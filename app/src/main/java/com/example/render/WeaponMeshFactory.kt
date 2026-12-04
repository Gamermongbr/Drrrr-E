package com.example.render

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class WeaponMeshGroup(
    val primaryMetal: MeshBuffers,
    val darkPolymer: MeshBuffers,
    val accent: MeshBuffers,
    val muzzleOffsetZ: Float
)

object WeaponMeshFactory {

    private class Builder {
        val data = ArrayList<Float>(1024)

        fun addTri(x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float, x3: Float, y3: Float, z3: Float) {
            val ux = x2 - x1; val uy = y2 - y1; val uz = z2 - z1
            val vx = x3 - x1; val vy = y3 - y1; val vz = z3 - z1
            var nx = uy * vz - uz * vy
            var ny = uz * vx - ux * vz
            var nz = ux * vy - uy * vx
            val len = sqrt(nx * nx + ny * ny + nz * nz)
            if (len > 1e-6f) { nx /= len; ny /= len; nz /= len } else { nx = 0f; ny = 1f; nz = 0f }
            push(x1, y1, z1, nx, ny, nz)
            push(x2, y2, z2, nx, ny, nz)
            push(x3, y3, z3, nx, ny, nz)
        }

        fun addQuad(
            x1: Float, y1: Float, z1: Float,
            x2: Float, y2: Float, z2: Float,
            x3: Float, y3: Float, z3: Float,
            x4: Float, y4: Float, z4: Float
        ) {
            addTri(x1, y1, z1, x2, y2, z2, x3, y3, z3)
            addTri(x1, y1, z1, x3, y3, z3, x4, y4, z4)
        }

        fun addBox(cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float) {
            val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
            val x0 = cx - hx; val x1 = cx + hx
            val y0 = cy - hy; val y1 = cy + hy
            val z0 = cz - hz; val z1 = cz + hz
            // Top (+Y)
            addQuad(x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0)
            // Bottom (-Y)
            addQuad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1)
            // Back (-Z)
            addQuad(x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0)
            // Front (+Z)
            addQuad(x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1)
            // Left (-X)
            addQuad(x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0)
            // Right (+X)
            addQuad(x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1)
        }

        fun addCylinderZ(cx: Float, cy: Float, z0: Float, z1: Float, radius: Float, segs: Int = 10) {
            for (i in 0 until segs) {
                val a0 = (i.toFloat() / segs) * 2f * PI.toFloat()
                val a1 = ((i + 1).toFloat() / segs) * 2f * PI.toFloat()
                val x0 = cx + cos(a0) * radius; val y0 = cy + sin(a0) * radius
                val x1 = cx + cos(a1) * radius; val y1 = cy + sin(a1) * radius
                addQuad(x0, y0, z0, x1, y1, z0, x1, y1, z1, x0, y0, z1)
                addTri(cx, cy, z0, x1, y1, z0, x0, y0, z0)
                addTri(cx, cy, z1, x0, y0, z1, x1, y1, z1)
            }
        }

        fun addSphere(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, rings: Int = 6, segs: Int = 10) {
            for (r in 0 until rings) {
                val t0 = -PI.toFloat() * 0.5f + (r.toFloat() / rings) * PI.toFloat()
                val t1 = -PI.toFloat() * 0.5f + ((r + 1).toFloat() / rings) * PI.toFloat()
                val ct0 = cos(t0); val st0 = sin(t0)
                val ct1 = cos(t1); val st1 = sin(t1)
                for (s in 0 until segs) {
                    val p0 = (s.toFloat() / segs) * 2f * PI.toFloat()
                    val p1 = ((s + 1).toFloat() / segs) * 2f * PI.toFloat()
                    val ax = cx + ct0 * cos(p0) * rx; val ay = cy + st0 * ry; val az = cz + ct0 * sin(p0) * rz
                    val bx = cx + ct0 * cos(p1) * rx; val by = cy + st0 * ry; val bz = cz + ct0 * sin(p1) * rz
                    val dx = cx + ct1 * cos(p0) * rx; val dy = cy + st1 * ry; val dz = cz + ct1 * sin(p0) * rz
                    val ex = cx + ct1 * cos(p1) * rx; val ey = cy + st1 * ry; val ez = cz + ct1 * sin(p1) * rz
                    addQuad(ax, ay, az, dx, dy, dz, ex, ey, ez, bx, by, bz)
                }
            }
        }

        private fun push(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float) {
            data.add(x); data.add(y); data.add(z)
            data.add(nx); data.add(ny); data.add(nz)
        }

        fun build(): MeshBuffers {
            val arr = FloatArray(data.size)
            for (i in data.indices) arr[i] = data[i]
            val bb = ByteBuffer.allocateDirect(arr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            bb.put(arr).position(0)
            return MeshBuffers(bb, arr.size / 6)
        }
    }

