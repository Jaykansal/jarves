package com.jarvis.s25ultra.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Lightweight local acoustic voice signature analyzer for Jay Sir owner-lock mode.
 * Extracts zero-crossing rate, RMS energy, frame variance, and pitch-period proxy
 * from short 16kHz PCM audio segments.
 */
object OwnerVoiceMatcher {

    @SuppressLint("MissingPermission")
    suspend fun recordVoiceSignature(durationMs: Long = 2400L): FloatArray? = withContext(Dispatchers.IO) {
        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return@withContext null

        val totalSamples = ((sampleRate * durationMs) / 1000L).toInt()
        val buffer = ShortArray(totalSamples)
        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf, 4096)
            )
        }.getOrNull() ?: return@withContext null

        return@withContext try {
            if (recorder.state != AudioRecord.STATE_INITIALIZED) return@withContext null
            recorder.startRecording()
            var offset = 0
            while (offset < totalSamples) {
                val read = recorder.read(buffer, offset, minOf(1024, totalSamples - offset))
                if (read <= 0) break
                offset += read
            }
            extractFeatures(buffer, offset)
        } finally {
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
        }
    }

    fun extractFeatures(samples: ShortArray, length: Int): FloatArray? {
        if (length < 1600) return null
        var sumSq = 0.0
        var zcr = 0
        var prev = samples[0].toInt()
        for (i in 0 until length) {
            val s = samples[i].toDouble()
            sumSq += s * s
            val cur = samples[i].toInt()
            if ((cur >= 0 && prev < 0) || (cur < 0 && prev >= 0)) zcr++
            prev = cur
        }
        val rms = sqrt(sumSq / length).toFloat() / 32768f
        if (rms < 0.005f) return null

        val zcrNorm = zcr.toFloat() / length.toFloat()
        // Low-band vs high-band first-difference ratio (formant tilt proxy)
        var diffSum = 0.0
        var absSum = 0.0
        for (i in 1 until length) {
            diffSum += abs(samples[i] - samples[i - 1]).toDouble()
            absSum += abs(samples[i].toInt()).toDouble()
        }
        val spectralTilt = if (absSum > 1.0) (diffSum / absSum).toFloat() else 0.5f

        // Autocorrelation pitch proxy around 70Hz..300Hz (lags 53..228 at 16kHz)
        var bestLag = 100
        var bestCorr = -1.0
        val win = minOf(length, 3200)
        for (lag in 53..228 step 2) {
            var corr = 0.0
            for (i in 0 until (win - lag)) {
                corr += samples[i].toDouble() * samples[i + lag].toDouble()
            }
            if (corr > bestCorr) {
                bestCorr = corr
                bestLag = lag
            }
        }
        val pitchProxy = (16000f / bestLag.toFloat()) / 300f

        return floatArrayOf(zcrNorm, spectralTilt, pitchProxy, rms.coerceIn(0f, 1f))
    }

    fun matchesOwner(enrolled: FloatArray, candidate: FloatArray, threshold: Float = 0.78f): Boolean {
        if (enrolled.size < 3 || candidate.size < 3) return true
        // Compare pitch proxy, spectral tilt, and ZCR (exclude raw volume rms at index 3)
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in 0..2) {
            dot += enrolled[i] * candidate[i]
            normA += enrolled[i] * enrolled[i]
            normB += candidate[i] * candidate[i]
        }
        val denom = sqrt(normA) * sqrt(normB)
        if (denom <= 1e-6) return false
        val similarity = (dot / denom).toFloat()
        return similarity >= threshold
    }

    suspend fun recordWakePhraseSignature(durationMs: Long = 1600L): FloatArray? =
        recordVoiceSignature(durationMs)

    fun matchesWakeAudio(enrolled: FloatArray?, samples: ShortArray, length: Int): Boolean {
        if (enrolled == null || length < 3200) return false
        val candidate = extractFeatures(samples, length) ?: return false
        return matchesOwner(enrolled, candidate, threshold = 0.88f)
    }
}
