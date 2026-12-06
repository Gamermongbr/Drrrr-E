package com.example.physics

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

class BulletTracer {
    var active = false
    var x1 = 0f
    var y1 = 0f
    var z1 = 0f
    var x2 = 0f
    var y2 = 0f
    var z2 = 0f
    var age = 0f
    var maxAge = 0.11f
}

class ActiveGrenade {
    var active = false
    var x = 0f
    var y = 0f
    var z = 0f
    var vx = 0f
    var vy = 0f
    var vz = 0f
    var fuseTimer = 1.35f
}

class BlastFlash {
    var active = false
    var x = 0f
    var y = 0f
    var z = 0f
    var radius = 1f
    var age = 0f
    var maxAge = 0.35f
}

class CharacterPhysicsEngine {

    var x: Float = -1.6f
        private set
    var y: Float = 0f
        private set
    var z: Float = 0f
        private set
    var yaw: Float = 0f
        private set

    var vx: Float = 0f
        private set
    var vz: Float = 0f
        private set
    var vy: Float = 0f
        private set
    var speed: Float = 0f
        private set

    var animState: CharacterAnimState = CharacterAnimState.IDLE
        private set

    var upperBodyAnimState: CharacterAnimState? = null
        private set

    var equippedWeapon: WeaponType = WeaponType.UNARMED
        private set

    var isReloading: Boolean = false
        private set

    var muzzleFlashTimer: Float = 0f
        private set

    var muzzleWorldX: Float = 0f
    var muzzleWorldY: Float = 1.35f
    var muzzleWorldZ: Float = 0f

    val bulletTracers = Array(28) { BulletTracer() }
    private var tracerHead = 0

    val activeGrenades = Array(6) { ActiveGrenade() }
    private var grenadeHead = 0

    val blastFlashes = Array(6) { BlastFlash() }
    private var blastHead = 0

    private val magAmmo = IntArray(WeaponType.entries.size) { idx -> WeaponType.entries[idx].magSize }
    private val reserveAmmo = IntArray(WeaponType.entries.size) { idx -> WeaponType.entries[idx].reserveStart }

    private var wasMoving = false
    private var stopWalkTimer = 0f
    private var jumpTimer = 0f

    private var fireCooldown = 0f
    private var reloadTimer = 0f
    private var wasFireHeld = false
    private var pendingGrenadeTimer = -1f
    private var pendingGrenadeYaw = 0f

    private var upperBodyTimer = 0f
    private var idleBoredTimer = 0f
    private var nextBoredAlternate = false
    private var collisionReactionCooldown = 0f
    private var happyCuePending = false
    private var happyCueDelay = 0f

    private var rngSeed = 7919

    private val walkSpeed = 2.45f
    private val runSpeed = 5.85f
    private val backSpeed = 1.85f
    private val turnRateRad = 2.65f
    private val joySteerRateRad = 8.8f
    private val charRadius = 0.38f

    fun currentMagAmmo(weapon: WeaponType = equippedWeapon): Int = magAmmo[weapon.ordinal]

    fun currentReserveAmmo(weapon: WeaponType = equippedWeapon): Int = reserveAmmo[weapon.ordinal]

    fun resetWeapons() {
        for (w in WeaponType.entries) {
            magAmmo[w.ordinal] = w.magSize
            reserveAmmo[w.ordinal] = w.reserveStart
        }
        isReloading = false
        reloadTimer = 0f
        fireCooldown = 0f
        muzzleFlashTimer = 0f
        pendingGrenadeTimer = -1f
        for (t in bulletTracers) t.active = false
        for (g in activeGrenades) g.active = false
        for (b in blastFlashes) b.active = false
    }

    fun triggerRejectedActionGesture() {
        setUpperBodyAction(CharacterAnimState.GESTURE_SHAKE_NO, 1.25f)
    }

    fun spawnOutsideCar(car: CarPhysicsEngine) {
        val rightX = cos(car.yaw)
        val rightZ = -sin(car.yaw)

        // Driver door side (-right), fallback to passenger side (+right) if blocked
        var spawnX = car.x - rightX * 1.52f
        var spawnZ = car.z - rightZ * 1.52f
        if (isPointBlockedByBarrier(car.activeBarriers, spawnX, spawnZ)) {
            spawnX = car.x + rightX * 1.52f
            spawnZ = car.z + rightZ * 1.52f
        }

        x = spawnX
        z = spawnZ
        y = car.sampleSurfaceHeight(x, z, maxStepUpY = car.y + 2.0f)
        yaw = car.yaw
        vx = 0f
        vz = 0f
        vy = 0f
        speed = 0f
        wasMoving = false
        stopWalkTimer = 0f
        jumpTimer = 0f
        isReloading = false
        reloadTimer = 0f
        fireCooldown = 0f
        pendingGrenadeTimer = -1f
        idleBoredTimer = 0f
        happyCuePending = false
        animState = CharacterAnimState.IDLE

        // Organic exit gesture from Gestures Pack Basic (no extra buttons needed)
        val exitSpeed = abs(car.vLong)
        if (exitSpeed > 7.0f) {
            setUpperBodyAction(CharacterAnimState.GESTURE_BEING_COCKY, 2.0f)
        } else {
            setUpperBodyAction(CharacterAnimState.GESTURE_ACKNOWLEDGE, 1.35f)
        }
    }