    /**
     * Pistol in gun-local space (+Z = barrel forward, +Y = up, origin near grip/trigger).
     */
    fun buildPistol(): WeaponMeshGroup {
        val metal = Builder().apply {
            // Slide
            addBox(0f, 0.055f, 0.085f, 0.032f, 0.034f, 0.21f)
            // Barrel bore extension
            addCylinderZ(0f, 0.054f, 0.18f, 0.205f, 0.010f, 10)
            // Ejection port / top sight
            addBox(0f, 0.075f, 0.175f, 0.008f, 0.008f, 0.012f)
            addBox(0f, 0.075f, -0.012f, 0.018f, 0.008f, 0.010f)
        }
        val polymer = Builder().apply {
            // Lower dustcover & trigger housing
            addBox(0f, 0.032f, 0.080f, 0.029f, 0.020f, 0.19f)
            // Angled handle grip
            addBox(0f, -0.032f, -0.006f, 0.031f, 0.115f, 0.044f)
            // Trigger guard
            addBox(0f, 0.004f, 0.046f, 0.014f, 0.008f, 0.056f)
            addBox(0f, 0.018f, 0.072f, 0.014f, 0.028f, 0.008f)
        }
        val accent = Builder().apply {
            // Chrome mag floorplate & front dot
            addBox(0f, -0.092f, -0.008f, 0.033f, 0.012f, 0.046f)
            addBox(0f, 0.081f, 0.176f, 0.007f, 0.005f, 0.008f)
        }
        return WeaponMeshGroup(metal.build(), polymer.build(), accent.build(), muzzleOffsetZ = 0.21f)
    }

    /**
     * Tactical Carbine Rifle (+Z = barrel forward, ~0.78m long).
     */
    fun buildAssaultRifle(): WeaponMeshGroup {
        val metal = Builder().apply {
            // Upper receiver
            addBox(0f, 0.058f, 0.085f, 0.044f, 0.052f, 0.25f)
            // Quad-rail handguard
            addBox(0f, 0.056f, 0.30f, 0.048f, 0.048f, 0.22f)
            // Long rifle barrel & flash hider
            addCylinderZ(0f, 0.060f, 0.20f, 0.56f, 0.013f, 10)
            addCylinderZ(0f, 0.060f, 0.54f, 0.595f, 0.017f, 10)
            // Top Picatinny rail + Holographic reflex optic
            addBox(0f, 0.090f, 0.18f, 0.022f, 0.012f, 0.36f)
            addBox(0f, 0.114f, 0.09f, 0.036f, 0.036f, 0.078f)
        }
        val polymer = Builder().apply {
            // Buttstock
            addCylinderZ(0f, 0.054f, -0.22f, -0.035f, 0.018f, 8)
            addBox(0f, 0.028f, -0.205f, 0.036f, 0.118f, 0.12f)
            // Pistol grip
            addBox(0f, -0.022f, -0.005f, 0.032f, 0.112f, 0.044f)
            // Curved 30-rd magazine
            addBox(0f, -0.048f, 0.135f, 0.028f, 0.145f, 0.062f)
            addBox(0f, -0.125f, 0.155f, 0.028f, 0.055f, 0.060f)
            // Vertical foregrip aligned with LeftHand
            addBox(0f, 0.004f, 0.255f, 0.028f, 0.076f, 0.030f)
        }
        val accent = Builder().apply {
            // Optic lens reticle glow & bolt carrier silver
            addBox(0f, 0.115f, 0.128f, 0.024f, 0.022f, 0.008f)
            addBox(0.023f, 0.062f, 0.11f, 0.006f, 0.018f, 0.068f)
        }
        return WeaponMeshGroup(metal.build(), polymer.build(), accent.build(), muzzleOffsetZ = 0.60f)
    }

    /**
     * Heavy Combat Pump Shotgun (+Z = barrel forward, ~0.82m long).
     */
    fun buildShotgun(): WeaponMeshGroup {
        val metal = Builder().apply {
            // Heavy receiver
            addBox(0f, 0.050f, 0.09f, 0.048f, 0.060f, 0.24f)
            // Long 12-gauge barrel + under-barrel tube magazine
            addCylinderZ(0f, 0.066f, 0.18f, 0.61f, 0.018f, 10)
            addCylinderZ(0f, 0.034f, 0.18f, 0.56f, 0.016f, 10)
            // Ghost ring iron sight
            addBox(0f, 0.088f, 0.59f, 0.012f, 0.014f, 0.016f)
        }
        val polymer = Builder().apply {
            // Solid tactical stock
            addBox(0f, 0.026f, -0.155f, 0.038f, 0.095f, 0.24f)
            // Shotgun pistol grip
            addBox(0f, -0.024f, -0.002f, 0.034f, 0.105f, 0.044f)
            // Ribbed pump forend around tube mag aligned with LeftHand
            addBox(0f, 0.030f, 0.265f, 0.048f, 0.044f, 0.165f)
        }
        val accent = Builder().apply {
            // Brass shell carrier side saddle + red front bead
            addBox(-0.026f, 0.048f, 0.08f, 0.008f, 0.034f, 0.11f)
            addBox(0f, 0.096f, 0.592f, 0.008f, 0.007f, 0.010f)
        }
        return WeaponMeshGroup(metal.build(), polymer.build(), accent.build(), muzzleOffsetZ = 0.62f)
    }

    /**
     * Frag Grenade (for both hand holding & flying projectile rendering).
     */
    fun buildGrenade(): WeaponMeshGroup {
        val oliveBody = Builder().apply {
            addSphere(0f, 0.015f, 0.015f, 0.044f, 0.056f, 0.044f, rings = 6, segs = 10)
        }
        val fuseSpoon = Builder().apply {
            addBox(0f, 0.075f, 0.015f, 0.024f, 0.022f, 0.024f)
            addBox(0.026f, 0.046f, 0.015f, 0.010f, 0.075f, 0.018f)
        }
        val pinRing = Builder().apply {
            addBox(-0.022f, 0.078f, 0.015f, 0.024f, 0.008f, 0.024f)
        }
        return WeaponMeshGroup(oliveBody.build(), fuseSpoon.build(), pinRing.build(), muzzleOffsetZ = 0.05f)
    }
}
