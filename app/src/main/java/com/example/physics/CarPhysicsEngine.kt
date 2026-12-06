package com.example.physics

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

class SkidMarkSegment {
    var active = false
    var x1 = 0f
    var z1 = 0f
    var x2 = 0f
    var z2 = 0f
    var y = 0.017f
    var nx = 0f
    var nz = 0f
    var alpha = 0f
    var age = 0f
}

class SmokeParticle {
    var active = false
    var x = 0f
    var y = 0f
    var z = 0f
    var vx = 0f
    var vy = 0f
    var vz = 0f
    var size = 0.35f
    var alpha = 0f
    var age = 0f
    var maxAge = 0.9f
    var isWaterSpray = false
    var isDirtDust = false
}

class CarPhysicsEngine {

    // Car physical dimensions (updated dynamically per active car preset and wheel adjust)
    private val mass = 1230f
    private val inertiaZ = 1880f
    private var lf = 1.290f
    private var lr = 1.289f
    private var wheelTrackHalf = 0.79f
    private var wheelRadius = 0.322f
    private val cgHeight = 0.42f
    private val dragCoeff = 0.33f
    private val rollingResistance = 11.5f
    private val gravity = 14.5f

    private val gearRatios = floatArrayOf(-3.15f, 0f, 3.55f, 2.28f, 1.58f, 1.18f, 0.92f, 0.74f)
    private val finalDrive = 3.70f
    private val idleRpm = 950f
    private val redlineRpm = 8500f

    // Primary world pose
    var x: Float = 0f
        private set
    var y: Float = 0f
        private set
    var z: Float = 0f
        private set
    var yaw: Float = 0f
        private set

    // Body-space & vertical velocities
    var vLong: Float = 0f
        private set
    var vLat: Float = 0f
        private set
    var vy: Float = 0f
        private set
    var omega: Float = 0f
        private set
    var isAirborne: Boolean = false
        private set

    // Visual & mechanical state
    var steerAngleRad: Float = 0f
        private set
    var wheelSpinRad: Float = 0f
        private set
    var pitchRad: Float = 0f
        private set
    var rollRad: Float = 0f
        private set
    var rpm: Float = idleRpm
        private set
    var gearIndex: Int = 2
        private set
    var isBrakingLight: Boolean = false
        private set
    var isReverseLight: Boolean = false
        private set

    // Telemetry metrics
    var gLong: Float = 0f
        private set
    var gLat: Float = 0f
        private set
    var driftAngleDeg: Float = 0f
        private set
    var rearSlipIntensity: Float = 0f
        private set
    var topSpeedKmh: Float = 0f
        private set
    var conesHit: Int = 0
        private set
    var distanceMeters: Float = 0f
        private set

    private var pitchVel = 0f
    private var rollVel = 0f
    private var shiftTimer = 0f
    private var reverseHoldTimer = 0f
    private var reverseEngaged = false
    private var handbrakeBlend = 0f
    private var accumulator = 0f
    var groundHeightUnderCar: Float = 0f
        private set
    private var prevSlopeGroundH = 0f
    private var rampSlopePitch = 0f
    private var rampSlopeRoll = 0f

    // Pre-allocated surface sample state (zero-alloc per 120Hz substep)
    private var sampleOutY = 0f
    private var sampleOutSlopeY = 0f
    private var sampleOutIsOnRoad = false
    private var sampleOutIsPaved = true
    private var sampleOutOnBridge = false
    private var sampleOutBridgeLatOffset = 0f
    private var sampleOutBridgeHalfW = 0f
    private var sampleOutBridgeRightX = 0f
    private var sampleOutBridgeRightZ = 0f

    // Track current drive surface at car center
    var isOnRoadUnderCar: Boolean = true
        private set
    var isPavedRoadUnderCar: Boolean = true
        private set

    private var hasPrevWheelPos = false
    private var prevRlX = 0f
    private var prevRlZ = 0f
    private var prevRrX = 0f
    private var prevRrZ = 0f
    private var smokeSpawnAccum = 0f
    private var rngSeed = 1337

    val world = ProvingGroundWorld()

    @Volatile
    var worldMode: WorldMode = WorldMode.PROVING_GROUND
        private set

    @Volatile
    var customWorld: CustomWorldData = CustomWorldData()
        private set

    @Volatile
    private var lastCustomWorldVersion: Int = -1

    @Volatile
    private var customBarriers: List<SolidBarrier> = emptyList()

    private class RoadPhysicsCache(
        val minX: Float,
        val maxX: Float,
        val minZ: Float,
        val maxZ: Float,
        val cumDist: FloatArray,
        val totalLen: Float,
        val startGroundY: Float,
        val endGroundY: Float
    )

    @Volatile
    private var customRoadCaches: List<RoadPhysicsCache> = emptyList()

    @Volatile
    var activeWeather: WeatherDisaster = WeatherDisaster.CLEAR
        private set

    @Volatile
    private var pendingCollisionImpact: Float = 0f

    @Volatile
    private var pendingLandingImpact: Float = 0f

    @Volatile
    private var pendingPropHit: Boolean = false

    fun setWeatherState(weather: WeatherDisaster) {
        activeWeather = weather
    }

    fun consumePendingCollisionImpact(): Float {
        val v = pendingCollisionImpact
        pendingCollisionImpact = 0f
        return v
    }

    fun consumePendingLandingImpact(): Float {
        val v = pendingLandingImpact
        pendingLandingImpact = 0f
        return v
    }

    fun consumePendingPropHit(): Boolean {
        val v = pendingPropHit
        pendingPropHit = false
        return v
    }

    val activeRamps: List<TestRamp>
        get() = if (worldMode == WorldMode.CUSTOM_WORLD) emptyList() else world.ramps

    val activeBarriers: List<SolidBarrier>
        get() = if (worldMode == WorldMode.CUSTOM_WORLD) customBarriers else world.barriers

    val activeProps: List<DynamicProp>
        get() = if (worldMode == WorldMode.CUSTOM_WORLD) emptyList() else world.props

