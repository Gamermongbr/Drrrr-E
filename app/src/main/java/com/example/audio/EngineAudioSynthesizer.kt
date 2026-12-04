package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin

class EngineAudioSynthesizer {

    @Volatile
    private var running = false

    @Volatile
    var isMuted: Boolean = false

    @Volatile
    private var targetRpm: Float = 950f

    @Volatile
    private var targetThrottle: Float = 0f

    @Volatile
    private var targetSlip: Float = 0f

    private var audioThread: Thread? = null

    fun updateParams(rpm: Float, throttle: Float, slip: Float) {
        targetRpm = rpm
        targetThrottle = throttle
        targetSlip = slip
    }

    fun start() {
        if (running) return
        running = true
        audioThread = thread(start = true, isDaemon = true, name = "ApexEngineAudio") {
            val sampleRate = 22050
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(1024)

            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (_: Throwable) {
                running = false
                return@thread
            }

            try {
                track.play()
                val chunk = ShortArray(512)
                var phase1 = 0.0
                var phase2 = 0.0
                var phase3 = 0.0
                var smoothRpm = 950f
                var smoothThrottle = 0f
                var smoothSlip = 0f
                var noiseSeed = 2463534242L.toInt()
                var lpNoise = 0f

                while (running) {
                    if (isMuted) {
                        chunk.fill(0)
                        track.write(chunk, 0, chunk.size)
                        Thread.sleep(25)
                        continue
                    }

                    smoothRpm += (targetRpm - smoothRpm) * 0.14f
                    smoothThrottle += (targetThrottle - smoothThrottle) * 0.16f
                    smoothSlip += (targetSlip - smoothSlip) * 0.18f

                    // Base 4-cylinder/V6 harmonic fundamental (Hz)
                    val baseFreq = (smoothRpm / 60.0) * 1.65
                    val amp = 0.08f + smoothThrottle * 0.11f + (smoothRpm / 8200f) * 0.06f

                    for (i in chunk.indices) {
                        phase1 += 2.0 * PI * baseFreq / sampleRate
                        phase2 += 2.0 * PI * (baseFreq * 2.0) / sampleRate
                        phase3 += 2.0 * PI * (baseFreq * 3.0) / sampleRate
                        if (phase1 > 2.0 * PI) phase1 -= 2.0 * PI
                        if (phase2 > 2.0 * PI) phase2 -= 2.0 * PI
                        if (phase3 > 2.0 * PI) phase3 -= 2.0 * PI

                        val engineWave = (
                            sin(phase1) * 0.55 +
                                sin(phase2) * (0.30 + smoothThrottle * 0.18) +
                                sin(phase3) * (0.12 + smoothThrottle * 0.14)
                            ).toFloat() * amp

                        // Tire screech filtered noise when slipping
                        var screech = 0f
                        if (smoothSlip > 0.2f) {
                            noiseSeed = noiseSeed xor (noiseSeed shl 13)
                            noiseSeed = noiseSeed xor (noiseSeed ushr 17)
                            noiseSeed = noiseSeed xor (noiseSeed shl 5)
                            val rawNoise = (noiseSeed and 0xFFFF) / 32768f - 1f
                            lpNoise += (rawNoise - lpNoise) * 0.25f
                            val highPass = rawNoise - lpNoise
                            screech = highPass * (smoothSlip - 0.15f) * 0.12f
                        }

                        val sample = ((engineWave + screech) * 14000f).toInt().coerceIn(-32767, 32767)
                        chunk[i] = sample.toShort()
                    }
                    track.write(chunk, 0, chunk.size)
                }
            } catch (_: Throwable) {
                // Ignore audio hardware interruption cleanly
            } finally {
                try {
                    track.stop()
                    track.release()
                } catch (_: Throwable) {
                }
            }
        }
    }

    fun stop() {
        running = false
        audioThread?.interrupt()
        audioThread = null
    }
}
