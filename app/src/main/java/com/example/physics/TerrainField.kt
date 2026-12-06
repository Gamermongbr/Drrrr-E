package com.example.physics

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Editable 3D terrain heightfield covering [-360m, +360m] at 6.0m vertex resolution (121x121 = 14,641 vertices).
 * Fits within 16-bit GL_UNSIGNED_SHORT indices for single-draw-call rendering while giving smooth hills,
 * valleys, mountain passes, and GTA-style road elevation changes.
 */
class TerrainField(
    val heights: FloatArray = FloatArray(GRID_SIZE * GRID_SIZE)
) {
    val isFlat: Boolean
    val minHeight: Float
    val maxHeight: Float

    init {
        var flat = true
        var minH = 0f
        var maxH = 0f
        for (h in heights) {
            if (abs(h) > 0.015f) flat = false
            if (h < minH) minH = h
            if (h > maxH) maxH = h
        }
        isFlat = flat
        minHeight = minH
        maxHeight = maxH
    }

    fun gridX(ix: Int): Float = -HALF_SPAN + ix * CELL_SIZE
    fun gridZ(iz: Int): Float = -HALF_SPAN + iz * CELL_SIZE

    fun getHeightAtIndex(ix: Int, iz: Int): Float {
        val cx = ix.coerceIn(0, GRID_SIZE - 1)
        val cz = iz.coerceIn(0, GRID_SIZE - 1)
        return heights[cz * GRID_SIZE + cx]
    }

    /**
     * Smooth bilinear elevation sample at arbitrary world (wx, wz).
     * Smoothly tapers to 0.0m between 336m and 360m so terrain edges meet the outer ground seam cleanly.
     */
    fun sampleHeight(wx: Float, wz: Float): Float {
        if (isFlat) return 0f
        val ax = abs(wx)
        val az = abs(wz)
        if (ax >= HALF_SPAN || az >= HALF_SPAN) return 0f

        val fx = ((wx + HALF_SPAN) / CELL_SIZE).coerceIn(0f, (GRID_SIZE - 1).toFloat())
        val fz = ((wz + HALF_SPAN) / CELL_SIZE).coerceIn(0f, (GRID_SIZE - 1).toFloat())

        val ix0 = floor(fx).toInt().coerceIn(0, GRID_SIZE - 2)
        val iz0 = floor(fz).toInt().coerceIn(0, GRID_SIZE - 2)
        val tx = (fx - ix0).coerceIn(0f, 1f)
        val tz = (fz - iz0).coerceIn(0f, 1f)

        val h00 = heights[iz0 * GRID_SIZE + ix0]
        val h10 = heights[iz0 * GRID_SIZE + ix0 + 1]
        val h01 = heights[(iz0 + 1) * GRID_SIZE + ix0]
        val h11 = heights[(iz0 + 1) * GRID_SIZE + ix0 + 1]

        val hx0 = h00 + (h10 - h00) * tx
        val hx1 = h01 + (h11 - h01) * tx
        val raw = hx0 + (hx1 - hx0) * tz

        val maxCoord = max(ax, az)
        return if (maxCoord <= TAPER_START) {
            raw
        } else {
            val edgeT = ((HALF_SPAN - maxCoord) / (HALF_SPAN - TAPER_START)).coerceIn(0f, 1f)
            val smoothEdge = edgeT * edgeT * (3f - 2f * edgeT)
            raw * smoothEdge
        }
    }

    fun sampleNormal(wx: Float, wz: Float): Triple<Float, Float, Float> {
        if (isFlat) return Triple(0f, 1f, 0f)
        val eps = 1.8f
        val hL = sampleHeight(wx - eps, wz)
        val hR = sampleHeight(wx + eps, wz)
        val hD = sampleHeight(wx, wz - eps)
        val hU = sampleHeight(wx, wz + eps)
        var nx = hL - hR
        var ny = 2f * eps
        var nz = hD - hU
        val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
        nx /= len; ny /= len; nz /= len
        return Triple(nx, ny, nz)
    }

    /**
     * Intersects a world-space camera ray against the 3D terrain heightfield (and y=0 outside +/-HALF_SPAN).
     */
    fun rayIntersectXZ(
        cx: Float,
        cy: Float,
        cz: Float,
        dirX: Float,
        dirY: Float,
        dirZ: Float
    ): Vec2 {
        val safeDirY = min(-0.045f, dirY)
        if (isFlat) {
            val tFlat = (-cy / safeDirY).coerceIn(1f, 3500f)
            return Vec2(
                (cx + dirX * tFlat).coerceIn(-5000f, 5000f),
                (cz + dirZ * tFlat).coerceIn(-5000f, 5000f)
            )
        }

        val step = 8f
        var prevT = 1f
        var t = step
        while (t <= 1800f) {
            val rx = cx + dirX * t
            val ry = cy + safeDirY * t
            val rz = cz + dirZ * t
            val h = sampleHeight(rx, rz)
            if (ry <= h) {
                var lo = prevT
                var hi = t
                for (iter in 0 until 7) {
                    val mid = 0.5f * (lo + hi)
                    val mx = cx + dirX * mid
                    val my = cy + safeDirY * mid
                    val mz = cz + dirZ * mid
                    if (my <= sampleHeight(mx, mz)) {
                        hi = mid
                    } else {
                        lo = mid
                    }
                }
                val hitT = 0.5f * (lo + hi)
                return Vec2(
                    (cx + dirX * hitT).coerceIn(-5000f, 5000f),
                    (cz + dirZ * hitT).coerceIn(-5000f, 5000f)
                )
            }
            prevT = t
            t += step
        }

        val fallbackT = (-cy / safeDirY).coerceIn(1f, 3500f)
        return Vec2(
            (cx + dirX * fallbackT).coerceIn(-5000f, 5000f),
            (cz + dirZ * fallbackT).coerceIn(-5000f, 5000f)
        )
    }

    fun applyBrush(
        wx: Float,
        wz: Float,
        mode: TerrainBrushMode,
        radius: Float,
        strength: Float,
        flattenTargetY: Float = 0f
    ): TerrainField {
        val r = radius.coerceIn(6f, 110f)
        val str = strength.coerceIn(0.2f, 12f)
        val next = heights.copyOf()

        val minIx = floor(((wx - r + HALF_SPAN) / CELL_SIZE)).toInt().coerceIn(1, GRID_SIZE - 2)
        val maxIx = floor(((wx + r + HALF_SPAN) / CELL_SIZE)).toInt().coerceIn(1, GRID_SIZE - 2)
        val minIz = floor(((wz - r + HALF_SPAN) / CELL_SIZE)).toInt().coerceIn(1, GRID_SIZE - 2)
        val maxIz = floor(((wz + r + HALF_SPAN) / CELL_SIZE)).toInt().coerceIn(1, GRID_SIZE - 2)

        val rSq = r * r
        for (iz in minIz..maxIz) {
            val gz = gridZ(iz)
            val dz = gz - wz
            val rowOff = iz * GRID_SIZE
            for (ix in minIx..maxIx) {
                val gx = gridX(ix)
                val dx = gx - wx
                val dSq = dx * dx + dz * dz
                if (dSq > rSq) continue
                val d = sqrt(dSq)
                val u = (d / r).coerceIn(0f, 1f)
                val falloff = 0.5f + 0.5f * cos(PI.toFloat() * u)
                val idx = rowOff + ix
                val cur = heights[idx]

                // Taper strength near map boundary so edges stay anchored at 0m
                val edgeDist = min(HALF_SPAN - abs(gx), HALF_SPAN - abs(gz))
                val edgeScale = (edgeDist / 24f).coerceIn(0f, 1f)

                val updated = when (mode) {
                    TerrainBrushMode.RAISE -> cur + str * falloff * edgeScale
                    TerrainBrushMode.LOWER -> cur - str * falloff * edgeScale
                    TerrainBrushMode.FLATTEN -> {
                        val blend = (0.38f * (str / 3.5f).coerceIn(0.2f, 1.8f) * falloff * edgeScale).coerceIn(0f, 0.92f)
                        cur + (flattenTargetY - cur) * blend
                    }
                    TerrainBrushMode.SMOOTH -> {
                        val avg = (
                            heights[idx - 1] +
                                heights[idx + 1] +
                                heights[idx - GRID_SIZE] +
                                heights[idx + GRID_SIZE] +
                                cur * 2f
                            ) / 6f
                        val blend = (0.55f * (str / 3.5f).coerceIn(0.2f, 1.5f) * falloff * edgeScale).coerceIn(0f, 0.95f)
                        cur + (avg - cur) * blend
                    }
                }
                next[idx] = updated.coerceIn(MIN_ALTITUDE, MAX_ALTITUDE)
            }
        }
        return TerrainField(next)
    }

    /**
     * Generates a dramatic GTA-style mountain range + valley + winding hillclimb slopes
     * while keeping a driveable starter valley near the center.
     */
    fun applyMountainPreset(): TerrainField {
        val next = FloatArray(GRID_SIZE * GRID_SIZE)
        for (iz in 1 until GRID_SIZE - 1) {
            val z = gridZ(iz)
            val rowOff = iz * GRID_SIZE
            for (ix in 1 until GRID_SIZE - 1) {
                val x = gridX(ix)
                val distCenter = sqrt(x * x + z * z)
                val edgeFade = ((HALF_SPAN - max(abs(x), abs(z))) / 36f).coerceIn(0f, 1f)

                // Smooth undulating base hills + dramatic outer mountain peaks
                val ridge1 = sin(x * 0.021f + 0.4f) * cos(z * 0.019f - 0.3f) * 14f
                val ridge2 = sin((x + z) * 0.034f) * 6.5f
                val domeA = expHill(x, z, -125f, -110f, 92f, 44f)
                val domeB = expHill(x, z, 138f, -95f, 88f, 38f)
                val domeC = expHill(x, z, 115f, 128f, 95f, 34f)
                val valleyDip = -expHill(x, z, -95f, 105f, 75f, 11f)
                val centerPlateauMask = ((distCenter - 32f) / 48f).coerceIn(0.18f, 1f)

                val h = (ridge1 + ridge2 + domeA + domeB + domeC + valleyDip) * centerPlateauMask * edgeFade
                next[rowOff + ix] = h.coerceIn(MIN_ALTITUDE, MAX_ALTITUDE)
            }
        }
        return TerrainField(next)
    }

    fun applyRollingHillsPreset(): TerrainField {
        val next = FloatArray(GRID_SIZE * GRID_SIZE)
        for (iz in 1 until GRID_SIZE - 1) {
            val z = gridZ(iz)
            val rowOff = iz * GRID_SIZE
            for (ix in 1 until GRID_SIZE - 1) {
                val x = gridX(ix)
                val edgeFade = ((HALF_SPAN - max(abs(x), abs(z))) / 32f).coerceIn(0f, 1f)
                val wave = sin(x * 0.028f) * cos(z * 0.026f) * 10.5f +
                    sin((x - z) * 0.045f) * 3.8f +
                    expHill(x, z, 82f, -76f, 64f, 14f)
                next[rowOff + ix] = (wave * edgeFade).coerceIn(MIN_ALTITUDE, MAX_ALTITUDE)
            }
        }
        return TerrainField(next)
    }

    /**
     * Compact sparse pairs `[gridIndex, height]` for fast JSON storage.
     */
    fun encodeSparseEntries(): List<Pair<Int, Float>> {
        if (isFlat) return emptyList()
        val out = ArrayList<Pair<Int, Float>>(256)
        for (i in heights.indices) {
            val h = heights[i]
            if (abs(h) > 0.02f) {
                val q = (h * 100f).roundToInt() / 100f
                if (abs(q) > 0.02f) {
                    out.add(i to q)
                }
            }
        }
        return out
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TerrainField) return false
        return heights.contentEquals(other.heights)
    }

    override fun hashCode(): Int = heights.contentHashCode()

    companion object {
        const val HALF_SPAN = 360f
        const val CELL_SIZE = 6.0f
        const val GRID_SIZE = 121 // 121 * 6 - 6 = 720m (-360..+360)
        const val TAPER_START = 336f
        const val MIN_ALTITUDE = -22f
        const val MAX_ALTITUDE = 68f

        val FLAT = TerrainField()

        fun fromSparseEntries(entries: List<Pair<Int, Float>>): TerrainField {
            if (entries.isEmpty()) return FLAT
            val arr = FloatArray(GRID_SIZE * GRID_SIZE)
            for ((idx, h) in entries) {
                if (idx in arr.indices && h.isFinite()) {
                    arr[idx] = h.coerceIn(MIN_ALTITUDE, MAX_ALTITUDE)
                }
            }
            return TerrainField(arr)
        }

        private fun expHill(x: Float, z: Float, cx: Float, cz: Float, radius: Float, height: Float): Float {
            val dx = x - cx
            val dz = z - cz
            val dSq = dx * dx + dz * dz
            val rSq = radius * radius
            if (dSq >= rSq) return 0f
            val u = sqrt(dSq) / radius
            val w = 0.5f + 0.5f * cos(PI.toFloat() * u)
            return height * w * w
        }
    }
}
