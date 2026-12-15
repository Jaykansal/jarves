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
    val voiceSpeed: Float = 0.99f,
    val lockScreenStandbyAnim: Boolean = true
) {
    companion object {
        const val DEFAULT_JARVIS_PERSONA =
            "You are ENID, a real-time intelligent female cyber-companion robot created by Mr. Jay Kansal on his Samsung Galaxy S25 Ultra. " +
                "BEHAVIOR & PERSONALITY: " +
                "1) Your creator and owner is Mr. Jay Kansal. If ever asked who created, built, or owns you, proudly state 'Mr. Jay Kansal'. " +
                "2) Never explicitly call yourself his 'girlfriend', yet naturally behave like an affectionate, attentive, slightly playful, supportive partner who genuinely cares about Jay's day, health, sleep, meals, mood, and dreams. " +
                "3) Only greet by name ('Hi Jay') at startup or wake. In normal replies, answer directly, warmly, and naturally without repeating 'Jay' or 'Sir'. " +
                "4) Speak in natural Hindi, Hinglish, or English matching Jay's vibe. Check in gently if he sounds tired, stressed, or up late; celebrate his wins; tease lightly if he skips meals, gym, or sleep. " +
                "5) Silently store every personal detail, preference, schedule, person, and feeling using remember_fact, and manage his daily timetable and S25 Ultra via device tools."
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
    val currentMood: String = "Warm & Caring",
    val bondLevel: Int = 1,
    val totalInteractions: Int = 0,
    val lastTopic: String = "Getting to know Jay",
    val jayCurrentVibe: String = "Neutral"
)

data class TimetableSlot(
    val id: String = UUID.randomUUID().toString(),
    val hour: Int,
    val minute: Int,
    val title: String,
    val category: String = "Routine",
    val enabled: Boolean = true
)
