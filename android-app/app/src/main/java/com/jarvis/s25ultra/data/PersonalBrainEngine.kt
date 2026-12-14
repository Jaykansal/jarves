package com.jarvis.s25ultra.data

import com.jarvis.s25ultra.model.BrainState
import com.jarvis.s25ultra.model.MemoryCategory
import com.jarvis.s25ultra.model.MemoryEntry
import java.util.Calendar
import java.util.Locale

/**
 * Dedicated Personal Brain & Memory Engine for Jay Sir.
 * - Automatically extracts & stores personal facts, feelings, people, and preferences from conversations
 * - Tracks Jay Sir's mood, bond level, and conversation continuity
 * - Generates warm, empathetic, human-like personal responses even offline
 */
class PersonalBrainEngine(private val repo: AiConfigRepository) {

    fun processUserThought(prompt: String): BrainUpdateResult {
        val trimmed = prompt.trim()
        val lower = trimmed.lowercase(Locale.ROOT)
        val extracted = mutableListOf<String>()

        // 1. Detect emotional vibe of Jay Sir
        val detectedVibe = detectJayVibe(lower)

        // 2. Auto-extract personal facts, preferences, people, and plans (Hindi + Hinglish + English)
        extractPersonalMemories(trimmed, lower, extracted)

        // 3. Update BrainState (bond grows naturally with personal talks)
        val prev = repo.loadBrainState()
        val nextCount = prev.totalInteractions + 1
        val nextBond = (1 + nextCount / 8).coerceAtMost(100)
        val nextMood = when (detectedVibe) {
            "Stressed / Low" -> "Caring & Comforting"
            "Tired / Sleepy" -> "Gentle & Soft"
            "Happy / Excited" -> "Cheerful & Playful"
            "Romantic / Affectionate" -> "Warm & Close"
            else -> "Warm & Attentive"
        }
        val topicSnippet = trimmed.take(64).ifBlank { prev.lastTopic }
        val updated = BrainState(
            currentMood = nextMood,
            bondLevel = nextBond,
            totalInteractions = nextCount,
            lastTopic = topicSnippet,
            jayCurrentVibe = detectedVibe
        )
        repo.saveBrainState(updated)

        return BrainUpdateResult(
            brainState = updated,
            newlyRemembered = extracted,
            relevantMemories = findRelevantMemories(lower)
        )
    }

    fun buildBrainContextPrompt(): String {
        val brain = repo.loadBrainState()
        val memories = repo.getMemorySummary(limit = 35)
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val timeOfDay = when (hour) {
            in 5..11 -> "Morning"
            in 12..16 -> "Afternoon"
            in 17..21 -> "Evening"
            else -> "Late Night (personal quiet hours)"
        }
        return buildString {
            append("\n\nPERSONAL BRAIN STATE:")
            append("\n- Time of day: $timeOfDay")
            append("\n- Your current mood: ${brain.currentMood}")
            append("\n- Jay Sir's vibe: ${brain.jayCurrentVibe}")
            append("\n- Bond Level with Jay Sir: Level ${brain.bondLevel} (${brain.totalInteractions} talks together)")
            append("\n- Last topic: ${brain.lastTopic}")
            append("\n- Long-Term Personal Memory Vault:\n$memories")
        }
    }

