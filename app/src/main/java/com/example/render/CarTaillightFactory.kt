package com.example.render

import com.example.physics.CarPreset
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class CarTailLightMeshes(
    val runningLights: MeshBuffers,
    val brakeLights: MeshBuffers
)

object CarTaillightFactory {

    private class TailBuilder {
        private val data = ArrayList<Float>(512)

        private fun addTri(
            x1: Float, y1: Float, z1: Float,
            x2: Float, y2: Float, z2: Float,
            x3: Float, y3: Float, z3: Float,
            nxOverride: Float? = null,
            nyOverride: Float? = null,
            nzOverride: Float? = null
        ) {
            var nx: Float
            var ny: Float
            var nz: Float
            if (nxOverride != null && nyOverride != null && nzOverride != null) {
                nx = nxOverride; ny = nyOverride; nz = nzOverride
            } else {
                val ux = x2 - x1; val uy = y2 - y1; val uz = z2 - z1
                val vx = x3 - x1; val vy = y3 - y1; val vz = z3 - z1
                nx = uy * vz - uz * vy
                ny = uz * vx - ux * vz
                nz = ux * vy - uy * vx
                val len = sqrt(nx * nx + ny * ny + nz * nz)
                if (len > 1e-6f) {
                    nx /= len; ny /= len; nz /= len
                } else {
                    nx = 0f; ny = 0f; nz = 1f
                }
            }
            push(x1, y1, z1, nx, ny, nz)
            push(x2, y2, z2, nx, ny, nz)
            push(x3, y3, z3, nx, ny, nz)
        }

        private fun push(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float) {
            data.add(x); data.add(y); data.add(z)
            data.add(nx); data.add(ny); data.add(nz)
        }

        /** Adds a contoured quad strip following Z(x) profile facing +Z. */
        fun addContouredStrip(
            xs: FloatArray,
            zs: FloatArray,
            yBottom: Float,
            yTop: Float,
            tiltBackZ: Float = 0f
        ) {
            for (i in 0 until xs.size - 1) {
                val x0 = xs[i]; val x1 = xs[i + 1]
                val z0 = zs[i]; val z1 = zs[i + 1]
                val t0 = z0 + tiltBackZ
                val t1 = z1 + tiltBackZ
                if (x1 >= x0) {
                    addTri(x0, yBottom, z0, x1, yBottom, z1, x1, yTop, t1)
                    addTri(x0, yBottom, z0, x1, yTop, t1, x0, yTop, t0)
                } else {
                    addTri(x1, yBottom, z1, x0, yBottom, z0, x0, yTop, t0)
                    addTri(x1, yBottom, z1, x0, yTop, t0, x1, yTop, t1)
                }
            }
        }

        /** Adds a flat centered rectangular stop bar facing +Z. */
        fun addCenterBar(halfW: Float, yBottom: Float, yTop: Float, z: Float, tiltTopZ: Float = 0f) {
            addContouredStrip(
                xs = floatArrayOf(-halfW, halfW),
                zs = floatArrayOf(z, z),
                yBottom = yBottom,
                yTop = yTop,
                tiltBackZ = tiltTopZ
            )
        }

        /** Adds a mirrored pair of rounded oval/circular taillight discs angled slightly with the rear quarter. */
        fun addMirroredOval(
            centerXAbs: Float,
            centerY: Float,
            centerZ: Float,
            radiusX: Float,
            radiusY: Float,
            yawOutRad: Float = 0f,
            pitchUpRad: Float = 0f,
            segments: Int = 16
        ) {
            for (side in intArrayOf(-1, 1)) {
                val cx = side * centerXAbs
                val yaw = side * yawOutRad
                val cosY = cos(yaw); val sinY = sin(yaw)
                val cosP = cos(pitchUpRad); val sinP = sin(pitchUpRad)

                // Outward normal for disc center
                val nx = sinY * cosP
                val ny = sinP
                val nz = cosY * cosP

                for (s in 0 until segments) {
                    val a0 = (s.toFloat() / segments) * (2f * PI.toFloat())
                    val a1 = ((s + 1).toFloat() / segments) * (2f * PI.toFloat())
                    val lx0 = cos(a0) * radiusX; val ly0 = sin(a0) * radiusY
                    val lx1 = cos(a1) * radiusX; val ly1 = sin(a1) * radiusY

                    // Rotate local (lx, ly, 0) by pitch around X then yaw around Y
                    val py0 = ly0 * cosP; val pz0 = -ly0 * sinP
                    val py1 = ly1 * cosP; val pz1 = -ly1 * sinP

                    val wx0 = cx + lx0 * cosY + pz0 * sinY
                    val wz0 = centerZ - lx0 * sinY + pz0 * cosY
                    val wx1 = cx + lx1 * cosY + pz1 * sinY
                    val wz1 = centerZ - lx1 * sinY + pz1 * cosY

                    addTri(
                        cx, centerY, centerZ,
                        wx0, centerY + py0, wz0,
                        wx1, centerY + py1, wz1,
                        nx, ny, nz
                    )
                }
            }
        }

        fun build(): MeshBuffers {
            val arr = data.toFloatArray()
            val buf = ByteBuffer.allocateDirect(maxOf(4, arr.size * 4))
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
            if (arr.isNotEmpty()) {
                buf.put(arr)
                buf.position(0)
            }
            return MeshBuffers(buf, arr.size / 6)
        }
    }

