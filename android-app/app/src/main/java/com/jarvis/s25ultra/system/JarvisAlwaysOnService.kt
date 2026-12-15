package com.jarvis.s25ultra.system

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
import com.jarvis.s25ultra.data.OnDeviceLlmEngine
import com.jarvis.s25ultra.data.PersonalBrainEngine
import com.jarvis.s25ultra.data.UnifiedAiClient
import com.jarvis.s25ultra.ui.hud.FloatingEnidOverlayView
import com.jarvis.s25ultra.ui.hud.SystemSideGridView
import com.jarvis.s25ultra.voice.OwnerVoiceMatcher
import com.jarvis.s25ultra.voice.VoiceEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.sqrt

/**
 * Always-on background E.N.I.D. core:
 * - Fast 150ms VAD -> SpeechRecognizer handoff (works while using ANY other app or screen off)
 * - Executes commands & answers DIRECTLY over other apps via FloatingEnidOverlayView + VoiceEngine TTS
 * - Wakes LockScreenJarvisActivity via Full-Screen Intent when screen is OFF
 * - Runs autonomous timetable & care checks every 60 seconds
 */
class JarvisAlwaysOnService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var recognizer: SpeechRecognizer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var sideGridView: SystemSideGridView? = null
    private var floatingOverlayView: FloatingEnidOverlayView? = null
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

    private lateinit var configRepo: AiConfigRepository
    private lateinit var personalBrain: PersonalBrainEngine
    private lateinit var onDeviceLlm: OnDeviceLlmEngine
    private lateinit var toolExecutor: DeviceToolExecutor
    private lateinit var sensorCore: RobotSensorCore
    private lateinit var aiClient: UnifiedAiClient
    private lateinit var voiceEngine: VoiceEngine

    private val hideOverlayRunnable = Runnable { removeFloatingOverlay() }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                val cfg = configRepo.loadConfig()
                // Pocket guard: only launch OLED hologram if phone is NOT covered in pocket/face-down
                if (cfg.lockScreenStandbyAnim && !sensorCore.snapshot.value.isCovered) {
                    wakeScreenAndLaunchLockHud("", silentStandby = true)
                }
            }
        }
    }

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
        personalBrain = PersonalBrainEngine(configRepo)
        onDeviceLlm = OnDeviceLlmEngine(this)
        sensorCore = RobotSensorCore(this).apply { start() }
        toolExecutor = DeviceToolExecutor(this, configRepo, sensorCore)
        aiClient = UnifiedAiClient(toolExecutor, configRepo, personalBrain, onDeviceLlm)
        voiceEngine = VoiceEngine(
            context = this,
            scope = serviceScope,
            onAudioLevel = {},
            onListeningStarted = {},
            onTranscript = { _, _ -> },
            onListeningError = {},
            onSpeakingStateChanged = {}
        )
        val cfg = configRepo.loadConfig()
        voiceEngine.setSpeechLocale(cfg.speechLocale)
        voiceEngine.updateVoiceProfile(cfg.femaleVoiceEnabled, cfg.voicePitch, cfg.voiceSpeed)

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
        runCatching {
            registerReceiver(screenReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        }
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
                removeFloatingOverlay()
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

        for (slot in configRepo.loadTimetable()) {
            if (!slot.enabled) continue
            if (slot.hour == hr && kotlin.math.abs(slot.minute - min) <= 1) {
                val fireKey = "tt_${dayKey}_${slot.hour}_${slot.minute}"
                if (!configRepo.wasProactiveEventFired(fireKey)) {
                    configRepo.markProactiveEventFired(fireKey)
                    val msg = "${slot.title} ka time ho gaya hai! Chalo start karo."
                    sendCareNotification("E.N.I.D. • Timetable (%02d:%02d)".format(slot.hour, slot.minute), msg)
                    showFloatingOverlay("E.N.I.D. • TIMETABLE", msg, 6000L)
                    voiceEngine.speak(msg)
                }
            }
        }

        val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
        val charging = bm.isCharging
        if (pct in 1..15 && !charging) {
            val lowKey = "bat_low_${dayKey}_$hr"
            if (!configRepo.wasProactiveEventFired(lowKey)) {
                configRepo.markProactiveEventFired(lowKey)
                sendCareNotification("E.N.I.D. • Battery Care", "Battery sirf $pct% bachi hai, please charger laga do!")
            }
        } else if (pct >= 100 && charging) {
            val fullKey = "bat_full_${dayKey}_$hr"
            if (!configRepo.wasProactiveEventFired(fullKey)) {
                configRepo.markProactiveEventFired(fullKey)
                sendCareNotification("E.N.I.D. • Full Charge", "Phone 100% charge ho gaya hai, charger nikaal do!")
            }
        }

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (pm.isInteractive && hr == 23 && min in 30..32) {
            val sleepKey = "sleep_$dayKey"
            if (!configRepo.wasProactiveEventFired(sleepKey)) {
                configRepo.markProactiveEventFired(sleepKey)
                sendCareNotification("E.N.I.D. • Sleep Check", "Raat ke 11:30 baj gaye hain, ab phone rakho aur aaram se so jaao!")
            }
        }
    }

    private fun sendCareNotification(title: String, body: String) {
        val openIntent = PendingIntent.getActivity(this, 3001, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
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

    private fun showFloatingOverlay(title: String, body: String, autoHideMs: Long = 5500L) {
        if (!Settings.canDrawOverlays(this)) return
        handler.post {
            handler.removeCallbacks(hideOverlayRunnable)
            val wm = windowManager ?: (getSystemService(Context.WINDOW_SERVICE) as WindowManager).also { windowManager = it }
            val view = floatingOverlayView
            if (view != null) {
                view.statusTitle = title
                view.messageBody = body
            } else {
                val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_SYSTEM_OVERLAY
                }
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    overlayType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    y = (resources.displayMetrics.density * 38).toInt()
                }
                val newView = FloatingEnidOverlayView(this).apply {
                    statusTitle = title
                    messageBody = body
                }
                runCatching {
                    wm.addView(newView, params)
                    floatingOverlayView = newView
                }
            }
            if (autoHideMs > 0L) {
                handler.postDelayed(hideOverlayRunnable, autoHideMs)
            }
        }
    }

    private fun removeFloatingOverlay() {
        floatingOverlayView?.let { v ->
            runCatching { windowManager?.removeView(v) }
        }
        floatingOverlayView = null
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
        sideGridView?.let { v -> runCatching { windowManager?.removeView(v) } }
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
            val buffer = ShortArray(800) // 50ms chunks for fast 150ms handoff!
            val offScreenBuf = ShortArray(1600 * 10)
            var offScreenPos = 0

            var recorder: AudioRecord? = null
            var triggeredOfflineWake = false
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
                    handler.postDelayed({ startPassiveWakeListen() }, 500L)
                    return@Thread
                }
                recorder.startRecording()
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                var speechFrames = 0
                var capturingOffline = false

                while (isRunning && vadActive) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read <= 0) {
                        Thread.sleep(40)
                        continue
                    }
                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val s = buffer[i].toDouble()
                        sumSq += s * s
                    }
                    val rms = sqrt(sumSq / read)
                    val screenOff = !pm.isInteractive
                    val wakeProfile = configRepo.loadWakePhraseProfile()

                    if (capturingOffline) {
                        val copyLen = minOf(read, offScreenBuf.size - offScreenPos)
                        System.arraycopy(buffer, 0, offScreenBuf, offScreenPos, copyLen)
                        offScreenPos += copyLen
                        if (offScreenPos >= offScreenBuf.size) {
                            if (wakeProfile != null && OwnerVoiceMatcher.matchesWakeAudio(wakeProfile, offScreenBuf, offScreenPos)) {
                                triggeredOfflineWake = true
                            }
                            vadActive = false
                            break
                        }
                    } else if (rms > 650.0) {
                        speechFrames++
                        if (speechFrames >= 2) {
                            if (screenOff && wakeProfile != null) {
                                capturingOffline = true
                                offScreenPos = 0
                                val copyLen = minOf(read, offScreenBuf.size)
                                System.arraycopy(buffer, 0, offScreenBuf, 0, copyLen)
                                offScreenPos = copyLen
                            } else {
                                // Hand off to SpeechRecognizer in 100ms!
                                vadActive = false
                                break
                            }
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
                handler.post {
                    if (triggeredOfflineWake) {
                        val now = System.currentTimeMillis()
                        if (now - lastWakeTimeMs >= 5500L) {
                            lastWakeTimeMs = now
                            wakeScreenAndLaunchLockHud("", silentStandby = false)
                            handler.postDelayed({ startVadLoop() }, 5500L)
                            return@post
                        }
                    }
                    startPassiveWakeListen()
                }
            }
        }.apply {
            name = "EnidVadThread"
            isDaemon = true
            start()
        }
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
                handler.postDelayed({ startVadLoop() }, 400L)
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
        val exactRx = Regex("(?:^|\\s|[,.!?])(?:$escaped|enid|anid|inid|innit|e need|एनिड|एनीड|इनिड|ऐनिड)(?:$|\\s|[,.!?])", RegexOption.IGNORE_CASE)
        val greetingPhoneticRx = Regex("\\b(?:hi|hey|hello|ok)\\s+(?:enid|unit|need|in it|anid|ened|annied|he need|i need|e need)\\b", RegexOption.IGNORE_CASE)
        return exactRx.containsMatchIn(text) || greetingPhoneticRx.containsMatchIn(text)
    }

    private fun handleHeardPhrase(text: String, wakePhrase: String) {
        if (!containsWakeWord(text, wakePhrase)) {
            destroyRecognizer()
            handler.postDelayed({ startVadLoop() }, 350L)
            return
        }

        val now = System.currentTimeMillis()
        if (now - lastWakeTimeMs < 5500L) {
            destroyRecognizer()
            handler.postDelayed({ startVadLoop() }, 800L)
            return
        }
        lastWakeTimeMs = now

        destroyRecognizer()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val isScreenOn = pm.isInteractive
        val extractedCommand = text
            .replace(Regex("(?i)\\b(hey|hi|ok|hello)?\\s*(enid|unit|need|in it|anid|ened|annied|inid|innit|e need|एनिड|एनीड|इनिड|ऐनिड)\\b"), "")
            .trim()

        if (!isScreenOn) {
            sensorCore.pulseHaptic(30L, 190)
            wakeScreenAndLaunchLockHud(extractedCommand, silentStandby = false)
            handler.postDelayed({ startVadLoop() }, 5500L)
        } else {
            sensorCore.pulseHaptic(24L, 160)
            // Execute directly over ANY open app without forcing MainActivity!
            if (extractedCommand.isNotBlank()) {
                executeCommandInOverlay(extractedCommand)
            } else {
                listenForCommandOverOtherApps()
            }
        }
    }

    private fun listenForCommandOverOtherApps() {
        showFloatingOverlay("E.N.I.D. • LISTENING", "Haan bolo, main sun rahi hoon...", 0L)
        voiceEngine.speak("Haan bolo")

        handler.postDelayed({
            if (!isRunning || micPausedForForeground) return@postDelayed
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
                    showFloatingOverlay("E.N.I.D.", "Koi command sunai nahi di, phir bolen.", 2800L)
                    handler.postDelayed({ startVadLoop() }, 1000L)
                }
                override fun onResults(results: Bundle?) {
                    val cmd = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    destroyRecognizer()
                    if (cmd.isNotBlank()) {
                        executeCommandInOverlay(cmd)
                    } else {
                        removeFloatingOverlay()
                        handler.postDelayed({ startVadLoop() }, 600L)
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val txt = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (txt.isNotBlank()) {
                        showFloatingOverlay("E.N.I.D. • HEARING", txt, 0L)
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
                removeFloatingOverlay()
                handler.postDelayed({ startVadLoop() }, 1000L)
            }
        }, 950L)
    }

    private fun executeCommandInOverlay(command: String) {
        showFloatingOverlay("E.N.I.D. • EXECUTING", command, 0L)
        serviceScope.launch {
            val cfg = configRepo.loadConfig()
            val history = configRepo.loadConversationHistory()
            val result = runCatching {
                aiClient.sendTurn(
                    config = cfg,
                    history = history,
                    userPrompt = command,
                    onToolExecuting = { status ->
                        showFloatingOverlay("E.N.I.D. • ACTION", status, 0L)
                    }
                )
            }.getOrNull()

            val reply = result?.replyText ?: "Command execute ho gaya."
            showFloatingOverlay("E.N.I.D.", reply, 6000L)
            if (!Settings.canDrawOverlays(this@JarvisAlwaysOnService)) {
                sendCareNotification("E.N.I.D. Reply", reply)
            }
            if (cfg.autoSpeak) {
                voiceEngine.speak(reply)
            }
            handler.postDelayed({ startVadLoop() }, 3500L)
        }
    }

    private fun wakeScreenAndLaunchLockHud(initialCommand: String, silentStandby: Boolean) {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!silentStandby) {
            @Suppress("DEPRECATION")
            val screenWake = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "EnidS25Ultra::ScreenWake"
            )
            runCatching { screenWake.acquire(8000L) }
        }

        val lockIntent = Intent(this, LockScreenJarvisActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(EXTRA_INITIAL_COMMAND, initialCommand)
            putExtra(EXTRA_SILENT_STANDBY, silentStandby)
        }

        val fullScreenPending = PendingIntent.getActivity(
            this,
            2051,
            lockIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val wakeNotif = NotificationCompat.Builder(this, WAKE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("E.N.I.D. Standby")
            .setContentText(if (silentStandby) "OLED Companion Active" else "Haan bolo, main sun rahi hoon...")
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
                NotificationChannel(CHANNEL_ID, "E.N.I.D. Background Core", NotificationManager.IMPORTANCE_LOW)
            )
            nm.createNotificationChannel(
                NotificationChannel(WAKE_CHANNEL_ID, "E.N.I.D. Wake & Care Alerts", NotificationManager.IMPORTANCE_HIGH)
            )
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stopIntent = PendingIntent.getService(
            this, 1, Intent(this, JarvisAlwaysOnService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("E.N.I.D. Active")
            .setContentText("Autonomous care, timetable & 'Hi Enid' active")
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
        runCatching { unregisterReceiver(screenReceiver) }
        destroyRecognizer()
        removeFloatingOverlay()
        removeSideGridOverlay()
        sensorCore.stop()
        voiceEngine.release()
        serviceScope.cancel()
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
        const val EXTRA_SILENT_STANDBY = "extra_silent_standby"

        @Volatile
        var isServiceActive: Boolean = false
            private set

        fun start(context: Context) {
            val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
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
