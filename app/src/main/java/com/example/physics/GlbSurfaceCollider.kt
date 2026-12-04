package com.example.physics

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Fast uniform 2D XZ spatial-grid surface collider built from upward-facing triangles
 * of a parsed GLB model so cars and on-foot characters can drive/walk on imported 3D maps,
 * hills, bridges, and elevated road decks without falling through or getting trapped.
 */
class GlbSurfaceCollider private constructor(
    private val minX: Float,
    private val maxX: Float,
    private val minZ: Float,
    private val maxZ: Float,
    private val halfDiagLocal: Float,
    private val gridN: Int,
    private val cellSizeX: Float,
    private val cellSizeZ: Float,
    /** 9 floats per triangle: x0,y0,z0, x1,y1,z1, x2,y2,z2 */
    private val triCoords: FloatArray,
    private val triCount: Int,
    private val cellStarts: IntArray,
    private val cellCounts: IntArray,
    private val cellTriIndices: IntArray
) {

    fun sampleWorldHeight(
        wx: Float,
        wz: Float,
        placement: CustomGlbPlacement,
        maxWorldY: Float? = null
    ): Float? {
        if (triCount == 0) return null
        val scale = placement.scale.coerceAtLeast(0.01f)
        val dx = wx - placement.x
        val dz = wz - placement.z
        val maxRadWorld = (halfDiagLocal * scale) + 2.0f
        if (dx * dx + dz * dz > maxRadWorld * maxRadWorld) return null

        val cosB = cos(placement.yawRad)
        val sinB = sin(placement.yawRad)
        val lx = (dx * cosB - dz * sinB) / scale
        val lz = (dx * sinB + dz * cosB) / scale

        if (lx < minX - 0.1f || lx > maxX + 0.1f || lz < minZ - 0.1f || lz > maxZ + 0.1f) {
            return null
        }

        val gx = floor((lx - minX) / cellSizeX).toInt().coerceIn(0, gridN - 1)
        val gz = floor((lz - minZ) / cellSizeZ).toInt().coerceIn(0, gridN - 1)
        val cellIdx = gz * gridN + gx
        val count = cellCounts[cellIdx]
        if (count == 0) return null
        val start = cellStarts[cellIdx]

        var bestWorldY = Float.NEGATIVE_INFINITY
        var found = false

        for (i in 0 until count) {
            val tIdx = cellTriIndices[start + i]
            val base = tIdx * 9
            val x0 = triCoords[base]
            val y0 = triCoords[base + 1]
            val z0 = triCoords[base + 2]
            val x1 = triCoords[base + 3]
            val y1 = triCoords[base + 4]
            val z1 = triCoords[base + 5]
            val x2 = triCoords[base + 6]
            val y2 = triCoords[base + 7]
            val z2 = triCoords[base + 8]

            // Fast XZ AABB reject
            val tMinX = min(x0, min(x1, x2))
            if (lx < tMinX - 0.02f) continue
            val tMaxX = max(x0, max(x1, x2))
            if (lx > tMaxX + 0.02f) continue
            val tMinZ = min(z0, min(z1, z2))
            if (lz < tMinZ - 0.02f) continue
            val tMaxZ = max(z0, max(z1, z2))
            if (lz > tMaxZ + 0.02f) continue

            val v0x = x2 - x0
            val v0z = z2 - z0
            val v1x = x1 - x0
            val v1z = z1 - z0
            val v2x = lx - x0
            val v2z = lz - z0

            val denom = v0x * v1z - v1x * v0z
            if (abs(denom) < 1e-7f) continue
            val invD = 1f / denom
            val u = (v2x * v1z - v1x * v2z) * invD
            val v = (v0x * v2z - v2x * v0z) * invD
            if (u < -0.008f || v < -0.008f || u + v > 1.016f) continue

            val uc = u.coerceIn(0f, 1f)
            val vc = v.coerceIn(0f, 1f - uc)
            val localY = y0 + uc * (y2 - y0) + vc * (y1 - y0)
            val worldY = localY * scale + placement.offsetY
            if (!worldY.isFinite()) continue
            if (maxWorldY != null && worldY > maxWorldY) continue

            if (!found || worldY > bestWorldY) {
                bestWorldY = worldY
                found = true
            }
        }

        return if (found) bestWorldY else null
    }

    companion object {
        private const val DEFAULT_GRID_N = 48
        private const val MAX_COLLIDER_TRIS = 260_000

        fun build(model: ParsedGlbModel): GlbSurfaceCollider {
            var totalUpwardEst = 0
            for (b in model.batches) {
                totalUpwardEst += b.triangleCount
            }
            val stride = max(1, (totalUpwardEst + MAX_COLLIDER_TRIS - 1) / MAX_COLLIDER_TRIS)

            var cap = min(MAX_COLLIDER_TRIS, max(256, totalUpwardEst / stride))
            var coords = FloatArray(cap * 9)
            var count = 0

            var minX = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var minZ = Float.POSITIVE_INFINITY
            var maxZ = Float.NEGATIVE_INFINITY

            var triOrdinal = 0
            for (batch in model.batches) {
                val verts = batch.vertices
                val indices = batch.indices
                val batchTriCount = batch.triangleCount
                for (t in 0 until batchTriCount) {
                    if (triOrdinal++ % stride != 0) continue
                    val i0: Int
                    val i1: Int
                    val i2: Int
                    if (indices != null) {
                        val b = t * 3
                        i0 = (indices[b].toInt() and 0xFFFF) * 8
                        i1 = (indices[b + 1].toInt() and 0xFFFF) * 8
                        i2 = (indices[b + 2].toInt() and 0xFFFF) * 8
                    } else {
                        val b = t * 24
                        i0 = b
                        i1 = b + 8
                        i2 = b + 16
                    }
                    if (i0 + 2 >= verts.size || i1 + 2 >= verts.size || i2 + 2 >= verts.size) continue

                    val x0 = verts[i0]; val y0 = verts[i0 + 1]; val z0 = verts[i0 + 2]
                    val x1 = verts[i1]; val y1 = verts[i1 + 1]; val z1 = verts[i1 + 2]
                    val x2 = verts[i2]; val y2 = verts[i2 + 1]; val z2 = verts[i2 + 2]

                    val ux = x1 - x0; val uy = y1 - y0; val uz = z1 - z0
                    val vx = x2 - x0; val vy = y2 - y0; val vz = z2 - z0
                    val nx = uy * vz - uz * vy
                    val ny = uz * vx - ux * vz
                    val nz = ux * vy - uy * vx
                    val lenSq = nx * nx + ny * ny + nz * nz
                    if (lenSq < 1e-9f) continue

                    // Accept upward-facing triangles (and double-sided horizontal floors regardless of winding)
                    val upDot = ny / sqrt(lenSq)
                    val acceptable = if (batch.isDoubleSided) abs(upDot) >= 0.38f else upDot >= 0.38f
                    if (!acceptable) continue

                    if (count >= cap) {
                        if (cap >= MAX_COLLIDER_TRIS) break
                        cap = min(MAX_COLLIDER_TRIS, cap * 2)
                        coords = coords.copyOf(cap * 9)
                    }

                    val dst = count * 9
                    coords[dst] = x0; coords[dst + 1] = y0; coords[dst + 2] = z0
                    coords[dst + 3] = x1; coords[dst + 4] = y1; coords[dst + 5] = z1
                    coords[dst + 6] = x2; coords[dst + 7] = y2; coords[dst + 8] = z2
                    count++

                    minX = min(minX, min(x0, min(x1, x2)))
                    maxX = max(maxX, max(x0, max(x1, x2)))
                    minZ = min(minZ, min(z0, min(z1, z2)))
                    maxZ = max(maxZ, max(z0, max(z1, z2)))
                }
                if (count >= MAX_COLLIDER_TRIS) break
            }

            if (count == 0 || !minX.isFinite()) {
                return GlbSurfaceCollider(
                    minX = 0f, maxX = 0f, minZ = 0f, maxZ = 0f,
                    halfDiagLocal = 0f,
                    gridN = 1,
                    cellSizeX = 1f,
                    cellSizeZ = 1f,
                    triCoords = FloatArray(0),
                    triCount = 0,
                    cellStarts = IntArray(1),
                    cellCounts = IntArray(1),
                    cellTriIndices = IntArray(0)
                )
            }

            val finalCoords = if (coords.size == count * 9) coords else coords.copyOf(count * 9)
            val spanX = (maxX - minX).coerceAtLeast(1f)
            val spanZ = (maxZ - minZ).coerceAtLeast(1f)
            val halfMax = max(abs(minX), max(abs(maxX), max(abs(minZ), abs(maxZ))))
            val halfDiag = halfMax * 1.42f

            val gridN = DEFAULT_GRID_N
            val totalCells = gridN * gridN
            val cellSizeX = spanX / gridN
            val cellSizeZ = spanZ / gridN
            val counts = IntArray(totalCells)

            // Pass 1: count triangle references per grid cell
            for (t in 0 until count) {
                val base = t * 9
                val tMinX = min(finalCoords[base], min(finalCoords[base + 3], finalCoords[base + 6]))
                val tMaxX = max(finalCoords[base], max(finalCoords[base + 3], finalCoords[base + 6]))
                val tMinZ = min(finalCoords[base + 2], min(finalCoords[base + 5], finalCoords[base + 8]))
                val tMaxZ = max(finalCoords[base + 2], max(finalCoords[base + 5], finalCoords[base + 8]))

                val gx0 = floor((tMinX - minX) / cellSizeX).toInt().coerceIn(0, gridN - 1)
                val gx1 = floor((tMaxX - minX) / cellSizeX).toInt().coerceIn(0, gridN - 1)
                val gz0 = floor((tMinZ - minZ) / cellSizeZ).toInt().coerceIn(0, gridN - 1)
                val gz1 = floor((tMaxZ - minZ) / cellSizeZ).toInt().coerceIn(0, gridN - 1)

                for (gz in gz0..gz1) {
                    val rowOff = gz * gridN
                    for (gx in gx0..gx1) {
                        counts[rowOff + gx]++
                    }
                }
            }

            val starts = IntArray(totalCells)
            var running = 0
            for (c in 0 until totalCells) {
                starts[c] = running
                running += counts[c]
            }

            val flatIndices = IntArray(running)
            val cursors = starts.copyOf()

            // Pass 2: scatter triangle indices into cell buckets
            for (t in 0 until count) {
                val base = t * 9
                val tMinX = min(finalCoords[base], min(finalCoords[base + 3], finalCoords[base + 6]))
                val tMaxX = max(finalCoords[base], max(finalCoords[base + 3], finalCoords[base + 6]))
                val tMinZ = min(finalCoords[base + 2], min(finalCoords[base + 5], finalCoords[base + 8]))
                val tMaxZ = max(finalCoords[base + 2], max(finalCoords[base + 5], finalCoords[base + 8]))

                val gx0 = floor((tMinX - minX) / cellSizeX).toInt().coerceIn(0, gridN - 1)
                val gx1 = floor((tMaxX - minX) / cellSizeX).toInt().coerceIn(0, gridN - 1)
                val gz0 = floor((tMinZ - minZ) / cellSizeZ).toInt().coerceIn(0, gridN - 1)
                val gz1 = floor((tMaxZ - minZ) / cellSizeZ).toInt().coerceIn(0, gridN - 1)

                for (gz in gz0..gz1) {
                    val rowOff = gz * gridN
                    for (gx in gx0..gx1) {
                        val cell = rowOff + gx
                        flatIndices[cursors[cell]++] = t
                    }
                }
            }

            return GlbSurfaceCollider(
                minX = minX,
                maxX = maxX,
                minZ = minZ,
                maxZ = maxZ,
                halfDiagLocal = halfDiag,
                gridN = gridN,
                cellSizeX = cellSizeX,
                cellSizeZ = cellSizeZ,
                triCoords = finalCoords,
                triCount = count,
                cellStarts = starts,
                cellCounts = counts,
                cellTriIndices = flatIndices
            )
        }
    }
}