    fun setWorldState(mode: WorldMode, data: CustomWorldData) {
        if (worldMode == mode && customWorld === data && lastCustomWorldVersion == data.version) return
        worldMode = mode
        customWorld = data
        lastCustomWorldVersion = data.version
        customBarriers = data.toBarriers()
        customRoadCaches = data.roads.map { road ->
            if (road.points.size < 2) {
                RoadPhysicsCache(0f, 0f, 0f, 0f, FloatArray(0), 0f, 0f, 0f)
            } else {
                var minX = Float.POSITIVE_INFINITY
                var maxX = Float.NEGATIVE_INFINITY
                var minZ = Float.POSITIVE_INFINITY
                var maxZ = Float.NEGATIVE_INFINITY
                for (p in road.points) {
                    if (p.x < minX) minX = p.x
                    if (p.x > maxX) maxX = p.x
                    if (p.z < minZ) minZ = p.z
                    if (p.z > maxZ) maxZ = p.z
                }
                val pad = road.width * 0.5f + 0.55f
                val cum = RoadSurfaceSampler.computeCumulativeDistances(road.points)
                val totalLen = cum.lastOrNull() ?: 0f
                val sGY = data.terrain.sampleHeight(road.points.first().x, road.points.first().z)
                val eGY = data.terrain.sampleHeight(road.points.last().x, road.points.last().z)
                RoadPhysicsCache(minX - pad, maxX + pad, minZ - pad, maxZ + pad, cum, totalLen, sGY, eGY)
            }
        }
    }

    val skidMarks = Array(320) { SkidMarkSegment() }
    private var skidHead = 0

    val smokeParticles = Array(110) { SmokeParticle() }
    private var smokeHead = 0

    fun applyGeometry(frontZ: Float, rearZ: Float, trackHalf: Float, radius: Float) {
        lf = abs(frontZ).coerceIn(0.85f, 1.85f)
        lr = abs(rearZ).coerceIn(0.85f, 1.85f)
        wheelTrackHalf = trackHalf.coerceIn(0.55f, 1.15f)
        wheelRadius = radius.coerceIn(0.24f, 0.48f)
    }

    fun summonCarTo(targetX: Float, targetZ: Float, targetYaw: Float) {
        val deckH = sampleSurfaceHeight(targetX, targetZ, maxStepUpY = null)
        x = targetX
        y = deckH
        z = targetZ
        yaw = targetYaw
        vLong = 0f
        vLat = 0f
        vy = 0f
        omega = 0f
        isAirborne = false
        groundHeightUnderCar = deckH
        prevSlopeGroundH = sampleOutSlopeY
        rampSlopePitch = 0f
        rampSlopeRoll = 0f
        isOnRoadUnderCar = sampleOutIsOnRoad
        isPavedRoadUnderCar = sampleOutIsPaved
        steerAngleRad = 0f
        pitchRad = 0f
        rollRad = 0f
        pitchVel = 0f
        rollVel = 0f
        rpm = idleRpm
        gearIndex = 2
        shiftTimer = 0f
        reverseHoldTimer = 0f
        reverseEngaged = false
        handbrakeBlend = 0f
        gLong = 0f
        gLat = 0f
        driftAngleDeg = 0f
        rearSlipIntensity = 0f
        hasPrevWheelPos = false
    }

    fun resetCar(spawnX: Float = 0f, spawnZ: Float = 0f, spawnYaw: Float = 0f) {
        val deckH = sampleSurfaceHeight(spawnX, spawnZ, maxStepUpY = null)
        x = spawnX
        y = deckH
        z = spawnZ
        yaw = spawnYaw
        vLong = 0f
        vLat = 0f
        vy = 0f
        omega = 0f
        isAirborne = false
        groundHeightUnderCar = deckH
        prevSlopeGroundH = sampleOutSlopeY
        rampSlopePitch = 0f
        rampSlopeRoll = 0f
        isOnRoadUnderCar = sampleOutIsOnRoad
        isPavedRoadUnderCar = sampleOutIsPaved
        steerAngleRad = 0f
        wheelSpinRad = 0f
        pitchRad = 0f
        rollRad = 0f
        pitchVel = 0f
        rollVel = 0f
        rpm = idleRpm
        gearIndex = 2
        shiftTimer = 0f
        reverseHoldTimer = 0f
        reverseEngaged = false
        handbrakeBlend = 0f
        gLong = 0f
        gLat = 0f
        driftAngleDeg = 0f
        rearSlipIntensity = 0f
        conesHit = 0
        hasPrevWheelPos = false
        for (s in skidMarks) s.active = false
        for (p in smokeParticles) p.active = false
        pendingCollisionImpact = 0f
        pendingLandingImpact = 0f
        pendingPropHit = false
        world.resetAll()
    }

    fun step(
        rawDt: Float,
        inputs: ControlInputs,
        driveMode: DriveMode,
        tuning: TuningParams
    ) {
        val dt = rawDt.coerceIn(0f, 0.05f)
        accumulator += dt
        val fixedDt = 1f / 120f
        while (accumulator >= fixedDt) {
            substep(fixedDt, inputs, driveMode, tuning)
            accumulator -= fixedDt
        }
        if (worldMode == WorldMode.PROVING_GROUND) {
            world.stepProps(dt)
        }
        updateEffects(dt)
    }

