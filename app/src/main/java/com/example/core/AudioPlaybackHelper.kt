package com.example.core

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder

object AudioPlaybackHelper {
    private const val TAG = "AudioPlaybackHelper"

    /**
     * Plays raw PCM (24kHz 16-bit mono default for Gemini TTS) or WAV byte payloads safely on IO.
     */
    suspend fun playAudioBytes(bytes: ByteArray, mimeType: String) = withContext(Dispatchers.IO) {
        if (bytes.isEmpty()) return@withContext
        var sampleRate = 24000
        var pcmOffset = 0
        var pcmLength = bytes.size

        // Parse standard RIFF/WAVE header if present
        if (bytes.size > 44 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
        ) {
            sampleRate = ByteBuffer.wrap(bytes, 24, 4).order(ByteOrder.LITTLE_ENDIAN).int
                .coerceIn(8000, 48000)
            // Find 'data' chunk
            var idx = 12
            while (idx + 8 < bytes.size) {
                val chunkId = String(bytes, idx, 4, Charsets.US_ASCII)
                val chunkSize = ByteBuffer.wrap(bytes, idx + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                if (chunkSize < 0) break
                if (chunkId == "data") {
                    pcmOffset = idx + 8
                    val avail = bytes.size - pcmOffset
                    pcmLength = if (chunkSize in 1..avail) chunkSize else avail
                    break
                }
                val nextIdx = idx.toLong() + 8L + chunkSize.toLong()
                if (nextIdx >= bytes.size.toLong() || nextIdx <= idx.toLong()) break
                idx = nextIdx.toInt()
            }
            if (pcmOffset == 0) {
                pcmOffset = 44
                pcmLength = bytes.size - 44
            }
        } else if (mimeType.contains("rate=")) {
            val match = Regex("rate=(\\d+)").find(mimeType)
            match?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
                sampleRate = it.coerceIn(8000, 48000)
            }
        }

        if (pcmLength <= 0) return@withContext

        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val audioTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        try {
            audioTrack.play()
            var written = 0
            while (written < pcmLength) {
                val chunk = minOf(minBuf, pcmLength - written)
                val result = audioTrack.write(bytes, pcmOffset + written, chunk)
                if (result <= 0) break
                written += result
            }
            audioTrack.stop()
        } catch (e: Exception) {
            Log.e(TAG, "AudioTrack playback failed", e)
        } finally {
            audioTrack.release()
        }
    }
}
