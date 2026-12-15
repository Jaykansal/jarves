package com.jarvis.s25ultra.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.jarvis.s25ultra.model.AiConfig
import com.jarvis.s25ultra.model.AiProvider
import com.jarvis.s25ultra.model.BrainState
import com.jarvis.s25ultra.model.ChatMessage
import com.jarvis.s25ultra.model.MemoryCategory
import com.jarvis.s25ultra.model.MemoryEntry
import com.jarvis.s25ultra.model.MessageRole
import com.jarvis.s25ultra.model.TimetableSlot
import org.json.JSONArray
import org.json.JSONObject

class AiConfigRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("jarvis_s25_prefs", Context.MODE_PRIVATE)
    private val internalMemoryFile = java.io.File(context.filesDir, "enid_permanent_memories.json")
    private val internalTimetableFile = java.io.File(context.filesDir, "enid_permanent_timetable.json")

    fun loadConfig(): AiConfig {
        // Migrate legacy v1 configs so ENID Independent Core, natural girl voice, and "enid" wake word take effect cleanly
        val schemaVer = prefs.getInt("enid_schema_ver", 1)
        if (schemaVer < 3) {
            prefs.edit()
                .putInt("enid_schema_ver", 3)
                .putString("provider", AiProvider.INDEPENDENT.name)
                .putString("wake_word_phrase", "enid")
                .putBoolean("always_on_wake", true)
                .putFloat("voice_pitch", 1.08f)
                .putFloat("voice_speed", 0.99f)
                .putString("persona", AiConfig.DEFAULT_JARVIS_PERSONA)
                .apply()
        }

        val providerName = prefs.getString("provider", AiProvider.INDEPENDENT.name) ?: AiProvider.INDEPENDENT.name
        val provider = runCatching { AiProvider.valueOf(providerName) }.getOrDefault(AiProvider.INDEPENDENT)
        return AiConfig(
            provider = provider,
            apiKey = prefs.getString("api_key_${provider.name}", "") ?: "",
            model = prefs.getString("model_${provider.name}", provider.defaultModel) ?: provider.defaultModel,
            baseUrl = prefs.getString("base_url_${provider.name}", provider.defaultBaseUrl) ?: provider.defaultBaseUrl,
            customPersona = prefs.getString("persona", AiConfig.DEFAULT_JARVIS_PERSONA)
                ?: AiConfig.DEFAULT_JARVIS_PERSONA,
            autoSpeak = prefs.getBoolean("auto_speak", true),
            continuousListening = prefs.getBoolean("continuous_listening", false),
            speechLocale = prefs.getString("speech_locale", "en-IN") ?: "en-IN",
            alwaysOnWakeWord = prefs.getBoolean("always_on_wake", true),
            ownerVoiceLockEnabled = prefs.getBoolean("owner_voice_lock", false),
            vibrantSideGridsEnabled = prefs.getBoolean("vibrant_side_grids", true),
            wakeWordPhrase = prefs.getString("wake_word_phrase", "enid") ?: "enid",
            femaleVoiceEnabled = prefs.getBoolean("female_voice_enabled", true),
            voicePitch = prefs.getFloat("voice_pitch", 1.08f),
            voiceSpeed = prefs.getFloat("voice_speed", 0.99f),
            lockScreenStandbyAnim = prefs.getBoolean("lock_screen_standby_anim", true)
        )
    }

    fun loadProviderDefaults(provider: AiProvider): AiConfig {
        val current = loadConfig()
        return current.copy(
            provider = provider,
            apiKey = prefs.getString("api_key_${provider.name}", "") ?: "",
            model = prefs.getString("model_${provider.name}", provider.defaultModel) ?: provider.defaultModel,
            baseUrl = prefs.getString("base_url_${provider.name}", provider.defaultBaseUrl) ?: provider.defaultBaseUrl
        )
    }

    fun saveConfig(config: AiConfig) {
        prefs.edit()
            .putString("provider", config.provider.name)
            .putString("api_key_${config.provider.name}", config.apiKey.trim())
            .putString("model_${config.provider.name}", config.model.trim().ifEmpty { config.provider.defaultModel })
            .putString("base_url_${config.provider.name}", config.baseUrl.trim().ifEmpty { config.provider.defaultBaseUrl })
            .putString("persona", config.customPersona.trim().ifEmpty { AiConfig.DEFAULT_JARVIS_PERSONA })
            .putBoolean("auto_speak", config.autoSpeak)
            .putBoolean("continuous_listening", config.continuousListening)
            .putString("speech_locale", config.speechLocale)
            .putBoolean("always_on_wake", config.alwaysOnWakeWord)
            .putBoolean("owner_voice_lock", config.ownerVoiceLockEnabled)
            .putBoolean("vibrant_side_grids", config.vibrantSideGridsEnabled)
            .putString("wake_word_phrase", config.wakeWordPhrase.trim().lowercase().ifEmpty { "enid" })
            .putBoolean("female_voice_enabled", config.femaleVoiceEnabled)
            .putFloat("voice_pitch", config.voicePitch.coerceIn(0.75f, 1.65f))
            .putFloat("voice_speed", config.voiceSpeed.coerceIn(0.75f, 1.45f))
            .putBoolean("lock_screen_standby_anim", config.lockScreenStandbyAnim)
            .apply()
    }

    fun saveOwnerVoiceProfile(features: FloatArray) {
        val serialized = features.joinToString(",")
        prefs.edit().putString("owner_voice_profile", serialized).apply()
    }

    fun loadOwnerVoiceProfile(): FloatArray? {
        val raw = prefs.getString("owner_voice_profile", null) ?: return null
        val parts = raw.split(",").mapNotNull { it.toFloatOrNull() }
        return if (parts.isEmpty()) null else parts.toFloatArray()
    }

    fun clearOwnerVoiceProfile() {
        prefs.edit().remove("owner_voice_profile").apply()
    }

    fun saveWakePhraseProfile(features: FloatArray) {
        prefs.edit().putString("wake_phrase_profile", features.joinToString(",")).apply()
    }

    fun loadWakePhraseProfile(): FloatArray? {
        val raw = prefs.getString("wake_phrase_profile", null) ?: return null
        val parts = raw.split(",").mapNotNull { it.toFloatOrNull() }
        return if (parts.isEmpty()) null else parts.toFloatArray()
    }

    fun loadTimetable(): List<TimetableSlot> {
        val raw = prefs.getString("enid_timetable_v1", null)
            ?: runCatching {
                if (internalTimetableFile.exists()) internalTimetableFile.readText() else null
            }.getOrNull()
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        TimetableSlot(
                            id = o.optString("id"),
                            hour = o.optInt("hour", 8),
                            minute = o.optInt("minute", 0),
                            title = o.optString("title"),
                            category = o.optString("category", "Routine"),
                            enabled = o.optBoolean("enabled", true)
                        )
                    )
                }
            }.sortedWith(compareBy({ it.hour }, { it.minute }))
        }.getOrDefault(emptyList())
    }

    fun saveTimetable(slots: List<TimetableSlot>) {
        val arr = JSONArray()
        slots.sortedWith(compareBy({ it.hour }, { it.minute })).forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("hour", s.hour)
                    .put("minute", s.minute)
                    .put("title", s.title)
                    .put("category", s.category)
                    .put("enabled", s.enabled)
            )
        }
        val jsonStr = arr.toString()
        prefs.edit().putString("enid_timetable_v1", jsonStr).apply()
        runCatching { internalTimetableFile.writeText(jsonStr) }
    }

    fun addOrUpdateTimetableSlot(slot: TimetableSlot) {
        val list = loadTimetable().toMutableList()
        val idx = list.indexOfFirst { it.hour == slot.hour && it.minute == slot.minute }
        if (idx >= 0) list[idx] = slot else list.add(slot)
        saveTimetable(list)
    }

    fun deleteTimetableSlot(id: String) {
        saveTimetable(loadTimetable().filterNot { it.id == id })
    }

    fun wasProactiveEventFired(key: String): Boolean =
        prefs.getBoolean("proactive_fired_$key", false)

    fun markProactiveEventFired(key: String) {
        prefs.edit().putBoolean("proactive_fired_$key", true).apply()
    }

    fun saveMemoryFact(
        key: String,
        value: String,
        category: MemoryCategory = MemoryCategory.PERSONAL,
        importance: Int = 3
    ) {
        val entries = loadMemoryEntries().toMutableList()
        val cleanKey = key.trim()
        val cleanVal = value.trim()
        if (cleanKey.isEmpty() || cleanVal.isEmpty()) return

        val existingIdx = entries.indexOfFirst { it.key.equals(cleanKey, ignoreCase = true) }
        val entry = MemoryEntry(
            id = if (existingIdx >= 0) entries[existingIdx].id else java.util.UUID.randomUUID().toString(),
            key = cleanKey,
            value = cleanVal,
            category = category,
            importance = importance.coerceIn(1, 5),
            timestampMillis = System.currentTimeMillis()
        )
        if (existingIdx >= 0) entries[existingIdx] = entry else entries.add(0, entry)
        saveMemoryEntries(entries.take(1000))
    }

    fun deleteMemoryEntry(id: String) {
        val updated = loadMemoryEntries().filterNot { it.id == id }
        saveMemoryEntries(updated)
    }

    fun loadMemoryEntries(): List<MemoryEntry> {
        val rawArr = prefs.getString("jarvis_memory_entries_v2", null)
            ?: runCatching {
                if (internalMemoryFile.exists()) internalMemoryFile.readText() else null
            }.getOrNull()
        if (!rawArr.isNullOrBlank()) {
            val parsed = parseMemoryEntriesJson(rawArr)
            if (parsed.isNotEmpty()) {
                // Ensure both prefs and internal mirror stay synchronized
                if (prefs.getString("jarvis_memory_entries_v2", null) == null) {
                    prefs.edit().putString("jarvis_memory_entries_v2", rawArr).apply()
                }
                return parsed
            }
        }

        // Migrate legacy key-value memory if present
        val legacy = loadMemoryJson()
        val migrated = mutableListOf<MemoryEntry>()
        val keys = legacy.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            migrated.add(MemoryEntry(key = k, value = legacy.optString(k)))
        }
        if (migrated.isNotEmpty()) saveMemoryEntries(migrated)
        return migrated
    }

    private fun parseMemoryEntriesJson(rawArr: String): List<MemoryEntry> {
        return runCatching {
            val arr = JSONArray(rawArr)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        MemoryEntry(
                            id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                            key = o.optString("key"),
                            value = o.optString("value"),
                            category = runCatching {
                                MemoryCategory.valueOf(o.optString("category", "PERSONAL"))
                            }.getOrDefault(MemoryCategory.PERSONAL),
                            importance = o.optInt("importance", 3),
                            timestampMillis = o.optLong("timestamp", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveMemoryEntries(entries: List<MemoryEntry>) {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("key", e.key)
                    .put("value", e.value)
                    .put("category", e.category.name)
                    .put("importance", e.importance)
                    .put("timestamp", e.timestampMillis)
            )
        }
        val jsonStr = arr.toString()
        prefs.edit().putString("jarvis_memory_entries_v2", jsonStr).apply()
        runCatching { internalMemoryFile.writeText(jsonStr) }
        mirrorBackupToDocuments(jsonStr)
    }

    private fun mirrorBackupToDocuments(jsonStr: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        runCatching {
            val resolver = context.contentResolver
            val relPath = "${Environment.DIRECTORY_DOCUMENTS}/ENID_Vault"
            val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
            val args = arrayOf("enid_permanent_memories.json", "%ENID_Vault%")
            var existingUri: Uri? = null
            resolver.query(
                MediaStore.Files.getContentUri("external"),
                arrayOf(MediaStore.MediaColumns._ID),
                selection,
                args,
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val id = c.getLong(0)
                    existingUri = Uri.withAppendedPath(MediaStore.Files.getContentUri("external"), id.toString())
                }
            }

            val targetUri = existingUri ?: resolver.insert(
                MediaStore.Files.getContentUri("external"),
                ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, "enid_permanent_memories.json")
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                }
            )
            if (targetUri != null) {
                resolver.openOutputStream(targetUri, "wt")?.use { os ->
                    os.write(jsonStr.toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    fun importMemoriesFromUri(uri: Uri): Int {
        val raw = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull().orEmpty()
        if (raw.isBlank()) return 0
        val imported = parseMemoryEntriesJson(raw)
        if (imported.isEmpty()) return 0
        val existing = loadMemoryEntries().toMutableList()
        var added = 0
        for (item in imported) {
            if (existing.none { it.key.equals(item.key, ignoreCase = true) && it.value == item.value }) {
                existing.add(item)
                added++
            }
        }
        saveMemoryEntries(existing.take(1000))
        return added
    }

    fun getMemorySummary(limit: Int = 80): String {
        val entries = loadMemoryEntries()
        if (entries.isEmpty()) return "No saved personal memories yet."
        return entries
            .sortedWith(compareByDescending<MemoryEntry> { it.importance }.thenByDescending { it.timestampMillis })
            .take(limit)
            .joinToString("\n") { "- [${it.category.label}] ${it.key}: ${it.value}" }
    }

    fun saveConversationHistory(messages: List<ChatMessage>) {
        val arr = JSONArray()
        messages.takeLast(250).forEach { msg ->
            arr.put(
                JSONObject()
                    .put("id", msg.id)
                    .put("role", msg.role.name)
                    .put("text", msg.text)
                    .put("timestamp", msg.timestampMillis)
            )
        }
        prefs.edit().putString("jarvis_chat_history_v1", arr.toString()).apply()
    }

    fun loadConversationHistory(): List<ChatMessage> {
        val raw = prefs.getString("jarvis_chat_history_v1", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        ChatMessage(
                            id = o.optString("id"),
                            role = runCatching { MessageRole.valueOf(o.optString("role")) }
                                .getOrDefault(MessageRole.JARVIS),
                            text = o.optString("text"),
                            timestampMillis = o.optLong("timestamp", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun clearConversationHistory() {
        prefs.edit().remove("jarvis_chat_history_v1").apply()
    }

    fun loadBrainState(): BrainState {
        val raw = prefs.getString("jarvis_brain_state", null) ?: return BrainState()
        return runCatching {
            val o = JSONObject(raw)
            BrainState(
                currentMood = o.optString("currentMood", "Warm & Attentive"),
                bondLevel = o.optInt("bondLevel", 1),
                totalInteractions = o.optInt("totalInteractions", 0),
                lastTopic = o.optString("lastTopic", "Getting to know Jay Sir"),
                jayCurrentVibe = o.optString("jayCurrentVibe", "Neutral")
            )
        }.getOrDefault(BrainState())
    }

    fun saveBrainState(state: BrainState) {
        val o = JSONObject()
            .put("currentMood", state.currentMood)
            .put("bondLevel", state.bondLevel)
            .put("totalInteractions", state.totalInteractions)
            .put("lastTopic", state.lastTopic)
            .put("jayCurrentVibe", state.jayCurrentVibe)
        prefs.edit().putString("jarvis_brain_state", o.toString()).apply()
    }

    private fun loadMemoryJson(): JSONObject {
        val raw = prefs.getString("jarvis_memory_json", "{}") ?: "{}"
        return runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
    }
}
