package com.example.physics

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class PropType {
    CONE,
    BARREL
}

class DynamicProp(
    val type: PropType,
    val initX: Float,
    val initZ: Float,
    val radius: Float,
    val height: Float
) {
    var x = initX
    var y = 0f
    var z = initZ
    var vx = 0f
    var vy = 0f
    var vz = 0f
    var tiltAngle = 0f // 0 upright .. ~90 deg knocked over
    var tiltAxisX = 1f
    var tiltAxisZ = 0f
    var spinYaw = 0f
    var hitCounted = false

    fun reset() {
        x = initX
        y = 0f
        z = initZ
        vx = 0f
        vy = 0f
        vz = 0f
        tiltAngle = 0f
        tiltAxisX = 1f
        tiltAxisZ = 0f
        spinYaw = 0f
        hitCounted = false
    }
}

data class SolidBarrier(
    val x: Float,
    val z: Float,
    val halfW: Float,
    val halfL: Float,
    val height: Float,
    val yawRad: Float
)

data class TestRamp(
    val x: Float,
    val z: Float,
    val halfW: Float,
    val length: Float,
    val height: Float,
    val yawRad: Float // Direction ramp climbs toward (-Z when yaw=0)
) {
    /**
     * Returns height on ramp if (wx, wz) is over the ramp footprint, else -1f.
     */
    fun sampleHeight(wx: Float, wz: Float): Float {
        val dx = wx - x
        val dz = wz - z
        // Local coords: fwd is (-sin(yaw), -cos(yaw)), right is (cos(yaw), -sin(yaw))
        val fwdX = -sin(yawRad)
        val fwdZ = -cos(yawRad)
        val rightX = cos(yawRad)
        val rightZ = -sin(yawRad)

        val localRight = dx * rightX + dz * rightZ
        val localFwd = dx * fwdX + dz * fwdZ // -length/2 (entry) .. +length/2 (high lip)

        val halfL = length * 0.5f
        if (abs(localRight) <= halfW && localFwd >= -halfL && localFwd <= halfL) {
            val t = ((localFwd + halfL) / length).coerceIn(0f, 1f)
            return t * height
        }
        return -1f
    }
}

class ProvingGroundWorld {
    val ramps = listOf(
        // Main straightaway jump ramp ahead of spawn
        TestRamp(x = 0f, z = -92f, halfW = 3.0f, length = 9.5f, height = 1.75f, yawRad = 0f),
        // Secondary angled drift jump ramp on left sector
        TestRamp(x = -26f, z = -64f, halfW = 2.6f, length = 8.5f, height = 1.45f, yawRad = 0.45f)
    )

    val barriers = listOf(
        // Drift apex central barrier block
        SolidBarrier(x = 28f, z = -48f, halfW = 1.9f, halfL = 1.9f, height = 1.15f, yawRad = 0.78f),
        // Chicane left sector walls
        SolidBarrier(x = -20f, z = -22f, halfW = 3.2f, halfL = 0.65f, height = 0.95f, yawRad = 0.2f),
        SolidBarrier(x = -32f, z = -38f, halfW = 3.2f, halfL = 0.65f, height = 0.95f, yawRad = -0.2f),
        // Outer proving ground safety curbing blocks on far corners
        SolidBarrier(x = 46f, z = -48f, halfW = 0.75f, halfL = 6.0f, height = 0.95f, yawRad = 0f),
        SolidBarrier(x = 28f, z = -68f, halfW = 6.0f, halfL = 0.75f, height = 0.95f, yawRad = 0f)
    )

    val props: List<DynamicProp> = buildList {
        // Slalom cone lane directly ahead (-18m to -74m)
        for (i in 0 until 8) {
            val zPos = -18f - i * 8f
            val xPos = if (i % 2 == 0) -1.65f else 1.65f
            add(DynamicProp(PropType.CONE, xPos, zPos, radius = 0.34f, height = 0.85f))
        }
        // Ramp approach guide cones
        add(DynamicProp(PropType.CONE, -3.5f, -86f, radius = 0.34f, height = 0.85f))
        add(DynamicProp(PropType.CONE, 3.5f, -86f, radius = 0.34f, height = 0.85f))

        // Ring of knockable test barrels around the drift apex zone (28, -48)
        for (i in 0 until 8) {
            val angle = i * (Math.PI.toFloat() * 2f / 8f)
            val bx = 28f + cos(angle) * 11.5f
            val bz = -48f + sin(angle) * 11.5f
            add(DynamicProp(PropType.BARREL, bx, bz, radius = 0.45f, height = 1.05f))
        }

        // Chicane marker cones
        add(DynamicProp(PropType.CONE, -14f, -26f, radius = 0.34f, height = 0.85f))
        add(DynamicProp(PropType.CONE, -26f, -30f, radius = 0.34f, height = 0.85f))
        add(DynamicProp(PropType.CONE, -36f, -44f, radius = 0.34f, height = 0.85f))
    }

    fun resetAll() {
        for (p in props) p.reset()
    }

    fun stepProps(dt: Float) {
        for (p in props) {
            val moving = abs(p.vx) > 0.01f || abs(p.vz) > 0.01f || p.y > 0.001f || abs(p.vy) > 0.01f
            if (!moving) continue

            p.x += p.vx * dt
            p.z += p.vz * dt
            p.y += p.vy * dt
            p.vy -= 14.5f * dt

            if (p.y <= 0f) {
                p.y = 0f
                if (p.vy < -1.2f) {
                    p.vy = -p.vy * 0.32f
                } else {
                    p.vy = 0f
                }
                p.vx *= (1f - 4.2f * dt).coerceAtLeast(0f)
                p.vz *= (1f - 4.2f * dt).coerceAtLeast(0f)
            } else {
                p.vx *= (1f - 0.5f * dt).coerceAtLeast(0f)
                p.vz *= (1f - 0.5f * dt).coerceAtLeast(0f)
            }

            val speed = sqrt(p.vx * p.vx + p.vz * p.vz)
            if (speed > 0.1f && p.tiltAngle < 86f) {
                p.tiltAngle = (p.tiltAngle + speed * 38f * dt).coerceAtMost(88f)
            }
            p.spinYaw += speed * 45f * dt
        }
    }
}
