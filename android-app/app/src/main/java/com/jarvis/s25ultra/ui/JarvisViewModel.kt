package com.jarvis.s25ultra.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jarvis.s25ultra.data.AiConfigRepository
import com.jarvis.s25ultra.data.OfflineModelStatus
import com.jarvis.s25ultra.data.OnDeviceLlmEngine
import com.jarvis.s25ultra.data.PersonalBrainEngine
import com.jarvis.s25ultra.data.UnifiedAiClient
import com.jarvis.s25ultra.model.AiConfig
import com.jarvis.s25ultra.model.AiProvider
import com.jarvis.s25ultra.model.BrainState
import com.jarvis.s25ultra.model.ChatMessage
import com.jarvis.s25ultra.model.DeviceTelemetry
import com.jarvis.s25ultra.model.JarvisState
import com.jarvis.s25ultra.model.MemoryCategory
import com.jarvis.s25ultra.model.MemoryEntry
import com.jarvis.s25ultra.model.MessageRole
import com.jarvis.s25ultra.model.TimetableSlot
import com.jarvis.s25ultra.system.DeviceToolExecutor
import com.jarvis.s25ultra.system.JarvisAlwaysOnService
import com.jarvis.s25ultra.system.RobotSensorCore
import com.jarvis.s25ultra.voice.OwnerVoiceMatcher
import com.jarvis.s25ultra.voice.VoiceEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

data class JarvisUiState(
    val jarvisState: JarvisState = JarvisState.IDLE,
    val audioLevel: Float = 0f,
    val telemetry: DeviceTelemetry = DeviceTelemetry(),
    val config: AiConfig = AiConfig(),
    val messages: List<ChatMessage> = emptyList(),
    val liveTranscript: String = "",
    val statusBanner: String? = null,
    val showBootOverlay: Boolean = true,
    val pendingImageBase64: String? = null,
    val ownerVoiceEnrolled: Boolean = false,
    val isEnrollingVoice: Boolean = false,
    val brainState: BrainState = BrainState(),
    val memories: List<MemoryEntry> = emptyList(),
    val timetable: List<TimetableSlot> = emptyList(),
    val wakePhraseEnrolled: Boolean = false,
    val isEnrollingWakePhrase: Boolean = false,
    val offlineModel: OfflineModelStatus = OfflineModelStatus(),
    val sensorTiltX: Float = 0f,
    val sensorTiltY: Float = 0f
)

class JarvisViewModel(application: Application) : AndroidViewModel(application) {

    private val configRepository = AiConfigRepository(application)
    private val personalBrain = PersonalBrainEngine(configRepository)
    private val onDeviceLlm = OnDeviceLlmEngine(application)
    private val sensorCore = RobotSensorCore(application)
    private val toolExecutor = DeviceToolExecutor(application, configRepository, sensorCore)
    private val aiClient = UnifiedAiClient(toolExecutor, configRepository, personalBrain, onDeviceLlm)

    private val savedHistory = configRepository.loadConversationHistory()
    private val initialMessages = if (savedHistory.isNotEmpty()) {
        savedHistory
    } else {
        listOf(
            ChatMessage(
                role = MessageRole.JARVIS,
                text = "Hi Jay! Main ENID hoon—aapki personal AI companion. Ab aap mujhse Hindi, Hinglish ya English me kuch bhi pooch sakte hain ya phone control karwa sakte hain."
            )
        )
    }

    private val _uiState = MutableStateFlow(
        JarvisUiState(
            telemetry = toolExecutor.readTelemetry(),
            config = configRepository.loadConfig(),
            messages = initialMessages,
            ownerVoiceEnrolled = configRepository.loadOwnerVoiceProfile() != null,
            wakePhraseEnrolled = configRepository.loadWakePhraseProfile() != null,
            brainState = configRepository.loadBrainState(),
            memories = configRepository.loadMemoryEntries(),
            timetable = configRepository.loadTimetable()
        )
    )
    val uiState: StateFlow<JarvisUiState> = _uiState.asStateFlow()

