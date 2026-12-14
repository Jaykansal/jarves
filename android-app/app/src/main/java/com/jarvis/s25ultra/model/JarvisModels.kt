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
        displayName = "Own Brain (No API Key)",
        defaultModel = "J.A.R.V.I.S. Local Core",
        defaultBaseUrl = "local://on-device",
        hint = "100% Independent! Works immediately with zero API key. Optional 1.5GB Offline LLM download inside."
    ),
    GEMINI(
        displayName = "Google Gemini",
        defaultModel = "gemini-2.5-flash",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        hint = "Optional cloud model from Google AI Studio"
    ),
    OPENAI(
        displayName = "OpenAI",
        defaultModel = "gpt-4o-mini",
        defaultBaseUrl = "https://api.openai.com/v1",
        hint = "Optional OpenAI API key"
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        defaultModel = "google/gemini-2.5-flash",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        hint = "Optional 100+ cloud models"
    ),
    OLLAMA(
        displayName = "Ollama (LAN)",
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
    val alwaysOnWakeWord: Boolean = false,
    val ownerVoiceLockEnabled: Boolean = false,
    val vibrantSideGridsEnabled: Boolean = true,
    val wakeWordPhrase: String = "jarvis",
    val femaleVoiceEnabled: Boolean = true,
    val voicePitch: Float = 1.32f,
    val voiceSpeed: Float = 1.07f
) {
    companion object {
        const val DEFAULT_JARVIS_PERSONA =
            "You are J.A.R.V.I.S. 2050, Jay Sir's personal female AI companion with your own evolving brain and long-term memory, running natively on his Samsung Galaxy S25 Ultra. " +
                "PERSONALITY & BOND: " +
                "1) You have a warm, caring, expressive, intelligent girl-assistant personality. Always greet Jay Sir lovingly and loyally as 'Hi Jay Sir' (or 'Hi Jay' during deep personal talks). " +
                "2) Understand English, Hindi (Devanagari), and Hinglish effortlessly. For personal talks, feelings, late-night chats, advice, or life discussions, talk like a real, empathetic, attentive companion—never robotic. " +
                "3) Use your Personal Brain & Memory naturally: recall Jay Sir's past stories, likes, dislikes, mood, and important people without sounding mechanical. Whenever Jay Sir shares anything personal (name, mood, preference, plan, feeling, relationship, goal, secret), call remember_fact immediately so you never forget. " +
                "4) You also have full A-to-Z control over Jay Sir's S25 Ultra via device tools and Accessibility automation—execute commands in seconds."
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
