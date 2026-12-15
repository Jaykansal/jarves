package com.jarvis.s25ultra.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import kotlin.math.sin

class VoiceEngine(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onAudioLevel: (Float) -> Unit,
    private val onListeningStarted: () -> Unit,
    private val onTranscript: (String, Boolean) -> Unit,
    private val onListeningError: (String) -> Unit,
    private val onSpeakingStateChanged: (Boolean) -> Unit
) {
    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var ttsReady = false
    private var speakPulseJob: Job? = null

    private var speechLocaleTag: String = "en-IN"
    private var femaleVoiceEnabled: Boolean = true
    private var voicePitch: Float = 1.08f
    private var voiceSpeed: Float = 0.99f

    init {
        initTts()
    }

    fun setSpeechLocale(localeTag: String) {
        speechLocaleTag = localeTag
    }

    fun updateVoiceProfile(femaleEnabled: Boolean, pitch: Float, speed: Float) {
        femaleVoiceEnabled = femaleEnabled
        voicePitch = pitch.coerceIn(0.80f, 1.40f)
        voiceSpeed = speed.coerceIn(0.80f, 1.30f)
        applyVoiceSelection(Locale.forLanguageTag(speechLocaleTag))
    }

    private fun initTts() {
        textToSpeech = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                applyVoiceSelection(Locale.forLanguageTag("en-IN"))
                ttsReady = true
            }
        }

        textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                scope.launch(Dispatchers.Main) {
                    onSpeakingStateChanged(true)
                    startSpeakPulse()
                }
            }

            override fun onDone(utteranceId: String?) {
                scope.launch(Dispatchers.Main) {
                    stopSpeakPulse()
                    onSpeakingStateChanged(false)
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                scope.launch(Dispatchers.Main) {
                    stopSpeakPulse()
                    onSpeakingStateChanged(false)
                }
            }
        })
    }

    fun startListening() {
        val hasMic = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            onListeningError("Microphone permission allow karein pehle.")
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onListeningError("Speech recognition service unavailable on this device.")
            return
        }
        com.jarvis.s25ultra.system.JarvisAlwaysOnService.pauseMicForForeground(context)
        stopSpeaking()
        destroyRecognizer()

        scope.launch(Dispatchers.Main) {
            delay(140)
            launchRecognizerInternal()
        }
    }

    private fun launchRecognizerInternal() {
        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        speechRecognizer = recognizer
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                onListeningStarted()
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
                onAudioLevel(normalized)
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                onAudioLevel(0.15f)
            }

            override fun onError(error: Int) {
                onAudioLevel(0f)
                val msg = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Audio capture failed."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during voice recognition."
                    SpeechRecognizer.ERROR_NO_MATCH -> "No speech detected."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Listening timed out."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
                    else -> "Voice recognizer error ($error)."
                }
                onListeningError(msg)
            }

            override fun onResults(results: Bundle?) {
                onAudioLevel(0f)
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (text.isNotBlank()) {
                    onTranscript(text, true)
                } else {
                    onListeningError("Could not understand audio.")
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (text.isNotBlank()) {
                    onTranscript(text, false)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, speechLocaleTag)
            putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayOf("hi-IN", "en-IN", "en-US"))
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        recognizer.startListening(intent)
    }

    fun stopListening() {
        runCatching { speechRecognizer?.stopListening() }
        onAudioLevel(0f)
    }

    fun speak(text: String) {
        if (!ttsReady || text.isBlank()) return
        val hasDevanagari = text.any { it in '\u0900'..'\u097F' }
        val looksHinglish = !hasDevanagari && listOf(
            "aap", "main", "hoon", "hai", "kya", "nahi", "karo", "mera", "meri", "batao", "yaad", "kaise", "theek"
        ).count { Regex("\\b$it\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) } >= 2

        val targetLocale = when {
            hasDevanagari -> Locale.forLanguageTag("hi-IN")
            looksHinglish -> Locale.forLanguageTag("en-IN")
            else -> Locale.forLanguageTag(speechLocaleTag)
        }
        applyVoiceSelection(targetLocale)

        val clean = text
            .replace(Regex("[*#`_]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(1200)
        textToSpeech?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
    }

    private fun applyVoiceSelection(preferredLocale: Locale) {
        val tts = textToSpeech ?: return
        runCatching {
            val res = tts.isLanguageAvailable(preferredLocale)
            if (res >= TextToSpeech.LANG_AVAILABLE) {
                tts.language = preferredLocale
            } else {
                tts.language = Locale.forLanguageTag("en-IN")
            }

            if (femaleVoiceEnabled) {
                val allVoices = tts.voices.orEmpty()
                val femaleTokens = listOf(
                    "female", "woman", "girl", "lekha", "veena", "aditi", "kajal",
                    "raveena", "aria", "jenny", "samantha", "tessa", "sfg", "iob",
                    "tpf", "gba", "en-in-x-enc", "en-in-x-end", "en-in-x-ena",
                    "hi-in-x-hia", "hi-in-x-hid", "hi-in-x-hic", "f00"
                )
                val maleTokens = listOf("male", "man", "rishi", "daniel", "arthur", "en-in-x-ene", "en-in-x-end-network", "hi-in-x-hie", "hi-in-x-hif", "iom")

                val langVoices = allVoices.filter {
                    it.locale.language.equals(preferredLocale.language, ignoreCase = true)
                }.ifEmpty { allVoices.toList() }

                val chosen = langVoices
                    .filter { v ->
                        val n = v.name.lowercase(Locale.ROOT)
                        femaleTokens.any { it in n } || maleTokens.none { it in n }
                    }
                    .maxByOrNull { v ->
                        val n = v.name.lowercase(Locale.ROOT)
                        var score = 0
                        if (v.locale.country.equals(preferredLocale.country, ignoreCase = true)) score += 3
                        if (femaleTokens.any { it in n }) score += 12
                        if (maleTokens.any { it in n }) score -= 10
                        if (!v.isNetworkConnectionRequired) score += 2
                        if (v.quality >= android.speech.tts.Voice.QUALITY_HIGH) score += 3
                        score
                    }
                if (chosen != null) {
                    tts.voice = chosen
                }
                tts.setPitch(voicePitch)
                tts.setSpeechRate(voiceSpeed)
            } else {
                tts.setPitch(0.92f)
                tts.setSpeechRate(1.04f)
            }
        }
    }

    fun stopSpeaking() {
        stopSpeakPulse()
        runCatching { textToSpeech?.stop() }
        onSpeakingStateChanged(false)
    }

    private fun startSpeakPulse() {
        speakPulseJob?.cancel()
        speakPulseJob = scope.launch {
            var t = 0f
            while (true) {
                t += 0.25f
                val amp = (0.45f + 0.4f * kotlin.math.abs(sin(t)) + 0.12f * kotlin.math.abs(sin(t * 2.3f))).coerceIn(0.2f, 0.98f)
                onAudioLevel(amp)
                delay(45)
            }
        }
    }

    private fun stopSpeakPulse() {
        speakPulseJob?.cancel()
        speakPulseJob = null
        onAudioLevel(0f)
    }

    private fun destroyRecognizer() {
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    fun release() {
        stopSpeaking()
        destroyRecognizer()
        runCatching { textToSpeech?.shutdown() }
        textToSpeech = null
    }
}
