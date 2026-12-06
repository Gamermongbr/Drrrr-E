package com.example.render

import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLUtils
import com.example.physics.RoadType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.sqrt

data class WorldTextures(
    val normalTexId: Int,
    val pitchTexId: Int,
    val mudTexId: Int,
    val highwayTexId: Int,
    val nationalWayTexId: Int,
    val junctionPlazaTexId: Int,
    val mudJunctionPlazaTexId: Int,
    val junctionArmTexId: Int,
    val buildingTexId: Int
) {
    fun texForRoadType(type: RoadType): Int = when (type) {
        RoadType.NORMAL -> normalTexId
        RoadType.PITCH -> pitchTexId
        RoadType.MUD -> mudTexId
        RoadType.HIGHWAY -> highwayTexId
        RoadType.NATIONAL_WAY -> nationalWayTexId
    }
}

object WorldTextureFactory {

    fun createAll(): WorldTextures {
        return WorldTextures(
            normalTexId = uploadBitmapTexture(generateNormalRoadBitmap(512), repeatV = true),
            pitchTexId = uploadBitmapTexture(generatePitchRoadBitmap(512), repeatV = true),
            mudTexId = uploadBitmapTexture(generateMudRoadBitmap(256), repeatV = true),
            highwayTexId = uploadBitmapTexture(generateHighwayRoadBitmap(512), repeatV = true),
            nationalWayTexId = uploadBitmapTexture(generateNationalWayRoadBitmap(512), repeatV = true),
            junctionPlazaTexId = uploadBitmapTexture(generateJunctionPlazaBitmap(256), repeatV = false),
            mudJunctionPlazaTexId = uploadBitmapTexture(generateMudJunctionPlazaBitmap(256), repeatV = false),
            junctionArmTexId = uploadBitmapTexture(generateJunctionArmBitmap(256), repeatV = false),
            buildingTexId = uploadBitmapTexture(generateBuildingBitmap(512), repeatV = true, repeatU = true)
        )
    }