    fun isNearCar(car: CarPhysicsEngine): Boolean {
        val dx = x - car.x
        val dz = z - car.z
        return dx * dx + dz * dz <= 3.55f * 3.55f
    }

    fun step(rawDt: Float, inputs: CharacterInputs, car: CarPhysicsEngine) {
        val dt = rawDt.coerceIn(0.001f, 0.05f)

        // Weapon change resets reload/cooldowns cleanly
        if (inputs.equippedWeapon != equippedWeapon) {
            equippedWeapon = inputs.equippedWeapon
            isReloading = false
            reloadTimer = 0f
            pendingGrenadeTimer = -1f
            upperBodyAnimState = null
            upperBodyTimer = 0f
            idleBoredTimer = 0f
        }

        // Tick unconditional one-shot timers
        if (jumpTimer > 0f) jumpTimer = max(0f, jumpTimer - dt)
        if (fireCooldown > 0f) fireCooldown = max(0f, fireCooldown - dt)
        if (muzzleFlashTimer > 0f) muzzleFlashTimer = max(0f, muzzleFlashTimer - dt)
        if (collisionReactionCooldown > 0f) collisionReactionCooldown = max(0f, collisionReactionCooldown - dt)

        if (upperBodyTimer > 0f) {
            upperBodyTimer = max(0f, upperBodyTimer - dt)
            if (upperBodyTimer <= 0f) {
                upperBodyAnimState = null
            }
        }

        // Reload timer completion
        if (isReloading) {
            reloadTimer = max(0f, reloadTimer - dt)
            if (reloadTimer <= 0f) {
                finishReload(equippedWeapon)
            }
        } else if (inputs.reloadTrigger) {
            startReload(equippedWeapon)
        }

        val joyMag = sqrt(inputs.joyX * inputs.joyX + inputs.joyY * inputs.joyY).coerceIn(0f, 1f)
        val hasJoystickInput = joyMag > 0.14f
        val hasFirearm = equippedWeapon == WeaponType.PISTOL ||
            equippedWeapon == WeaponType.ASSAULT_RIFLE ||
            equippedWeapon == WeaponType.SHOTGUN
        val isAimStrafing = hasFirearm && inputs.fireHeld

        var joyAngleDiff = 0f
        var joyWantsSprint = false
        var desX = 0f
        var desZ = 0f

        if (hasJoystickInput) {
            val camFwdX = -sin(inputs.cameraYaw)
            val camFwdZ = -cos(inputs.cameraYaw)
            val camRightX = cos(inputs.cameraYaw)
            val camRightZ = -sin(inputs.cameraYaw)
            desX = camFwdX * (-inputs.joyY) + camRightX * inputs.joyX
            desZ = camFwdZ * (-inputs.joyY) + camRightZ * inputs.joyX
            val desLen = sqrt(desX * desX + desZ * desZ).coerceAtLeast(0.001f)
            desX /= desLen
            desZ /= desLen

            val desYaw = atan2(-desX, -desZ)
            joyAngleDiff = normalizeAngle(desYaw - yaw)
            joyWantsSprint = inputs.sprint || joyMag > 0.72f
        }

        // 1. Turning / aim facing
        if (isAimStrafing) {
            // While firing a gun, smoothly lock facing toward camera forward so 8-way rifle strafing works
            val aimDiff = normalizeAngle(inputs.cameraYaw - yaw)
            val maxTurnStep = 12.5f * dt
            yaw += aimDiff.coerceIn(-maxTurnStep, maxTurnStep)
        } else if (hasJoystickInput) {
            val maxTurnStep = joySteerRateRad * dt
            val delta = joyAngleDiff.coerceIn(-maxTurnStep, maxTurnStep)
            yaw += delta
        } else if (abs(inputs.turn) > 0.05f) {
            val activeTurnRate = if (inputs.sprint) turnRateRad * 1.15f else turnRateRad
            yaw -= inputs.turn * activeTurnRate * dt
        }
        yaw = normalizeAngle(yaw)

        // 2. Locomotion velocity
        val fwdX = -sin(yaw)
        val fwdZ = -cos(yaw)
        val rightX = cos(yaw)
        val rightZ = -sin(yaw)

        val moveFwd = inputs.moveForward.coerceIn(-1f, 1f)
        val isMovingInput = hasJoystickInput || abs(moveFwd) > 0.05f
        val targetVx: Float
        val targetVz: Float

        if (isAimStrafing && hasJoystickInput) {
            val strafeSpeed = if (joyWantsSprint) runSpeed * 0.75f else walkSpeed * ((joyMag - 0.14f) / 0.58f).coerceIn(0.4f, 1f)
            targetVx = desX * strafeSpeed
            targetVz = desZ * strafeSpeed
        } else {
            val targetSpeed = when {
                hasJoystickInput -> {
                    if (joyWantsSprint) {
                        val runFactor = if (inputs.sprint) 1f else ((joyMag - 0.14f) / 0.86f).coerceIn(0.65f, 1f)
                        runSpeed * runFactor
                    } else {
                        val walkFactor = ((joyMag - 0.14f) / 0.58f).coerceIn(0.35f, 1f)
                        walkSpeed * walkFactor
                    }
                }
                moveFwd > 0.05f && inputs.sprint -> runSpeed * moveFwd
                moveFwd > 0.05f -> walkSpeed * moveFwd
                moveFwd < -0.05f -> -backSpeed * abs(moveFwd)
                else -> 0f
            }
            targetVx = fwdX * targetSpeed
            targetVz = fwdZ * targetSpeed
        }

        val accel = if (isMovingInput) 12.0f else 9.5f
        vx += (targetVx - vx) * min(1f, accel * dt)
        vz += (targetVz - vz) * min(1f, accel * dt)

        x += vx * dt
        z += vz * dt
        speed = sqrt(vx * vx + vz * vz)

        // 3. Ramps, custom 3D terrains, overbridges, jump & gravity
        val groundH = car.sampleSurfaceHeight(x, z, maxStepUpY = y + 1.85f)
        val isGrounded = y <= groundH + 0.04f && vy <= 0.15f
        if (inputs.jumpTrigger && isGrounded) {
            vy = 6.2f
            jumpTimer = 0.78f
            // Jumping interrupts passive idle gestures
            if (isPassiveIdleGesture(upperBodyAnimState)) {
                upperBodyAnimState = null
                upperBodyTimer = 0f
            }
        }
        vy -= 14.5f * dt
        y += vy * dt
        if (y <= groundH) {
            y = groundH
            vy = 0f
        }

        // Update world muzzle position in front of chest/right shoulder
        muzzleWorldX = x + fwdX * 0.62f + rightX * 0.18f
        muzzleWorldY = y + 1.38f
        muzzleWorldZ = z + fwdZ * 0.62f + rightZ * 0.18f

        // 4. Collisions with barriers, parked Ferrari F50 chassis, and props
        val hitWall = resolveBarrierCollisions(car.activeBarriers, car)
        val hitCar = resolveCarCollision(car)
        resolvePropCollisions(car.activeProps)
        if ((hitWall || hitCar) && speed > 4.0f && collisionReactionCooldown <= 0f) {
            collisionReactionCooldown = 2.4f
            if (hasFirearm) {
                setUpperBodyAction(CharacterAnimState.HIT_REACTION, 0.42f)
            } else {
                setUpperBodyAction(CharacterAnimState.GESTURE_ANGRY, 1.35f)
            }
        }

        // 5. Combat firing & delayed grenade release
        val fireEdge = inputs.fireHeld && !wasFireHeld
        wasFireHeld = inputs.fireHeld
        val wantsShot = when {
            !inputs.fireHeld -> false
            equippedWeapon.isAutomatic -> fireCooldown <= 0f
            else -> fireEdge && fireCooldown <= 0f
        }
        if (wantsShot && !isReloading) {
            handleFireRequest(car, fwdX, fwdZ, rightX, rightZ)
        }

        if (pendingGrenadeTimer >= 0f) {
            pendingGrenadeTimer -= dt
            if (pendingGrenadeTimer <= 0f) {
                pendingGrenadeTimer = -1f
                launchGrenadeProjectile(pendingGrenadeYaw)
            }
        }

        // 6. Update tracers, flying grenades, and blast flashes
        stepCombatProjectiles(dt, car)

        // Cancel passive idle gesture immediately on movement/action
        if (isMovingInput || inputs.fireHeld || abs(inputs.turn) > 0.15f) {
            idleBoredTimer = 0f
            if (isPassiveIdleGesture(upperBodyAnimState)) {
                upperBodyAnimState = null
                upperBodyTimer = 0f
            }
        }

        if (happyCuePending) {
            happyCueDelay -= dt
            if (happyCueDelay <= 0f) {
                happyCuePending = false
                if (!inputs.fireHeld && !isReloading) {
                    setUpperBodyAction(CharacterAnimState.GESTURE_HAPPY, 1.45f)
                }
            }
        }

        // 7. Locomotion animation state machine (Locomotion Pack + Rifle 8-Way Locomotion Pack)
        if (isMovingInput) {
            stopWalkTimer = 0f
            if (speed > 0.35f) wasMoving = true
        } else if (wasMoving) {
            wasMoving = false
            // STOP_WALK clip holds a two-handed rifle; only use it when carrying a rifle/shotgun
            stopWalkTimer = if (equippedWeapon.isTwoHanded) 0.55f else 0f
        } else if (stopWalkTimer > 0f) {
            stopWalkTimer = max(0f, stopWalkTimer - dt)
        }

        val airborneNow = y > groundH + 0.18f || (jumpTimer > 0.05f && vy > 0.5f)
        animState = if (hasFirearm) {
            chooseArmedLocomotionState(
                airborne = airborneNow,
                isMovingInput = isMovingInput,
                joyWantsSprint = joyWantsSprint,
                inputs = inputs,
                fwdX = fwdX, fwdZ = fwdZ,
                rightX = rightX, rightZ = rightZ
            )
        } else {
            chooseUnarmedLocomotionState(
                airborne = airborneNow,
                isMovingInput = isMovingInput,
                joyWantsSprint = joyWantsSprint,
                hasJoystickInput = hasJoystickInput,
                joyAngleDiff = joyAngleDiff,
                inputs = inputs
            )
        }

        // Organic idle gesture when standing peacefully
        if (!hasFirearm && animState == CharacterAnimState.IDLE && upperBodyAnimState == null) {
            idleBoredTimer += dt
            if (idleBoredTimer > 4.5f) {
                idleBoredTimer = 0f
                val gesture = if (nextBoredAlternate) {
                    CharacterAnimState.GESTURE_LOOK_AWAY
                } else {
                    CharacterAnimState.GESTURE_WEIGHT_SHIFT
                }
                nextBoredAlternate = !nextBoredAlternate
                setUpperBodyAction(gesture, 2.2f)
            }
        }
    }