    private val voiceEngine = VoiceEngine(
        context = application,
        scope = viewModelScope,
        onAudioLevel = { level ->
            _uiState.update { it.copy(audioLevel = level) }
        },
        onListeningStarted = {
            _uiState.update { it.copy(jarvisState = JarvisState.LISTENING, liveTranscript = "") }
        },
        onTranscript = { text, isFinal ->
            if (isFinal) {
                _uiState.update { it.copy(liveTranscript = "", jarvisState = JarvisState.IDLE) }
                sendMessage(text)
            } else {
                _uiState.update { it.copy(liveTranscript = text) }
            }
        },
        onListeningError = { err ->
            _uiState.update {
                it.copy(
                    jarvisState = JarvisState.IDLE,
                    liveTranscript = "",
                    statusBanner = err
                )
            }
        },
        onSpeakingStateChanged = { speaking ->
            _uiState.update { state ->
                val nextState = when {
                    speaking -> JarvisState.SPEAKING
                    state.jarvisState == JarvisState.SPEAKING -> JarvisState.IDLE
                    else -> state.jarvisState
                }
                state.copy(jarvisState = nextState)
            }
            if (!speaking && _uiState.value.config.continuousListening && _uiState.value.jarvisState == JarvisState.IDLE) {
                viewModelScope.launch {
                    delay(450)
                    if (_uiState.value.jarvisState == JarvisState.IDLE) {
                        toggleVoiceInput()
                    }
                }
            }
        }
    )

    init {
        val cfg = _uiState.value.config
        voiceEngine.setSpeechLocale(cfg.speechLocale)
        voiceEngine.updateVoiceProfile(cfg.femaleVoiceEnabled, cfg.voicePitch, cfg.voiceSpeed)
        if (cfg.alwaysOnWakeWord) {
            JarvisAlwaysOnService.start(getApplication())
        }
        viewModelScope.launch {
            sensorCore.start(onShake = {
                if (_uiState.value.jarvisState == JarvisState.IDLE && !_uiState.value.showBootOverlay) {
                    sensorCore.pulseHaptic(28L, 180)
                    toggleVoiceInput()
                }
            })
            sensorCore.snapshot.collect { snap ->
                _uiState.update { it.copy(sensorTiltX = snap.tiltX, sensorTiltY = snap.tiltY) }
            }
        }
        viewModelScope.launch {
            onDeviceLlm.status.collect { modelStatus ->
                _uiState.update { it.copy(offlineModel = modelStatus) }
            }
        }
        viewModelScope.launch {
            if (_uiState.value.telemetry.networkType == "WI-FI" && !onDeviceLlm.isModelReady()) {
                onDeviceLlm.downloadOfflineModel()
            }
        }
        viewModelScope.launch {
            while (true) {
                _uiState.update { it.copy(telemetry = toolExecutor.readTelemetry()) }
                delay(5000)
            }
        }
    }

    fun startOfflineModelDownload() {
        viewModelScope.launch {
            onDeviceLlm.downloadOfflineModel()
        }
    }

    fun enrollWakePhrase() {
        if (_uiState.value.isEnrollingWakePhrase) return
        viewModelScope.launch {
            JarvisAlwaysOnService.pauseMicForForeground(getApplication())
            _uiState.update {
                it.copy(
                    isEnrollingWakePhrase = true,
                    jarvisState = JarvisState.LISTENING,
                    statusBanner = "Say 'Hi Enid' clearly now (1.6 sec)..."
                )
            }
            delay(150)
            val profile = OwnerVoiceMatcher.recordWakePhraseSignature(1600L)
            if (profile != null) {
                configRepository.saveWakePhraseProfile(profile)
                _uiState.update {
                    it.copy(
                        isEnrollingWakePhrase = false,
                        wakePhraseEnrolled = true,
                        jarvisState = JarvisState.IDLE,
                        statusBanner = "'Hi Enid' screen-off wake calibrated!"
                    )
                }
                voiceEngine.speak("Screen-off wake saved. Ab phone band hone par bhi 'Hi Enid' bol sakte ho.")
            } else {
                _uiState.update {
                    it.copy(
                        isEnrollingWakePhrase = false,
                        jarvisState = JarvisState.ERROR,
                        statusBanner = "Could not capture 'Hi Enid'. Speak clearly near mic."
                    )
                }
            }
        }
    }

    fun dismissBootOverlay(speakGreeting: Boolean = true) {
        _uiState.update { it.copy(showBootOverlay = false) }
        if (speakGreeting && _uiState.value.config.autoSpeak) {
            voiceEngine.speak("Hi Jay, ENID online hai.")
        }
    }

    fun ensureBackgroundServiceIfPermitted() {
        if (_uiState.value.config.alwaysOnWakeWord) {
            JarvisAlwaysOnService.start(getApplication())
        }
    }

