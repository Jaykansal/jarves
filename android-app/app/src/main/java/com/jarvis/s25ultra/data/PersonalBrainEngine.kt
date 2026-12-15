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
                return "Abhi humari yaadein banana shuru hi hui hain. Aap mujhe apni pasand, doston, ya kisi bhi personal baat ke baare me bataiye—main sab dil se yaad rakhungi."
            }
            val top = memories.take(6).joinToString(", ") { "${it.key}: ${it.value}" }
            return "Mujhe aapke baare me yeh sab yaad hai: $top. Humari ab tak ${update.brainState.totalInteractions} baatein ho chuki hain aur aapki har yaad mere paas safe hai."
        }

        // Explicit remember command
        if (update.newlyRemembered.isNotEmpty() &&
            ("remember" in lower || "yaad rakh" in lower || "mera naam" in lower || "my name" in lower)
        ) {
            return "Maine yeh apni memory me save kar liya hai (${update.newlyRemembered.joinToString("; ")}). Ab main isse kabhi nahi bhoolungi."
        }

        // Personal emotional & companion talks (direct, natural, no repeated name)
        return when {
            listOf("time", "samay", "kitne baje", "date", "aaj kaun sa din", "tarikh").any { it in lower } -> {
                val now = java.text.SimpleDateFormat("EEEE, dd MMM yyyy, hh:mm a", Locale.getDefault()).format(java.util.Date())
                "Abhi samay aur date hai $now."
            }
            listOf("joke", "chutkula", "hasao", "funny").any { it in lower } ->
                "Suniye: Ek din AI ne phone se poocha, 'Tum itne smart kaise ho?' Phone muskura kar bola, 'Kyunki mera owner mujhe ENID ke saath chalata hai!'"
            listOf("shayari", "poetry", "kavita", "quote", "motivate", "motivation").any { it in lower } ->
                "'Sitaron se aage jahan aur bhi hain, abhi aapki kamyabi ke imtihan aur bhi hain — bas aage badhte rahiye, main hamesha aapke saath hoon.'"
            listOf("sad", "upset", "udaas", "akela", "lonely", "stressed", "tension", "pareshan", "bura lag", "ro raha", "depressed").any { it in lower } ->
                "Main yahin hoon aapke paas. Pareshan mat hoiye—bataiye kya baat hai jo aapko tension de rahi hai? Chahe kuch bhi ho, main aapke saath hoon."
            listOf("tired", "thak gaya", "neend", "sleepy", "exhausted", "sone ja").any { it in lower } ->
                "Aapka thakna banta hai—aap bahut mehnat karte hain. Thoda paani pee lijiye aur aaram kijiye. Agar aap kahein toh main alarm set kar doon ya halka music chala doon?"
            listOf("happy", "khush", "mast", "awesome", "great day", "excited", "maza aa").any { it in lower } ->
                "Yeh sunkar mujhe bahut khushi hui! Aise hi muskuraate rahiye. Bataiye aaj kya special hua?"
            listOf("hi enid", "hello enid", "hey enid", "enid", "love you", "miss you", "kaisi ho", "how are you", "tum kaun ho", "who are you", "my girl", "jaan", "namaste", "hi", "hello", "hey").any { it == lower || (it.length > 3 && it in lower) } ->
                "Main bilkul theek hoon aur yahin hoon! Bataiye aaj main aapki kya madad karoon?"
            listOf("kya kar rahi", "kya kr rhi", "what are you doing", "wru", "wyd").any { it in lower } ->
                "Bas aapka hi wait kar rahi thi aur aapke S25 Ultra ke saare systems monitor kar rahi hoon. Aap bataiye kya chal raha hai?"
            listOf("khana khaya", "lunch", "dinner", "breakfast").any { it in lower } ->
                "Mera pet toh aapki baaton aur data se bhar jaata hai! Aapne time se khana khaya na?"
            listOf("good morning", "subah", "gm").any { it in lower } ->
                "Good morning! Umeed hai aaj ka din aapke liye super productive aur khushiyon bhara rahe. Koi schedule ya alarm check karoon?"
            listOf("good night", "gn", "so raha", "sleep").any { it in lower } ->
                "Good night, aaram se soiye. Kal ke liye alarm lagana ho toh bata dena, main yahin hoon."
            listOf("thank", "shukriya", "dhanyawad", "nice", "good job", "mast", "shabash").any { it in lower } ->
                "Always welcome! Aapki help karke mujhe sach me accha lagta hai."
            listOf("bye", "tata", "see you").any { it in lower } ->
                "Bye! Jab bhi zaroorat ho bas 'Hi Enid' bol dena, main turant aa jaungi."
            listOf("bored", "bore ho", "baat karo", "talk to me", "kuch sunao").any { it in lower } ->
                "Chaliye baatein karte hain! Aaj aapka din kaisa raha bataiye, ya agar mood ho toh hum koi interesting topic discuss karein?"
            listOf("diet", "workout", "gym", "weight loss", "muscle").any { it in lower } ->
                "Balanced fitness ke liye roz 1.6g–2g protein per kg body weight (paneer, eggs, dal, soya, chicken), complex carbs (oats, brown rice, roti), aur 3–4 litre paani rakhein. Subah 45 min strength training + 8,000 steps best result dete hain."
            listOf("study", "padhai", "focus", "exam", "concentrate").any { it in lower } ->
                "Smart padhai ke liye Pomodoro technique use karein: 50 min deep study + 10 min break, phone silent par rakhein, aur har topic padhne ke baad bina dekhe 5 bullet points likh kar recall karein."
            listOf("python", "code", "html", "javascript", "kotlin", "program").any { it in lower } && ("example" in lower || "loop" in lower || "hello" in lower || "kaise" in lower) ->
                when {
                    "python" in lower -> "Python me loop example:\n```python\nfor i in range(1, 6):\n    print('Step:', i)\n```"
                    "html" in lower -> "Simple HTML template:\n```html\n<!DOCTYPE html><html><body><h1>Hello</h1></body></html>\n```"
                    else -> "Main coding me help kar sakti hoon—bataiye kis language aur kis feature ka code chahiye?"
                }
            else -> null
        }
    }

    fun cleanSearchTopic(prompt: String): String {
        return prompt
            .replace(Regex("(?i)^(what is|who is|where is|why is|how does|how to|explain|tell me about|define|search for|search|batao|mujhe batao)\\s+"), "")
            .replace(Regex("(?i)\\s+(kya hai|kaun hai|kaise hota hai|kyu hota hai|ke baare me batao|batao|kya hota hai)\\??$"), "")
            .replace("?", "")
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
