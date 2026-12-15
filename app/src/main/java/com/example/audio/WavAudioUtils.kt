package com.example.audio

import android.media.MediaMetadataRetriever
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object WavAudioUtils {

    data class AudioMetadata(
        val filePath: String,
        val durationMs: Long,
        val waveformCsv: String
    )

    fun saveModelAudioToFile(
        outputDir: File,
        fileNamePrefix: String,
        rawBytes: ByteArray,
        mimeType: String?
    ): AudioMetadata {
        if (!outputDir.exists()) {
            outputDir.mkdirs()
        }

        val mime = mimeType.orEmpty().lowercase()
        val isRiffWav = rawBytes.size >= 12 &&
            rawBytes[0] == 'R'.code.toByte() &&
            rawBytes[1] == 'I'.code.toByte() &&
            rawBytes[2] == 'F'.code.toByte() &&
            rawBytes[3] == 'F'.code.toByte()

        val isMp3 = mime.contains("mpeg") || mime.contains("mp3") ||
            (rawBytes.size >= 3 && rawBytes[0] == 'I'.code.toByte() && rawBytes[1] == 'D'.code.toByte() && rawBytes[2] == '3'.code.toByte())

        return when {
            isRiffWav -> {
                val outFile = File(outputDir, "${fileNamePrefix}.wav")
                FileOutputStream(outFile).use { it.write(rawBytes) }
                val duration = estimateWavDurationMs(rawBytes)
                val peaks = extractWavWaveform(rawBytes)
                AudioMetadata(outFile.absolutePath, duration, peaks.joinToString(","))
            }
            isMp3 -> {
                val outFile = File(outputDir, "${fileNamePrefix}.mp3")
                FileOutputStream(outFile).use { it.write(rawBytes) }
                val duration = readMediaDurationMs(outFile)
                val peaks = fallbackEnvelopeFromCompressed(rawBytes)
                AudioMetadata(outFile.absolutePath, duration, peaks.joinToString(","))
            }
            else -> {
                // Gemini TTS commonly returns raw 16-bit PCM (e.g. audio/L16;codec=pcm;rate=24000)
                val sampleRate = parseRateFromMime(mime) ?: 24000
                val channels = parseChannelsFromMime(mime) ?: 1
                val bitsPerSample = 16
                val wavBytes = wrapPcmAsWav(rawBytes, sampleRate, channels, bitsPerSample)
                val outFile = File(outputDir, "${fileNamePrefix}.wav")
                FileOutputStream(outFile).use { it.write(wavBytes) }
                val duration = calculatePcmDurationMs(rawBytes.size, sampleRate, channels, bitsPerSample)
                val peaks = extractPcmWaveform(rawBytes)
                AudioMetadata(outFile.absolutePath, duration, peaks.joinToString(","))
            }
        }
    }

    fun inspectExistingWavFile(file: File): AudioMetadata {
        val bytes = file.readBytes()
        val isRiffWav = bytes.size >= 44 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
        val duration = if (isRiffWav) estimateWavDurationMs(bytes) else readMediaDurationMs(file)
        val peaks = if (isRiffWav) extractWavWaveform(bytes) else fallbackEnvelopeFromCompressed(bytes)
        return AudioMetadata(
            filePath = file.absolutePath,
            durationMs = max(duration, readMediaDurationMs(file)),
            waveformCsv = peaks.joinToString(",")
        )
    }

    fun parseWaveformCsv(csv: String): List<Float> {
        if (csv.isBlank()) return defaultWaveform()
        val parsed = csv.split(",").mapNotNull { it.toFloatOrNull()?.coerceIn(0.08f, 1f) }
        return if (parsed.isEmpty()) defaultWaveform() else parsed
    }

    private fun defaultWaveform(): List<Float> =
        List(40) { idx -> 0.2f + 0.55f * abs(kotlin.math.sin(idx * 0.42)).toFloat() }

    private fun parseRateFromMime(mime: String): Int? {
        val match = Regex("rate=(\\d+)").find(mime) ?: return null
        return match.groupValues[1].toIntOrNull()?.takeIf { it in 8000..96000 }
    }

    private fun parseChannelsFromMime(mime: String): Int? {
        val match = Regex("channels=(\\d+)").find(mime) ?: return null
        return match.groupValues[1].toIntOrNull()?.takeIf { it in 1..2 }
    }

    private fun calculatePcmDurationMs(
        pcmByteCount: Int,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): Long {
        val bytesPerSecond = sampleRate * channels * (bitsPerSample / 8)
        if (bytesPerSecond <= 0) return 0L
        return (pcmByteCount.toLong() * 1000L) / bytesPerSecond
    }

    private fun estimateWavDurationMs(wavBytes: ByteArray): Long {
        if (wavBytes.size < 44) return 0L
        val buffer = ByteBuffer.wrap(wavBytes).order(ByteOrder.LITTLE_ENDIAN)
        val byteRate = buffer.getInt(28)
        if (byteRate <= 0) return 0L
        val dataSize = wavBytes.size - 44
        return (dataSize.toLong() * 1000L) / byteRate
    }

    private fun readMediaDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun wrapPcmAsWav(
        pcmData: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val totalDataLen = pcmData.size + 36
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalDataLen)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM subchunk size
            putShort(1.toShort()) // AudioFormat = 1 (PCM)
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcmData.size)
        }.array()

        return ByteArrayOutputStream(44 + pcmData.size).apply {
            write(header)
            write(pcmData)
        }.toByteArray()
    }

    private fun extractWavWaveform(wavBytes: ByteArray, barCount: Int = 44): List<Float> {
        if (wavBytes.size <= 44) return defaultWaveform()
        return extractPcmWaveform(wavBytes.copyOfRange(44, wavBytes.size), barCount)
    }

    private fun extractPcmWaveform(pcmBytes: ByteArray, barCount: Int = 44): List<Float> {
        val sampleCount = pcmBytes.size / 2
        if (sampleCount < barCount) return defaultWaveform()
        val buffer = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
        val bucketSize = max(1, sampleCount / barCount)
        val rawPeaks = FloatArray(barCount)
        var maxPeak = 1f

        for (bar in 0 until barCount) {
            val startSample = bar * bucketSize
            val endSample = min(sampleCount, startSample + bucketSize)
            var sumSquares = 0.0
            var count = 0
            for (s in startSample until endSample) {
                val sample = buffer.getShort(s * 2).toDouble() / 32768.0
                sumSquares += sample * sample
                count++
            }
            val rms = if (count > 0) sqrt(sumSquares / count).toFloat() else 0f
            rawPeaks[bar] = rms
            if (rms > maxPeak) maxPeak = rms
        }

        val normalizer = if (maxPeak > 0.01f) maxPeak else 1f
        return rawPeaks.map { value ->
            (value / normalizer).coerceIn(0.10f, 1.0f)
        }
    }

    private fun fallbackEnvelopeFromCompressed(bytes: ByteArray, barCount: Int = 44): List<Float> {
        if (bytes.size < barCount) return defaultWaveform()
        val step = bytes.size / barCount
        return List(barCount) { idx ->
            val v = abs(bytes[idx * step].toInt()) / 128f
            v.coerceIn(0.14f, 0.95f)
        }
    }
}
