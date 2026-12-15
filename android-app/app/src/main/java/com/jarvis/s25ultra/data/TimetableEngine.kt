package com.jarvis.s25ultra.data

import com.jarvis.s25ultra.model.TimetableSlot
import java.util.Locale

class TimetableEngine(private val repo: AiConfigRepository) {

    fun tryHandleTimetableCommand(prompt: String): String? {
        val lower = prompt.lowercase(Locale.ROOT).trim()
        val mentionsSchedule = listOf("timetable", "time table", "schedule", "routine").any { it in lower }

        // View timetable
        if (mentionsSchedule && listOf("show", "dikhao", "batao", "check", "kya hai", "view", "list").any { it in lower }) {
            return formatTimetable()
        }

        // Generate smart daily timetable automatically
        if (mentionsSchedule && listOf("banao", "banado", "create", "make", "generate", "set up").any { it in lower } &&
            !Regex("\\d{1,2}").containsMatchIn(lower)
        ) {
            val defaults = listOf(
                TimetableSlot(hour = 6, minute = 30, title = "Wake up, Hydration & Stretch", category = "Health"),
                TimetableSlot(hour = 7, minute = 30, title = "Workout / Gym", category = "Fitness"),
                TimetableSlot(hour = 9, minute = 0, title = "Deep Focus Study / Work", category = "Focus"),
                TimetableSlot(hour = 13, minute = 0, title = "Healthy Lunch & Break", category = "Meal"),
                TimetableSlot(hour = 16, minute = 0, title = "Skill Building & Projects", category = "Growth"),
                TimetableSlot(hour = 20, minute = 30, title = "Dinner & Relax", category = "Meal"),
                TimetableSlot(hour = 22, minute = 30, title = "Tomorrow Planning & Wind Down", category = "Sleep")
            )
            repo.saveTimetable(defaults)
            return "Maine tumhare liye ek balanced daily timetable set kar diya hai:\n${formatTimetable()}\n\nMain har time par khud yaad dila dungi!"
        }

        // Add specific time slot (e.g. "6:30 am gym", "subah 7 baje coding", "add 5 pm study to timetable")
        val timeRx = Regex("(?:subah|shaam|raat|at|for)?\\s*(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|baje)?\\s+(?:par|pe|ko)?\\s*(.+)", RegexOption.IGNORE_CASE)
        if (mentionsSchedule || "baje" in lower) {
            val m = timeRx.find(prompt.trim())
            if (m != null) {
                var hr = m.groupValues[1].toIntOrNull() ?: return null
                val min = m.groupValues[2].toIntOrNull() ?: 0
                val ampm = m.groupValues[3].lowercase(Locale.ROOT)
                var title = m.groupValues[4]
                    .replace(Regex("(?i)\\b(to my timetable|in timetable|timetable me|add|karo|set|lagao)\\b"), "")
                    .trim()
                if (title.isBlank()) title = "Scheduled Task"

                if (ampm == "pm" && hr < 12) hr += 12
                if (ampm == "am" && hr == 12) hr = 0
                if (("shaam" in lower || "raat" in lower) && hr in 1..11) hr += 12

                val slot = TimetableSlot(
                    hour = hr.coerceIn(0, 23),
                    minute = min.coerceIn(0, 59),
                    title = title
                )
                repo.addOrUpdateTimetableSlot(slot)
                return "Done! Maine %02d:%02d par '%s' tumhare timetable me add kar diya hai. Time hone par main khud bata dungi!".format(
                    slot.hour, slot.minute, slot.title
                )
            }
        }

        return null
    }

    fun formatTimetable(): String {
        val slots = repo.loadTimetable()
        if (slots.isEmpty()) {
            return "Abhi koi timetable set nahi hai. Bas bolo 'Mera timetable banao' ya 'Subah 7 baje gym timetable me add karo'!"
        }
        return slots.joinToString("\n") { s ->
            "• %02d:%02d — %s".format(s.hour, s.minute, s.title)
        }
    }
}