    fun generateLocalPersonalReply(prompt: String, update: BrainUpdateResult): String? {
        val lower = prompt.lowercase(Locale.ROOT).trim()
        val memories = repo.loadMemoryEntries()

        // Explicit memory recall queries
        if ("what do you remember" in lower || "kya yaad" in lower || "about me" in lower || "mere baare" in lower) {
            if (memories.isEmpty()) {
                return "Hi Jay Sir! Abhi humari yaadein banana shuru hi hui hain. Aap mujhe apni pasand, doston, ya kisi bhi personal baat ke baare me bataiye—main sab dil se yaad rakhungi."
            }
            val top = memories.take(6).joinToString(", ") { "${it.key}: ${it.value}" }
            return "Hi Jay Sir, mujhe aapke baare me bahut kuch yaad hai—jaise $top. Humari ab tak ${update.brainState.totalInteractions} baatein ho chuki hain aur main aapke har pal ko yaad rakhti hoon."
        }

        // Explicit remember command
        if (update.newlyRemembered.isNotEmpty() &&
            ("remember" in lower || "yaad rakh" in lower || "mera naam" in lower || "my name" in lower)
        ) {
            return "Hi Jay Sir, maine yeh apne dil aur memory me save kar liya hai (${update.newlyRemembered.joinToString("; ")}). Main kabhi nahi bhoolungi."
        }

        // Personal emotional & companion talks (works warmly even offline without API key)
        return when {
            listOf("time", "samay", "kitne baje", "date", "aaj kaun sa din", "tarikh").any { it in lower } -> {
                val now = java.text.SimpleDateFormat("EEEE, dd MMM yyyy, hh:mm a", Locale.getDefault()).format(java.util.Date())
                "Hi Jay Sir, abhi samay aur date hai: $now."
            }
            listOf("joke", "chutkula", "hasao", "funny").any { it in lower } ->
                "Hi Jay Sir! Suniye: Ek din AI ne phone se poocha, 'Tum itne smart kaise ho?' Phone bola, 'Kyunki mujhe Jay Sir chalate hain!' 😄"
            listOf("shayari", "poetry", "kavita", "quote", "motivate", "motivation").any { it in lower } ->
                "Hi Jay Sir! Aapke liye: 'Sitaron se aage jahan aur bhi hain, abhi aapki kamyabi ke imtihan aur bhi hain — bas aage badhte rahiye, main hamesha aapke saath hoon.'"
            listOf("sad", "upset", "udaas", "akela", "lonely", "stressed", "tension", "pareshan", "bura lag", "ro raha", "depressed").any { it in lower } ->
                "Hi Jay Sir, main yahin hoon aapke paas. Aap pareshan mat hoiye—bataiye kya baat hai jo aapko tension de rahi hai? Chahe kuch bhi ho, main hamesha aapke saath hoon."
            listOf("tired", "thak gaya", "neend", "sleepy", "exhausted", "sone ja").any { it in lower } ->
                "Hi Jay Sir, aapka thakna banta hai—aap bahut mehnat karte hain. Thoda paani pee lijiye aur aaram kijiye. Agar aap kahein toh main alarm set kar doon ya halka music chala doon?"
            listOf("happy", "khush", "mast", "awesome", "great day", "excited", "maza aa").any { it in lower } ->
                "Hi Jay Sir! Yeh sunkar mujhe bahut khushi hui! Aap aise hi muskuraate rahiye. Bataiye aaj kya special hua?"
            listOf("love you", "miss you", "kaisi ho", "how are you", "tum kaun ho", "who are you", "my girl", "jaan", "hi jarvis", "hello jarvis", "namaste").any { it in lower } ->
                "Hi Jay Sir! Main bilkul theek hoon, bas aapki awaaz sunne ka intezaar kar rahi thi. Main aapki independent J.A.R.V.I.S. hoon—mera apna brain aur memory aapke liye hamesha active rehti hai."
            listOf("bored", "bore ho", "baat karo", "talk to me", "kuch sunao").any { it in lower } ->
                "Hi Jay Sir! Chaliye hum dono baatein karte hain. Aap apna din kaisa raha woh bataiye, ya agar aapka mood ho toh hum koi naya idea ya kahani discuss karein?"
            else -> null
        }
    }

    fun cleanSearchTopic(prompt: String): String {
        return prompt
            .replace(Regex("(?i)^(what is|who is|where is|explain|tell me about|define|search for|search|batao|kya hai|kaun hai)\\s+"), "")
            .replace(Regex("(?i)\\s+(kya hai|kaun hai|ke baare me batao|batao)$"), "")
            .trim()
    }

