package com.jarvis.s25ultra.data

import com.jarvis.s25ultra.model.AiConfig
import com.jarvis.s25ultra.model.AiProvider
import com.jarvis.s25ultra.model.ChatMessage
import com.jarvis.s25ultra.model.MessageRole
import com.jarvis.s25ultra.system.DeviceToolExecutor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AiTurnResult(
    val replyText: String,
    val executedTools: List<String> = emptyList()
)

class UnifiedAiClient(
    private val toolExecutor: DeviceToolExecutor,
    private val configRepository: AiConfigRepository,
    private val personalBrain: PersonalBrainEngine
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun sendTurn(
        config: AiConfig,
        history: List<ChatMessage>,
        userPrompt: String,
        imageBase64: String? = null,
        onToolExecuting: (String) -> Unit
    ): AiTurnResult = withContext(Dispatchers.IO) {
        val brainUpdate = personalBrain.processUserThought(userPrompt)

        if (config.apiKey.isBlank() && config.provider != AiProvider.OLLAMA) {
            val localDevice = toolExecutor.tryLocalFallbackCommand(userPrompt)
            if (localDevice != null) {
                return@withContext AiTurnResult(
                    replyText = "Hi Jay Sir, $localDevice\n\n(Add your Gemini / OpenAI / OpenRouter API key in Settings for full Hindi/English AI talks.)",
                    executedTools = listOf(localDevice)
                )
            }
            val personalReply = personalBrain.generateLocalPersonalReply(userPrompt, brainUpdate)
            if (personalReply != null) {
                return@withContext AiTurnResult(replyText = personalReply)
            }
            return@withContext AiTurnResult(
                replyText = "Hi Jay Sir! Main aapki personal baatein aur feelings yaad rakh sakti hoon aur phone ke offline commands (flashlight, apps, screenshot, lock, volume, battery) abhi bhi chala sakti hoon. Deep AI conversations ke liye Settings me apna ${config.provider.displayName} API key add kar dijiye."
            )
        }

        val telemetry = toolExecutor.readTelemetry()
        val systemPrompt = buildString {
            append(config.customPersona)
            append("\n\nLIVE S25 ULTRA CONTEXT:")
            append("\n- Device: ${telemetry.deviceModel}, Battery: ${telemetry.batteryPercent}%, Network: ${telemetry.networkType}")
            append(personalBrain.buildBrainContextPrompt())
            if (brainUpdate.relevantMemories.isNotEmpty()) {
                append("\n- Directly Relevant Memories for this message:\n")
                brainUpdate.relevantMemories.forEach { m ->
                    append("  * ${m.key}: ${m.value}\n")
                }
            }
        }

        when (config.provider) {
            AiProvider.GEMINI -> runGeminiLoop(config, systemPrompt, history, userPrompt, imageBase64, onToolExecuting)
            AiProvider.OPENAI,
            AiProvider.OPENROUTER,
            AiProvider.OLLAMA -> runOpenAiCompatibleLoop(config, systemPrompt, history, userPrompt, imageBase64, onToolExecuting)
        }
    }

    private fun runGeminiLoop(
        config: AiConfig,
        systemPrompt: String,
        history: List<ChatMessage>,
        userPrompt: String,
        imageBase64: String?,
        onToolExecuting: (String) -> Unit
    ): AiTurnResult {
        val contents = JSONArray()
        for (msg in history.takeLast(14)) {
            if (msg.role == MessageRole.TOOL || msg.text.isBlank()) continue
            val role = if (msg.role == MessageRole.USER) "user" else "model"
            contents.put(
                JSONObject()
                    .put("role", role)
                    .put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
            )
        }

        val userParts = JSONArray().put(JSONObject().put("text", userPrompt))
        if (!imageBase64.isNullOrBlank()) {
            userParts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject()
                        .put("mimeType", "image/jpeg")
                        .put("data", imageBase64)
                )
            )
        }
        contents.put(JSONObject().put("role", "user").put("parts", userParts))

        val toolsArray = JSONArray().put(
            JSONObject().put("functionDeclarations", DeviceToolExecutor.buildGeminiFunctionDeclarations())
        )
        val executed = mutableListOf<String>()

        repeat(5) {
            val payload = JSONObject()
                .put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
                )
                .put("contents", contents)
                .put("tools", toolsArray)

            val baseUrl = config.baseUrl.trimEnd('/')
            val url = "$baseUrl/models/${config.model}:generateContent?key=${config.apiKey}"
            val req = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            val respJson = executeJsonRequest(req)
            val candidates = respJson.optJSONArray("candidates")
                ?: throw IllegalStateException("Empty Gemini response: $respJson")
            val content = candidates.getJSONObject(0).getJSONObject("content")
            val parts = content.getJSONArray("parts")

            contents.put(content)

            val fnCalls = mutableListOf<JSONObject>()
            val textParts = mutableListOf<String>()
            for (i in 0 until parts.length()) {
                val p = parts.getJSONObject(i)
                if (p.has("functionCall")) fnCalls.add(p.getJSONObject("functionCall"))
                if (p.has("text")) textParts.add(p.getString("text"))
            }

            if (fnCalls.isEmpty()) {
                return AiTurnResult(
                    replyText = textParts.joinToString("\n").ifBlank { "Done, Jay Sir." },
                    executedTools = executed
                )
            }

            val responseParts = JSONArray()
            for (call in fnCalls) {
                val name = call.getString("name")
                val args = call.optJSONObject("args") ?: JSONObject()
                onToolExecuting("Executing $name...")
                val result = toolExecutor.executeTool(name, args)
                executed.add("$name → $result")
                responseParts.put(
                    JSONObject().put(
                        "functionResponse",
                        JSONObject()
                            .put("name", name)
                            .put("response", JSONObject().put("result", result))
                    )
                )
            }
            contents.put(JSONObject().put("role", "user").put("parts", responseParts))
        }

        return AiTurnResult("Completed multi-step actions.", executed)
    }

    private fun runOpenAiCompatibleLoop(
        config: AiConfig,
        systemPrompt: String,
        history: List<ChatMessage>,
        userPrompt: String,
        imageBase64: String?,
        onToolExecuting: (String) -> Unit
    ): AiTurnResult {
        val messages = JSONArray().put(
            JSONObject().put("role", "system").put("content", systemPrompt)
        )
        for (msg in history.takeLast(14)) {
            if (msg.role == MessageRole.TOOL || msg.text.isBlank()) continue
            val role = if (msg.role == MessageRole.USER) "user" else "assistant"
            messages.put(JSONObject().put("role", role).put("content", msg.text))
        }

        if (!imageBase64.isNullOrBlank()) {
            val contentArray = JSONArray()
                .put(JSONObject().put("type", "text").put("text", userPrompt))
                .put(
                    JSONObject()
                        .put("type", "image_url")
                        .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$imageBase64"))
                )
            messages.put(JSONObject().put("role", "user").put("content", contentArray))
        } else {
            messages.put(JSONObject().put("role", "user").put("content", userPrompt))
        }

        val tools = DeviceToolExecutor.buildOpenAiToolsArray()
        val executed = mutableListOf<String>()

        repeat(5) {
            val payload = JSONObject()
                .put("model", config.model)
                .put("messages", messages)
                .put("tools", tools)

            val url = "${config.baseUrl.trimEnd('/')}/chat/completions"
            val builder = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(jsonMediaType))

            if (config.apiKey.isNotBlank()) {
                builder.header("Authorization", "Bearer ${config.apiKey}")
            }
            if (config.provider == AiProvider.OPENROUTER) {
                builder.header("HTTP-Referer", "https://jarvis-s25-ultra.local")
                builder.header("X-Title", "Jarvis S25 Ultra")
            }

            val respJson = executeJsonRequest(builder.build())
            val choice = respJson.getJSONArray("choices").getJSONObject(0)
            val assistantMsg = choice.getJSONObject("message")
            messages.put(assistantMsg)

            val toolCalls = assistantMsg.optJSONArray("tool_calls")
            if (toolCalls == null || toolCalls.length() == 0) {
                val reply = assistantMsg.optString("content").ifBlank { "Done, Jay Sir." }
                return AiTurnResult(reply, executed)
            }

            for (i in 0 until toolCalls.length()) {
                val tc = toolCalls.getJSONObject(i)
                val id = tc.getString("id")
                val fn = tc.getJSONObject("function")
                val name = fn.getString("name")
                val argsStr = fn.optString("arguments", "{}")
                val args = runCatching { JSONObject(argsStr) }.getOrDefault(JSONObject())
                onToolExecuting("Executing $name...")
                val result = toolExecutor.executeTool(name, args)
                executed.add("$name → $result")

                messages.put(
                    JSONObject()
                        .put("role", "tool")
                        .put("tool_call_id", id)
                        .put("content", result)
                )
            }
        }

        return AiTurnResult("Completed multi-step actions.", executed)
    }

    private fun executeJsonRequest(request: Request): JSONObject {
        client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val errMsg = runCatching {
                    JSONObject(raw).optJSONObject("error")?.optString("message")
                }.getOrNull() ?: raw.take(280)
                throw IllegalStateException("API ${resp.code}: $errMsg")
            }
            return JSONObject(raw)
        }
    }
}
