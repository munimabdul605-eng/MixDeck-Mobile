package id.mixdeck.app.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteOrder
import kotlin.math.min

sealed interface DecodeResult {
    data class Success(
        val interleavedStereo: FloatArray,
        val displayName: String,
        val durationSec: Float
    ) : DecodeResult

    data class Error(val message: String) : DecodeResult
}

object AudioDecoder {
    fun resolveDisplayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val raw = c.getString(idx)
                    if (!raw.isNullOrBlank()) return raw.substringBeforeLast('.')
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "Audio Sample"
    }

    fun copyUriToInternalFile(context: Context, uri: Uri, destFile: File): Boolean {
        return try {
            destFile.parentFile?.mkdirs()
            context.contentResolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
                true
            } ?: false
        } catch (_: Throwable) {
            false
        }
    }

    fun decodeFile(file: File, targetSampleRate: Int, maxSeconds: Int, displayName: String): DecodeResult {
        if (!file.exists() || file.length() == 0L) {
            return DecodeResult.Error("Audio file is missing or empty.")
        }
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            decodeFromExtractor(extractor, targetSampleRate, maxSeconds, displayName)
        } catch (t: Throwable) {
            DecodeResult.Error(t.message ?: "Unable to open audio file.")
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun decodeFromExtractor(
        extractor: MediaExtractor,
        targetSampleRate: Int,
        maxSeconds: Int,
        displayName: String
    ): DecodeResult {
        var audioTrackIdx = -1
        var inputFormat: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
            if (mime.startsWith("audio/")) {
                audioTrackIdx = i
                inputFormat = fmt
                break
            }
        }
        if (audioTrackIdx < 0 || inputFormat == null) {
            return DecodeResult.Error("No playable audio track found in file.")
        }

        extractor.selectTrack(audioTrackIdx)
        val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: return DecodeResult.Error("Unsupported audio format.")
        var srcSampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
            inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        } else 44100
        var srcChannels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
            inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        } else 2
        var pcmEncoding = if (inputFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
            inputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
        } else AudioFormat.ENCODING_PCM_16BIT

        val codec = MediaCodec.createDecoderByType(mime)
        val rawBytes = ByteArrayOutputStream()
        val maxCapBytes = 96L * 1024L * 1024L

        fun currentMaxRawBytes(): Long {
            val bytesPerSample = if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) 4L else 2L
            val computed = maxSeconds.toLong() * srcSampleRate.coerceAtLeast(8000).toLong() *
                srcChannels.coerceAtLeast(1).toLong() * bytesPerSample
            return min(maxCapBytes, computed)
        }

        try {
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var sawInputEos = false
            var sawOutputEos = false

            while (!sawOutputEos && rawBytes.size().toLong() < currentMaxRawBytes()) {
                if (!sawInputEos) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEos = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            srcSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            srcChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val chunk = ByteArray(bufferInfo.size)
                            outBuf.get(chunk)
                            rawBytes.write(chunk)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawOutputEos = true
                        }
                    }
                }
            }
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
        }

        val bytes = rawBytes.toByteArray()
        if (bytes.isEmpty()) {
            return DecodeResult.Error("Decoded audio buffer was empty.")
        }

        val stereoSrc = convertRawToStereoFloat(bytes, srcChannels.coerceAtLeast(1), pcmEncoding)
        val resampled = resampleStereoLinear(stereoSrc, srcSampleRate.coerceAtLeast(8000), targetSampleRate.coerceAtLeast(8000))
        val durationSec = (resampled.size / 2f) / targetSampleRate.coerceAtLeast(8000)
        return DecodeResult.Success(resampled, displayName, durationSec)
    }

    internal fun convertRawToStereoFloat(bytes: ByteArray, channels: Int, pcmEncoding: Int): FloatArray {
        val bb = java.nio.ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
            val fb = bb.asFloatBuffer()
            val totalSamples = fb.remaining()
            val frames = totalSamples / channels
            val out = FloatArray(frames * 2)
            for (f in 0 until frames) {
                val base = f * channels
                val l = fb.get(base).coerceIn(-1f, 1f)
                val r = if (channels > 1) fb.get(base + 1).coerceIn(-1f, 1f) else l
                out[f * 2] = l
                out[f * 2 + 1] = r
            }
            out
        } else {
            val sb = bb.asShortBuffer()
            val totalSamples = sb.remaining()
            val frames = totalSamples / channels
            val out = FloatArray(frames * 2)
            val inv = 1f / 32768f
            for (f in 0 until frames) {
                val base = f * channels
                val l = sb.get(base) * inv
                val r = if (channels > 1) sb.get(base + 1) * inv else l
                out[f * 2] = l
                out[f * 2 + 1] = r
            }
            out
        }
    }

    internal fun resampleStereoLinear(src: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
        val srcFrames = src.size / 2
        if (srcFrames == 0) return FloatArray(0)
        if (srcRate == dstRate) return src

        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val dstFrames = ((srcFrames / ratio).toInt()).coerceAtLeast(1)
        val dst = FloatArray(dstFrames * 2)
        for (i in 0 until dstFrames) {
            val pos = i * ratio
            val idx0 = min(srcFrames - 1, pos.toInt())
            val idx1 = min(srcFrames - 1, idx0 + 1)
            val frac = (pos - idx0).toFloat()
            dst[i * 2] = src[idx0 * 2] + (src[idx1 * 2] - src[idx0 * 2]) * frac
            dst[i * 2 + 1] = src[idx0 * 2 + 1] + (src[idx1 * 2 + 1] - src[idx0 * 2 + 1]) * frac
        }
        return dst
    }
}