    fun greetJaySirAndListen() {
        viewModelScope.launch {
            voiceEngine.speak("Hi Jay, main sun rahi hoon.")
            delay(1300)
            if (_uiState.value.jarvisState == JarvisState.IDLE) {
                voiceEngine.startListening()
            }
        }
    }

    fun enrollOwnerVoice() {
        if (_uiState.value.isEnrollingVoice) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isEnrollingVoice = true,
                    jarvisState = JarvisState.LISTENING,
                    statusBanner = "Speak clearly for 2.5 seconds: 'Hi Jarvis, execute my command'..."
                )
            }
            val profile = OwnerVoiceMatcher.recordVoiceSignature(2400L)
            if (profile != null) {
                configRepository.saveOwnerVoiceProfile(profile)
                _uiState.update {
                    it.copy(
                        isEnrollingVoice = false,
                        ownerVoiceEnrolled = true,
                        jarvisState = JarvisState.IDLE,
                        statusBanner = "Jay Sir voice signature calibrated and locked."
                    )
                }
                voiceEngine.speak("Voice signature saved. Main ab aapki voice recognize kar rahi hoon.")
            } else {
                _uiState.update {
                    it.copy(
                        isEnrollingVoice = false,
                        jarvisState = JarvisState.ERROR,
                        statusBanner = "Could not capture voice sample. Check Mic permission and speak louder."
                    )
                }
            }
        }
    }

    fun clearOwnerVoice() {
        configRepository.clearOwnerVoiceProfile()
        _uiState.update {
            it.copy(
                ownerVoiceEnrolled = false,
                statusBanner = "Owner voice signature cleared."
            )
        }
    }

    fun toggleContinuousLiveVoice() {
        val next = !_uiState.value.config.continuousListening
        val updated = _uiState.value.config.copy(continuousListening = next)
        configRepository.saveConfig(updated)
        _uiState.update {
            it.copy(
                config = updated,
                statusBanner = if (next) "Live Voice Mode ON — bolo, main sun rahi hoon!" else "Live Voice Mode paused."
            )
        }
        if (next && _uiState.value.jarvisState == JarvisState.IDLE) {
            voiceEngine.startListening()
        } else if (!next && _uiState.value.jarvisState == JarvisState.LISTENING) {
            voiceEngine.stopListening()
            _uiState.update { it.copy(jarvisState = JarvisState.IDLE) }
        }
    }

    fun toggleVoiceInput() {
        when (_uiState.value.jarvisState) {
            JarvisState.LISTENING -> {
                voiceEngine.stopListening()
                _uiState.update { it.copy(jarvisState = JarvisState.IDLE) }
            }
            JarvisState.SPEAKING -> {
                voiceEngine.stopSpeaking()
                _uiState.update { it.copy(jarvisState = JarvisState.IDLE) }
            }
            JarvisState.THINKING, JarvisState.EXECUTING -> Unit
            else -> {
                sensorCore.pulseHaptic(22L, 150)
                _uiState.update { it.copy(statusBanner = null) }
                voiceEngine.startListening()
            }
        }
    }

    fun attachBitmap(bitmap: Bitmap) {
        viewModelScope.launch {
            val scaled = scaleBitmap(bitmap, 1024)
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            _uiState.update { it.copy(pendingImageBase64 = b64, statusBanner = "Visual frame attached. Ask anything about it.") }
        }
    }

    fun clearAttachedImage() {
        _uiState.update { it.copy(pendingImageBase64 = null) }
    }

    fun sendMessage(rawText: String) {
        val text = rawText.trim()
        val attachedImg = _uiState.value.pendingImageBase64
        if (text.isEmpty() && attachedImg == null) return

        val prompt = text.ifEmpty { "Analyze this image in detail." }
        val userMsg = ChatMessage(
            role = MessageRole.USER,
            text = prompt,
            imageBase64 = attachedImg
        )

        val historySnapshot = _uiState.value.messages
        _uiState.update {
            it.copy(
                messages = it.messages + userMsg,
                jarvisState = JarvisState.THINKING,
                pendingImageBase64 = null,
                statusBanner = null
            )
        }

        viewModelScope.launch {
            val cfg = _uiState.value.config
            runCatching {
                aiClient.sendTurn(
                    config = cfg,
                    history = historySnapshot,
                    userPrompt = prompt,
                    imageBase64 = attachedImg,
                    onToolExecuting = { label ->
                        _uiState.update { it.copy(jarvisState = JarvisState.EXECUTING, statusBanner = label) }
                    }
                )
            }.onSuccess { result ->
                val newMessages = mutableListOf<ChatMessage>()
                if (result.executedTools.isNotEmpty()) {
                    newMessages.add(
                        ChatMessage(
                            role = MessageRole.TOOL,
                            text = result.executedTools.joinToString("\n")
                        )
                    )
                }
                newMessages.add(
                    ChatMessage(
                        role = MessageRole.JARVIS,
                        text = result.replyText
                    )
                )
                _uiState.update {
                    val updatedMsgs = it.messages + newMessages
                    configRepository.saveConversationHistory(updatedMsgs)
                    it.copy(
                        messages = updatedMsgs,
                        jarvisState = JarvisState.IDLE,
                        statusBanner = null,
                        telemetry = toolExecutor.readTelemetry(),
                        brainState = configRepository.loadBrainState(),
                        memories = configRepository.loadMemoryEntries(),
                        timetable = configRepository.loadTimetable()
                    )
                }
                if (cfg.autoSpeak) {
                    voiceEngine.speak(result.replyText)
                }
            }.onFailure { err ->
                val errorText = err.message ?: "Unknown neural core error."
                _uiState.update {
                    it.copy(
                        jarvisState = JarvisState.ERROR,
                        statusBanner = errorText,
                        messages = it.messages + ChatMessage(
                            role = MessageRole.JARVIS,
                            text = "Diagnostic alert: $errorText"
                        )
                    )
                }
            }
        }
    }

    fun speakMessage(text: String) {
        voiceEngine.speak(text)
    }

    fun switchProviderDefaults(provider: AiProvider): AiConfig {
        return configRepository.loadProviderDefaults(provider)
    }

    fun saveConfig(newConfig: AiConfig) {
        configRepository.saveConfig(newConfig)
        voiceEngine.setSpeechLocale(newConfig.speechLocale)
        voiceEngine.updateVoiceProfile(newConfig.femaleVoiceEnabled, newConfig.voicePitch, newConfig.voiceSpeed)
        if (newConfig.alwaysOnWakeWord) {
            JarvisAlwaysOnService.start(getApplication())
        } else {
            JarvisAlwaysOnService.stop(getApplication())
        }
        _uiState.update { it.copy(config = newConfig, statusBanner = "Settings saved.") }
    }

    fun addManualMemory(key: String, value: String, category: MemoryCategory) {
        configRepository.saveMemoryFact(key, value, category, importance = 4)
        _uiState.update { it.copy(memories = configRepository.loadMemoryEntries()) }
    }

    fun importMemoriesFromUri(uri: android.net.Uri) {
        val added = configRepository.importMemoriesFromUri(uri)
        _uiState.update {
            it.copy(
                memories = configRepository.loadMemoryEntries(),
                statusBanner = if (added > 0) "Restored $added permanent memories!" else "Memory vault synced."
            )
        }
    }

    fun addTimetableSlot(hour: Int, minute: Int, title: String) {
        configRepository.addOrUpdateTimetableSlot(TimetableSlot(hour = hour, minute = minute, title = title))
        _uiState.update { it.copy(timetable = configRepository.loadTimetable()) }
    }

    fun deleteTimetableSlot(id: String) {
        configRepository.deleteTimetableSlot(id)
        _uiState.update { it.copy(timetable = configRepository.loadTimetable()) }
    }

    fun clearChat() {
        configRepository.clearConversationHistory()
        _uiState.update {
            it.copy(
                messages = listOf(
                    ChatMessage(
                        role = MessageRole.JARVIS,
                        text = "Chat log cleared—lekin aapki saari personal memories mere Brain Vault me safe hain."
                    )
                ),
                statusBanner = null
            )
        }
    }

    fun openDevicePanel(panel: String) {
        val app = getApplication<Application>()
        when (panel) {
            "app_info" -> {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${app.packageName}")
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                app.startActivity(intent)
            }
            "overlay" -> {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${app.packageName}")
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                app.startActivity(intent)
            }
            "battery_ignore" -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val intent = Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:${app.packageName}")
                    ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                    app.startActivity(intent)
                }
            }
            else -> toolExecutor.executeTool("open_system_settings", org.json.JSONObject().put("panel", panel))
        }
    }

    private fun scaleBitmap(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= maxDim && h <= maxDim) return src
        val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
        return Bitmap.createScaledBitmap(src, (w * ratio).toInt(), (h * ratio).toInt(), true)
    }

    override fun onCleared() {
        sensorCore.stop()
        voiceEngine.release()
        onDeviceLlm.close()
        super.onCleared()
    }
}
