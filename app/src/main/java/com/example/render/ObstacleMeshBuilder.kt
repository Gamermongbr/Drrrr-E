package com.example.render

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object ObstacleMeshFactory {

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
            // Top
            addQuad(x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0)
            // Bottom
            addQuad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1)
            // Front (-Z)
            addQuad(x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0)
            // Back (+Z)
            addQuad(x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1)
            // Left (-X)
            addQuad(x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0)
            // Right (+X)
            addQuad(x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1)
        }

        fun addConeFrustumY(rBottom: Float, rTop: Float, y0: Float, y1: Float, segs: Int) {
            for (i in 0 until segs) {
                val a0 = (i.toFloat() / segs) * 2f * PI.toFloat()
                val a1 = ((i + 1).toFloat() / segs) * 2f * PI.toFloat()
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)

                val bx0 = c0 * rBottom; val bz0 = s0 * rBottom
                val bx1 = c1 * rBottom; val bz1 = s1 * rBottom
                val tx0 = c0 * rTop; val tz0 = s0 * rTop
                val tx1 = c1 * rTop; val tz1 = s1 * rTop

                // Side wall (note CCW outward around +Y: b1 -> b0 -> t0 -> t1)
                addQuad(bx1, y0, bz1, bx0, y0, bz0, tx0, y1, tz0, tx1, y1, tz1)
                // Top cap
                if (rTop > 0.005f) {
                    addTri(0f, y1, 0f, tx1, y1, tz1, tx0, y1, tz0)
                }
                // Bottom cap
                addTri(0f, y0, 0f, bx0, y0, bz0, bx1, y0, bz1)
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

    fun buildConeBaseMesh(): MeshBuffers {
        val b = Builder()
        b.addBox(0f, 0.03f, 0f, 0.56f, 0.06f, 0.56f)
        return b.build()
    }

    fun buildConeBodyMesh(): MeshBuffers {
        val b = Builder()
        b.addConeFrustumY(0.22f, 0.045f, 0.06f, 0.86f, 12)
        return b.build()
    }

    fun buildConeCollarMesh(): MeshBuffers {
        val b = Builder()
        b.addConeFrustumY(0.155f, 0.115f, 0.36f, 0.54f, 12)
        return b.build()
    }

    fun buildBarrelMesh(): MeshBuffers {
        val b = Builder()
        b.addConeFrustumY(0.42f, 0.42f, 0f, 1.05f, 16)
        return b.build()
    }

    fun buildBarrelStripeMesh(): MeshBuffers {
        val b = Builder()
        b.addConeFrustumY(0.432f, 0.432f, 0.36f, 0.68f, 16)
        return b.build()
    }

    // Unit wedge ramp: spans X[-1..1], Z[-0.5..0.5], rising from Y=0 at Z=+0.5 (entry) to Y=1 at Z=-0.5 (lip)
    fun buildUnitRampMesh(): MeshBuffers {
        val b = Builder()
        // Sloped top deck
        b.addQuad(-1f, 0f, 0.5f, 1f, 0f, 0.5f, 1f, 1f, -0.5f, -1f, 1f, -0.5f)
        // Back vertical drop (-Z)
        b.addQuad(-1f, 0f, -0.5f, -1f, 1f, -0.5f, 1f, 1f, -0.5f, 1f, 0f, -0.5f)
        // Left triangle (-X)
        b.addTri(-1f, 0f, 0.5f, -1f, 1f, -0.5f, -1f, 0f, -0.5f)
        // Right triangle (+X)
        b.addTri(1f, 0f, 0.5f, 1f, 0f, -0.5f, 1f, 1f, -0.5f)
        return b.build()
    }

    // Unit barrier block: X[-1..1], Y[0..1], Z[-1..1]
    fun buildUnitBarrierMesh(): MeshBuffers {
        val b = Builder()
        b.addBox(0f, 0.5f, 0f, 2f, 1f, 2f)
        return b.build()
    }
}