    private fun chooseUnarmedLocomotionState(
        airborne: Boolean,
        isMovingInput: Boolean,
        joyWantsSprint: Boolean,
        hasJoystickInput: Boolean,
        joyAngleDiff: Float,
        inputs: CharacterInputs
    ): CharacterAnimState {
        return when {
            airborne -> CharacterAnimState.JUMP
            (hasJoystickInput && joyWantsSprint && speed > 2.2f) ||
                (isMovingInput && speed > 3.65f) ||
                (inputs.sprint && inputs.moveForward > 0.1f && speed > 1.6f) -> CharacterAnimState.RUN
            hasJoystickInput && abs(joyAngleDiff) > 0.65f && speed < 3.0f ->
                if (joyAngleDiff > 0f) CharacterAnimState.TURN_LEFT else CharacterAnimState.TURN_RIGHT
            speed > 0.35f -> CharacterAnimState.WALK
            inputs.turn < -0.25f -> CharacterAnimState.TURN_LEFT
            inputs.turn > 0.25f -> CharacterAnimState.TURN_RIGHT
            else -> CharacterAnimState.IDLE
        }
    }

    private fun chooseArmedLocomotionState(
        airborne: Boolean,
        isMovingInput: Boolean,
        joyWantsSprint: Boolean,
        inputs: CharacterInputs,
        fwdX: Float, fwdZ: Float,
        rightX: Float, rightZ: Float
    ): CharacterAnimState {
        if (airborne) return CharacterAnimState.JUMP
        if (speed <= 0.35f && !isMovingInput) {
            return if (equippedWeapon.isTwoHanded && stopWalkTimer > 0.02f) {
                CharacterAnimState.STOP_WALK
            } else {
                CharacterAnimState.RIFLE_IDLE
            }
        }

        val spdSafe = speed.coerceAtLeast(0.01f)
        val dotFwd = (vx * fwdX + vz * fwdZ) / spdSafe
        val dotRight = (vx * rightX + vz * rightZ) / spdSafe

        return when {
            dotFwd < -0.45f -> CharacterAnimState.RIFLE_WALK_BWD
            abs(dotRight) > 0.58f -> if (dotRight > 0f) CharacterAnimState.RIFLE_WALK_RIGHT else CharacterAnimState.RIFLE_WALK_LEFT
            equippedWeapon.isTwoHanded && (joyWantsSprint || inputs.sprint) && speed > 4.4f -> CharacterAnimState.RIFLE_SPRINT_FWD
            speed > 2.6f -> CharacterAnimState.RIFLE_RUN_FWD
            speed > 0.35f -> CharacterAnimState.RIFLE_WALK_FWD
            else -> CharacterAnimState.RIFLE_IDLE
        }
    }