    private fun substep(
        dt: Float,
        inputs: ControlInputs,
        driveMode: DriveMode,
        tuning: TuningParams
    ) {
        val speed = sqrt(vLong * vLong + vLat * vLat)
        val speedKmh = speed * 3.6f
        if (speedKmh > topSpeedKmh) topSpeedKmh = speedKmh

        // 1. Speed-sensitive steering rack + wider drift lock for clean counter-steering
        val driftLockBonus = (abs(driftAngleDeg) / 35f).coerceIn(0f, 1f) * 0.22f
        val maxSteerLow = 0.64f
        val maxSteerHigh = when (driveMode) {
            DriveMode.TRACK -> 0.28f
            DriveMode.DRIFT -> 0.48f
            DriveMode.PRO -> 0.36f
        } + driftLockBonus
        val speedFactor = (speed / 44f).coerceIn(0f, 1f)
        val maxSteer = maxSteerLow + (maxSteerHigh - maxSteerLow) * (speedFactor * speedFactor * (3f - 2f * speedFactor))

        var targetSteer = -inputs.steer * maxSteer * tuning.steeringSensitivity.coerceIn(0.6f, 1.5f)
        targetSteer = targetSteer.coerceIn(-0.74f, 0.74f)

        val rackRate = if (abs(targetSteer) > abs(steerAngleRad)) 10.5f else 13.5f
        steerAngleRad += (targetSteer - steerAngleRad) * min(1f, rackRate * dt)

        // 2. Brake / Reverse State Machine + Progressive Handbrake Blend
        val throttle = inputs.throttle.coerceIn(0f, 1f)
        val brake = inputs.brake.coerceIn(0f, 1f)
        val handbrake = inputs.handbrake

        val hbRate = if (handbrake) 13.0f else 4.8f
        val hbTarget = if (handbrake) 1f else 0f
        handbrakeBlend += (hbTarget - handbrakeBlend) * min(1f, hbRate * dt)

        if (throttle > 0.05f) {
            reverseEngaged = false
            reverseHoldTimer = 0f
            if (gearIndex == 0) gearIndex = 2
        } else if (brake > 0.1f) {
            if (vLong <= 0.7f && vLong >= -0.8f) {
                reverseHoldTimer += dt
                if (reverseHoldTimer > 0.12f) {
                    reverseEngaged = true
                    gearIndex = 0
                }
            } else if (vLong < -0.5f) {
                reverseEngaged = true
                gearIndex = 0
            }
        } else {
            reverseHoldTimer = 0f
            if (reverseEngaged && abs(vLong) < 0.4f) {
                reverseEngaged = false
                gearIndex = 2
            }
        }

        isReverseLight = reverseEngaged && brake > 0.05f
        isBrakingLight = (!reverseEngaged && brake > 0.05f) || handbrake

        // 3. Engine RPM & 6-Speed Naturally Aspirated V12 curve
        if (shiftTimer > 0f) shiftTimer = max(0f, shiftTimer - dt)

        val activeRatio = gearRatios[gearIndex]
        val wheelOmega = vLong / wheelRadius
        val coupledRpm = abs(wheelOmega * activeRatio * finalDrive) * (60f / (2f * PI.toFloat()))

        val launchSlipBoost = if (abs(vLong) < 13f && throttle > 0.2f && !reverseEngaged) {
            throttle * 2800f * (1f - (abs(vLong) / 13f))
        } else 0f
        val airborneRev = if (isAirborne && throttle > 0.1f) throttle * 5000f else 0f
        val driftRevBoost = if ((handbrakeBlend > 0.15f || abs(driftAngleDeg) > 14f) && throttle > 0.2f) {
            throttle * 1850f
        } else 0f

        val targetRpm = if (shiftTimer > 0f) {
            max(idleRpm, coupledRpm * 0.87f)
        } else {
            max(idleRpm + throttle * 800f, coupledRpm + launchSlipBoost + driftRevBoost + airborneRev)
                .coerceIn(idleRpm, redlineRpm)
        }
        rpm += (targetRpm - rpm) * min(1f, 16f * dt)

        if (!reverseEngaged && !isAirborne && shiftTimer <= 0f) {
            if (gearIndex in 2..6 && rpm > 7950f && vLong > 8f) {
                gearIndex++
                shiftTimer = 0.075f
            } else if (gearIndex in 3..7 && rpm < 3400f) {
                gearIndex--
                shiftTimer = 0.065f
            }
        }

        val normRpm = ((rpm - idleRpm) / (redlineRpm - idleRpm)).coerceIn(0f, 1f)
        val baseTorque = (345f + 245f * sin(normRpm * PI.toFloat() * 0.84f)) *
            tuning.powerMultiplier * tuning.carPreset.powerScale
        val limiterCut = if (rpm > redlineRpm - 180f) 0.30f else 1f
        val shiftCut = if (shiftTimer > 0f) 0.22f else 1f

        var driveForce = 0f
        var brakeForce = 0f

        val cw = customWorld
        val offRoadSurface = (worldMode == WorldMode.CUSTOM_WORLD && !isOnRoadUnderCar && !cw.terrain.isFlat) ||
            (worldMode == WorldMode.CUSTOM_WORLD && isOnRoadUnderCar && !isPavedRoadUnderCar)
        val climbingBoost = if (!isAirborne && !reverseEngaged && throttle > 0.1f && rampSlopePitch > 0.04f) {
            1.0f + min(0.85f, sin(rampSlopePitch) * 2.25f)
        } else 1.0f

        if (!isAirborne) {
            if (reverseEngaged) {
                val revThrottle = brake
                if (vLong > -18f) {
                    driveForce = revThrottle * baseTorque * gearRatios[0] * finalDrive * 0.78f / wheelRadius
                }
                if (throttle > 0.05f) brakeForce = throttle * 10200f
            } else {
                driveForce = throttle * baseTorque * climbingBoost * activeRatio * finalDrive * limiterCut * shiftCut / wheelRadius
                if (brake > 0.05f) brakeForce = brake * 12400f
            }
        }

        // 4. Weight transfer & normal axle loads
        val totalWeight = mass * 9.81f
        val wheelbase = lf + lr
        val prevAccelLong = gLong * 9.81f
        val weightShift = (cgHeight / wheelbase) * mass * prevAccelLong
        val loadFront = (totalWeight * (lr / wheelbase) - weightShift).coerceIn(totalWeight * 0.24f, totalWeight * 0.76f)
        val loadRear = (totalWeight - loadFront).coerceIn(totalWeight * 0.24f, totalWeight * 0.76f)

        // 5. Refined Pacejka-like Tire Model (peaked curve + smooth drift plateau)
        val gripScale = if (isAirborne) 0.0f else 1.0f
        val modeGripFront = when (driveMode) {
            DriveMode.TRACK -> 1.24f
            DriveMode.DRIFT -> 1.18f
            DriveMode.PRO -> 1.08f
        } * tuning.gripMultiplier * tuning.carPreset.gripScale

        val modeGripRear = when (driveMode) {
            DriveMode.TRACK -> 1.26f
            DriveMode.DRIFT -> 0.90f
            DriveMode.PRO -> 1.02f
        } * tuning.gripMultiplier * tuning.carPreset.gripScale

        // Progressive handbrake rear grip drop (0.45 min instead of snap-spin 0.22)
        val handbrakeRearGrip = 1.0f - 0.54f * handbrakeBlend

        val vxSafe = max(abs(vLong), 2.8f) * if (vLong >= 0f) 1f else -1f
        val signFwd = if (vLong >= -0.2f) 1f else -1f

        val vLatFront = vLat - omega * lf
        val vLatRear = vLat + omega * lr

        val alphaFront = atan2(vLatFront, abs(vxSafe)) + steerAngleRad * signFwd
        val alphaRear = atan2(vLatRear, abs(vxSafe))

        // Counter-steer authority: front axle holds crisp bite when angled opposite to velocity
        val isCounterSteering = (vLat * steerAngleRad > 0f) && abs(vLat) > 1.5f
        val frontBiteBoost = if (isCounterSteering) 1.14f else 1.0f

        val weather = activeWeather
        val speedHydroplaneLoss = if (weather.roadWetness > 0.25f) {
            1.0f - ((speed - 14f).coerceIn(0f, 36f) / 36f) * 0.14f * weather.roadWetness
        } else 1.0f
        val weatherGrip = weather.tireGripScale * speedHydroplaneLoss

        val terrainGripScale = if (offRoadSurface) 0.80f else 1.0f
        val muFront = 1.38f * modeGripFront * frontBiteBoost * weatherGrip * terrainGripScale
        val muRear = 1.34f * modeGripRear * handbrakeRearGrip * weatherGrip * terrainGripScale

        val wetStiffnessScale = if (weather.roadWetness > 0.2f) 1.0f - 0.18f * weather.roadWetness else 1.0f
        val stiffnessFront = (if (driveMode == DriveMode.DRIFT) 10.6f else 9.8f) * wetStiffnessScale
        val stiffnessRear = (if (driveMode == DriveMode.DRIFT) 8.2f else 9.4f) * wetStiffnessScale

        val latForceFront = -loadFront * muFront * pacejkaTireCurve(alphaFront, stiffnessFront) * gripScale
        val latForceRear = -loadRear * muRear * pacejkaTireCurve(alphaRear, stiffnessRear) * gripScale

        // Smooth traction circle coupling under heavy throttle (allows controllable power slides without washing out)
        val throttleCoupling = if (!reverseEngaged && throttle > 0.55f && speed > 4.5f) {
            val powerSlip = ((throttle - 0.55f) / 0.45f).coerceIn(0f, 1f)
            when (driveMode) {
                DriveMode.TRACK -> 1.0f - 0.06f * powerSlip
                DriveMode.DRIFT -> 1.0f - 0.24f * powerSlip
                DriveMode.PRO -> 1.0f - 0.16f * powerSlip
            }
        } else 1.0f
        val effectiveLatRear = latForceRear * throttleCoupling

        // 6. Longitudinal forces (gentle handbrake momentum preservation + slope gravity + off-road drag)
        val maxRearDriveTraction = loadRear * muRear * (1.35f + 0.20f * handbrakeBlend)
        val clampedDrive = driveForce.coerceIn(-maxRearDriveTraction, maxRearDriveTraction)

        val wetRollingBonus = if (!isAirborne && weather.roadWetness > 0.2f) 1.0f + 0.55f * weather.roadWetness else 1.0f
        val offRoadRollBonus = if (!isAirborne && offRoadSurface) 1.65f else 1.0f
        val dragForce = -dragCoeff * vLong * abs(vLong) -
            (if (isAirborne) 1.4f else rollingResistance * wetRollingBonus * offRoadRollBonus) * vLong
        val handbrakeDrag = if (!isAirborne && abs(vLong) > 0.2f) -sign(vLong) * 1450f * handbrakeBlend else 0f
        val serviceBrake = if (abs(vLong) > 0.15f && !isAirborne) -sign(vLong) * brakeForce else 0f
        val slopeGravityForce = if (!isAirborne && abs(rampSlopePitch) > 0.01f) {
            -mass * 9.81f * sin(rampSlopePitch) * (if (climbingBoost > 1.05f) 0.58f else 0.92f)
        } else 0f

        // Reduced steer scrub during active drift so slides carry speed naturally around corners
        val steerScrubFactor = if (driveMode == DriveMode.DRIFT || handbrakeBlend > 0.2f) 0.18f else 0.32f
        val fLongTotal = clampedDrive + serviceBrake + handbrakeDrag + dragForce + slopeGravityForce -
            abs(latForceFront * sin(steerAngleRad)) * steerScrubFactor * sign(vLong)

        val fLatTotal = latForceFront * cos(steerAngleRad) + effectiveLatRear

        var yawTorque = -latForceFront * cos(steerAngleRad) * lf + effectiveLatRear * lr

        // Natural yaw damping + drift equilibrium stabilizer (prevents endless snap-spins)
        val baseYawDamp = when (driveMode) {
            DriveMode.TRACK -> 460f
            DriveMode.DRIFT -> 340f
            DriveMode.PRO -> 185f
        } * (if (isAirborne) 0.15f else 1f)
        yawTorque -= omega * baseYawDamp * (1f + speed * 0.032f)

        if (!isAirborne && driveMode != DriveMode.PRO && speed > 5f) {
            val slipRatio = (abs(alphaRear) / 0.35f).coerceIn(0f, 1f)
            if (slipRatio > 0.25f) {
                val assistStrength = if (driveMode == DriveMode.DRIFT) 1250f else 850f
                // Target angular velocity aligned with steering + natural slide decay
                val targetOmega = steerAngleRad * (speed / (wheelbase * 1.15f)).coerceAtMost(2.2f)
                yawTorque += (targetOmega - omega) * assistStrength * slipRatio
            }
        }

        // 7. Integrate velocities
        val aLong = fLongTotal / mass
        val aLat = fLatTotal / mass
        val alphaYaw = yawTorque / inertiaZ

        vLong += (aLong - omega * vLat) * dt
        vLat += (aLat + omega * vLong) * dt
        omega += alphaYaw * dt

        if (!isAirborne && abs(vLong) < 0.25f && abs(vLat) < 0.25f && throttle < 0.05f && ((brake > 0.1f && !reverseEngaged) || handbrake)) {
            vLong *= 0.85f
            vLat *= 0.85f
            omega *= 0.8f
        }
        if (!isAirborne && speed < 0.05f && throttle < 0.02f && !reverseEngaged) {
            vLong = 0f
            vLat = 0f
            omega = 0f
        }

        // 8. Integrate world pose & 3D Ramps / Collisions
        yaw += omega * dt
        val fwdX = -sin(yaw)
        val fwdZ = -cos(yaw)
        val rightX = cos(yaw)
        val rightZ = -sin(yaw)

        val worldVx = vLong * fwdX + vLat * rightX
        val worldVz = vLong * fwdZ + vLat * rightZ

        x += worldVx * dt
        z += worldVz * dt
        distanceMeters += sqrt(worldVx * worldVx + worldVz * worldVz) * dt

        val frontAxleX = x + fwdX * lf
        val frontAxleZ = z + fwdZ * lf
        val rearAxleX = x - fwdX * lr
        val rearAxleZ = z - fwdZ * lr

        val stepCapY = y + 2.35f
        val centerH = sampleSurfaceHeight(x, z, maxStepUpY = stepCapY)
        val centerSlopeH = sampleOutSlopeY
        isOnRoadUnderCar = sampleOutIsOnRoad
        isPavedRoadUnderCar = sampleOutIsPaved
        val onElevatedBridge = sampleOutOnBridge
        val brLatOff = sampleOutBridgeLatOffset
        val brHalfW = sampleOutBridgeHalfW
        val brRx = sampleOutBridgeRightX
        val brRz = sampleOutBridgeRightZ

        // Bridge lateral parapet rail containment when elevated above ground/lower road
        if (onElevatedBridge && brHalfW > 1.4f) {
            val safeHalf = (brHalfW - 1.12f).coerceAtLeast(0.8f)
            if (abs(brLatOff) > safeHalf) {
                val excess = abs(brLatOff) - safeHalf
                val pushSign = if (brLatOff > 0f) -1f else 1f
                x += brRx * pushSign * excess
                z += brRz * pushSign * excess
                val outVx = worldVx * brRx * (-pushSign) + worldVz * brRz * (-pushSign)
                if (outVx > 0f) {
                    val adjVx = worldVx - outVx * 1.15f * brRx * (-pushSign)
                    val adjVz = worldVz - outVx * 1.15f * brRz * (-pushSign)
                    vLong = (adjVx * fwdX + adjVz * fwdZ) * 0.90f
                    vLat = (adjVx * rightX + adjVz * rightZ) * 0.72f
                    omega *= 0.68f
                    if (outVx > 2.2f) {
                        val mag = (outVx / 18f).coerceIn(0.2f, 0.85f)
                        if (mag > pendingCollisionImpact) pendingCollisionImpact = mag
                    }
                }
            }
        }

        // 4-wheel corner terrain/road sampling for true uphill pitch & cambered side-slope roll
        val flH = sampleSurfaceHeight(x + fwdX * lf - rightX * wheelTrackHalf, z + fwdZ * lf - rightZ * wheelTrackHalf, maxStepUpY = stepCapY)
        val flSlopeH = sampleOutSlopeY
        val frH = sampleSurfaceHeight(x + fwdX * lf + rightX * wheelTrackHalf, z + fwdZ * lf + rightZ * wheelTrackHalf, maxStepUpY = stepCapY)
        val frSlopeH = sampleOutSlopeY
        val rlH = sampleSurfaceHeight(x - fwdX * lr - rightX * wheelTrackHalf, z - fwdZ * lr - rightZ * wheelTrackHalf, maxStepUpY = stepCapY)
        val rlSlopeH = sampleOutSlopeY
        val rrH = sampleSurfaceHeight(x - fwdX * lr + rightX * wheelTrackHalf, z - fwdZ * lr + rightZ * wheelTrackHalf, maxStepUpY = stepCapY)
        val rrSlopeH = sampleOutSlopeY

        val frontSlopeH = 0.5f * (flSlopeH + frSlopeH)
        val rearSlopeH = 0.5f * (rlSlopeH + rrSlopeH)
        val leftSlopeH = 0.5f * (flSlopeH + rlSlopeH)
        val rightSlopeH = 0.5f * (frSlopeH + rrSlopeH)
        val avg4H = 0.25f * (flH + frH + rlH + rrH)
        val avg4SlopeH = 0.25f * (flSlopeH + frSlopeH + rlSlopeH + rrSlopeH)

        groundHeightUnderCar = max(centerH, avg4H)
        val slopeGroundH = max(centerSlopeH, avg4SlopeH)
        val slopeDelta = slopeGroundH - prevSlopeGroundH
        prevSlopeGroundH = slopeGroundH

        val targetRampPitch = atan2((frontSlopeH - rearSlopeH).toDouble(), (lf + lr).toDouble()).toFloat()
        val targetRampRoll = atan2((rightSlopeH - leftSlopeH).toDouble(), (2f * wheelTrackHalf).toDouble()).toFloat()
        rampSlopePitch += (targetRampPitch - rampSlopePitch) * min(1f, 18f * dt)
        rampSlopeRoll += (targetRampRoll - rampSlopeRoll) * min(1f, 18f * dt)

        vy -= gravity * dt
        y += vy * dt

        if (y <= groundHeightUnderCar) {
            val landingImpact = -vy
            y = groundHeightUnderCar
            vy = if (slopeDelta > 0.001f && vLong > 0.8f && (targetRampPitch > 0.02f || slopeDelta > 0.025f)) {
                (slopeDelta / dt).coerceIn(0f, 9.5f)
            } else {
                0f
            }
            if (isAirborne && landingImpact > 2.4f) {
                pitchVel -= landingImpact * 0.14f
                vy = max(vy, landingImpact * 0.12f)
                if (landingImpact > pendingLandingImpact) pendingLandingImpact = landingImpact
            }
            isAirborne = false
        } else {
            isAirborne = (y - groundHeightUnderCar) > 0.22f
        }

        resolveBarrierCollisions(fwdX, fwdZ, rightX, rightZ)
        resolvePropCollisions(worldVx, worldVz)

        // 9. Wheel spin & suspension springs
        if (!isAirborne) {
            wheelSpinRad += (vLong / wheelRadius) * dt
        } else {
            wheelSpinRad += (throttle * 42f) * dt
        }
        if (wheelSpinRad > 2f * PI.toFloat()) wheelSpinRad -= 2f * PI.toFloat()
        if (wheelSpinRad < -2f * PI.toFloat()) wheelSpinRad += 2f * PI.toFloat()

        gLong = (aLong / 9.81f).coerceIn(-2.5f, 2.5f)
        gLat = (aLat / 9.81f).coerceIn(-2.5f, 2.5f)

        val stiff = tuning.suspensionStiffness.coerceIn(0.7f, 1.5f)
        val aeroPitch = if (isAirborne) (vy * 0.025f).coerceIn(-0.22f, 0.25f) else rampSlopePitch
        val offRoadVibPitch = if (!isAirborne && offRoadSurface && speed > 4f) {
            sin(x * 1.9f + z * 2.1f) * 0.012f * (speed / 25f).coerceAtMost(1f)
        } else 0f
        val targetPitch = ((gLong * 0.028f / stiff) + aeroPitch + offRoadVibPitch).coerceIn(-0.62f, 0.62f)
        val targetRoll = ((gLat * 0.048f / stiff) + rampSlopeRoll).coerceIn(-0.46f, 0.46f)

        val kSpring = 120f * stiff
        val cDamp = 15.5f
        pitchVel += ((targetPitch - pitchRad) * kSpring - pitchVel * cDamp) * dt
        rollVel += ((targetRoll - rollRad) * kSpring - rollVel * cDamp) * dt
        pitchRad += pitchVel * dt
        rollRad += rollVel * dt

        driftAngleDeg = if (speed > 2.5f && !isAirborne) {
            Math.toDegrees(atan2(vLat.toDouble(), max(abs(vLong), 0.5f).toDouble())).toFloat()
        } else 0f

        val slipMag = (abs(alphaRear) * 1.75f + (if (handbrakeBlend > 0.25f && speed > 4f) 0.65f * handbrakeBlend else 0f)).coerceIn(0f, 1.35f)
        rearSlipIntensity = if (!isAirborne && speed > 3.2f && (abs(driftAngleDeg) > 8.5f || (handbrakeBlend > 0.25f && speed > 4f) || (throttle > 0.85f && speed < 14f && driveMode != DriveMode.TRACK))) {
            slipMag.coerceIn(0.24f, 1f)
        } else {
            0f
        }
    }

