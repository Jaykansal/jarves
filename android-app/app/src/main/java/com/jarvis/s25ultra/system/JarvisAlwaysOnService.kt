package com.jarvis.s25ultra.system

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.jarvis.s25ultra.LockScreenJarvisActivity
import com.jarvis.s25ultra.MainActivity
import com.jarvis.s25ultra.data.AiConfigRepository
import com.jarvis.s25ultra.ui.hud.SystemSideGridView
import com.jarvis.s25ultra.voice.OwnerVoiceMatcher
import java.util.Calendar
import kotlin.math.sqrt

/**
 * Always-on background microphone, autonomous timetable/care engine, and side-grid service for E.N.I.D.
 * Combines AudioRecord VAD + acoustic wake fallback (for screen-off reliability when Google SpeechRecognizer
 * is blocked on lockscreen) + phonetic SpeechRecognizer wake matching ("Hi Enid").
 */
class JarvisAlwaysOnService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var sideGridView: SystemSideGridView? = null
    private var windowManager: WindowManager? = null
    @Volatile
    private var isRunning = false
    @Volatile
    private var vadThread: Thread? = null
    @Volatile
    private var vadActive = false
    @Volatile
    private var micPausedForForeground = false
    @Volatile
    private var lastWakeTimeMs = 0L
    @Volatile
    private var lastCapturedAudio: ShortArray? = null
    private lateinit var configRepo: AiConfigRepository

    private val autonomousCareRunnable = object : Runnable {
        override fun run() {
            if (!isRunning) return
            runCatching { checkAutonomousCareAndTimetable() }
            handler.postDelayed(this, 60_000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        configRepo = AiConfigRepository(this)
        createNotificationChannels()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceCompat.startForeground(
                this,
                NOTIF_ID,
                buildNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIF_ID, buildNotification())
        }
        acquireWakeLock()
        attachSideGridOverlayIfAllowed()
        isRunning = true
        isServiceActive = true
        startVadLoop()
        handler.postDelayed(autonomousCareRunnable, 15_000L)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE_MIC -> {
                micPausedForForeground = true
                vadActive = false
                vadThread?.interrupt()
                handler.removeCallbacksAndMessages(null)
                handler.postDelayed(autonomousCareRunnable, 60_000L)
                destroyRecognizer()
                return START_STICKY
            }
            ACTION_RESUME_MIC -> {
                micPausedForForeground = false
                attachSideGridOverlayIfAllowed()
                if (!vadActive) {
                    handler.postDelayed({ startVadLoop() }, 300L)
                }
                return START_STICKY
            }
        }
        attachSideGridOverlayIfAllowed()
        return START_STICKY
    }

    private fun checkAutonomousCareAndTimetable() {
        val cal = Calendar.getInstance()
        val dayKey = "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
        val hr = cal.get(Calendar.HOUR_OF_DAY)
        val min = cal.get(Calendar.MINUTE)

        // 1. Timetable reminders
        for (slot in configRepo.loadTimetable()) {
            if (!slot.enabled) continue
            if (slot.hour == hr && kotlin.math.abs(slot.minute - min) <= 1) {
                val fireKey = "tt_${dayKey}_${slot.hour}_${slot.minute}"
                if (!configRepo.wasProactiveEventFired(fireKey)) {
                    configRepo.markProactiveEventFired(fireKey)
                    sendCareNotification(
                        title = "E.N.I.D. • Timetable (%02d:%02d)".format(slot.hour, slot.minute),
                        body = "${slot.title} ka time ho gaya hai! Chalo start karo."
                    )
                }
            }
        }

        // 2. Battery care check-ins
        val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
        val charging = bm.isCharging
        if (pct in 1..15 && !charging) {
            val lowKey = "bat_low_${dayKey}_$hr"
            if (!configRepo.wasProactiveEventFired(lowKey)) {
                configRepo.markProactiveEventFired(lowKey)
                sendCareNotification(
                    title = "E.N.I.D. • Battery Care",
                    body = "Battery sirf $pct% bachi hai, please charger laga do!"
                )
            }
        } else if (pct >= 100 && charging) {
            val fullKey = "bat_full_${dayKey}_$hr"
            if (!configRepo.wasProactiveEventFired(fullKey)) {
                configRepo.markProactiveEventFired(fullKey)
                sendCareNotification(
                    title = "E.N.I.D. • Full Charge",
                    body = "Phone 100% charge ho gaya hai, charger nikaal do!"
                )
            }
        }

        // 3. Late night gentle sleep care if screen is active
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (pm.isInteractive && hr == 23 && min in 30..32) {
            val sleepKey = "sleep_$dayKey"
            if (!configRepo.wasProactiveEventFired(sleepKey)) {
                configRepo.markProactiveEventFired(sleepKey)
                sendCareNotification(
                    title = "E.N.I.D. • Sleep Check",
                    body = "Raat ke 11:30 baj gaye hain, ab phone rakho aur aaram se so jaao!"
                )
            }
        }
    }

    private fun sendCareNotification(title: String, body: String) {
        val openIntent = PendingIntent.getActivity(
            this,
            3001,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(this, WAKE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .build()
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify((System.currentTimeMillis() % 10000).toInt() + 4000, notif)
    }

    private fun attachSideGridOverlayIfAllowed() {
        val cfg = configRepo.loadConfig()
        if (!cfg.vibrantSideGridsEnabled || !Settings.canDrawOverlays(this)) {
            removeSideGridOverlay()
            return
        }
        if (sideGridView != null) return

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_SYSTEM_OVERLAY
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        val view = SystemSideGridView(this)
        runCatching {
            windowManager?.addView(view, params)
            sideGridView = view
        }
    }

    private fun removeSideGridOverlay() {
        sideGridView?.let { v ->
            runCatching { windowManager?.removeView(v) }
        }
        sideGridView = null
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "EnidS25Ultra::AlwaysOnWakeLock").apply {
            acquire(6 * 60 * 60 * 1000L)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startVadLoop() {
        if (!isRunning || vadActive || micPausedForForeground) return
        val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) return

        vadActive = true
        vadThread = Thread {
            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(3200)
            val buffer = ShortArray(1600)
            val windowBuf = ShortArray(1600 * 12) // 1.2s speech window for acoustic wake check
            var windowPos = 0

            var recorder: AudioRecord? = null
            try {
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    vadActive = false
                    handler.postDelayed({ startPassiveWakeListen() }, 600L)
                    return@Thread
                }
                recorder.startRecording()
                var speechFrames = 0
                var capturing = false
                while (isRunning && vadActive) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read <= 0) {
                        Thread.sleep(60)
                        continue
                    }
                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val s = buffer[i].toDouble()
                        sumSq += s * s
                    }
                    val rms = sqrt(sumSq / read)
                    if (capturing) {
                        val copyLen = minOf(read, windowBuf.size - windowPos)
                        System.arraycopy(buffer, 0, windowBuf, windowPos, copyLen)
                        windowPos += copyLen
                        if (windowPos >= windowBuf.size) {
                            lastCapturedAudio = windowBuf.copyOf()
                            vadActive = false
                            break
                        }
                    } else if (rms > 980.0) {
                        speechFrames++
                        if (speechFrames >= 3) {
                            capturing = true
                            windowPos = 0
                            val copyLen = minOf(read, windowBuf.size)
                            System.arraycopy(buffer, 0, windowBuf, 0, copyLen)
                            windowPos = copyLen
                        }
                    } else {
                        speechFrames = 0
                    }
                }
            } catch (_: Throwable) {
                vadActive = false
            } finally {
                runCatching { recorder?.stop() }
                runCatching { recorder?.release() }
            }

            if (isRunning && !micPausedForForeground) {
                handler.post { evaluateWakeAudioThenRecognize() }
            }
        }.apply {
            name = "EnidVadThread"
            isDaemon = true
            start()
        }
    }

    private fun evaluateWakeAudioThenRecognize() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val isScreenOff = !pm.isInteractive
        val wakeProfile = configRepo.loadWakePhraseProfile()
        val captured = lastCapturedAudio
        lastCapturedAudio = null

        // If screen is OFF and Jay enrolled his "Hi Enid" acoustic wake signature, check it offline first!
        if (isScreenOff && wakeProfile != null && captured != null) {
            if (OwnerVoiceMatcher.matchesWakeAudio(wakeProfile, captured, captured.size)) {
                val now = System.currentTimeMillis()
                if (now - lastWakeTimeMs >= 6000L) {
                    lastWakeTimeMs = now
                    wakeScreenAndLaunchLockHud("")
                    handler.postDelayed({ startVadLoop() }, 5500L)
                    return
                }
            }
        }
        startPassiveWakeListen()
    }

    private fun startPassiveWakeListen() {
        if (!isRunning || micPausedForForeground) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            handler.postDelayed({ startVadLoop() }, 2000L)
            return
        }
        destroyRecognizer()

        val cfg = configRepo.loadConfig()
        val sr = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}

            override fun onError(error: Int) {
                destroyRecognizer()
                handler.postDelayed({ startVadLoop() }, 450L)
            }

            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                handleHeardPhrase(text, cfg.wakeWordPhrase)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (containsWakeWord(text, cfg.wakeWordPhrase)) {
                    handleHeardPhrase(text, cfg.wakeWordPhrase)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, cfg.speechLocale)
            putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayOf("hi-IN", "en-IN"))
        }
        runCatching { sr.startListening(intent) }.onFailure {
            handler.postDelayed({ startVadLoop() }, 1000L)
        }
    }

    private fun containsWakeWord(text: String, wakePhrase: String): Boolean {
        val target = wakePhrase.trim().lowercase().ifBlank { "enid" }
        val escaped = Regex.escape(target)
        // Exact "enid" word OR greeting + common Google STT phonetic variants of "Hi Enid"
        val exactRx = Regex("(?:^|\\s|[,.!?])(?:$escaped|enid|एनिड|एनीड|इनिड)(?:$|\\s|[,.!?])", RegexOption.IGNORE_CASE)
        val greetingPhoneticRx = Regex("\\b(?:hi|hey|hello|ok)\\s+(?:enid|unit|need|in it|anid|ened|annied|he need)\\b", RegexOption.IGNORE_CASE)
        return exactRx.containsMatchIn(text) || greetingPhoneticRx.containsMatchIn(text)
    }

    private fun handleHeardPhrase(text: String, wakePhrase: String) {
        if (!containsWakeWord(text, wakePhrase)) {
            destroyRecognizer()
            handler.postDelayed({ startVadLoop() }, 350L)
            return
        }

        val now = System.currentTimeMillis()
        if (now - lastWakeTimeMs < 6000L) {
            destroyRecognizer()
            handler.postDelayed({ startVadLoop() }, 1000L)
            return
        }
        lastWakeTimeMs = now

        destroyRecognizer()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val isScreenOn = pm.isInteractive
        val extractedCommand = text
            .replace(Regex("(?i)\\b(hey|hi|ok|hello)?\\s*(enid|unit|need|in it|anid|ened|annied|एनिड|एनीड|इनिड)\\b"), "")
            .trim()

        if (!isScreenOn) {
            wakeScreenAndLaunchLockHud(extractedCommand)
        } else {
            val mainIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_VOICE_WAKE, true)
                putExtra(EXTRA_INITIAL_COMMAND, extractedCommand)
            }
            startActivity(mainIntent)
        }
        handler.postDelayed({ startVadLoop() }, 5000L)
    }

    private fun wakeScreenAndLaunchLockHud(initialCommand: String) {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        @Suppress("DEPRECATION")
        val screenWake = pm.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "EnidS25Ultra::ScreenWake"
        )
        runCatching { screenWake.acquire(8000L) }

        val lockIntent = Intent(this, LockScreenJarvisActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(EXTRA_INITIAL_COMMAND, initialCommand)
        }

        val fullScreenPending = PendingIntent.getActivity(
            this,
            2051,
            lockIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val wakeNotif = NotificationCompat.Builder(this, WAKE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("E.N.I.D. Listening")
            .setContentText("Haan bolo, main sun rahi hoon...")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setFullScreenIntent(fullScreenPending, true)
            .setAutoCancel(true)
            .build()

        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(WAKE_NOTIF_ID, wakeNotif)
        runCatching { startActivity(lockIntent) }
    }

    private fun destroyRecognizer() {
        runCatching {
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "E.N.I.D. Background Core",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
            nm.createNotificationChannel(
                NotificationChannel(
                    WAKE_CHANNEL_ID,
                    "E.N.I.D. Wake & Care Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, JarvisAlwaysOnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("E.N.I.D. Active")
            .setContentText("Autonomous care, timetable & 'Hi Enid' wake active")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_media_pause, "Pause", stopIntent)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        isRunning = false
        isServiceActive = false
        vadActive = false
        vadThread?.interrupt()
        handler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        removeSideGridOverlay()
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "enid_always_on_channel"
        private const val WAKE_CHANNEL_ID = "enid_screen_off_wake_channel"
        private const val NOTIF_ID = 2050
        private const val WAKE_NOTIF_ID = 2051
        const val ACTION_STOP = "com.jarvis.s25ultra.STOP_ALWAYS_ON"
        const val ACTION_PAUSE_MIC = "com.jarvis.s25ultra.PAUSE_MIC"
        const val ACTION_RESUME_MIC = "com.jarvis.s25ultra.RESUME_MIC"
        const val EXTRA_VOICE_WAKE = "extra_voice_wake"
        const val EXTRA_INITIAL_COMMAND = "extra_initial_command"

        @Volatile
        var isServiceActive: Boolean = false
            private set

        fun start(context: Context) {
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasMic) return
            val intent = Intent(context, JarvisAlwaysOnService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun pauseMicForForeground(context: Context) {
            if (!isServiceActive) return
            runCatching {
                context.startService(Intent(context, JarvisAlwaysOnService::class.java).setAction(ACTION_PAUSE_MIC))
            }
        }

        fun resumeMicAfterForeground(context: Context) {
            if (!isServiceActive) return
            runCatching {
                context.startService(Intent(context, JarvisAlwaysOnService::class.java).setAction(ACTION_RESUME_MIC))
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, JarvisAlwaysOnService::class.java))
        }
    }
}