    private fun handleFireRequest(
        car: CarPhysicsEngine,
        fwdX: Float,
        fwdZ: Float,
        rightX: Float,
        rightZ: Float
    ) {
        val weapon = equippedWeapon
        if (weapon == WeaponType.UNARMED) {
            fireCooldown = weapon.fireCooldownSec
            setUpperBodyAction(CharacterAnimState.GESTURE_ANGRY, 0.55f)
            for (p in car.activeProps) {
                val dx = p.x - x
                val dz = p.z - z
                if (dx * dx + dz * dz < 2.2f * 2.2f) {
                    val d = sqrt(dx * dx + dz * dz).coerceAtLeast(0.1f)
                    p.vx = (dx / d) * weapon.propImpulse
                    p.vz = (dz / d) * weapon.propImpulse
                    p.vy = 2.0f
                    p.tiltAxisX = -(dz / d)
                    p.tiltAxisZ = (dx / d)
                    if (!p.hitCounted) {
                        p.hitCounted = true
                        car.recordExternalPropHit()
                    }
                }
            }
            return
        }

        val wIdx = weapon.ordinal
        if (magAmmo[wIdx] <= 0) {
            if (reserveAmmo[wIdx] > 0) {
                startReload(weapon)
            } else {
                fireCooldown = 0.5f
                setUpperBodyAction(CharacterAnimState.GESTURE_SHAKE_NO, 1.25f)
            }
            return
        }

        if (weapon == WeaponType.GRENADE) {
            magAmmo[wIdx] = (magAmmo[wIdx] - 1).coerceAtLeast(0)
            fireCooldown = weapon.fireCooldownSec
            pendingGrenadeTimer = 0.42f
            pendingGrenadeYaw = yaw
            setUpperBodyAction(CharacterAnimState.TOSS_GRENADE, 1.15f)
            // Pull next grenade from belt if any left
            if (magAmmo[wIdx] == 0 && reserveAmmo[wIdx] > 0) {
                isReloading = true
                reloadTimer = weapon.reloadDurationSec
            }
            return
        }

        // Firearm shot (Pistol / Carbine Rifle / Combat Shotgun)
        magAmmo[wIdx] = (magAmmo[wIdx] - 1).coerceAtLeast(0)
        fireCooldown = weapon.fireCooldownSec
        muzzleFlashTimer = 0.085f
        setUpperBodyAction(CharacterAnimState.RIFLE_FIRE, 0.26f)

        val originX = muzzleWorldX
        val originY = muzzleWorldY
        val originZ = muzzleWorldZ

        var scoredHit = false
        for (pellet in 0 until weapon.pellets) {
            val yawOffset = (nextRand() - 0.5f) * 2f * weapon.spreadRad
            val pitchOffset = (nextRand() - 0.5f) * 1.4f * weapon.spreadRad
            val shotYaw = yaw + yawOffset
            val dirX = -sin(shotYaw)
            val dirY = -0.025f + pitchOffset
            val dirZ = -cos(shotYaw)

            var bestT = 72f
            var hitProp: DynamicProp? = null

            // Check walls / barriers
            val terrain = if (car.worldMode == WorldMode.CUSTOM_WORLD) car.customWorld.terrain else TerrainField.FLAT
            for (b in car.activeBarriers) {
                val baseY = terrain.sampleHeight(b.x, b.z)
                val t = intersectRayBoxXZ(originX, originY, originZ, dirX, dirY, dirZ, b.x, b.z, b.halfW, b.halfL, baseY, b.height)
                if (t > 0f && t < bestT) {
                    bestT = t
                }
            }
            for (b in car.customWorld.buildings) {
                val baseY = terrain.sampleHeight(b.x, b.z)
                val t = intersectRayBoxXZ(originX, originY, originZ, dirX, dirY, dirZ, b.x, b.z, b.width * 0.5f, b.length * 0.5f, baseY, b.height)
                if (t > 0f && t < bestT) {
                    bestT = t
                }
            }

            // Check parked Ferrari F50 chassis
            val carT = intersectRaySphere(originX, originY, originZ, dirX, dirY, dirZ, car.x, car.y + 0.72f, car.z, 1.45f)
            if (carT > 0f && carT < bestT) {
                bestT = carT
                car.spawnExplosionSmoke(originX + dirX * carT, originY + dirY * carT, originZ + dirZ * carT, 1)
            }

            // Check props (cones & barrels)
            for (p in car.activeProps) {
                val pCenterY = p.y + p.height * 0.52f
                val hitR = p.radius + 0.22f
                val t = intersectRaySphere(originX, originY, originZ, dirX, dirY, dirZ, p.x, pCenterY, p.z, hitR)
                if (t > 0f && t < bestT) {
                    bestT = t
                    hitProp = p
                }
            }

            if (hitProp != null) {
                scoredHit = true
                hitProp.vx += dirX * weapon.propImpulse
                hitProp.vz += dirZ * weapon.propImpulse
                hitProp.vy = max(hitProp.vy, 2.8f + nextRand() * 2.4f)
                hitProp.tiltAxisX = -dirZ
                hitProp.tiltAxisZ = dirX
                if (!hitProp.hitCounted) {
                    hitProp.hitCounted = true
                    car.recordExternalPropHit()
                }
            }

            spawnBulletTracer(
                originX, originY, originZ,
                originX + dirX * bestT,
                (originY + dirY * bestT).coerceAtLeast(0.05f),
                originZ + dirZ * bestT
            )
        }

        if (scoredHit) {
            happyCuePending = true
            happyCueDelay = 0.55f
        }

        // Auto-reload when magazine hits 0 and reserve exists
        if (magAmmo[wIdx] == 0 && reserveAmmo[wIdx] > 0) {
            startReload(weapon)
        }
    }