    fun sampleSurfaceHeight(wx: Float, wz: Float, maxStepUpY: Float? = null): Float {
        if (worldMode == WorldMode.CUSTOM_WORLD) {
            sampleCustomSurface(wx, wz, maxStepUpY)
            return sampleOutY
        }
        var bestH = 0f
        for (ramp in activeRamps) {
            val h = ramp.sampleHeight(wx, wz)
            if (h > bestH && (maxStepUpY == null || h <= maxStepUpY)) {
                bestH = h
            }
        }
        sampleOutY = bestH
        sampleOutSlopeY = bestH
        sampleOutIsOnRoad = true
        sampleOutIsPaved = true
        sampleOutOnBridge = false
        return bestH
    }

    private fun sampleCustomSurface(wx: Float, wz: Float, maxStepUpY: Float?) {
        val cw = customWorld
        val terrainY = cw.terrain.sampleHeight(wx, wz)
        var bestH = terrainY
        var bestSlopeH = terrainY
        var foundRoad = false
        var pavedRoad = false
        var onBridge = false
        var brLatOff = 0f
        var brHalfW = 0f
        var brRx = 0f
        var brRz = 0f

        for (inter in cw.intersections) {
            val dx = wx - inter.x
            val dz = wz - inter.z
            val r = inter.trimRadius + 0.25f
            if (dx * dx + dz * dz <= r * r) {
                val deckY = terrainY + 0.045f
                if (maxStepUpY == null || deckY <= maxStepUpY) {
                    if (!foundRoad || deckY > bestH) {
                        bestH = deckY
                        bestSlopeH = terrainY
                        foundRoad = true
                        pavedRoad = !inter.isUnpaved
                    }
                }
            }
        }

        val caches = customRoadCaches
        for (ri in cw.roads.indices) {
            val cache = if (ri < caches.size) caches[ri] else null
            if (cache != null) {
                if (wx < cache.minX || wx > cache.maxX || wz < cache.minZ || wz > cache.maxZ) continue
            }
            val road = cw.roads[ri]
            val pts = road.points
            if (pts.size < 2) continue
            val halfW = road.width * 0.5f + 0.15f
            val hwSq = halfW * halfW

            var bestDistSq = Float.POSITIVE_INFINITY
            var bestSegIdx = -1
            var bestT = 0f
            var bestSegLen = 1f
            var bestCx = wx
            var bestCz = wz
            var bestAbx = 0f
            var bestAbz = 0f

            for (i in 0 until pts.lastIndex) {
                val a = pts[i]; val b = pts[i + 1]
                val abx = b.x - a.x; val abz = b.z - a.z
                val lenSq = abx * abx + abz * abz
                if (lenSq < 1e-5f) continue
                val t = (((wx - a.x) * abx + (wz - a.z) * abz) / lenSq).coerceIn(0f, 1f)
                val cx = a.x + abx * t
                val cz = a.z + abz * t
                val ddx = wx - cx
                val ddz = wz - cz
                val dSq = ddx * ddx + ddz * ddz
                if (dSq <= hwSq && dSq < bestDistSq) {
                    bestDistSq = dSq
                    bestSegIdx = i
                    bestT = t
                    bestSegLen = sqrt(lenSq)
                    bestCx = cx
                    bestCz = cz
                    bestAbx = abx
                    bestAbz = abz
                }
            }

            if (bestSegIdx >= 0) {
                val deckY = if (road.isBridge && cache != null && cache.cumDist.size == pts.size) {
                    val distAlong = cache.cumDist[bestSegIdx] + bestT * bestSegLen
                    RoadSurfaceSampler.sampleRoadCenterY(
                        road = road,
                        terrain = cw.terrain,
                        wx = bestCx,
                        wz = bestCz,
                        distAlong = distAlong,
                        totalLen = cache.totalLen,
                        startGroundY = cache.startGroundY,
                        endGroundY = cache.endGroundY
                    )
                } else {
                    terrainY + 0.045f
                }

                if (maxStepUpY == null || deckY <= maxStepUpY) {
                    if (!foundRoad || deckY >= bestH) {
                        bestH = deckY
                        bestSlopeH = if (road.isBridge) max(terrainY, deckY - 0.045f) else terrainY
                        foundRoad = true
                        pavedRoad = road.roadType != RoadType.MUD
                        val clearanceAboveGround = deckY - terrainY
                        if (road.isBridge && clearanceAboveGround > 1.35f) {
                            onBridge = true
                            val rx = -bestAbz / bestSegLen
                            val rz = bestAbx / bestSegLen
                            brRx = rx
                            brRz = rz
                            brHalfW = road.width * 0.5f
                            brLatOff = (wx - bestCx) * rx + (wz - bestCz) * rz
                        } else {
                            onBridge = false
                        }
                    }
                }
            }
        }

        sampleOutY = bestH
        sampleOutSlopeY = bestSlopeH
        sampleOutIsOnRoad = foundRoad
        sampleOutIsPaved = pavedRoad
        sampleOutOnBridge = onBridge
        sampleOutBridgeLatOffset = brLatOff
        sampleOutBridgeHalfW = brHalfW
        sampleOutBridgeRightX = brRx
        sampleOutBridgeRightZ = brRz
    }

