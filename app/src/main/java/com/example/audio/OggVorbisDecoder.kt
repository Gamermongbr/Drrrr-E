package com.example.audio

import android.content.res.AssetManager
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min

object OggVorbisDecoder {

    const val TARGET_SAMPLE_RATE = 22050

    fun decodeAsset(assets: AssetManager, path: String, makeLoopSeamless: Boolean): ShortArray? {
        return try {
            val bytes = assets.open(path).use { it.readBytes() }
            decodeOggBytes(bytes, makeLoopSeamless)
        } catch (_: Throwable) {
            null
        }
    }

    fun decodeOggBytes(oggBytes: ByteArray, makeLoopSeamless: Boolean): ShortArray? {
        if (oggBytes.size < 32) return null
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(ByteArrayMediaDataSource(oggBytes))
            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    trackFormat = fmt
                    break
                }
            }
            val fmt = trackFormat ?: return null
            if (audioTrackIndex < 0) return null
            extractor.selectTrack(audioTrackIndex)

            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: return null
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(fmt, null, null, 0)
            codec.start()

            var outSampleRate = if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                TARGET_SAMPLE_RATE
            }
            var outChannels = if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else {
                1
            }

            val pcmBytes = ByteArrayOutputStream(32768)
            val info = MediaCodec.BufferInfo()
            var sawInputEos = false
            var sawOutputEos = false
            var loops = 0

            while (!sawOutputEos && loops < 4000) {
                loops++
                if (!sawInputEos) {
                    val inIdx = codec.dequeueInputBuffer(4000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        val sampleSize = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            sawInputEos = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 4000L)
                when {
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val chunk = ByteArray(info.size)
                            outBuf.get(chunk)
                            pcmBytes.write(chunk)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawOutputEos = true
                        }
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            outSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            outChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                    }
                }
            }

            val raw = pcmBytes.toByteArray()
            val totalShorts = raw.size / 2
            val frames = totalShorts / outChannels
            if (frames < 64) return null

            val sb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val mono = ShortArray(frames)
            if (outChannels == 1) {
                sb.get(mono)
            } else {
                for (f in 0 until frames) {
                    var sum = 0
                    for (c in 0 until outChannels) {
                        sum += sb.get(f * outChannels + c).toInt()
                    }
                    mono[f] = (sum / outChannels).toShort()
                }
            }

            val resampled = if (outSampleRate == TARGET_SAMPLE_RATE || outSampleRate <= 0) {
                mono
            } else {
                resampleLinear(mono, outSampleRate, TARGET_SAMPLE_RATE)
            }

            return if (makeLoopSeamless) applyLoopCrossfade(resampled) else resampled
        } catch (_: Throwable) {
            return null
        } finally {
            try {
                codec?.stop()
                codec?.release()
            } catch (_: Throwable) {
            }
            try {
                extractor.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun resampleLinear(input: ShortArray, srcRate: Int, dstRate: Int): ShortArray {
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = ((input.size / ratio).toInt()).coerceAtLeast(64)
        val out = ShortArray(outLen)
        val lastIdx = input.size - 1
        for (i in 0 until outLen) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, lastIdx)
            val idx1 = min(idx0 + 1, lastIdx)
            val frac = (srcPos - idx0).toFloat()
            val s0 = input[idx0].toFloat()
            val s1 = input[idx1].toFloat()
            out[i] = (s0 + (s1 - s0) * frac).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    /**
     * Overlaps the final 220 samples into the start of the buffer so infinite wrapping loops
     * never produce zero-crossing clicks.
     */
    private fun applyLoopCrossfade(samples: ShortArray): ShortArray {
        val fadeLen = min(220, samples.size / 6)
        if (fadeLen < 24 || samples.size <= fadeLen * 2) return samples
        val trimmedLen = samples.size - fadeLen
        val out = ShortArray(trimmedLen)
        System.arraycopy(samples, 0, out, 0, trimmedLen)
        for (i in 0 until fadeLen) {
            val t = i.toDouble() / fadeLen.toDouble()
            val fadeIn = (0.5 - 0.5 * cos(t * PI)).toFloat()
            val fadeOut = 1f - fadeIn
            val startSample = samples[i].toFloat()
            val tailSample = samples[trimmedLen + i].toFloat()
            out[i] = (startSample * fadeIn + tailSample * fadeOut)
                .toInt()
                .coerceIn(-32767, 32767)
                .toShort()
        }
        return out
    }

    private class ByteArrayMediaDataSource(private val data: ByteArray) : MediaDataSource() {
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position >= data.size) return -1
            val avail = (data.size - position.toInt()).coerceAtMost(size)
            if (avail <= 0) return -1
            System.arraycopy(data, position.toInt(), buffer, offset, avail)
            return avail
        }

        override fun getSize(): Long = data.size.toLong()
        override fun close() = Unit
    }
}