    private fun startReload(weapon: WeaponType) {
        if (weapon == WeaponType.UNARMED) return
        val wIdx = weapon.ordinal
        if (isReloading || magAmmo[wIdx] >= weapon.magSize || reserveAmmo[wIdx] <= 0) return
        isReloading = true
        reloadTimer = weapon.reloadDurationSec
        if (weapon != WeaponType.GRENADE) {
            setUpperBodyAction(CharacterAnimState.RIFLE_RELOAD, weapon.reloadDurationSec)
        }
    }

    private fun finishReload(weapon: WeaponType) {
        isReloading = false
        reloadTimer = 0f
        if (weapon == WeaponType.UNARMED) return
        val wIdx = weapon.ordinal
        val need = weapon.magSize - magAmmo[wIdx]
        val take = min(need, reserveAmmo[wIdx])
        magAmmo[wIdx] += take
        reserveAmmo[wIdx] -= take
    }

    private fun launchGrenadeProjectile(throwYaw: Float) {
        val fwdX = -sin(throwYaw)
        val fwdZ = -cos(throwYaw)
        val rightX = cos(throwYaw)
        val rightZ = -sin(throwYaw)
        val g = activeGrenades[grenadeHead]
        grenadeHead = (grenadeHead + 1) % activeGrenades.size
        g.active = true
        g.x = x + fwdX * 0.55f + rightX * 0.25f
        g.y = y + 1.52f
        g.z = z + fwdZ * 0.55f + rightZ * 0.25f
        g.vx = fwdX * 13.5f + vx * 0.45f
        g.vy = 6.6f
        g.vz = fwdZ * 13.5f + vz * 0.45f
        g.fuseTimer = 1.25f
    }

