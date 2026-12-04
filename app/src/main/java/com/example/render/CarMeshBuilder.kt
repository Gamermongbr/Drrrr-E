package com.example.render

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class MeshBuffers(
    val buffer: FloatBuffer,
    val vertexCount: Int
)

private class MeshBuilder {
    private val data = ArrayList<Float>(2048)

    fun addTri(
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float
    ) {
        val ux = x2 - x1; val uy = y2 - y1; val uz = z2 - z1
        val vx = x3 - x1; val vy = y3 - y1; val vz = z3 - z1
        var nx = uy * vz - uz * vy
        var ny = uz * vx - ux * vz
        var nz = ux * vy - uy * vx
        val len = sqrt(nx * nx + ny * ny + nz * nz)
        if (len > 1e-6f) {
            nx /= len; ny /= len; nz /= len
        } else {
            nx = 0f; ny = 1f; nz = 0f
        }
        pushVertex(x1, y1, z1, nx, ny, nz)
        pushVertex(x2, y2, z2, nx, ny, nz)
        pushVertex(x3, y3, z3, nx, ny, nz)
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

    fun addTaperedBox(
        cx: Float,
        y0: Float, y1: Float,
        zFront0: Float, zBack0: Float, wHalf0Front: Float, wHalf0Back: Float,
        zFront1: Float, zBack1: Float, wHalf1Front: Float, wHalf1Back: Float
    ) {
        val blf = floatArrayOf(cx - wHalf0Front, y0, zFront0)
        val brf = floatArrayOf(cx + wHalf0Front, y0, zFront0)
        val brb = floatArrayOf(cx + wHalf0Back, y0, zBack0)
        val blb = floatArrayOf(cx - wHalf0Back, y0, zBack0)

        val tlf = floatArrayOf(cx - wHalf1Front, y1, zFront1)
        val trf = floatArrayOf(cx + wHalf1Front, y1, zFront1)
        val trb = floatArrayOf(cx + wHalf1Back, y1, zBack1)
        val tlb = floatArrayOf(cx - wHalf1Back, y1, zBack1)

        addQuad(tlf[0], tlf[1], tlf[2], tlb[0], tlb[1], tlb[2], trb[0], trb[1], trb[2], trf[0], trf[1], trf[2])
        addQuad(blf[0], blf[1], blf[2], brf[0], brf[1], brf[2], brb[0], brb[1], brb[2], blb[0], blb[1], blb[2])
        addQuad(blf[0], blf[1], blf[2], tlf[0], tlf[1], tlf[2], trf[0], trf[1], trf[2], brf[0], brf[1], brf[2])
        addQuad(brb[0], brb[1], brb[2], trb[0], trb[1], trb[2], tlb[0], tlb[1], tlb[2], blb[0], blb[1], blb[2])
        addQuad(blb[0], blb[1], blb[2], tlb[0], tlb[1], tlb[2], tlf[0], tlf[1], tlf[2], blf[0], blf[1], blf[2])
        addQuad(brf[0], brf[1], brf[2], trf[0], trf[1], trf[2], trb[0], trb[1], trb[2], brb[0], brb[1], brb[2])
    }

    fun addBox(cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float) {
        val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
        addTaperedBox(
            cx = cx,
            y0 = cy - hy, y1 = cy + hy,
            zFront0 = cz - hz, zBack0 = cz + hz, wHalf0Front = hx, wHalf0Back = hx,
            zFront1 = cz - hz, zBack1 = cz + hz, wHalf1Front = hx, wHalf1Back = hx
        )
    }

    fun addCylinderX(radius: Float, width: Float, segments: Int, centerOffsetX: Float = 0f) {
        val xL = centerOffsetX - width * 0.5f
        val xR = centerOffsetX + width * 0.5f
        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segments) * 2f * PI.toFloat()
            val y0 = cos(a0) * radius; val z0 = sin(a0) * radius
            val y1 = cos(a1) * radius; val z1 = sin(a1) * radius

            addQuad(xL, y0, z0, xL, y1, z1, xR, y1, z1, xR, y0, z0)
            addTri(xL, 0f, 0f, xL, y1, z1, xL, y0, z0)
            addTri(xR, 0f, 0f, xR, y0, z0, xR, y1, z1)
        }
    }

    fun addCylinderZ(cx: Float, cy: Float, cz: Float, radius: Float, depth: Float, segments: Int) {
        val zF = cz - depth * 0.5f
        val zB = cz + depth * 0.5f
        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segments) * 2f * PI.toFloat()
            val x0 = cx + cos(a0) * radius; val y0 = cy + sin(a0) * radius
            val x1 = cx + cos(a1) * radius; val y1 = cy + sin(a1) * radius
            addQuad(x0, y0, zB, x1, y1, zB, x1, y1, zF, x0, y0, zF)
            addTri(cx, cy, zB, x0, y0, zB, x1, y1, zB)
            addTri(cx, cy, zF, x1, y1, zF, x0, y0, zF)
        }
    }

    private fun pushVertex(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float) {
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

object CarMeshFactory {

    // Widebody GT coupe shell with muscular arches and rear wing
    fun buildBodyMesh(): MeshBuffers {
        val mb = MeshBuilder()

        // Lower central tub
        mb.addTaperedBox(
            cx = 0f,
            y0 = 0.21f, y1 = 0.58f,
            zFront0 = -2.14f, zBack0 = 2.08f, wHalf0Front = 0.80f, wHalf0Back = 0.88f,
            zFront1 = -2.02f, zBack1 = 2.02f, wHalf1Front = 0.88f, wHalf1Back = 0.94f
        )

        // Sculpted hood
        mb.addTaperedBox(
            cx = 0f,
            y0 = 0.56f, y1 = 0.77f,
            zFront0 = -2.04f, zBack0 = -0.62f, wHalf0Front = 0.74f, wHalf0Back = 0.90f,
            zFront1 = -1.78f, zBack1 = -0.58f, wHalf1Front = 0.64f, wHalf1Back = 0.82f
        )

        // Widebody front fender flares
        mb.addTaperedBox(
            cx = -0.82f,
            y0 = 0.50f, y1 = 0.76f,
            zFront0 = -1.96f, zBack0 = -0.78f, wHalf0Front = 0.20f, wHalf0Back = 0.22f,
            zFront1 = -1.78f, zBack1 = -0.84f, wHalf1Front = 0.16f, wHalf1Back = 0.19f
        )
        mb.addTaperedBox(
            cx = 0.82f,
            y0 = 0.50f, y1 = 0.76f,
            zFront0 = -1.96f, zBack0 = -0.78f, wHalf0Front = 0.20f, wHalf0Back = 0.22f,
            zFront1 = -1.78f, zBack1 = -0.84f, wHalf1Front = 0.16f, wHalf1Back = 0.19f
        )

        // Widebody rear haunches (wide GT-R stance)
        mb.addTaperedBox(
            cx = -0.86f,
            y0 = 0.50f, y1 = 0.84f,
            zFront0 = 0.60f, zBack0 = 2.05f, wHalf0Front = 0.22f, wHalf0Back = 0.20f,
            zFront1 = 0.76f, zBack1 = 1.95f, wHalf1Front = 0.18f, wHalf1Back = 0.17f
        )
        mb.addTaperedBox(
            cx = 0.86f,
            y0 = 0.50f, y1 = 0.84f,
            zFront0 = 0.60f, zBack0 = 2.05f, wHalf0Front = 0.22f, wHalf0Back = 0.20f,
            zFront1 = 0.76f, zBack1 = 1.95f, wHalf1Front = 0.18f, wHalf1Back = 0.17f
        )

        // Rear trunk deck
        mb.addTaperedBox(
            cx = 0f,
            y0 = 0.58f, y1 = 0.84f,
            zFront0 = 0.72f, zBack0 = 2.04f, wHalf0Front = 0.80f, wHalf0Back = 0.78f,
            zFront1 = 0.82f, zBack1 = 1.98f, wHalf1Front = 0.68f, wHalf1Back = 0.70f
        )

        // Roof crown
        mb.addTaperedBox(
            cx = 0f,
            y0 = 1.09f, y1 = 1.16f,
            zFront0 = -0.26f, zBack0 = 0.64f, wHalf0Front = 0.55f, wHalf0Back = 0.53f,
            zFront1 = -0.20f, zBack1 = 0.56f, wHalf1Front = 0.49f, wHalf1Back = 0.47f
        )

        // Side mirrors
        mb.addBox(-1.01f, 0.78f, -0.52f, 0.18f, 0.08f, 0.14f)
        mb.addBox(1.01f, 0.78f, -0.52f, 0.18f, 0.08f, 0.14f)

        // Rear GT Wing airfoil
        mb.addTaperedBox(
            cx = 0f,
            y0 = 1.06f, y1 = 1.12f,
            zFront0 = 1.84f, zBack0 = 2.20f, wHalf0Front = 0.94f, wHalf0Back = 0.94f,
            zFront1 = 1.86f, zBack1 = 2.22f, wHalf1Front = 0.92f, wHalf1Back = 0.92f
        )

        return mb.build()
    }

    fun buildCarbonTrimMesh(): MeshBuffers {
        val mb = MeshBuilder()
        // Front splitter
        mb.addTaperedBox(
            cx = 0f,
            y0 = 0.14f, y1 = 0.21f,
            zFront0 = -2.26f, zBack0 = -1.78f, wHalf0Front = 0.90f, wHalf0Back = 0.94f,
            zFront1 = -2.20f, zBack1 = -1.78f, wHalf1Front = 0.86f, wHalf1Back = 0.90f
        )
        // Side skirts
        mb.addBox(-0.92f, 0.18f, 0.0f, 0.14f, 0.08f, 1.88f)
        mb.addBox(0.92f, 0.18f, 0.0f, 0.14f, 0.08f, 1.88f)
        // Aggressive rear diffuser + fins
        mb.addTaperedBox(
            cx = 0f,
            y0 = 0.15f, y1 = 0.36f,
            zFront0 = 1.76f, zBack0 = 2.18f, wHalf0Front = 0.88f, wHalf0Back = 0.80f,
            zFront1 = 1.80f, zBack1 = 2.14f, wHalf1Front = 0.84f, wHalf1Back = 0.78f
        )
        // Quad exhaust tips
        mb.addCylinderZ(-0.56f, 0.25f, 2.15f, 0.065f, 0.14f, 10)
        mb.addCylinderZ(-0.40f, 0.25f, 2.15f, 0.065f, 0.14f, 10)
        mb.addCylinderZ(0.40f, 0.25f, 2.15f, 0.065f, 0.14f, 10)
        mb.addCylinderZ(0.56f, 0.25f, 2.15f, 0.065f, 0.14f, 10)

        // Rear wing pylons & endplates
        mb.addBox(-0.46f, 0.94f, 1.96f, 0.05f, 0.28f, 0.22f)
        mb.addBox(0.46f, 0.94f, 1.96f, 0.05f, 0.28f, 0.22f)
        mb.addBox(-0.95f, 1.09f, 2.03f, 0.045f, 0.24f, 0.42f)
        mb.addBox(0.95f, 1.09f, 2.03f, 0.045f, 0.24f, 0.42f)
        return mb.build()
    }

    fun buildGlassCabinMesh(): MeshBuffers {
        val mb = MeshBuilder()
        mb.addTaperedBox(
            cx = 0f,
            y0 = 0.72f, y1 = 1.11f,
            zFront0 = -0.82f, zBack0 = 1.14f, wHalf0Front = 0.74f, wHalf0Back = 0.72f,
            zFront1 = -0.28f, zBack1 = 0.66f, wHalf1Front = 0.56f, wHalf1Back = 0.54f
        )
        return mb.build()
    }

    fun buildHeadlightsMesh(): MeshBuffers {
        val mb = MeshBuilder()
        mb.addBox(-0.64f, 0.48f, -2.10f, 0.34f, 0.08f, 0.10f)
        mb.addBox(0.64f, 0.48f, -2.10f, 0.34f, 0.08f, 0.10f)
        return mb.build()
    }

    // Quad twin-ring GT taillights (signature widebody rear view!)
    fun buildTaillightsMesh(): MeshBuffers {
        val mb = MeshBuilder()
        mb.addCylinderZ(-0.66f, 0.64f, 2.05f, 0.095f, 0.08f, 12)
        mb.addCylinderZ(-0.42f, 0.64f, 2.05f, 0.075f, 0.08f, 12)
        mb.addCylinderZ(0.42f, 0.64f, 2.05f, 0.075f, 0.08f, 12)
        mb.addCylinderZ(0.66f, 0.64f, 2.05f, 0.095f, 0.08f, 12)
        return mb.build()
    }

    fun buildTireMesh(): MeshBuffers {
        val mb = MeshBuilder()
        mb.addCylinderX(radius = 0.34f, width = 0.31f, segments = 22)
        return mb.build()
    }

    fun buildRimMesh(): MeshBuffers {
        val mb = MeshBuilder()
        mb.addCylinderX(radius = 0.22f, width = 0.325f, segments = 16)
        for (i in 0 until 5) {
            val angle = i * (2f * PI.toFloat() / 5f)
            val cy = cos(angle) * 0.11f
            val cz = sin(angle) * 0.11f
            mb.addBox(0f, cy, cz, 0.34f, 0.045f, 0.045f)
        }
        return mb.build()
    }
}