    /**
     * Simplified Pacejka Magic Formula:
     * Peaks cleanly around ~10–12 deg slip and settles smoothly onto an ~84% slide plateau
     * instead of clipping sharply or spinning out uncontrollably.
     */
    private fun pacejkaTireCurve(alphaRad: Float, stiffness: Float): Float {
        return sin(1.48f * atan(stiffness * alphaRad))
    }

    private fun resolveBarrierCollisions(fwdX: Float, fwdZ: Float, rightX: Float, rightZ: Float) {
        val carRadius = 1.12f
        val cw = customWorld
        val isCustom = worldMode == WorldMode.CUSTOM_WORLD && !cw.terrain.isFlat
        for (b in activeBarriers) {
            val baseY = if (isCustom) cw.terrain.sampleHeight(b.x, b.z) else 0f
            if (y > baseY + b.height + 0.15f || y + 1.4f < baseY) continue
            val dx = x - b.x
            val dz = z - b.z
            val cosB = cos(b.yawRad)
            val sinB = sin(b.yawRad)
            val lx = dx * cosB - dz * sinB
            val lz = dx * sinB + dz * cosB

            val clampedX = lx.coerceIn(-b.halfW, b.halfW)
            val clampedZ = lz.coerceIn(-b.halfL, b.halfL)
            val diffX = lx - clampedX
            val diffZ = lz - clampedZ
            val distSq = diffX * diffX + diffZ * diffZ

            if (distSq < carRadius * carRadius) {
                val dist = sqrt(distSq).coerceAtLeast(0.001f)
                val pen = carRadius - dist
                val localNx = diffX / dist
                val localNz = diffZ / dist

                val worldNx = localNx * cosB + localNz * sinB
                val worldNz = -localNx * sinB + localNz * cosB

                x += worldNx * pen
                z += worldNz * pen

                val worldVx = vLong * fwdX + vLat * rightX
                val worldVz = vLong * fwdZ + vLat * rightZ
                val vn = worldVx * worldNx + worldVz * worldNz
                if (vn < 0f) {
                    val bounce = 1.25f
                    val newVx = (worldVx - bounce * vn * worldNx) * 0.82f
                    val newVz = (worldVz - bounce * vn * worldNz) * 0.82f
                    vLong = newVx * fwdX + newVz * fwdZ
                    vLat = newVx * rightX + newVz * rightZ
                    omega *= 0.65f
                    if (vn < -1.5f) {
                        val mag = (-vn / 18f).coerceIn(0.2f, 1.0f)
                        if (mag > pendingCollisionImpact) pendingCollisionImpact = mag
                    }
                }
            }
        }
    }