    private fun stepCombatProjectiles(dt: Float, car: CarPhysicsEngine) {
        for (t in bulletTracers) {
            if (!t.active) continue
            t.age += dt
            if (t.age >= t.maxAge) t.active = false
        }

        for (b in blastFlashes) {
            if (!b.active) continue
            b.age += dt
            if (b.age >= b.maxAge) b.active = false
        }

        for (g in activeGrenades) {
            if (!g.active) continue
            g.fuseTimer -= dt
            g.vy -= 14.5f * dt
            g.x += g.vx * dt
            g.y += g.vy * dt
            g.z += g.vz * dt

            val ground = car.sampleSurfaceHeight(g.x, g.z, maxStepUpY = g.y + 1.5f) + 0.08f
            if (g.y <= ground) {
                g.y = ground
                if (g.vy < -1.0f) {
                    g.vy = -g.vy * 0.42f
                } else {
                    g.vy = 0f
                }
                g.vx *= (1f - 3.6f * dt).coerceAtLeast(0f)
                g.vz *= (1f - 3.6f * dt).coerceAtLeast(0f)
            }

            if (g.fuseTimer <= 0f) {
                detonateGrenade(g, car)
            }
        }
    }

    private fun detonateGrenade(g: ActiveGrenade, car: CarPhysicsEngine) {
        g.active = false
        val flash = blastFlashes[blastHead]
        blastHead = (blastHead + 1) % blastFlashes.size
        flash.active = true
        flash.x = g.x
        flash.y = g.y + 0.35f
        flash.z = g.z
        flash.radius = 4.6f
        flash.age = 0f
        flash.maxAge = 0.34f

        car.spawnExplosionSmoke(g.x, g.y, g.z, 12)

        val blastRadius = 11.5f
        var hitAny = false
        for (p in car.activeProps) {
            val dx = p.x - g.x
            val dz = p.z - g.z
            val dSq = dx * dx + dz * dz
            if (dSq < blastRadius * blastRadius) {
                val dist = sqrt(dSq).coerceAtLeast(0.4f)
                val falloff = (1f - dist / blastRadius).coerceIn(0.15f, 1f)
                val nx = dx / dist
                val nz = dz / dist
                p.vx += nx * 22f * falloff
                p.vz += nz * 22f * falloff
                p.vy += 8.5f * falloff
                p.tiltAxisX = -nz
                p.tiltAxisZ = nx
                hitAny = true
                if (!p.hitCounted) {
                    p.hitCounted = true
                    car.recordExternalPropHit()
                }
            }
        }

        // Shockwave nudge on the Ferrari F50 if parked near the blast
        val cdx = car.x - g.x
        val cdz = car.z - g.z
        val cDistSq = cdx * cdx + cdz * cdz
        if (cDistSq < 10f * 10f) {
            val cDist = sqrt(cDistSq).coerceAtLeast(1.0f)
            val falloff = (1f - cDist / 10f).coerceIn(0.1f, 1f)
            car.applyExplosionImpulse(
                worldIx = (cdx / cDist) * 10.5f * falloff,
                worldIy = 3.2f * falloff,
                worldIz = (cdz / cDist) * 10.5f * falloff
            )
            hitAny = true
        }

        val tdx = x - g.x
        val tdz = z - g.z
        val tDistSq = tdx * tdx + tdz * tdz
        if (tDistSq < 4.2f * 4.2f) {
            val flinch = if (equippedWeapon == WeaponType.PISTOL || equippedWeapon == WeaponType.ASSAULT_RIFLE || equippedWeapon == WeaponType.SHOTGUN) {
                CharacterAnimState.HIT_REACTION
            } else {
                CharacterAnimState.GESTURE_ANGRY
            }
            setUpperBodyAction(flinch, 0.55f)
        } else if (hitAny) {
            setUpperBodyAction(CharacterAnimState.GESTURE_HAPPY, 1.55f)
        }
    }

