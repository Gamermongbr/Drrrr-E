package com.example.physics

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class CameraController {

    var camX: Float = 0f
        private set
    var camY: Float = 2.0f
        private set
    var camZ: Float = 5.4f
        private set

    var lookX: Float = 0f
        private set
    var lookY: Float = 0.72f
        private set
    var lookZ: Float = -2.0f
        private set

    var fov: Float = 58f
        private set

    var orbitWorldYaw: Float = 0f
        private set
    var freePitchDeg: Float = 16f
        private set
    var freeDist: Float = 5.35f
        private set

    // World Builder 3D Moving View state
    var builderPivotX: Float = 0f
        private set
    var builderPivotY: Float = 0f
        private set
    var builderPivotZ: Float = -18f
        private set
    var builderYaw: Float = 0.45f
        private set
    var builderPitchDeg: Float = 36f
        private set
    var builderDist: Float = 46f
        private set

    val activeViewYaw: Float
        get() = orbitWorldYaw

    fun resetForDriving(carYaw: Float = 0f) {
        orbitWorldYaw = normalizeAngle(carYaw)
        freePitchDeg = 16f
        freeDist = 5.35f
    }

    fun resetForOnFoot(charYaw: Float) {
        orbitWorldYaw = normalizeAngle(charYaw + 0.25f)
        freePitchDeg = 14f
        freeDist = 3.65f
    }

    fun resetBuilderView(centerX: Float = 0f, centerZ: Float = -18f) {
        builderPivotX = centerX
        builderPivotZ = centerZ
        builderYaw = 0.45f
        builderPitchDeg = 36f
        builderDist = 46f
    }

    fun focusBuilderAt(worldX: Float, worldZ: Float) {
        builderPivotX = worldX.coerceIn(-5000f, 5000f)
        builderPivotZ = worldZ.coerceIn(-5000f, 5000f)
    }

    fun panBuilderByScreenDelta(dxPx: Float, dyPx: Float) {
        // Move builder pivot parallel to ground plane relative to builderYaw
        val speedScale = (builderDist * 0.0024f).coerceIn(0.03f, 2.8f)
        val rightX = cos(builderYaw)
        val rightZ = -sin(builderYaw)
        val fwdX = -sin(builderYaw)
        val fwdZ = -cos(builderYaw)

        builderPivotX = (builderPivotX - rightX * dxPx * speedScale + fwdX * dyPx * speedScale).coerceIn(-5000f, 5000f)
        builderPivotZ = (builderPivotZ - rightZ * dxPx * speedScale + fwdZ * dyPx * speedScale).coerceIn(-5000f, 5000f)
    }

    fun stepBuilderRelative(
        forwardMeters: Float,
        rightMeters: Float,
        terrain: TerrainField = TerrainField.FLAT
    ) {
        val rightX = cos(builderYaw)
        val rightZ = -sin(builderYaw)
        val fwdX = -sin(builderYaw)
        val fwdZ = -cos(builderYaw)
        builderPivotX = (builderPivotX + fwdX * forwardMeters + rightX * rightMeters).coerceIn(-5000f, 5000f)
        builderPivotZ = (builderPivotZ + fwdZ * forwardMeters + rightZ * rightMeters).coerceIn(-5000f, 5000f)
        stepBuilder(0.016f, 0f, 0f, 1f, false, terrain)
    }

    fun screenToGroundXZ(
        screenX: Float,
        screenY: Float,
        viewW: Float,
        viewH: Float,
        terrain: TerrainField = TerrainField.FLAT
    ): Vec2 {
        val w = viewW.coerceAtLeast(1f)
        val h = viewH.coerceAtLeast(1f)
        val aspect = w / h

        // Forward vector from current camera pose to lookAt
        val fxRaw = lookX - camX
        val fyRaw = lookY - camY
        val fzRaw = lookZ - camZ
        val fLen = kotlin.math.sqrt(fxRaw * fxRaw + fyRaw * fyRaw + fzRaw * fzRaw).coerceAtLeast(0.0001f)
        val fx = fxRaw / fLen
        val fy = fyRaw / fLen
        val fz = fzRaw / fLen

        // Right = normalize(F x (0, 1, 0)) = (-fz, 0, fx)
        val rxRaw = -fz
        val rzRaw = fx
        val rLen = kotlin.math.sqrt(rxRaw * rxRaw + rzRaw * rzRaw).coerceAtLeast(0.0001f)
        val rx = rxRaw / rLen
        val ry = 0f
        val rz = rzRaw / rLen

        // Up = R x F
        val ux = ry * fz - rz * fy
        val uy = rz * fx - rx * fz
        val uz = rx * fy - ry * fx

        val tanHalfFovY = kotlin.math.tan(Math.toRadians(fov.toDouble() * 0.5)).toFloat()
        val tanHalfFovX = tanHalfFovY * aspect

        val ndcX = (2f * screenX / w) - 1f
        val ndcY = 1f - (2f * screenY / h)

        val dx = fx + rx * (ndcX * tanHalfFovX) + ux * (ndcY * tanHalfFovY)
        val dy = fy + ry * (ndcX * tanHalfFovX) + uy * (ndcY * tanHalfFovY)
        val dz = fz + rz * (ndcX * tanHalfFovX) + uz * (ndcY * tanHalfFovY)
        val dLen = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.0001f)
        val dirX = dx / dLen
        val dirY = min(-0.045f, dy / dLen)
        val dirZ = dz / dLen

        return terrain.rayIntersectXZ(camX, camY, camZ, dirX, dirY, dirZ)
    }

    fun stepBuilder(
        rawDt: Float,
        orbitDragX: Float,
        orbitDragY: Float,
        zoomFactor: Float,
        snapNow: Boolean,
        terrain: TerrainField = TerrainField.FLAT
    ) {
        val dt = rawDt.coerceIn(0.001f, 0.05f)
        if (snapNow) {
            resetBuilderView()
        } else {
            if (orbitDragX != 0f || orbitDragY != 0f) {
                builderYaw = normalizeAngle(builderYaw - orbitDragX * 0.0055f)
                builderPitchDeg = (builderPitchDeg + orbitDragY * 0.14f).coerceIn(10f, 82f)
            }
            if (abs(zoomFactor - 1f) > 0.0005f) {
                builderDist = (builderDist / zoomFactor).coerceIn(10f, 1800f)
            }
        }

        val groundY = terrain.sampleHeight(builderPivotX, builderPivotZ)
        builderPivotY = groundY

        val pitchRad = Math.toRadians(builderPitchDeg.toDouble()).toFloat()
        val horiz = builderDist * cos(pitchRad)
        val vert = builderDist * sin(pitchRad)
        val viewFwdX = -sin(builderYaw)
        val viewFwdZ = -cos(builderYaw)

        camX = builderPivotX - viewFwdX * horiz
        camY = max(groundY + 2.2f, groundY + 1.0f + vert)
        camZ = builderPivotZ - viewFwdZ * horiz
        lookX = builderPivotX
        lookY = groundY + 0.8f
        lookZ = builderPivotZ
        fov += (56f - fov) * min(1f, 8f * dt)
    }

    fun step(
        rawDt: Float,
        mode: CameraMode,
        playerMode: PlayerMode,
        car: CarPhysicsEngine,
        character: CharacterPhysicsEngine,
        dragX: Float,
        dragY: Float,
        zoomFactor: Float,
        snapNow: Boolean
    ) {
        val dt = rawDt.coerceIn(0.001f, 0.05f)

        // Apply touch drag, pinch zoom, or double-tap reset for FREE_ORBIT
        if (snapNow) {
            val baseYaw = if (playerMode == PlayerMode.ON_FOOT) character.yaw else car.yaw
            orbitWorldYaw = normalizeAngle(baseYaw)
            freePitchDeg = if (playerMode == PlayerMode.ON_FOOT) 14f else 16f
            freeDist = if (playerMode == PlayerMode.ON_FOOT) 3.65f else 5.35f
        } else {
            if (dragX != 0f || dragY != 0f) {
                orbitWorldYaw = normalizeAngle(orbitWorldYaw - dragX * 0.0052f)
                freePitchDeg = (freePitchDeg + dragY * 0.14f).coerceIn(3f, 75f)
            }
            if (abs(zoomFactor - 1f) > 0.0005f) {
                val minDist = if (playerMode == PlayerMode.ON_FOOT) 2.0f else 3.1f
                freeDist = (freeDist / zoomFactor).coerceIn(minDist, 14.0f)
            }
        }

        // FREE_ORBIT: Strictly locked onto target center with fixed world-space angle & exact spherical radius
        val pivotX: Float
        val pivotY: Float
        val pivotZ: Float
        val groundFloorY: Float
        val minDist: Float
        if (playerMode == PlayerMode.ON_FOOT) {
            pivotX = character.x
            pivotY = character.y + 1.18f
            pivotZ = character.z
            groundFloorY = character.y + 0.25f
            minDist = 2.0f
        } else {
            pivotX = car.x
            pivotY = car.y + 0.68f
            pivotZ = car.z
            groundFloorY = car.y + 0.25f
            minDist = 3.1f
        }

        val dist = freeDist.coerceIn(minDist, 14.0f)
        val pitchRad = Math.toRadians(freePitchDeg.toDouble()).toFloat()
        val horiz = dist * cos(pitchRad)
        val vert = dist * sin(pitchRad)
        val viewFwdX = -sin(orbitWorldYaw)
        val viewFwdZ = -cos(orbitWorldYaw)

        camX = pivotX - viewFwdX * horiz
        camY = max(groundFloorY, pivotY + vert)
        camZ = pivotZ - viewFwdZ * horiz
        lookX = pivotX
        lookY = pivotY
        lookZ = pivotZ
        fov += (58f - fov) * min(1f, 8f * dt)
    }

    private fun normalizeAngle(angle: Float): Float {
        var a = angle % (2f * PI.toFloat())
        if (a > PI.toFloat()) a -= 2f * PI.toFloat()
        if (a < -PI.toFloat()) a += 2f * PI.toFloat()
        return a
    }
}
