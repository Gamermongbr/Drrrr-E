package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.physics.CarPreset
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class EngineAudioSynthesizer(private val context: Context? = null) {

    private class LoadedBand(
        val band: VxvsEngineBand,
        val pcm: ShortArray
    )

    private class LoadedEngineBank(
        val assetPath: String,
        val minRpm: Float,
        val maxRpm: Float,
        val onBands: List<LoadedBand>,
        val offBands: List<LoadedBand>
    )

    private class SfxBank(
        val tireBurnout: ShortArray?,
        val tireBrake: ShortArray?,
        val tireRoll: ShortArray?,
        val turboHiss: ShortArray?,
        val copSiren: ShortArray?,
        val impactBig: ShortArray?,
        val impactMed: ShortArray?,
        val impactLight: ShortArray?,
        val landThud: ShortArray?,
        val hitBarrel: ShortArray?,
        val engineStart: ShortArray?
    )

    private class OneShotSlot {
        var active = false
        var pcm: ShortArray? = null
        var pos = 0.0
        var rate = 1.0
        var gain = 1.0f
    }

    @Volatile
    private var running = false

    @Volatile
    var isMuted: Boolean = false

    @Volatile
    var isSirenEnabled: Boolean = false

    @Volatile
    private var targetRpm: Float = 950f

    @Volatile
    private var targetThrottle: Float = 0f

    @Volatile
    private var targetSlip: Float = 0f

    @Volatile
    private var targetSpeedKmh: Float = 0f

    @Volatile
    private var targetBraking: Boolean = false

    @Volatile
    private var targetAirborne: Boolean = false

    @Volatile
    private var targetGearIndex: Int = 2

    @Volatile
    private var targetWetness: Float = 0f

    @Volatile
    private var targetPreset: CarPreset = CarPreset.FERRARI_F50

    @Volatile
    private var activeEngineBank: LoadedEngineBank? = null

    @Volatile
    private var sfxBank: SfxBank? = null

    private val loadedBanksCache = ConcurrentHashMap<String, LoadedEngineBank>()
    private val loaderExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "ApexAudioLoader").apply { isDaemon = true }
    }
    @Volatile
    private var requestedAssetPath: String = CarPreset.FERRARI_F50.engineAudioAsset
    @Volatile
    private var sfxLoadStarted = false

    private var lastCollisionTimeMs = 0L
    private var lastLandingTimeMs = 0L
    private var lastPropTimeMs = 0L
    private var lastTurboTimeMs = 0L
    private var lastStartTimeMs = 0L

    private var prevTelemetryThrottle = 0f
    private var prevTelemetryGear = 2

    @Volatile
    private var pendingCollisionGain = 0f
    @Volatile
    private var pendingLandingGain = 0f
    @Volatile
    private var pendingPropGain = 0f
    @Volatile
    private var pendingTurboGain = 0f
    @Volatile
    private var pendingStartGain = 0f

    private var audioThread: Thread? = null

    fun setCarPreset(preset: CarPreset) {
        val prev = targetPreset
        targetPreset = preset
        val path = preset.engineAudioAsset
        if (requestedAssetPath != path || activeEngineBank?.assetPath != path) {
            requestedAssetPath = path
            loadEngineBankAsync(path)
        }
        if (prev != preset && context != null) {
            triggerEngineStart()
        }
    }

    fun updateParams(
        rpm: Float,
        throttle: Float,
        slip: Float,
        speedKmh: Float = 0f,
        isBraking: Boolean = false,
        isAirborne: Boolean = false,
        gearIndex: Int = 2,
        roadWetness: Float = 0f
    ) {
        targetRpm = rpm
        targetThrottle = throttle
        targetSlip = slip
        targetSpeedKmh = speedKmh
        targetBraking = isBraking
        targetAirborne = isAirborne
        targetGearIndex = gearIndex
        targetWetness = roadWetness

        // Detect turbo blow-off on throttle lift or high-boost upshift
        if (targetPreset.hasTurboAudio && !isMuted) {
            val liftOff = prevTelemetryThrottle > 0.62f && throttle < 0.18f && rpm > 3200f
            val upshift = gearIndex > prevTelemetryGear && prevTelemetryThrottle > 0.45f && rpm > 4200f
            if (liftOff || upshift) {
                triggerTurboBlowoff()
            }
        }
        prevTelemetryThrottle = throttle
        prevTelemetryGear = gearIndex
    }

    fun triggerCollision(severity: Float) {
        if (isMuted) return
        val now = System.currentTimeMillis()
        if (now - lastCollisionTimeMs < 95L) return
        lastCollisionTimeMs = now
        val g = severity.coerceIn(0.20f, 1.0f)
        if (g > pendingCollisionGain) pendingCollisionGain = g
    }

    fun triggerLanding(impactSpeed: Float) {
        if (isMuted) return
        val now = System.currentTimeMillis()
        if (now - lastLandingTimeMs < 140L) return
        lastLandingTimeMs = now
        val g = ((impactSpeed - 2.2f) / 10f).coerceIn(0.25f, 1.0f)
        if (g > pendingLandingGain) pendingLandingGain = g
    }

    fun triggerPropHit() {
        if (isMuted) return
        val now = System.currentTimeMillis()
        if (now - lastPropTimeMs < 75L) return
        lastPropTimeMs = now
        pendingPropGain = 0.78f
    }

    fun triggerTurboBlowoff() {
        if (isMuted) return
        val now = System.currentTimeMillis()
        if (now - lastTurboTimeMs < 420L) return
        lastTurboTimeMs = now
        pendingTurboGain = 0.65f
    }

    fun triggerEngineStart() {
        if (isMuted) return
        val now = System.currentTimeMillis()
        if (now - lastStartTimeMs < 600L) return
        lastStartTimeMs = now
        pendingStartGain = 0.72f
    }

    private fun ensureAssetsLoading() {
        val ctx = context ?: return
        if (!sfxLoadStarted) {
            sfxLoadStarted = true
            loaderExecutor.execute {
                val assets = ctx.assets
                sfxBank = SfxBank(
                    tireBurnout = OggVorbisDecoder.decodeAsset(assets, "sounds/sfx/sfx_tire_burnout.ogg", true),
                    tireBrake = OggVorbisDecoder.decodeAsset(assets, "sounds/sfx/sfx_tire_brake_concrete_01.ogg", true),
                    tireRoll = OggVorbisDecoder.decodeAsset(assets, "sounds/sfx/sfx_tire_roll_asphalt.ogg", true),
                    turboHiss = OggVorbisDecoder.decodeAsset(assets, "sounds/sfx/sfx_turbo_hiss.ogg", false),
                    copSiren = OggVorbisDecoder.decodeAsset(assets, "sounds/sfx/sfx_cop_siren_loop.ogg", true),
                    impactBig = OggVorbisDecoder.decodeAsset(assets, "sounds/sfx/sfx_big_impact_1.ogg", false),
                    impactMed = OggVorbisDecoder.decodeAsset(assets, "sounds/sfx/sfx_med_impact_1.ogg", false),
                    impactLight = OggVorbisDecoder.decodeAsset(assets, "sounds/sfx/sfx_light_impact_1.ogg", false),
                    landThud = OggVorbisDecoder.decodeAsset(assets, "sounds/sfx/sfx_car_land_2.ogg", false),
                    hitBarrel = OggVorbisDecoder.decodeAsset(assets, "sounds/sfx/sfx_hit_barrel_1.ogg", false),
                    engineStart = OggVorbisDecoder.decodeAsset(assets, "sounds/sfx/sfx_race_start_single.ogg", false)
                )
            }
        }
        if (activeEngineBank?.assetPath != requestedAssetPath) {
            loadEngineBankAsync(requestedAssetPath)
        }
    }

    private fun loadEngineBankAsync(path: String) {
        val ctx = context ?: return
        loadedBanksCache[path]?.let { cached ->
            activeEngineBank = cached
            return
        }
        loaderExecutor.execute {
            val cached = loadedBanksCache[path]
            if (cached != null) {
                if (requestedAssetPath == path) activeEngineBank = cached
                return@execute
            }
            try {
                val raw = ctx.assets.open(path).use { it.readBytes() }
                val parsed = VxvsSoundBank.parse(raw) ?: return@execute
                val decodedSegments = HashMap<Int, ShortArray>(parsed.segments.size)
                for ((segId, seg) in parsed.segments) {
                    val pcm = OggVorbisDecoder.decodeOggBytes(seg.oggBytes, makeLoopSeamless = true)
                    if (pcm != null && pcm.isNotEmpty()) {
                        decodedSegments[segId] = pcm
                    }
                }
                val onLoaded = parsed.onLoadBands.mapNotNull { b ->
                    decodedSegments[b.segId]?.let { LoadedBand(b, it) }
                }
                val offLoaded = parsed.offLoadBands.mapNotNull { b ->
                    decodedSegments[b.segId]?.let { LoadedBand(b, it) }
                }.ifEmpty { onLoaded }

                if (onLoaded.isNotEmpty()) {
                    val bank = LoadedEngineBank(
                        assetPath = path,
                        minRpm = parsed.minRpm,
                        maxRpm = parsed.maxRpm,
                        onBands = onLoaded,
                        offBands = offLoaded
                    )
                    loadedBanksCache[path] = bank
                    if (requestedAssetPath == path) {
                        activeEngineBank = bank
                    }
                }
            } catch (_: Throwable) {
                // Keep harmonic synth fallback if asset missing
            }
        }
    }

    fun start() {
        if (running) return
        ensureAssetsLoading()
        running = true
        audioThread = thread(start = true, isDaemon = true, name = "ApexEngineAudio") {
            val sampleRate = OggVorbisDecoder.TARGET_SAMPLE_RATE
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
                var smoothSpeed = 0f
                var noiseSeed = 2463534242L.toInt()
                var lpNoise = 0f

                val maxBands = 16
                val onPhases = DoubleArray(maxBands)
                val offPhases = DoubleArray(maxBands)
                val onWeights = FloatArray(maxBands)
                val offWeights = FloatArray(maxBands)
                var lastBankRef: LoadedEngineBank? = null

                var tireBurnoutPhase = 0.0
                var tireBrakePhase = 0.0
                var tireRollPhase = 0.0
                var sirenPhase = 0.0

                val oneShots = Array(6) { OneShotSlot() }
                fun spawnOneShot(pcm: ShortArray?, gain: Float, rate: Double = 1.0) {
                    if (pcm == null || pcm.isEmpty() || gain <= 0.01f) return
                    var targetSlot = oneShots.firstOrNull { !it.active } ?: oneShots[0]
                    for (s in oneShots) {
                        if (!s.active) {
                            targetSlot = s
                            break
                        }
                    }
                    targetSlot.active = true
                    targetSlot.pcm = pcm
                    targetSlot.pos = 0.0
                    targetSlot.rate = rate
                    targetSlot.gain = gain
                }

                while (running) {
                    if (isMuted) {
                        pendingCollisionGain = 0f
                        pendingLandingGain = 0f
                        pendingPropGain = 0f
                        pendingTurboGain = 0f
                        pendingStartGain = 0f
                        chunk.fill(0)
                        track.write(chunk, 0, chunk.size)
                        Thread.sleep(25)
                        continue
                    }

                    smoothRpm += (targetRpm - smoothRpm) * 0.18f
                    smoothThrottle += (targetThrottle - smoothThrottle) * 0.18f
                    smoothSlip += (targetSlip - smoothSlip) * 0.20f
                    smoothSpeed += (targetSpeedKmh - smoothSpeed) * 0.16f

                    val sfx = sfxBank
                    if (sfx != null) {
                        val colG = pendingCollisionGain
                        if (colG > 0.01f) {
                            pendingCollisionGain = 0f
                            val clip = when {
                                colG > 0.65f -> sfx.impactBig ?: sfx.impactMed
                                colG > 0.34f -> sfx.impactMed ?: sfx.impactLight
                                else -> sfx.impactLight ?: sfx.impactMed
                            }
                            spawnOneShot(clip, 0.55f + colG * 0.45f, 0.94 + (colG * 0.12))
                        }
                        val landG = pendingLandingGain
                        if (landG > 0.01f) {
                            pendingLandingGain = 0f
                            spawnOneShot(sfx.landThud, 0.45f + landG * 0.50f, 0.96)
                        }
                        val propG = pendingPropGain
                        if (propG > 0.01f) {
                            pendingPropGain = 0f
                            spawnOneShot(sfx.hitBarrel, propG, 0.96 + (noiseSeed and 7) * 0.015)
                        }
                        val turboG = pendingTurboGain
                        if (turboG > 0.01f) {
                            pendingTurboGain = 0f
                            spawnOneShot(sfx.turboHiss, turboG, 1.0)
                        }
                        val startG = pendingStartGain
                        if (startG > 0.01f) {
                            pendingStartGain = 0f
                            spawnOneShot(sfx.engineStart, startG, 1.0)
                        }
                    }

                    val bank = activeEngineBank
                    if (bank !== lastBankRef) {
                        onPhases.fill(0.0)
                        offPhases.fill(0.0)
                        lastBankRef = bank
                    }

                    val preset = targetPreset
                    val bankOnCount = bank?.onBands?.size?.coerceAtMost(maxBands) ?: 0
                    val bankOffCount = bank?.offBands?.size?.coerceAtMost(maxBands) ?: 0
                    val engineAmp = 0.56f + smoothThrottle * 0.34f + (smoothRpm / 8500f) * 0.14f
                    val onMix = (0.14f + smoothThrottle * 0.86f).coerceIn(0f, 1f)
                    val offMix = 1f - onMix

                    var scaledRpm = smoothRpm
                    if (bank != null) {
                        scaledRpm = (smoothRpm * preset.audioRpmScale).coerceIn(bank.minRpm, bank.maxRpm)
                        computeBandWeights(bank.onBands, bankOnCount, scaledRpm, onWeights)
                        computeBandWeights(bank.offBands, bankOffCount, scaledRpm, offWeights)
                    }

                    val wetness = targetWetness
                    val isAir = targetAirborne
                    val showTireSfx = !isAir && smoothSlip > 0.16f
                    val burnGain = if (showTireSfx) ((smoothSlip - 0.16f) * 0.72f).coerceIn(0f, 0.72f) else 0f
                    val brakeMix = if (targetBraking) 0.65f else 0.15f
                    val tireRate = (0.86 + smoothSlip * 0.24 - wetness * 0.12).coerceIn(0.68, 1.20)
                    val rollGain = if (!isAir && smoothSpeed > 22f) {
                        ((smoothSpeed - 22f) / 160f).coerceIn(0f, 0.30f) * (1f + wetness * 0.28f)
                    } else 0f
                    val rollRate = (0.72 + (smoothSpeed / 220f) * 0.68).coerceIn(0.65, 1.55)
                    val sirenActive = isSirenEnabled && sfx?.copSiren != null

                    for (i in chunk.indices) {
                        var mixSample = 0f

                        // 1. Multi-band real engine bank (or instant synth fallback during first ~50ms)
                        if (bank != null && bankOnCount > 0) {
                            var onVal = 0f
                            for (bIdx in 0 until bankOnCount) {
                                val w = onWeights[bIdx]
                                val lb = bank.onBands[bIdx]
                                val pitchStep = (scaledRpm / lb.band.nativeRpm).toDouble().coerceIn(0.45, 2.0)
                                val ph = onPhases[bIdx]
                                if (w > 0.004f) {
                                    onVal += sampleLoopLinear(lb.pcm, ph) * w
                                }
                                var nextPh = ph + pitchStep
                                val lenD = lb.pcm.size.toDouble()
                                if (nextPh >= lenD) nextPh -= lenD
                                onPhases[bIdx] = nextPh
                            }

                            var offVal = 0f
                            for (bIdx in 0 until bankOffCount) {
                                val w = offWeights[bIdx]
                                val lb = bank.offBands[bIdx]
                                val pitchStep = (scaledRpm / lb.band.nativeRpm).toDouble().coerceIn(0.45, 2.0)
                                val ph = offPhases[bIdx]
                                if (w > 0.004f) {
                                    offVal += sampleLoopLinear(lb.pcm, ph) * w
                                }
                                var nextPh = ph + pitchStep
                                val lenD = lb.pcm.size.toDouble()
                                if (nextPh >= lenD) nextPh -= lenD
                                offPhases[bIdx] = nextPh
                            }

                            mixSample += (onVal * onMix + offVal * offMix) * engineAmp
                        } else {
                            val baseFreq = (smoothRpm / 60.0) * 1.65
                            val amp = 0.14f + smoothThrottle * 0.18f + (smoothRpm / 8200f) * 0.08f
                            phase1 += 2.0 * PI * baseFreq / sampleRate
                            phase2 += 2.0 * PI * (baseFreq * 2.0) / sampleRate
                            phase3 += 2.0 * PI * (baseFreq * 3.0) / sampleRate
                            if (phase1 > 2.0 * PI) phase1 -= 2.0 * PI
                            if (phase2 > 2.0 * PI) phase2 -= 2.0 * PI
                            if (phase3 > 2.0 * PI) phase3 -= 2.0 * PI
                            mixSample += (
                                sin(phase1) * 0.55 +
                                    sin(phase2) * (0.30 + smoothThrottle * 0.18) +
                                    sin(phase3) * (0.12 + smoothThrottle * 0.14)
                                ).toFloat() * amp
                        }

                        // 2. Real road rolling & tire screech loops
                        if (sfx != null) {
                            if (rollGain > 0.005f && sfx.tireRoll != null) {
                                mixSample += sampleLoopLinear(sfx.tireRoll, tireRollPhase) * rollGain
                                tireRollPhase += rollRate
                                if (tireRollPhase >= sfx.tireRoll.size) tireRollPhase -= sfx.tireRoll.size
                            }
                            if (burnGain > 0.01f) {
                                val burnPcm = sfx.tireBurnout
                                val brkPcm = sfx.tireBrake
                                var screechS = 0f
                                if (burnPcm != null) {
                                    screechS += sampleLoopLinear(burnPcm, tireBurnoutPhase) * (1f - brakeMix * 0.5f)
                                    tireBurnoutPhase += tireRate
                                    if (tireBurnoutPhase >= burnPcm.size) tireBurnoutPhase -= burnPcm.size
                                }
                                if (brkPcm != null && brakeMix > 0.1f) {
                                    screechS += sampleLoopLinear(brkPcm, tireBrakePhase) * brakeMix
                                    tireBrakePhase += tireRate * 0.96
                                    if (tireBrakePhase >= brkPcm.size) tireBrakePhase -= brkPcm.size
                                }
                                mixSample += screechS * burnGain
                            } else if (sfx.tireBurnout == null && smoothSlip > 0.2f) {
                                noiseSeed = noiseSeed xor (noiseSeed shl 13)
                                noiseSeed = noiseSeed xor (noiseSeed ushr 17)
                                noiseSeed = noiseSeed xor (noiseSeed shl 5)
                                val rawNoise = (noiseSeed and 0xFFFF) / 32768f - 1f
                                lpNoise += (rawNoise - lpNoise) * 0.25f
                                mixSample += (rawNoise - lpNoise) * (smoothSlip - 0.15f) * 0.12f
                            }

                            if (sirenActive) {
                                val sPcm = sfx.copSiren!!
                                mixSample += sampleLoopLinear(sPcm, sirenPhase) * 0.36f
                                sirenPhase += 1.0
                                if (sirenPhase >= sPcm.size) sirenPhase -= sPcm.size
                            }
                        }

                        // 3. One-shot impacts, landings, barrel hits, turbo blowoff, starter
                        for (slot in oneShots) {
                            if (slot.active) {
                                val p = slot.pcm
                                val idx = slot.pos.toInt()
                                if (p == null || idx >= p.size - 1) {
                                    slot.active = false
                                } else {
                                    val frac = (slot.pos - idx).toFloat()
                                    val s0 = p[idx] / 32768f
                                    val s1 = p[idx + 1] / 32768f
                                    mixSample += (s0 + (s1 - s0) * frac) * slot.gain
                                    slot.pos += slot.rate
                                }
                            }
                        }

                        // Soft saturating limiter prevents clipping even under simultaneous crash + screech + redline
                        val limited = mixSample / (1f + abs(mixSample) * 0.28f)
                        chunk[i] = (limited * 28500f).toInt().coerceIn(-32767, 32767).toShort()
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

    private fun computeBandWeights(
        bands: List<LoadedBand>,
        count: Int,
        rpm: Float,
        outWeights: FloatArray
    ) {
        var sum = 0f
        for (i in 0 until count) {
            var w = bands[i].band.weightAt(rpm)
            if (i == 0 && rpm <= bands[i].band.fadeInFullRpm) {
                w = 1f
            } else if (i == count - 1 && rpm >= bands[i].band.fadeOutStartRpm) {
                w = 1f
            }
            outWeights[i] = w
            sum += w
        }
        if (sum > 0.0001f) {
            val inv = 1f / sum
            for (i in 0 until count) {
                outWeights[i] *= inv
            }
        } else if (count > 0) {
            // Fallback nearest native RPM band
            var bestIdx = 0
            var bestDiff = Float.MAX_VALUE
            for (i in 0 until count) {
                val d = abs(bands[i].band.nativeRpm - rpm)
                if (d < bestDiff) {
                    bestDiff = d
                    bestIdx = i
                }
                outWeights[i] = 0f
            }
            outWeights[bestIdx] = 1f
        }
    }

    private fun sampleLoopLinear(pcm: ShortArray, phase: Double): Float {
        val len = pcm.size
        val idx0 = phase.toInt().coerceIn(0, len - 1)
        val idx1 = if (idx0 + 1 < len) idx0 + 1 else 0
        val frac = (phase - idx0).toFloat()
        val s0 = pcm[idx0] / 32768f
        val s1 = pcm[idx1] / 32768f
        return s0 + (s1 - s0) * frac
    }
}