    fun buildForPreset(preset: CarPreset): CarTailLightMeshes {
        val run = TailBuilder()
        val brk = TailBuilder()

        when (preset) {
            CarPreset.PORSCHE_CARRERA_4S -> {
                // Full-width 911 Carrera 4S LED lightbar fitted 1.1 cm proud of rear glass contour
                run.addContouredStrip(
                    xs = floatArrayOf(-0.44f, -0.35f, -0.18f, 0.0f, 0.18f, 0.35f, 0.44f),
                    zs = floatArrayOf(2.172f, 2.198f, 2.210f, 2.214f, 2.210f, 2.198f, 2.172f),
                    yBottom = 0.696f,
                    yTop = 0.719f
                )
                // Left & right outer wing brake clusters + high-mount 3rd brake strip
                for (side in floatArrayOf(-1f, 1f)) {
                    brk.addContouredStrip(
                        xs = floatArrayOf(0.44f * side, 0.50f * side, 0.60f * side, 0.70f * side),
                        zs = floatArrayOf(2.173f, 2.138f, 2.044f, 1.968f),
                        yBottom = 0.691f,
                        yTop = 0.724f
                    )
                }
                brk.addCenterBar(halfW = 0.19f, yBottom = 0.814f, yTop = 0.832f, z = 2.016f, tiltTopZ = -0.004f)
            }

            CarPreset.PORSCHE_930_TURBO -> {
                // Classic 1975 930 Turbo center PORSCHE rear reflector + corner tail/stop housings (model forward=-Z, rear=+Z)
                run.addContouredStrip(
                    xs = floatArrayOf(-0.43f, -0.30f, -0.15f, 0.0f, 0.15f, 0.30f, 0.43f),
                    zs = floatArrayOf(1.972f, 1.976f, 1.985f, 1.988f, 1.985f, 1.976f, 1.972f),
                    yBottom = 0.503f,
                    yTop = 0.556f
                )
                for (side in floatArrayOf(-1f, 1f)) {
                    run.addContouredStrip(
                        xs = floatArrayOf(0.47f * side, 0.56f * side, 0.64f * side),
                        zs = floatArrayOf(1.958f, 1.936f, 1.910f),
                        yBottom = 0.499f,
                        yTop = 0.557f
                    )
                    brk.addContouredStrip(
                        xs = floatArrayOf(0.56f * side, 0.65f * side, 0.715f * side),
                        zs = floatArrayOf(1.939f, 1.912f, 1.828f),
                        yBottom = 0.501f,
                        yTop = 0.559f
                    )
                }
                // Subtle center decklid 3rd brake bar above rear grille
                brk.addCenterBar(halfW = 0.14f, yBottom = 0.742f, yTop = 0.760f, z = 1.622f, tiltTopZ = -0.008f)
            }

            CarPreset.JIOTTO_CASPITA -> {
                // Twin horizontal Group C rear lightbars in lower fascia + wing CHMSL + F1 center rain/brake lamp
                for (side in floatArrayOf(-1f, 1f)) {
                    run.addContouredStrip(
                        xs = floatArrayOf(0.425f * side, 0.52f * side, 0.63f * side),
                        zs = floatArrayOf(2.250f, 2.212f, 2.208f),
                        yBottom = 0.476f,
                        yTop = 0.518f
                    )
                    brk.addContouredStrip(
                        xs = floatArrayOf(0.625f * side, 0.75f * side, 0.855f * side),
                        zs = floatArrayOf(2.210f, 2.207f, 2.178f),
                        yBottom = 0.476f,
                        yTop = 0.522f
                    )
                }
                brk.addCenterBar(halfW = 0.155f, yBottom = 0.876f, yTop = 0.894f, z = 2.116f)
                brk.addCenterBar(halfW = 0.044f, yBottom = 0.248f, yTop = 0.296f, z = 2.226f)
            }

            CarPreset.FERRARI_550_BARCHETTA -> {
                // Signature quad circular Ferrari lenses (inner = running tail, outer = brake + high-mount 3rd brake)
                run.addMirroredOval(
                    centerXAbs = 0.455f,
                    centerY = 0.728f,
                    centerZ = 2.230f,
                    radiusX = 0.052f,
                    radiusY = 0.052f,
                    yawOutRad = 0.06f,
                    pitchUpRad = 0.06f
                )
                brk.addMirroredOval(
                    centerXAbs = 0.630f,
                    centerY = 0.728f,
                    centerZ = 2.206f,
                    radiusX = 0.056f,
                    radiusY = 0.056f,
                    yawOutRad = 0.16f,
                    pitchUpRad = 0.06f
                )
                brk.addCenterBar(halfW = 0.175f, yBottom = 0.874f, yTop = 0.894f, z = 2.184f, tiltTopZ = -0.006f)
            }

            CarPreset.BUGATTI_EB110 -> {
                // Twin oval EB110 Super Sport lenses inside rear grille + lower center F1 brake lamp
                run.addMirroredOval(
                    centerXAbs = 0.528f,
                    centerY = 0.678f,
                    centerZ = 2.144f,
                    radiusX = 0.054f,
                    radiusY = 0.052f,
                    yawOutRad = 0.04f
                )
                brk.addMirroredOval(
                    centerXAbs = 0.680f,
                    centerY = 0.678f,
                    centerZ = 2.138f,
                    radiusX = 0.058f,
                    radiusY = 0.054f,
                    yawOutRad = 0.10f
                )
                brk.addCenterBar(halfW = 0.085f, yBottom = 0.478f, yTop = 0.514f, z = 2.184f)
            }

            CarPreset.FERRARI_F50,
            CarPreset.LAMBORGHINI_COUNTACH -> {
                // F50 (b[20]) and Countach (b[11]) already possess complete dedicated 3D native rear tail/stop batches
            }
        }

        return CarTailLightMeshes(
            runningLights = run.build(),
            brakeLights = brk.build()
        )
    }
}