    private fun resolvePropCollisions(worldVx: Float, worldVz: Float) {
        val carHitRadius = 1.18f
        val carSpeed = sqrt(worldVx * worldVx + worldVz * worldVz)
        for (p in activeProps) {
            if (y > p.height + 0.4f) continue
            val dx = p.x - x
            val dz = p.z - z
            val minDist = carHitRadius + p.radius
            val distSq = dx * dx + dz * dz
            if (distSq < minDist * minDist) {
                val dist = sqrt(distSq).coerceAtLeast(0.01f)
                val nx = dx / dist
                val nz = dz / dist
                val overlap = minDist - dist

                p.x += nx * (overlap + 0.1f)
                p.z += nz * (overlap + 0.1f)
                val launchSpeed = max(carSpeed * 1.18f, 4.5f)
                p.vx = nx * launchSpeed + worldVx * 0.45f
                p.vz = nz * launchSpeed + worldVz * 0.45f
                p.vy = (2.2f + carSpeed * 0.24f).coerceAtMost(9.5f)
                p.tiltAxisX = -nz
                p.tiltAxisZ = nx

                if (!p.hitCounted) {
                    p.hitCounted = true
                    conesHit++
                    pendingPropHit = true
                }

                val scrub = if (p.type == PropType.BARREL) 0.93f else 0.985f
                vLong *= scrub
            }
        }
    }

