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
    private var rampSlopePitch = 0f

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

    @Volatile
    var glbModelLookup: ((String) -> ParsedGlbModel?)? = null

    private val glbColliders = HashMap<String, GlbSurfaceCollider>()

    val activeRamps: List<TestRamp>
        get() = if (worldMode == WorldMode.CUSTOM_WORLD) emptyList() else world.ramps

    val activeBarriers: List<SolidBarrier>
        get() = if (worldMode == WorldMode.CUSTOM_WORLD) customBarriers else world.barriers

    val activeProps: List<DynamicProp>
        get() = if (worldMode == WorldMode.CUSTOM_WORLD) emptyList() else world.props

    fun registerGlbCollider(modelId: String, model: ParsedGlbModel) {
        synchronized(glbColliders) {
            glbColliders[modelId] = GlbSurfaceCollider.build(model)
        }
    }

    fun setWorldState(mode: WorldMode, data: CustomWorldData) {
        if (worldMode == mode && lastCustomWorldVersion == data.version) return
        worldMode = mode
        customWorld = data
        lastCustomWorldVersion = data.version
        customBarriers = data.toBarriers()
        if (mode == WorldMode.CUSTOM_WORLD && data.customModels.isNotEmpty()) {
            val activeIds = data.customModels.mapTo(HashSet()) { it.modelId }
            synchronized(glbColliders) {
                glbColliders.keys.retainAll(activeIds)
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
        rampSlopePitch = 0f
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
        rampSlopePitch = 0f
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

        if (!isAirborne) {
            if (reverseEngaged) {
                val revThrottle = brake
                if (vLong > -18f) {
                    driveForce = revThrottle * baseTorque * gearRatios[0] * finalDrive * 0.78f / wheelRadius
                }
                if (throttle > 0.05f) brakeForce = throttle * 10200f
            } else {
                driveForce = throttle * baseTorque * activeRatio * finalDrive * limiterCut * shiftCut / wheelRadius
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

        val muFront = 1.38f * modeGripFront * frontBiteBoost
        val muRear = 1.34f * modeGripRear * handbrakeRearGrip

        val stiffnessFront = if (driveMode == DriveMode.DRIFT) 10.6f else 9.8f
        val stiffnessRear = if (driveMode == DriveMode.DRIFT) 8.2f else 9.4f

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

        // 6. Longitudinal forces (gentle handbrake momentum preservation)
        val maxRearDriveTraction = loadRear * muRear * (1.28f + 0.20f * handbrakeBlend)
        val clampedDrive = driveForce.coerceIn(-maxRearDriveTraction, maxRearDriveTraction)

        val dragForce = -dragCoeff * vLong * abs(vLong) - (if (isAirborne) 1.4f else rollingResistance) * vLong
        val handbrakeDrag = if (!isAirborne && abs(vLong) > 0.2f) -sign(vLong) * 1450f * handbrakeBlend else 0f
        val serviceBrake = if (abs(vLong) > 0.15f && !isAirborne) -sign(vLong) * brakeForce else 0f

        // Reduced steer scrub during active drift so slides carry speed naturally around corners
        val steerScrubFactor = if (driveMode == DriveMode.DRIFT || handbrakeBlend > 0.2f) 0.18f else 0.32f
        val fLongTotal = clampedDrive + serviceBrake + handbrakeDrag + dragForce -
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

        val stepCapY = y + 2.25f
        val maxRampH = sampleSurfaceHeight(x, z, maxStepUpY = stepCapY)
        val frontH = sampleSurfaceHeight(frontAxleX, frontAxleZ, maxStepUpY = stepCapY)
        val rearH = sampleSurfaceHeight(rearAxleX, rearAxleZ, maxStepUpY = stepCapY)
        val prevGroundH = groundHeightUnderCar
        groundHeightUnderCar = max(0f, max(maxRampH, (frontH + rearH) * 0.5f))
        val targetRampPitch = atan2((frontH - rearH).toDouble(), (lf + lr).toDouble()).toFloat()
        rampSlopePitch += (targetRampPitch - rampSlopePitch) * min(1f, 18f * dt)

        vy -= gravity * dt
        y += vy * dt

        if (y <= groundHeightUnderCar) {
            val landingImpact = -vy
            y = groundHeightUnderCar
            val groundRiseRate = (groundHeightUnderCar - prevGroundH) / dt
            vy = max(0f, groundRiseRate.coerceAtMost(9.5f))
            if (isAirborne && landingImpact > 2.4f) {
                pitchVel -= landingImpact * 0.14f
                vy = landingImpact * 0.12f
            }
            isAirborne = false
        } else {
            isAirborne = (y - groundHeightUnderCar) > 0.16f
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
        val targetPitch = ((gLong * 0.028f / stiff) + aeroPitch).coerceIn(-0.35f, 0.35f)
        val targetRoll = (gLat * 0.048f / stiff).coerceIn(-0.09f, 0.09f)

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
        var bestH = 0f
        if (worldMode == WorldMode.CUSTOM_WORLD) {
            val roadH = sampleCustomRoadHeight(wx, wz)
            if (roadH > bestH && (maxStepUpY == null || roadH <= maxStepUpY)) {
                bestH = roadH
            }
            val models = customWorld.customModels
            for (m in models) {
                if (m.solidCollision) continue
                val collider = getOrBuildGlbCollider(m.modelId) ?: continue
                val hitY = collider.sampleWorldHeight(wx, wz, m, maxWorldY = maxStepUpY)
                if (hitY != null && hitY > bestH) {
                    bestH = hitY
                }
            }
        } else {
            for (ramp in activeRamps) {
                val h = ramp.sampleHeight(wx, wz)
                if (h > bestH && (maxStepUpY == null || h <= maxStepUpY)) {
                    bestH = h
                }
            }
        }
        return bestH
    }

    private fun getOrBuildGlbCollider(modelId: String): GlbSurfaceCollider? {
        synchronized(glbColliders) {
            glbColliders[modelId]?.let { return it }
        }
        val parsed = glbModelLookup?.invoke(modelId) ?: return null
        val built = GlbSurfaceCollider.build(parsed)
        synchronized(glbColliders) {
            glbColliders[modelId] = built
        }
        return built
    }

    private fun sampleCustomRoadHeight(wx: Float, wz: Float): Float {
        val cw = customWorld
        for (inter in cw.intersections) {
            val dx = wx - inter.x
            val dz = wz - inter.z
            val r = inter.trimRadius + 0.25f
            if (dx * dx + dz * dz <= r * r) return 0.14f
        }
        for (road in cw.roads) {
            val pts = road.points
            if (pts.size < 2) continue
            val halfW = road.width * 0.5f + 0.15f
            val hwSq = halfW * halfW
            for (i in 0 until pts.lastIndex) {
                val a = pts[i]; val b = pts[i + 1]
                val abx = b.x - a.x; val abz = b.z - a.z
                val lenSq = abx * abx + abz * abz
                if (lenSq < 1e-5f) continue
                val t = (((wx - a.x) * abx + (wz - a.z) * abz) / lenSq).coerceIn(0f, 1f)
                val px = a.x + abx * t - wx
                val pz = a.z + abz * t - wz
                if (px * px + pz * pz <= hwSq) return 0.14f
            }
        }
        return 0f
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
        for (b in activeBarriers) {
            if (y > b.height + 0.15f) continue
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
                    p.vx *= (1f - 1.8f * dt)
                    p.vz *= (1f - 1.8f * dt)
                    p.size += 1.55f * dt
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

            smokeSpawnAccum += dt * (15f + 22f * rearSlipIntensity)
            while (smokeSpawnAccum >= 1f) {
                smokeSpawnAccum -= 1f
                spawnSmoke(rlX, rlZ)
                spawnSmoke(rrX, rrZ)
            }
        } else {
            hasPrevWheelPos = false
            smokeSpawnAccum = 0f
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

    private fun spawnSmoke(wx: Float, wz: Float) {
        val p = smokeParticles[smokeHead]
        smokeHead = (smokeHead + 1) % smokeParticles.size
        p.active = true
        p.x = wx + (nextRand() - 0.5f) * 0.24f
        p.y = groundHeightUnderCar + 0.16f + nextRand() * 0.12f
        p.z = wz + (nextRand() - 0.5f) * 0.24f
        p.vx = (nextRand() - 0.5f) * 1.4f
        p.vy = 0.75f + nextRand() * 0.85f
        p.vz = (nextRand() - 0.5f) * 1.4f
        p.size = 0.36f + nextRand() * 0.24f
        p.alpha = 0.30f + rearSlipIntensity * 0.20f
        p.age = 0f
        p.maxAge = 0.65f + nextRand() * 0.4f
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