    private fun spawnBulletTracer(x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float) {
        val t = bulletTracers[tracerHead]
        tracerHead = (tracerHead + 1) % bulletTracers.size
        t.active = true
        t.x1 = x1
        t.y1 = y1
        t.z1 = z1
        t.x2 = x2
        t.y2 = y2
        t.z2 = z2
        t.age = 0f
        t.maxAge = 0.11f
    }

    private fun intersectRaySphere(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        cx: Float, cy: Float, cz: Float,
        radius: Float
    ): Float {
        val fx = ox - cx
        val fy = oy - cy
        val fz = oz - cz
        val b = 2f * (fx * dx + fy * dy + fz * dz)
        val c = (fx * fx + fy * fy + fz * fz) - radius * radius
        val disc = b * b - 4f * c
        if (disc < 0f) return -1f
        val sqrtD = sqrt(disc)
        val t0 = (-b - sqrtD) * 0.5f
        if (t0 > 0.2f) return t0
        val t1 = (-b + sqrtD) * 0.5f
        return if (t1 > 0.2f) t1 else -1f
    }

    private fun intersectRayBoxXZ(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        bx: Float, bz: Float,
        halfW: Float, halfL: Float,
        baseY: Float, height: Float
    ): Float {
        if (oy > baseY + height + 0.5f && dy >= 0f) return -1f
        val minX = bx - halfW; val maxX = bx + halfW
        val minZ = bz - halfL; val maxZ = bz + halfL
        val invDx = if (abs(dx) > 1e-5f) 1f / dx else 1e5f
        val invDz = if (abs(dz) > 1e-5f) 1f / dz else 1e5f
        val t1 = (minX - ox) * invDx
        val t2 = (maxX - ox) * invDx
        val t3 = (minZ - oz) * invDz
        val t4 = (maxZ - oz) * invDz
        val tmin = max(min(t1, t2), min(t3, t4))
        val tmax = min(max(t1, t2), max(t3, t4))
        if (tmax < 0.2f || tmin > tmax) return -1f
        val t = if (tmin > 0.2f) tmin else tmax
        val hitY = oy + dy * t
        return if (hitY in (baseY - 0.2f)..(baseY + height + 0.2f)) t else -1f
    }

    private fun setUpperBodyAction(state: CharacterAnimState, durationSec: Float) {
        upperBodyAnimState = state
        upperBodyTimer = durationSec
    }

    private fun isPassiveIdleGesture(state: CharacterAnimState?): Boolean {
        return state == CharacterAnimState.GESTURE_WEIGHT_SHIFT ||
            state == CharacterAnimState.GESTURE_LOOK_AWAY ||
            state == CharacterAnimState.GESTURE_ACKNOWLEDGE
    }

