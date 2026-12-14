package com.jarvis.s25ultra.system

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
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
import com.jarvis.s25ultra.LockScreenJarvisActivity
import com.jarvis.s25ultra.MainActivity
import com.jarvis.s25ultra.data.AiConfigRepository
import com.jarvis.s25ultra.ui.hud.SystemSideGridView

class JarvisAlwaysOnService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var sideGridView: SystemSideGridView? = null
    private var windowManager: WindowManager? = null
    private var isRunning = false
    private lateinit var configRepo: AiConfigRepository

    override fun onCreate() {
        super.onCreate()
        configRepo = AiConfigRepository(this)
        createNotificationChannel()
        startForeground(NOTIF_ID, buildNotification())
        acquireWakeLock()
        attachSideGridOverlayIfAllowed()
        isRunning = true
        isServiceActive = true
        scheduleWakeListening(300L)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        attachSideGridOverlayIfAllowed()
        return START_STICKY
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
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "JarvisS25Ultra::AlwaysOnWakeLock").apply {
            acquire(60 * 60 * 1000L)
        }
    }

    private fun scheduleWakeListening(delayMs: Long) {
        if (!isRunning) return
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ startPassiveWakeListen() }, delayMs)
    }

    private fun startPassiveWakeListen() {
        if (!isRunning || !SpeechRecognizer.isRecognitionAvailable(this)) return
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
                scheduleWakeListening(if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1200L else 550L)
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
        runCatching { sr.startListening(intent) }.onFailure { scheduleWakeListening(1000L) }
    }

    private fun containsWakeWord(text: String, wakePhrase: String): Boolean {
        val lower = text.lowercase()
        val target = wakePhrase.lowercase().ifBlank { "jarvis" }
        return target in lower || "jarves" in lower || "जार्विस" in text
    }

    private fun handleHeardPhrase(text: String, wakePhrase: String) {
        if (!containsWakeWord(text, wakePhrase)) {
            scheduleWakeListening(350L)
            return
        }

        destroyRecognizer()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val isScreenOn = pm.isInteractive
        val extractedCommand = text
            .replace(Regex("(?i)(hey|hi|ok|hello)?\\s*(jarvis|jarves|जार्विस)"), "")
            .trim()

        if (!isScreenOn) {
            val lockIntent = Intent(this, LockScreenJarvisActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(EXTRA_INITIAL_COMMAND, extractedCommand)
            }
            startActivity(lockIntent)
        } else {
            val mainIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_VOICE_WAKE, true)
                putExtra(EXTRA_INITIAL_COMMAND, extractedCommand)
            }
            startActivity(mainIntent)
        }
        scheduleWakeListening(4500L)
    }

    private fun destroyRecognizer() {
        runCatching {
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "J.A.R.V.I.S. Always-On Wake Core",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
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
            .setContentTitle("J.A.R.V.I.S. 2050 Active")
            .setContentText("Listening for Jay Sir ('Hey Jarvis') + Vibrant Side Grids")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_media_pause, "Pause", stopIntent)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        isRunning = false
        isServiceActive = false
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
        private const val CHANNEL_ID = "jarvis_always_on_channel"
        private const val NOTIF_ID = 2050
        const val ACTION_STOP = "com.jarvis.s25ultra.STOP_ALWAYS_ON"
        const val EXTRA_VOICE_WAKE = "extra_voice_wake"
        const val EXTRA_INITIAL_COMMAND = "extra_initial_command"

        @Volatile
        var isServiceActive: Boolean = false
            private set

        fun start(context: Context) {
            val intent = Intent(context, JarvisAlwaysOnService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, JarvisAlwaysOnService::class.java))
        }
    }
}