    private fun sign(v: Float): Float = when {
        v > 0.0001f -> 1f
        v < -0.0001f -> -1f
        else -> 0f
    }

    private fun updateEffects(dt: Float) {
        for (s in skidMarks) {
            if (s.active) {
                s.age += dt
                if (s.age > 8.5f) s.active = false
            }
        }

        for (p in smokeParticles) {
            if (p.active) {
                p.age += dt
                if (p.age >= p.maxAge) {
                    p.active = false
                } else {
                    p.x += p.vx * dt
                    p.y += p.vy * dt
                    p.z += p.vz * dt
                    p.vx *= (1f - 2.1f * dt)
                    p.vz *= (1f - 2.1f * dt)
                    p.size += 1.72f * dt
                }
            }
        }

        val fwdX = -sin(yaw)
        val fwdZ = -cos(yaw)
        val rightX = cos(yaw)
        val rightZ = -sin(yaw)

        val rlX = x - fwdX * lr - rightX * wheelTrackHalf
        val rlZ = z - fwdZ * lr - rightZ * wheelTrackHalf
        val rrX = x - fwdX * lr + rightX * wheelTrackHalf
        val rrZ = z - fwdZ * lr + rightZ * wheelTrackHalf

        val carSpeed = sqrt(vLong * vLong + vLat * vLat)
        val offRoadDust = (worldMode == WorldMode.CUSTOM_WORLD && (!isOnRoadUnderCar && !customWorld.terrain.isFlat || isOnRoadUnderCar && !isPavedRoadUnderCar))

        if (rearSlipIntensity > 0.22f && !isAirborne && y < groundHeightUnderCar + 0.08f) {
            if (hasPrevWheelPos) {
                val dx = rlX - prevRlX
                val dz = rlZ - prevRlZ
                val dist = sqrt(dx * dx + dz * dz)
                if (dist > 0.18f && dist < 3.0f) {
                    val nx = -dz / dist
                    val nz = dx / dist
                    addSkidSegment(prevRlX, prevRlZ, rlX, rlZ, groundHeightUnderCar + 0.018f, nx, nz, rearSlipIntensity * 0.72f)
                    addSkidSegment(prevRrX, prevRrZ, rrX, rrZ, groundHeightUnderCar + 0.018f, nx, nz, rearSlipIntensity * 0.72f)
                    prevRlX = rlX; prevRlZ = rlZ
                    prevRrX = rrX; prevRrZ = rrZ
                }
            } else {
                prevRlX = rlX; prevRlZ = rlZ
                prevRrX = rrX; prevRrZ = rrZ
                hasPrevWheelPos = true
            }

            smokeSpawnAccum += dt * (18f + 26f * rearSlipIntensity)
            while (smokeSpawnAccum >= 1f) {
                smokeSpawnAccum -= 1f
                spawnSmoke(rlX, rlZ, isWaterSpray = activeWeather.roadWetness > 0.45f, isDirtDust = offRoadDust)
                spawnSmoke(rrX, rrZ, isWaterSpray = activeWeather.roadWetness > 0.45f, isDirtDust = offRoadDust)
            }
        } else {
            hasPrevWheelPos = false
            val wet = activeWeather.roadWetness
            if (wet > 0.25f && carSpeed > 6.5f && !isAirborne && y < groundHeightUnderCar + 0.08f) {
                val sprayRate = dt * (8f + (carSpeed - 6.5f) * 0.85f * wet)
                smokeSpawnAccum += sprayRate
                while (smokeSpawnAccum >= 1f) {
                    smokeSpawnAccum -= 1f
                    spawnWaterSpray(rlX, rlZ, fwdX, fwdZ, carSpeed, wet)
                    spawnWaterSpray(rrX, rrZ, fwdX, fwdZ, carSpeed, wet)
                }
            } else if (offRoadDust && carSpeed > 5.2f && !isAirborne && y < groundHeightUnderCar + 0.08f) {
                val dustRate = dt * (6f + (carSpeed - 5.2f) * 0.75f)
                smokeSpawnAccum += dustRate
                while (smokeSpawnAccum >= 1f) {
                    smokeSpawnAccum -= 1f
                    spawnSmoke(rlX, rlZ, isWaterSpray = false, isDirtDust = true)
                    spawnSmoke(rrX, rrZ, isWaterSpray = false, isDirtDust = true)
                }
            } else {
                smokeSpawnAccum = 0f
            }
        }
    }