    private fun uploadBitmapTexture(bmp: Bitmap, repeatV: Boolean, repeatU: Boolean = false): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        val texId = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(
            GLES20.GL_TEXTURE_2D,
            GLES20.GL_TEXTURE_WRAP_S,
            if (repeatU) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
        )
        GLES20.glTexParameteri(
            GLES20.GL_TEXTURE_2D,
            GLES20.GL_TEXTURE_WRAP_T,
            if (repeatV) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
        )
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        bmp.recycle()
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        return texId
    }

    /**
     * Multi-octave asphalt mineral aggregate + bitumen patchiness + subtle crack veins.
     * Returns delta intensity around ~[-24..+24] plus optional bright quartz flecks.
     */
    private fun sampleAsphaltDelta(px: Int, py: Int, size: Int, aggregateScale: Float = 1.0f): Float {
        val wrap = size - 1
        val patch = (smoothNoiseWrap(px * 0.035f, py * 0.035f, wrap / 14) - 0.5f) * 16f
        val midGrain = (smoothNoiseWrap(px * 0.19f, py * 0.19f, wrap / 4) - 0.5f) * 12f * aggregateScale
        val chipRnd = hash2(px, py)
        val stoneChip = when {
            chipRnd > 0.935f -> 20f * aggregateScale
            chipRnd < 0.09f -> -16f * aggregateScale
            else -> (chipRnd - 0.5f) * 11f * aggregateScale
        }
        // Subtle branching bitumen crack vein (smooth periodic tileable along V)
        val warp = (smoothNoiseWrap(px * 0.055f, py * 0.055f, wrap / 10) - 0.5f) * 2.4f
        val ridge = abs(smoothNoiseWrap(px * 0.042f + warp, py * 0.042f + warp * 0.6f, wrap / 12) - 0.5f)
        val crack = if (ridge < 0.017f) -(1f - ridge / 0.017f) * 19f else 0f
        return patch + midGrain + stoneChip + crack
    }

    /**
     * Normal City Street: 2 lanes, brushed concrete sidewalks with expansion joints & curb grime,
     * aggregate asphalt with subtle cracks & dual smooth tire-wear tracks, weathered lane markings.
     */
    private fun generateNormalRoadBitmap(size: Int): Bitmap {
        val pixels = IntArray(size * size)
        for (py in 0 until size) {
            val v = py.toFloat() / size.toFloat()
            val vDash = (v * 2f) % 1f
            for (px in 0 until size) {
                val u = px.toFloat() / size.toFloat()
                val asp = sampleAsphaltDelta(px, py, size, aggregateScale = 1.05f)
                val fine = (hash2(px, py) - 0.5f) * 9f

                var r: Float
                var g: Float
                var b: Float

                if (u < 0.085f || u > 0.915f) {
                    val seamDist = py % 64
                    val seam = if (seamDist < 2) -20f else if (seamDist == 2) 6f else 0f
                    val curbLip = if (u in 0.072f..0.085f || u in 0.915f..0.928f) -26f else 0f
                    val slabVar = (smoothNoiseWrap(px * 0.06f, py * 0.06f, 32) - 0.5f) * 14f
                    val brush = (hash2(px, py / 2) - 0.5f) * 8f
                    r = 152f + slabVar + brush + seam + curbLip
                    g = 156f + slabVar + brush + seam + curbLip
                    b = 162f + slabVar + brush + seam + curbLip
                } else {
                    val trackL = expFalloff(abs(u - 0.295f), 0.105f)
                    val trackR = expFalloff(abs(u - 0.705f), 0.105f)
                    val tirePolish = (trackL + trackR).coerceIn(0f, 1f) * 9.5f
                    val gutterEdge = (expFalloff(abs(u - 0.090f), 0.032f) + expFalloff(abs(u - 0.910f), 0.032f)) * 11f
                    val oilSpot = expFalloff(abs(u - 0.50f), 0.055f) * (smoothNoiseWrap(px * 0.04f, py * 0.04f, 20)) * 7f

                    r = 49f + asp - tirePolish - gutterEdge - oilSpot
                    g = 52f + asp - tirePolish - gutterEdge - oilSpot
                    b = 58f + asp - tirePolish * 0.75f - gutterEdge - oilSpot * 0.7f

                    // Slightly weathered crisp outer edge lines
                    if (u in 0.104f..0.123f || u in 0.877f..0.896f) {
                        val bleed = (0.88f + (hash2(px, py) - 0.5f) * 0.14f).coerceIn(0.72f, 0.96f)
                        r = lerp(r, 230f + fine * 0.4f, bleed)
                        g = lerp(g, 234f + fine * 0.4f, bleed)
                        b = lerp(b, 238f + fine * 0.4f, bleed)
                    }

                    // Dashed amber centerline
                    if (u in 0.486f..0.514f && vDash in 0.14f..0.68f) {
                        val bleed = (0.90f + (hash2(px, py) - 0.5f) * 0.12f).coerceIn(0.74f, 0.97f)
                        r = lerp(r, 236f + fine * 0.35f, bleed)
                        g = lerp(g, 180f + fine * 0.35f, bleed)
                        b = lerp(b, 48f + fine * 0.25f, bleed)
                    }
                }
                pixels[py * size + px] = packArgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    /**
     * Pitch Road: Fresh dark coal-tar / micro-macadam blacktop with aggregate sheen & crisp markings.
     */
    private fun generatePitchRoadBitmap(size: Int): Bitmap {
        val pixels = IntArray(size * size)
        for (py in 0 until size) {
            val v = py.toFloat() / size.toFloat()
            val vDash = (v * 2f) % 1f
            for (px in 0 until size) {
                val u = px.toFloat() / size.toFloat()
                val asp = sampleAsphaltDelta(px, py, size, aggregateScale = 0.88f)
                val fine = (hash2(px, py) - 0.5f) * 7f

                val trackL = expFalloff(abs(u - 0.31f), 0.095f)
                val trackR = expFalloff(abs(u - 0.69f), 0.095f)
                val tarSheen = (trackL + trackR).coerceIn(0f, 1f) * 6.5f
                val gravelVerge = (expFalloff(abs(u - 0.015f), 0.045f) + expFalloff(abs(u - 0.985f), 0.045f))

                var r = 30f + asp * 0.85f - tarSheen + gravelVerge * 10f
                var g = 32f + asp * 0.85f - tarSheen + gravelVerge * 9f
                var b = 38f + asp * 0.85f - tarSheen * 0.7f + gravelVerge * 6f

                if (u in 0.052f..0.068f || u in 0.932f..0.948f) {
                    val bleed = 0.92f
                    r = lerp(r, 226f + fine * 0.3f, bleed)
                    g = lerp(g, 230f + fine * 0.3f, bleed)
                    b = lerp(b, 236f + fine * 0.3f, bleed)
                }
                if (u in 0.488f..0.512f && vDash in 0.16f..0.64f) {
                    val bleed = 0.92f
                    r = lerp(r, 236f + fine * 0.3f, bleed)
                    g = lerp(g, 204f + fine * 0.3f, bleed)
                    b = lerp(b, 72f + fine * 0.2f, bleed)
                }
                pixels[py * size + px] = packArgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    /**
     * Mud Road: Unpaved dirt & compacted clay off-road trail with organic noisy grass verges,
     * damp darker twin tire ruts, scattered gravel stones & dry center crown.
     */
    private fun generateMudRoadBitmap(size: Int): Bitmap {
        val pixels = IntArray(size * size)
        for (py in 0 until size) {
            for (px in 0 until size) {
                val u = px.toFloat() / size.toFloat()
                val edgeWarp = (smoothNoiseWrap(px * 0.08f, py * 0.08f, 32) - 0.5f) * 0.045f
                val uW = u + edgeWarp
                val grain = (hash2(px, py) - 0.5f) * 20f
                val clod = (smoothNoiseWrap(px * 0.11f, py * 0.11f, 32) - 0.5f) * 26f
                val macro = (smoothNoiseWrap(px * 0.038f, py * 0.038f, 16) - 0.5f) * 18f
                val pebble = if (hash2(px / 2, py / 2) > 0.905f) 22f else 0f

                val rutL = expFalloff(abs(uW - 0.30f), 0.105f)
                val rutR = expFalloff(abs(uW - 0.70f), 0.105f)
                val rutFactor = (rutL + rutR).coerceIn(0f, 1f)
                val vergeBlend = ((0.11f - uW) / 0.06f).coerceIn(0f, 1f).coerceAtLeast(((uW - 0.89f) / 0.06f).coerceIn(0f, 1f))

                val dirtR = 126f - rutFactor * 30f + grain + clod + macro + pebble * 0.75f
                val dirtG = 93f - rutFactor * 25f + grain * 0.85f + clod * 0.82f + macro * 0.8f + pebble * 0.65f
                val dirtB = 64f - rutFactor * 18f + grain * 0.7f + clod * 0.65f + macro * 0.6f + pebble * 0.55f

                val mossR = 86f + grain * 0.7f + clod * 0.6f
                val mossG = 92f + grain * 0.75f + clod * 0.65f
                val mossB = 56f + grain * 0.55f + clod * 0.5f

                val r = lerp(dirtR, mossR, vergeBlend)
                val g = lerp(dirtG, mossG, vergeBlend)
                val b = lerp(dirtB, mossB, vergeBlend)
                pixels[py * size + px] = packArgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    /**
     * Highway: 4-lane divided expressway with concrete jersey shoulders, weathered tarmac lanes,
     * twin solid yellow median, and dashed white lane dividers.
     */
    private fun generateHighwayRoadBitmap(size: Int): Bitmap {
        val pixels = IntArray(size * size)
        for (py in 0 until size) {
            val v = py.toFloat() / size.toFloat()
            val vDash = (v * 3f) % 1f
            for (px in 0 until size) {
                val u = px.toFloat() / size.toFloat()
                val asp = sampleAsphaltDelta(px, py, size, aggregateScale = 0.96f)
                val fine = (hash2(px, py) - 0.5f) * 8f

                var r: Float
                var g: Float
                var b: Float

                if (u < 0.055f || u > 0.945f) {
                    val seamDist = py % 96
                    val seam = if (seamDist < 2) -20f else if (seamDist == 2) 6f else 0f
                    val slab = (smoothNoiseWrap(px * 0.05f, py * 0.05f, 32) - 0.5f) * 12f
                    r = 165f + slab + fine * 0.5f + seam
                    g = 168f + slab + fine * 0.5f + seam
                    b = 174f + slab + fine * 0.5f + seam
                } else {
                    val wear = (expFalloff(abs(u - 0.185f), 0.06f) +
                        expFalloff(abs(u - 0.39f), 0.06f) +
                        expFalloff(abs(u - 0.61f), 0.06f) +
                        expFalloff(abs(u - 0.815f), 0.06f)).coerceIn(0f, 1f) * 8.5f
                    val gutter = (expFalloff(abs(u - 0.06f), 0.025f) + expFalloff(abs(u - 0.94f), 0.025f)) * 9f
                    r = 45f + asp - wear - gutter
                    g = 48f + asp - wear - gutter
                    b = 54f + asp - wear * 0.75f - gutter

                    if (u in 0.074f..0.088f || u in 0.912f..0.926f) {
                        r = lerp(r, 232f + fine * 0.3f, 0.92f)
                        g = lerp(g, 236f + fine * 0.3f, 0.92f)
                        b = lerp(b, 240f + fine * 0.3f, 0.92f)
                    }
                    if ((u in 0.282f..0.296f || u in 0.704f..0.718f) && vDash in 0.14f..0.58f) {
                        r = lerp(r, 230f + fine * 0.3f, 0.90f)
                        g = lerp(g, 234f + fine * 0.3f, 0.90f)
                        b = lerp(b, 238f + fine * 0.3f, 0.90f)
                    }
                    if (u in 0.478f..0.491f || u in 0.509f..0.522f) {
                        r = lerp(r, 238f + fine * 0.3f, 0.93f)
                        g = lerp(g, 180f + fine * 0.3f, 0.93f)
                        b = lerp(b, 44f + fine * 0.2f, 0.93f)
                    }
                }
                pixels[py * size + px] = packArgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    /**
     * National Way: Wide 4-lane trunk corridor with grooved rumble breakdown shoulders,
     * brushed concrete jersey parapets, and central median barrier band.
     */
    private fun generateNationalWayRoadBitmap(size: Int): Bitmap {
        val pixels = IntArray(size * size)
        for (py in 0 until size) {
            val v = py.toFloat() / size.toFloat()
            val vDash = (v * 3f) % 1f
            for (px in 0 until size) {
                val u = px.toFloat() / size.toFloat()
                val asp = sampleAsphaltDelta(px, py, size, aggregateScale = 0.92f)
                val fine = (hash2(px, py) - 0.5f) * 8f

                var r: Float
                var g: Float
                var b: Float

                if (u < 0.042f || u > 0.958f) {
                    val seam = if (py % 80 < 2) -20f else 0f
                    val slab = (smoothNoiseWrap(px * 0.05f, py * 0.05f, 32) - 0.5f) * 12f
                    r = 174f + slab + fine * 0.45f + seam
                    g = 176f + slab + fine * 0.45f + seam
                    b = 182f + slab + fine * 0.45f + seam
                } else if (u < 0.115f || u > 0.885f) {
                    val rumble = if ((u in 0.100f..0.112f || u in 0.888f..0.900f) && (py / 8) % 2 == 0) -15f else 0f
                    r = 55f + asp * 0.85f + rumble
                    g = 57f + asp * 0.85f + rumble
                    b = 63f + asp * 0.85f + rumble
                } else {
                    val wear = (expFalloff(abs(u - 0.215f), 0.055f) +
                        expFalloff(abs(u - 0.40f), 0.055f) +
                        expFalloff(abs(u - 0.60f), 0.055f) +
                        expFalloff(abs(u - 0.785f), 0.055f)).coerceIn(0f, 1f) * 8f
                    r = 40f + asp - wear
                    g = 43f + asp - wear
                    b = 50f + asp - wear * 0.75f

                    if (u in 0.115f..0.130f || u in 0.870f..0.885f) {
                        r = lerp(r, 234f + fine * 0.3f, 0.93f)
                        g = lerp(g, 238f + fine * 0.3f, 0.93f)
                        b = lerp(b, 242f + fine * 0.3f, 0.93f)
                    }
                    if ((u in 0.295f..0.309f || u in 0.691f..0.705f) && vDash in 0.14f..0.58f) {
                        r = lerp(r, 230f + fine * 0.3f, 0.91f)
                        g = lerp(g, 234f + fine * 0.3f, 0.91f)
                        b = lerp(b, 238f + fine * 0.3f, 0.91f)
                    }
                    if (u in 0.490f..0.510f) {
                        val seam = if (py % 64 < 2) -18f else 0f
                        r = 168f + fine * 0.35f + seam
                        g = 170f + fine * 0.35f + seam
                        b = 174f + fine * 0.35f + seam
                    } else if (u in 0.474f..0.487f || u in 0.513f..0.526f) {
                        r = lerp(r, 242f + fine * 0.3f, 0.93f)
                        g = lerp(g, 178f + fine * 0.3f, 0.93f)
                        b = lerp(b, 38f + fine * 0.2f, 0.93f)
                    }
                }
                pixels[py * size + px] = packArgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    private fun generateJunctionPlazaBitmap(size: Int): Bitmap {
        val pixels = IntArray(size * size)
        for (py in 0 until size) {
            val v = py.toFloat() / size.toFloat() - 0.5f
            for (px in 0 until size) {
                val u = px.toFloat() / size.toFloat() - 0.5f
                val distR = sqrt(u * u + v * v)
                val asp = sampleAsphaltDelta(px, py, size, aggregateScale = 1.0f)
                val ringWear = expFalloff(abs(distR - 0.28f), 0.10f) * 8.0f
                val fine = (hash2(px, py) - 0.5f) * 7f

                var r = 46f + asp - ringWear
                var g = 49f + asp - ringWear
                var b = 55f + asp - ringWear * 0.75f

                // Subtle dashed 4-way intersection guide arcs & center box diamond
                val arcPhase = (((atan2(v.toDouble(), u.toDouble()).toFloat() + PI.toFloat()) / (2f * PI.toFloat())) * 16f) % 1f
                val outerTurnGuide = abs(distR - 0.30f) < 0.0085f && arcPhase < 0.42f
                val innerDiamond = abs(abs(u) + abs(v) - 0.14f) < 0.006f && ((abs(u) * 28f) % 1f) < 0.48f
                if (outerTurnGuide) {
                    r = lerp(r, 206f + fine * 0.3f, 0.38f)
                    g = lerp(g, 210f + fine * 0.3f, 0.38f)
                    b = lerp(b, 218f + fine * 0.3f, 0.38f)
                } else if (innerDiamond) {
                    r = lerp(r, 218f + fine * 0.3f, 0.34f)
                    g = lerp(g, 172f + fine * 0.3f, 0.34f)
                    b = lerp(b, 56f + fine * 0.2f, 0.34f)
                }

                pixels[py * size + px] = packArgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    private fun generateMudJunctionPlazaBitmap(size: Int): Bitmap {
        val pixels = IntArray(size * size)
        for (py in 0 until size) {
            val v = py.toFloat() / size.toFloat() - 0.5f
            for (px in 0 until size) {
                val u = px.toFloat() / size.toFloat() - 0.5f
                val distR = sqrt(u * u + v * v)
                val grain = (hash2(px, py) - 0.5f) * 20f
                val clod = (smoothNoiseWrap(px * 0.10f, py * 0.10f, 32) - 0.5f) * 24f
                val turnTrack = expFalloff(abs(distR - 0.26f), 0.12f)
                val r = 118f - turnTrack * 22f + grain + clod
                val g = 86f - turnTrack * 18f + grain * 0.85f + clod * 0.8f
                val b = 60f - turnTrack * 13f + grain * 0.7f + clod * 0.6f
                pixels[py * size + px] = packArgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    /**
     * Per-arm approach apron: v=0 is junction side, v=1 is outgoing road side.
     * Includes zebra crosswalk, directional stop bar, edge lines, and multi-lane center + bay dividers.
     */
    private fun generateJunctionArmBitmap(size: Int): Bitmap {
        val pixels = IntArray(size * size)
        for (py in 0 until size) {
            val v = py.toFloat() / size.toFloat()
            for (px in 0 until size) {
                val u = px.toFloat() / size.toFloat()
                val asp = sampleAsphaltDelta(px, py, size, aggregateScale = 1.0f)
                val fine = (hash2(px, py) - 0.5f) * 8f

                var r = 46f + asp
                var g = 49f + asp
                var b = 55f + asp

                val outerLine = u in 0.02f..0.048f || u in 0.952f..0.98f
                val stripePhase = ((u * 9f) % 1f) < 0.48f
                val crosswalk = v in 0.13f..0.44f && u in 0.085f..0.915f && stripePhase
                val stopBar = v in 0.56f..0.69f && u in 0.515f..0.93f
                val laneDash = v in 0.55f..0.99f && ((v * 5.0f) % 1f) < 0.58f &&
                    (u in 0.255f..0.275f || u in 0.725f..0.745f)
                val doubleCenterLine = v in 0.55f..0.99f &&
                    (u in 0.474f..0.491f || u in 0.509f..0.526f)

                if (outerLine || crosswalk || stopBar || laneDash) {
                    val scuff = expFalloff(abs(u - 0.28f), 0.08f) * 0.16f + expFalloff(abs(u - 0.72f), 0.08f) * 0.16f
                    val bleed = (0.91f - scuff + (hash2(px, py) - 0.5f) * 0.08f).coerceIn(0.68f, 0.96f)
                    r = lerp(r, 232f + fine * 0.3f, bleed)
                    g = lerp(g, 236f + fine * 0.3f, bleed)
                    b = lerp(b, 240f + fine * 0.3f, bleed)
                } else if (doubleCenterLine) {
                    r = lerp(r, 238f + fine * 0.3f, 0.92f)
                    g = lerp(g, 180f + fine * 0.3f, 0.92f)
                    b = lerp(b, 44f + fine * 0.2f, 0.92f)
                }

                pixels[py * size + px] = packArgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    /**
     * Multi-story architectural facade texture (2x2 high-detail panes per tile).
     * Structural concrete/spandrels are neutral gray (B ~ R); window glass panes carry crisp
     * slate-blue tint (B - R >= 76) so shaders detect windows cleanly for day glass & night lighting.
     */
    private fun generateBuildingBitmap(size: Int): Bitmap {
        val pixels = IntArray(size * size)
        for (py in 0 until size) {
            val v = py.toFloat() / size.toFloat()
            val vCell = (v * 2f) % 1f
            for (px in 0 until size) {
                val u = px.toFloat() / size.toFloat()
                val uCell = (u * 2f) % 1f
                val grain = (hash2(px, py) - 0.5f) * 8f

                // Outer structural slab/column seams & interior mullions
                val inSpandrel = vCell < 0.14f || vCell > 0.88f
                val inColumn = uCell < 0.11f || uCell > 0.89f
                val inCenterMullion = uCell in 0.475f..0.525f
                val isWindow = !inSpandrel && !inColumn && !inCenterMullion

                val r: Float
                val g: Float
                val b: Float
                if (isWindow) {
                    val skyRefl = (1f - vCell) * 28f
                    val blindBand = if (vCell < 0.34f) -8f else 0f
                    r = 32f + skyRefl * 0.65f + grain * 0.35f + blindBand
                    g = 62f + skyRefl * 0.85f + grain * 0.35f + blindBand
                    b = 118f + skyRefl + grain * 0.35f
                } else {
                    val slabEdge = if (vCell in 0.11f..0.14f || vCell in 0.88f..0.91f) -18f else 0f
                    r = 216f + grain + slabEdge
                    g = 216f + grain + slabEdge
                    b = 215f + grain + slabEdge
                }
                pixels[py * size + px] = packArgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    private fun smoothNoiseWrap(x: Float, y: Float, period: Int): Float {
        val p = period.coerceAtLeast(2)
        val ix = floor(x).toInt()
        val iy = floor(y).toInt()
        val fx = x - ix
        val fy = y - iy
        val sx = fx * fx * (3f - 2f * fx)
        val sy = fy * fy * (3f - 2f * fy)
        val x0 = ((ix % p) + p) % p
        val y0 = ((iy % p) + p) % p
        val x1 = (x0 + 1) % p
        val y1 = (y0 + 1) % p
        val a = hash2(x0, y0)
        val b = hash2(x1, y0)
        val c = hash2(x0, y1)
        val d = hash2(x1, y1)
        return lerp(lerp(a, b, sx), lerp(c, d, sx), sy)
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun expFalloff(dist: Float, radius: Float): Float {
        if (dist >= radius) return 0f
        val x = 1f - dist / radius
        return x * x
    }

    private fun hash2(x: Int, y: Int): Float {
        var h = x * 374761393 + y * 668265263
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xFF) / 255f
    }

    private fun packArgb(r: Float, g: Float, b: Float): Int {
        val ri = r.toInt().coerceIn(0, 255)
        val gi = g.toInt().coerceIn(0, 255)
        val bi = b.toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
    }
}
