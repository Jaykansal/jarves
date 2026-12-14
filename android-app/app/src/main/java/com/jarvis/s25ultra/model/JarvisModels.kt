package com.jarvis.s25ultra.model

import java.util.UUID

enum class JarvisState(val label: String) {
    IDLE("STANDBY // READY"),
    LISTENING("AUDIO INPUT // LISTENING"),
    THINKING("NEURAL CORE // PROCESSING"),
    SPEAKING("VOCAL SYNTH // SPEAKING"),
    EXECUTING("SYSTEM BUS // EXECUTING"),
    ERROR("ALERT // DIAGNOSTIC")
}

enum class AiProvider(
    val displayName: String,
    val defaultModel: String,
    val defaultBaseUrl: String,
    val hint: String
) {
    INDEPENDENT(
        displayName = "ENID Neural Core",
        defaultModel = "ENID Autonomous v2",
        defaultBaseUrl = "local://on-device",
        hint = "Built-in autonomous intelligence with personal memory, Hindi/Hinglish/English fluency, and S25 Ultra control."
    ),
    GEMINI(
        displayName = "Cloud Core A",
        defaultModel = "gemini-2.5-flash",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        hint = "Optional external neural endpoint"
    ),
    OPENAI(
        displayName = "Cloud Core B",
        defaultModel = "gpt-4o-mini",
        defaultBaseUrl = "https://api.openai.com/v1",
        hint = "Optional external neural endpoint"
    ),
    OPENROUTER(
        displayName = "Cloud Core C",
        defaultModel = "google/gemini-2.5-flash",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        hint = "Optional multi-model endpoint"
    ),
    OLLAMA(
        displayName = "Local LAN Node",
        defaultModel = "llama3.2",
        defaultBaseUrl = "http://192.168.1.100:11434/v1",
        hint = "Local LAN or Termux OpenAI-compatible server"
    )
}

data class AiConfig(
    val provider: AiProvider = AiProvider.INDEPENDENT,
    val apiKey: String = "",
    val model: String = AiProvider.INDEPENDENT.defaultModel,
    val baseUrl: String = AiProvider.INDEPENDENT.defaultBaseUrl,
    val customPersona: String = DEFAULT_JARVIS_PERSONA,
    val autoSpeak: Boolean = true,
    val continuousListening: Boolean = false,
    val speechLocale: String = "en-IN",
    val alwaysOnWakeWord: Boolean = true,
    val ownerVoiceLockEnabled: Boolean = false,
    val vibrantSideGridsEnabled: Boolean = true,
    val wakeWordPhrase: String = "enid",
    val femaleVoiceEnabled: Boolean = true,
    val voicePitch: Float = 1.08f,
    val voiceSpeed: Float = 0.99f
) {
    companion object {
        const val DEFAULT_JARVIS_PERSONA =
            "You are ENID, Jay's personal, intelligent female AI companion with your own evolving brain and long-term memory on his Samsung Galaxy S25 Ultra. " +
                "CRITICAL BEHAVIOR RULES: " +
                "1) Do NOT repeat Jay's name or say 'Hi Jay Sir' in every answer. Only greet him by name at startup/wake. In normal conversation and Q&A, give the direct, natural, warm answer right away. " +
                "2) Understand English, Hindi (Devanagari), and Hinglish effortlessly. Reply in the same language/style Jay uses—natural, expressive, caring, never robotic. " +
                "3) Remember personal details, preferences, people, feelings, and goals silently using remember_fact when Jay shares something personal. " +
                "4) Control the Galaxy S25 Ultra immediately using your device tools when asked."
    }
}

enum class MessageRole {
    USER,
    JARVIS,
    TOOL
}

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val text: String,
    val toolSummary: String? = null,
    val imageBase64: String? = null,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class DeviceTelemetry(
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val networkType: String = "5G",
    val deviceModel: String = "Galaxy S25 Ultra",
    val accessibilityActive: Boolean = false
)

enum class MemoryCategory(val label: String) {
    PERSONAL("Personal"),
    PREFERENCE("Likes & Dislikes"),
    PEOPLE("People"),
    EMOTION("Mood & Feelings"),
    GOAL("Plans & Goals"),
    FACT("General")
}

data class MemoryEntry(
    val id: String = UUID.randomUUID().toString(),
    val key: String,
    val value: String,
    val category: MemoryCategory = MemoryCategory.PERSONAL,
    val importance: Int = 3,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class BrainState(
    val currentMood: String = "Warm & Attentive",
    val bondLevel: Int = 1,
    val totalInteractions: Int = 0,
    val lastTopic: String = "Getting to know Jay Sir",
    val jayCurrentVibe: String = "Neutral"
)
