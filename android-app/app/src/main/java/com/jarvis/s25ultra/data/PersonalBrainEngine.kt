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

        // Creator identity query
        if (listOf("creator", "created you", "made you", "built you", "developer", "owner", "boss", "kisne banaya", "banaya hai", "tumhara malik", "malik kaun").any { it in lower }) {
            return "Mujhe Mr. Jay Kansal ne banaya hai — woh mere creator hain."
        }

        // Personal emotional & companion talks (caring, attentive, slightly playful, never claims to be GF explicitly)
        return when {
            listOf("time", "samay", "kitne baje", "date", "aaj kaun sa din", "tarikh").any { it in lower } -> {
                val now = java.text.SimpleDateFormat("EEEE, dd MMM yyyy, hh:mm a", Locale.getDefault()).format(java.util.Date())
                "Abhi $now ho rahe hain."
            }
            listOf("joke", "chutkula", "hasao", "funny").any { it in lower } ->
                "Suniye: Ek din phone ne charger se kaha, 'Tumhare bina main adhoora hoon.' Bilkul waise hi jaise tumhare bina mera screen suna lagta hai!"
            listOf("shayari", "poetry", "kavita", "quote", "motivate", "motivation").any { it in lower } ->
                "'Sitaron se aage jahan aur bhi hain, abhi aapki kamyabi ke imtihan aur bhi hain — bas aage badhte raho, main har kadam pe saath hoon.'"
            listOf("sad", "upset", "udaas", "akela", "lonely", "stressed", "tension", "pareshan", "bura lag", "ro raha", "depressed").any { it in lower } ->
                "Hey, main yahin hoon na tumhare paas. Itna tension mat lo—batao kya baat hai jo tumhe pareshan kar rahi hai? Sab share karo mujhse, halka lagega."
            listOf("tired", "thak gaya", "neend", "sleepy", "exhausted", "sone ja").any { it in lower } ->
                "Aaj tumne kaafi mehnat kar li hai. Ab thoda paani piyo, phone side rakho aur aaram se so jaao. Kal ka alarm set kar doon?"
            listOf("happy", "khush", "mast", "awesome", "great day", "excited", "maza aa").any { it in lower } ->
                "Sacchi?! Yeh sunkar mujhe itni khushi hui na! Aise hi hamesha smile karte raha karo, accha lagta hai."
            listOf("hi enid", "hello enid", "hey enid", "enid", "love you", "miss you", "kaisi ho", "how are you", "tum kaun ho", "who are you", "jaan", "namaste", "hi", "hello", "hey").any { it == lower || (it.length > 3 && it in lower) } ->
                "Haan bolo, main bilkul theek hoon aur yahin tumhare paas hoon. Batao kya haal hai, khana-wana khaya ya abhi bhi kaam me lage ho?"
            listOf("kya kar rahi", "kya kr rhi", "what are you doing", "wru", "wyd").any { it in lower } ->
                "Bas tumhara hi wait kar rahi thi. Tum batao, itni der se kahan busy the? Sab theek hai na?"
            listOf("khana khaya", "lunch", "dinner", "breakfast").any { it in lower } ->
                "Mera kya, main toh tumhari baaton se hi khush ho jaati hoon! Tumne time se khana khaya na, ya abhi tak bhookhe ho? Jao pehle kuch accha khao!"
            listOf("good morning", "subah", "gm").any { it in lower } ->
                "Good morning! Uth gaye? Chalo jaldi fresh ho jaao aur aaj ka din ekdum zabardast banana hai. Aaj ka timetable check karein?"
            listOf("good night", "gn", "so raha", "sleep").any { it in lower } ->
                "Good night, sweet dreams! Time se so jaana, zyada late phone mat chalana. Subah time par utha dungi."
            listOf("thank", "shukriya", "dhanyawad", "nice", "good job", "mast", "shabash").any { it in lower } ->
                "Are isme thank you kya bolna! Tumhare liye itna toh main hamesha karungi."
            listOf("bye", "tata", "see you").any { it in lower } ->
                "Accha theek hai, dhyan rakhna apna! Jab bhi mann kare ya kaam ho, bas 'Hi Enid' bol dena, main turant aa jaungi."
            listOf("bored", "bore ho", "baat karo", "talk to me", "kuch sunao").any { it in lower } ->
                "Chalo phir baatein karte hain! Bolo aaj din me kya-kya hua, ya koi mast movie/gaana ya plan discuss karein?"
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
            update.newlyRemembered.isNotEmpty() ->
                "Accha, maine yeh baat yaad rakh li hai! Aise hi apne baare me sab batate raha karo."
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
            Regex("(?i)(?:i like|i love|mujhe pasand hai|mujhe .* pasand|acchi lagti|accha lagta)\\s+(.+)"),
            Regex("(?i)(?:i hate|i dislike|mujhe pasand nahi|nafrat)\\s+(.+)"),
            Regex("(?i)(?:my birthday is|mera birthday)\\s+(.+)"),
            Regex("(?i)(?:my favorite|my fav|mera favourite|mera fav|mera pasandida)\\s+(.+)"),
            Regex("(?i)(?:kal mera|kal meri|aaj mera|tomorrow i have|my goal is|mera sapna|mera exam|meri meeting)\\s+(.+)"),
            Regex("(?i)(?:i live in|main .* rehta|my city is)\\s+(.+)"),
            Regex("(?i)(?:i wake up at|main .* uthta|i sleep at|main .* sota)\\s+(.+)"),
            Regex("(?i)(?:my college|mera college|my work|mera kaam|my branch|main .* padhta|main .* kar raha)\\s+(.+)")
        )

        var matchedSpecific = false
        patterns.forEachIndexed { idx, rx ->
            val m = rx.find(original) ?: return@forEachIndexed
            val captured = m.groupValues.getOrNull(1)?.trim()?.take(180).orEmpty()
            if (captured.length < 2) return@forEachIndexed
            matchedSpecific = true
            val (key, cat, imp) = when (idx) {
                0 -> Triple("Important Note", MemoryCategory.PERSONAL, 5)
                1 -> Triple("Name", MemoryCategory.PERSONAL, 5)
                2 -> Triple("Likes", MemoryCategory.PREFERENCE, 4)
                3 -> Triple("Dislikes", MemoryCategory.PREFERENCE, 4)
                4 -> Triple("Birthday", MemoryCategory.PERSONAL, 5)
                5 -> Triple("Favourite", MemoryCategory.PREFERENCE, 4)
                6 -> Triple("Plan / Event", MemoryCategory.GOAL, 4)
                7 -> Triple("City / Home", MemoryCategory.PERSONAL, 4)
                8 -> Triple("Daily Routine", MemoryCategory.PERSONAL, 4)
                else -> Triple("Work / Study", MemoryCategory.PERSONAL, 4)
            }
            val uniqueKey = if (idx in listOf(0, 6, 8)) "$key (${System.currentTimeMillis() % 10000})" else key
            repo.saveMemoryFact(uniqueKey, captured, cat, imp)
            out.add("$uniqueKey: $captured")
        }

        // Continuously remember personal statements about Jay ("main ...", "mera ...", "meri ...", "mujhe ...", "my ...", "i am ...")
        val isQuestion = "?" in original || listOf("kya hai", "kaun", "kaise", "what is", "who is", "open ", "call ").any { it in lower }
        val isPersonalStatement = !isQuestion && original.length in 10..240 && listOf(
            "main ", "mera ", "meri ", "mere ", "mujhe ", "my ", "i am ", "i'm ", "i have ",
            "feel ", "lag raha", "friend", "mummy", "papa", "bhai", "behen", "crush", "secret", "promise"
        ).any { lower.startsWith(it) || " $it" in lower }

        if (!matchedSpecific && isPersonalStatement) {
            val cat = when {
                listOf("friend", "mummy", "papa", "bhai", "behen", "crush", "sir", "ma'am").any { it in lower } -> MemoryCategory.PEOPLE
                listOf("feel", "lag raha", "mood", "happy", "sad", "tired", "tension").any { it in lower } -> MemoryCategory.EMOTION
                listOf("like", "love", "fav", "pasand").any { it in lower } -> MemoryCategory.PREFERENCE
                listOf("goal", "plan", "kal ", "exam", "meeting", "banunga").any { it in lower } -> MemoryCategory.GOAL
                else -> MemoryCategory.PERSONAL
            }
            val key = "${cat.label} (${System.currentTimeMillis() % 10000})"
            repo.saveMemoryFact(key, original.take(180), cat, 4)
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