    private fun addSkidSegment(
        x1: Float, z1: Float, x2: Float, z2: Float,
        yPos: Float,
        nx: Float, nz: Float, alpha: Float
    ) {
        val seg = skidMarks[skidHead]
        skidHead = (skidHead + 1) % skidMarks.size
        seg.active = true
        seg.x1 = x1
        seg.z1 = z1
        seg.x2 = x2
        seg.z2 = z2
        seg.y = yPos
        seg.nx = nx
        seg.nz = nz
        seg.alpha = alpha.coerceIn(0.15f, 0.80f)
        seg.age = 0f
    }

    private fun spawnSmoke(wx: Float, wz: Float, isWaterSpray: Boolean = false, isDirtDust: Boolean = false) {
        val p = smokeParticles[smokeHead]
        smokeHead = (smokeHead + 1) % smokeParticles.size
        p.active = true
        p.isWaterSpray = isWaterSpray
        p.isDirtDust = isDirtDust && !isWaterSpray
        p.x = wx + (nextRand() - 0.5f) * 0.28f
        p.y = groundHeightUnderCar + 0.14f + nextRand() * 0.12f
        p.z = wz + (nextRand() - 0.5f) * 0.28f
        p.vx = (nextRand() - 0.5f) * 1.15f
        p.vy = 0.58f + nextRand() * 0.68f
        p.vz = (nextRand() - 0.5f) * 1.15f
        p.size = 0.42f + nextRand() * 0.28f
        p.alpha = if (isWaterSpray) 0.26f + rearSlipIntensity * 0.18f else 0.34f + rearSlipIntensity * 0.22f
        p.age = 0f
        p.maxAge = if (isWaterSpray) 0.52f + nextRand() * 0.28f else 0.72f + nextRand() * 0.45f
    }

    private fun spawnWaterSpray(
        wx: Float, wz: Float,
        fwdX: Float, fwdZ: Float,
        speed: Float, wetness: Float
    ) {
        val p = smokeParticles[smokeHead]
        smokeHead = (smokeHead + 1) % smokeParticles.size
        p.active = true
        p.isWaterSpray = true
        p.x = wx + (nextRand() - 0.5f) * 0.22f
        p.y = groundHeightUnderCar + 0.10f + nextRand() * 0.10f
        p.z = wz + (nextRand() - 0.5f) * 0.22f
        val kick = (speed * 0.22f).coerceAtMost(4.5f)
        p.vx = -fwdX * kick + (nextRand() - 0.5f) * 1.1f
        p.vy = 0.72f + (speed * 0.045f).coerceAtMost(1.35f) + nextRand() * 0.45f
        p.vz = -fwdZ * kick + (nextRand() - 0.5f) * 1.1f
        p.size = 0.30f + nextRand() * 0.22f
        p.alpha = (0.16f + 0.20f * wetness * (speed / 35f).coerceIn(0.2f, 1f)).coerceIn(0.14f, 0.38f)
        p.age = 0f
        p.maxAge = 0.40f + nextRand() * 0.25f
    }

    fun recordExternalPropHit() {
        conesHit++
    }

    fun applyExplosionImpulse(worldIx: Float, worldIy: Float, worldIz: Float) {
        val fwdX = -sin(yaw)
        val fwdZ = -cos(yaw)
        val rightX = cos(yaw)
        val rightZ = -sin(yaw)
        vLong += worldIx * fwdX + worldIz * fwdZ
        vLat += worldIx * rightX + worldIz * rightZ
        vy += worldIy
        pitchVel += 0.35f
        rollVel += (nextRand() - 0.5f) * 0.55f
    }

    fun spawnExplosionSmoke(wx: Float, wy: Float, wz: Float, count: Int = 8) {
        repeat(count) {
            val p = smokeParticles[smokeHead]
            smokeHead = (smokeHead + 1) % smokeParticles.size
            p.active = true
            p.isWaterSpray = false
            p.x = wx + (nextRand() - 0.5f) * 1.1f
            p.y = wy + 0.3f + nextRand() * 0.65f
            p.z = wz + (nextRand() - 0.5f) * 1.1f
            p.vx = (nextRand() - 0.5f) * 5.2f
            p.vy = 2.2f + nextRand() * 3.8f
            p.vz = (nextRand() - 0.5f) * 5.2f
            p.size = 0.85f + nextRand() * 0.75f
            p.alpha = 0.65f
            p.age = 0f
            p.maxAge = 0.95f + nextRand() * 0.55f
        }
    }

    private fun nextRand(): Float {
        rngSeed = rngSeed * 1664525 + 1013904223
        return ((rngSeed ushr 16) and 0xFFFF) / 65535f
    }
}
