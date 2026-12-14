package com.jarvis.s25ultra.data

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

enum class OfflineModelState {
    NOT_DOWNLOADED,
    DOWNLOADING,
    LOADING,
    READY,
    ERROR
}

data class OfflineModelStatus(
    val state: OfflineModelState = OfflineModelState.NOT_DOWNLOADED,
    val progressPercent: Int = 0,
    val downloadedMb: Long = 0,
    val totalMb: Long = 1525,
    val detail: String = "Core Brain active • Tap below to install Deep Offline Pack (1.5 GB)"
)

class OnDeviceLlmEngine(private val context: Context) {

    private val modelDir = File(context.filesDir, "models").apply { mkdirs() }
    private val modelFile = File(modelDir, "jarvis_qwen25_1_5b_q8.task")
    private val tempFile = File(modelDir, "jarvis_qwen25_1_5b_q8.task.part")

    private val _status = MutableStateFlow(initialStatus())
    val status: StateFlow<OfflineModelStatus> = _status.asStateFlow()

    @Volatile
    private var llmInference: LlmInference? = null

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private fun initialStatus(): OfflineModelStatus {
        return if (modelFile.exists() && modelFile.length() > 500_000_000L) {
            OfflineModelStatus(
                state = OfflineModelState.READY,
                progressPercent = 100,
                downloadedMb = modelFile.length() / (1024L * 1024L),
                totalMb = modelFile.length() / (1024L * 1024L),
                detail = "ENID Deep Offline Neural Brain Ready (100% On-Device)"
            )
        } else {
            OfflineModelStatus()
        }
    }

    fun isModelReady(): Boolean = modelFile.exists() && modelFile.length() > 500_000_000L

    suspend fun downloadOfflineModel(): Result<Unit> = withContext(Dispatchers.IO) {
        if (isModelReady()) {
            _status.value = initialStatus()
            return@withContext Result.success(Unit)
        }

        runCatching {
            _status.value = OfflineModelStatus(
                state = OfflineModelState.DOWNLOADING,
                progressPercent = 0,
                detail = "Connecting to open model mirror..."
            )
            val req = Request.Builder().url(QWEN_MODEL_URL).build()
            downloadClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Download failed: HTTP ${resp.code}")
                }
                val body = resp.body ?: throw IllegalStateException("Empty download stream")
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: (1525L * 1024L * 1024L)
                val totalMb = totalBytes / (1024L * 1024L)

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buf = ByteArray(65536)
                        var downloaded = 0L
                        var lastEmitMs = 0L
                        while (true) {
                            val read = input.read(buf)
                            if (read == -1) break
                            output.write(buf, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs > 300L) {
                                lastEmitMs = now
                                val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 99)
                                val dlMb = downloaded / (1024L * 1024L)
                                _status.value = OfflineModelStatus(
                                    state = OfflineModelState.DOWNLOADING,
                                    progressPercent = pct,
                                    downloadedMb = dlMb,
                                    totalMb = totalMb,
                                    detail = "Downloading Offline Brain: $dlMb MB / $totalMb MB ($pct%)"
                                )
                            }
                        }
                    }
                }
            }
            if (!tempFile.renameTo(modelFile)) {
                throw IllegalStateException("Could not finalize offline model file.")
            }
            _status.value = initialStatus()
        }.onFailure { err ->
            runCatching { tempFile.delete() }
            _status.value = OfflineModelStatus(
                state = OfflineModelState.ERROR,
                detail = "Download error: ${err.message ?: "check internet"}"
            )
        }
    }

    suspend fun generateReply(systemPrompt: String, userPrompt: String): String = withContext(Dispatchers.IO) {
        val engine = ensureLoaded()
        val formatted = buildString {
            append("<|im_start|>system\n")
            append(systemPrompt.take(1400))
            append("<|im_end|>\n")
            append("<|im_start|>user\n")
            append(userPrompt)
            append("<|im_end|>\n")
            append("<|im_start|>assistant\n")
        }
        val raw = engine.generateResponse(formatted).orEmpty()
        raw.replace("<|im_end|>", "")
            .replace("<|endoftext|>", "")
            .trim()
            .ifBlank { "Hi Jay Sir, main sun rahi hoon." }
    }

    private fun ensureLoaded(): LlmInference {
        llmInference?.let { return it }
        if (!isModelReady()) {
            throw IllegalStateException("Offline neural model is not downloaded yet.")
        }
        _status.value = _status.value.copy(
            state = OfflineModelState.LOADING,
            detail = "Loading Offline Neural Brain into S25 Ultra memory..."
        )
        val options = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(modelFile.absolutePath)
            .setMaxTokens(1024)
            .setMaxTopK(40)
            .build()
        val created = LlmInference.createFromOptions(context, options)
        llmInference = created
        _status.value = initialStatus()
        return created
    }

    fun deleteModel() {
        close()
        runCatching { modelFile.delete() }
        runCatching { tempFile.delete() }
        _status.value = OfflineModelStatus()
    }

    fun close() {
        runCatching { llmInference?.close() }
        llmInference = null
    }

    companion object {
        const val QWEN_MODEL_URL =
            "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.task"
    }
}