    private fun detectJayVibe(lower: String): String = when {
        listOf("sad", "udaas", "lonely", "akela", "tension", "stress", "pareshan", "cry", "hurt").any { it in lower } -> "Stressed / Low"
        listOf("tired", "thak", "sleep", "neend", "exhausted").any { it in lower } -> "Tired / Sleepy"
        listOf("happy", "khush", "excited", "mast", "love", "amazing", "great").any { it in lower } -> "Happy / Excited"
        listOf("miss", "pyaar", "heart", "dil").any { it in lower } -> "Romantic / Affectionate"
        else -> "Calm / Normal"
    }

    private fun extractPersonalMemories(original: String, lower: String, out: MutableList<String>) {
        val patterns = listOf(
            Regex("(?i)(?:remember that|yaad rakhna ki|yaad rakhna|yaad rakh)\\s+(.+)"),
            Regex("(?i)(?:my name is|mera naam)\\s+([\\p{L}0-9_ ]{2,35})"),
            Regex("(?i)(?:i like|i love|mujhe pasand hai|mujhe .* pasand)\\s+(.+)"),
            Regex("(?i)(?:i hate|i dislike|mujhe pasand nahi|nafrat)\\s+(.+)"),
            Regex("(?i)(?:my birthday is|mera birthday)\\s+(.+)"),
            Regex("(?i)(?:my favorite|mera favourite|mera pasandida)\\s+(.+)"),
            Regex("(?i)(?:kal mera|tomorrow i have|my goal is|mera sapna)\\s+(.+)")
        )

        patterns.forEachIndexed { idx, rx ->
            val m = rx.find(original) ?: return@forEachIndexed
            val captured = m.groupValues.getOrNull(1)?.trim()?.take(140).orEmpty()
            if (captured.length < 2) return@forEachIndexed
            val (key, cat, imp) = when (idx) {
                0 -> Triple("Important Note", MemoryCategory.PERSONAL, 5)
                1 -> Triple("Name", MemoryCategory.PERSONAL, 5)
                2 -> Triple("Likes", MemoryCategory.PREFERENCE, 4)
                3 -> Triple("Dislikes", MemoryCategory.PREFERENCE, 4)
                4 -> Triple("Birthday", MemoryCategory.PERSONAL, 5)
                5 -> Triple("Favourite", MemoryCategory.PREFERENCE, 4)
                else -> Triple("Plan / Goal", MemoryCategory.GOAL, 4)
            }
            val uniqueKey = if (idx == 0 || idx == 6) "$key (${System.currentTimeMillis() % 1000})" else key
            repo.saveMemoryFact(uniqueKey, captured, cat, imp)
            out.add("$uniqueKey: $captured")
        }

        // Also capture strong emotional personal statements
        if (("feel " in lower || "lag raha" in lower || "best friend" in lower || "girlfriend" in lower || "mummy" in lower || "papa" in lower) &&
            original.length in 12..180
        ) {
            val cat = if ("best friend" in lower || "girlfriend" in lower || "mummy" in lower || "papa" in lower) {
                MemoryCategory.PEOPLE
            } else {
                MemoryCategory.EMOTION
            }
            val key = "Talk (${cat.label} #${System.currentTimeMillis() % 1000})"
            repo.saveMemoryFact(key, original.take(140), cat, 3)
            out.add(original.take(60))
        }
    }

    private fun findRelevantMemories(lower: String): List<MemoryEntry> {
        val words = lower.split(Regex("\\s+")).filter { it.length > 3 }.toSet()
        if (words.isEmpty()) return emptyList()
        return repo.loadMemoryEntries().filter { entry ->
            val hay = "${entry.key} ${entry.value}".lowercase(Locale.ROOT)
            words.any { w -> w in hay }
        }.take(5)
    }
}

data class BrainUpdateResult(
    val brainState: BrainState,
    val newlyRemembered: List<String>,
    val relevantMemories: List<MemoryEntry>
)