    private fun normalizeAngle(angle: Float): Float {
        var a = angle % (2f * PI.toFloat())
        if (a > PI.toFloat()) a -= 2f * PI.toFloat()
        if (a < -PI.toFloat()) a += 2f * PI.toFloat()
        return a
    }

    private fun sampleMaxRampHeight(ramps: List<TestRamp>, wx: Float, wz: Float): Float {
        var maxH = 0f
        for (r in ramps) {
            val h = r.sampleHeight(wx, wz)
            if (h > maxH) maxH = h
        }
        return maxH
    }

    private fun isPointBlockedByBarrier(barriers: List<SolidBarrier>, wx: Float, wz: Float): Boolean {
        for (b in barriers) {
            val dx = wx - b.x
            val dz = wz - b.z
            val cosB = cos(b.yawRad)
            val sinB = sin(b.yawRad)
            val lx = dx * cosB - dz * sinB
            val lz = dx * sinB + dz * cosB
            if (abs(lx) < b.halfW + charRadius && abs(lz) < b.halfL + charRadius) return true
        }
        return false
    }

    private fun resolveBarrierCollisions(barriers: List<SolidBarrier>, car: CarPhysicsEngine): Boolean {
        var collided = false
        val cw = car.customWorld
        val isCustom = car.worldMode == WorldMode.CUSTOM_WORLD && !cw.terrain.isFlat
        for (b in barriers) {
            val baseY = if (isCustom) cw.terrain.sampleHeight(b.x, b.z) else 0f
            if (y > baseY + b.height + 0.1f || y + 1.6f < baseY) continue
            val dx = x - b.x
            val dz = z - b.z
            val cosB = cos(b.yawRad)
            val sinB = sin(b.yawRad)
            val lx = dx * cosB - dz * sinB
            val lz = dx * sinB + dz * cosB

            val cx = lx.coerceIn(-b.halfW, b.halfW)
            val cz = lz.coerceIn(-b.halfL, b.halfL)
            val diffX = lx - cx
            val diffZ = lz - cz
            val d2 = diffX * diffX + diffZ * diffZ
            if (d2 < charRadius * charRadius) {
                collided = true
                val dist = sqrt(d2).coerceAtLeast(0.001f)
                val pen = charRadius - dist
                val nxLocal = diffX / dist
                val nzLocal = diffZ / dist
                val nx = nxLocal * cosB + nzLocal * sinB
                val nz = -nxLocal * sinB + nzLocal * cosB
                x += nx * pen
                z += nz * pen
            }
        }
        return collided
    }

    private fun resolveCarCollision(car: CarPhysicsEngine): Boolean {
        if (y > car.y + 1.35f) return false
        val halfW = 1.02f
        val halfL = 2.26f
        val dx = x - car.x
        val dz = z - car.z
        val cosC = cos(car.yaw)
        val sinC = sin(car.yaw)
        val lx = dx * cosC - dz * sinC
        val lz = dx * sinC + dz * cosC

        val cx = lx.coerceIn(-halfW, halfW)
        val cz = lz.coerceIn(-halfL, halfL)
        val diffX = lx - cx
        val diffZ = lz - cz
        val d2 = diffX * diffX + diffZ * diffZ
        if (d2 < charRadius * charRadius) {
            val dist = sqrt(d2).coerceAtLeast(0.001f)
            val pen = charRadius - dist
            val nxLocal = diffX / dist
            val nzLocal = diffZ / dist
            val nx = nxLocal * cosC + nzLocal * sinC
            val nz = -nxLocal * sinC + nzLocal * cosC
            x += nx * pen
            z += nz * pen
            return true
        }
        return false
    }

    private fun resolvePropCollisions(props: List<DynamicProp>) {
        for (p in props) {
            if (y > p.height + 0.25f) continue
            val dx = p.x - x
            val dz = p.z - z
            val minD = charRadius + p.radius
            val d2 = dx * dx + dz * dz
            if (d2 < minD * minD) {
                val d = sqrt(d2).coerceAtLeast(0.01f)
                val nx = dx / d
                val nz = dz / d
                val pen = minD - d
                if (p.type == PropType.CONE) {
                    p.x += nx * (pen + 0.04f)
                    p.z += nz * (pen + 0.04f)
                    if (speed > 1.2f) {
                        p.vx = nx * speed * 0.9f
                        p.vz = nz * speed * 0.9f
                        p.vy = 1.1f
                        p.tiltAxisX = -nz
                        p.tiltAxisZ = nx
                    }
                } else {
                    x -= nx * pen
                    z -= nz * pen
                }
            }
        }
    }

    private fun nextRand(): Float {
        rngSeed = rngSeed * 1664525 + 1013904223
        return ((rngSeed ushr 16) and 0xFFFF) / 65535f
    }
}
