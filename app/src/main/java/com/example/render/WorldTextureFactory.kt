package com.example.render

import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLUtils
import com.example.physics.RoadType
import kotlin.math.abs
import kotlin.math.sqrt

data class WorldTextures(
    val twoLaneTexId: Int,
    val fourLaneTexId: Int,
    val highwayTexId: Int,
    val alleyTexId: Int,
    val junctionPlazaTexId: Int,
    val junctionArmTexId: Int,
    val buildingTexId: Int
) {
    fun texForRoadType(type: RoadType): Int = when (type) {
        RoadType.TWO_LANE -> twoLaneTexId
        RoadType.FOUR_LANE -> fourLaneTexId
        RoadType.HIGHWAY -> highwayTexId
        RoadType.ALLEY -> alleyTexId
    }
}

object WorldTextureFactory {

    fun createAll(): WorldTextures {
        return WorldTextures(
            twoLaneTexId = uploadBitmapTexture(generateTwoLaneRoadBitmap(512), repeatV = true),
            fourLaneTexId = uploadBitmapTexture(generateFourLaneRoadBitmap(512), repeatV = true),
            highwayTexId = uploadBitmapTexture(generateHighwayRoadBitmap(512), repeatV = true),
            alleyTexId = uploadBitmapTexture(generateAlleyRoadBitmap(256), repeatV = true),
            junctionPlazaTexId = uploadBitmapTexture(generateJunctionPlazaBitmap(256), repeatV = false),
            junctionArmTexId = uploadBitmapTexture(generateJunctionArmBitmap(256), repeatV = false),
            buildingTexId = uploadBitmapTexture(generateBuildingBitmap(256), repeatV = true)
        )
    }

    private fun uploadBitmapTexture(bmp: Bitmap, repeatV: Boolean): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        val texId = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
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

    private fun generateTwoLaneRoadBitmap(size: Int): Bitmap {
        val pixels = IntArray(size * size)
        for (py in 0 until size) {
            val v = py.toFloat() / size.toFloat()
            for (px in 0 until size) {
                val u = px.toFloat() / size.toFloat()
                val grain = (hash2(px, py) - 0.5f) * 16f
                val coarse = (hash2(px / 3, py / 3) - 0.5f) * 8f

                var r: Float
                var g: Float
                var b: Float

                if (u < 0.085f || u > 0.915f) {
                    // Clean Cities-style concrete sidewalk & curb edge
                    val seam = if (py % 64 < 3) -16f else 0f
                    val curbStep = if (u in 0.075f..0.085f || u in 0.915f..0.925f) -24f else 0f
                    r = 152f + grain * 0.6f + seam + curbStep
                    g = 156f + grain * 0.6f + seam + curbStep
                    b = 162f + grain * 0.6f + seam + curbStep
                } else {
                    val leftTrack = abs(u - 0.29f)
                    val rightTrack = abs(u - 0.71f)
                    val wear = if (leftTrack < 0.075f || rightTrack < 0.075f) -6f else 0f
                    r = 46f + grain + coarse + wear
                    g = 49f + grain + coarse + wear
                    b = 55f + grain + coarse + wear

                    // Crisp solid white outer lane lines
                    if (u in 0.105f..0.125f || u in 0.875f..0.895f) {
                        r = 228f + grain * 0.3f
                        g = 232f + grain * 0.3f
                        b = 236f + grain * 0.3f
                    }

                    // Dashed amber-yellow center divider
                    val vDash = (v * 2f) % 1f
                    if (u in 0.486f..0.514f && vDash in 0.14f..0.68f) {
                        r = 236f + grain * 0.3f
                        g = 180f + grain * 0.3f
                        b = 46f + grain * 0.2f
                    }
                }
                pixels[py * size + px] = packArgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    private fun generateFourLaneRoadBitmap(size: Int): Bitmap {
        val pixels = IntArray(size * size)
        for (py in 0 until size) {
            val v = py.toFloat() / size.toFloat()
            for (px in 0 until size) {
                val u = px.toFloat() / size.toFloat()
                val grain = (hash2(px, py) - 0.5f) * 16f
                val coarse = (hash2(px / 3, py / 3) - 0.5f) * 8f

                var r: Float
                var g: Float
                var b: Float

                if (u < 0.07f || u > 0.93f) {
                    val seam = if (py % 64 < 3) -16f else 0f
                    val curbStep = if (u in 0.062f..0.07f || u in 0.93f..0.938f) -24f else 0f
                    r = 154f + grain * 0.6f + seam + curbStep
                    g = 158f + grain * 0.6f + seam + curbStep
                    b = 165f + grain * 0.6f + seam + curbStep
                } else {
                    val wear = if (abs(u - 0.19f) < 0.05f || abs(u - 0.38f) < 0.05f ||
                        abs(u - 0.62f) < 0.05f || abs(u - 0.81f) < 0.05f
                    ) -6f else 0f
                    r = 45f + grain + coarse + wear
                    g = 48f + grain + coarse + wear
                    b = 54f + grain + coarse + wear

                    // Solid outer white lane lines
                    if (u in 0.084f..0.098f || u in 0.902f..0.916f) {
                        r = 228f + grain * 0.3f; g = 232f + grain * 0.3f; b = 236f + grain * 0.3f
                    }

                    // Dashed white lane dividers (left & right pair)
                    val vDash = (v * 3f) % 1f
                    if ((u in 0.282f..0.296f || u in 0.704f..0.718f) && vDash in 0.15f..0.62f) {
                        r = 226f + grain * 0.3f; g = 230f + grain * 0.3f; b = 234f + grain * 0.3f
                    }

                    // Double solid amber center median lines
                    if (u in 0.478f..0.491f || u in 0.509f..0.522f) {
                        r = 238f + grain * 0.3f; g = 178f + grain * 0.3f; b = 44f + grain * 0.2f
                    }
                }
                pixels[py * size + px] = packArgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    private fun generateHighwayRoadBitmap(size: Int): Bitmap {
        val pixels = IntArray(size * size)
        for (py in 0 until size) {
            val v = py.toFloat() / size.toFloat()
            for (px in 0 until size) {
                val u = px.toFloat() / size.toFloat()
                val grain = (hash2(px, py) - 0.5f) * 15f
                val coarse = (hash2(px / 4, py / 4) - 0.5f) * 8f

                var r: Float
                var g: Float
                var b: Float

                if (u < 0.055f || u > 0.945f) {
                    // Jersey-style concrete shoulder wall strip
                    val seam = if (py % 96 < 3) -18f else 0f
                    r = 166f + grain * 0.5f + seam
                    g = 168f + grain * 0.5f + seam
                    b = 172f + grain * 0.5f + seam
                } else {
                    r = 42f + grain + coarse
                    g = 45f + grain + coarse
                    b = 51f + grain + coarse

                    // Left yellow expressway shoulder stripe, right crisp white edge stripe
                    if (u in 0.10f..0.118f) {
                        r = 236f; g = 178f; b = 42f
                    } else if (u in 0.882f..0.90f) {
                        r = 230f; g = 234f; b = 238f
                    }

                    // Crisp high-speed white dashed center divider
                    val vDash = (v * 2f) % 1f
                    if (u in 0.49f..0.51f && vDash in 0.12f..0.58f) {
                        r = 230f; g = 234f; b = 238f
                    }
                }
                pixels[py * size + px] = packArgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    private fun generateAlleyRoadBitmap(size: Int): Bitmap {
        val pixels = IntArray(size * size)
        for (py in 0 until size) {
            for (px in 0 until size) {
                val u = px.toFloat() / size.toFloat()
                val grain = (hash2(px, py) - 0.5f) * 20f
                val coarse = (hash2(px / 3, py / 3) - 0.5f) * 12f
                val tile = if ((px / 16 + py / 16) % 2 == 0) 4f else -4f

                val r: Float
                val g: Float
                val b: Float
                if (u < 0.08f || u > 0.92f) {
                    r = 138f + grain * 0.6f
                    g = 140f + grain * 0.6f
                    b = 144f + grain * 0.6f
                } else {
                    r = 76f + grain + coarse + tile
                    g = 78f + grain + coarse + tile
                    b = 82f + grain + coarse + tile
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
                val grain = (hash2(px, py) - 0.5f) * 16f
                val coarse = (hash2(px / 3, py / 3) - 0.5f) * 8f

                val ringWear = if (abs(distR - 0.28f) < 0.07f) -5f else 0f
                val r = 46f + grain + coarse + ringWear
                val g = 49f + grain + coarse + ringWear
                val b = 55f + grain + coarse + ringWear
                pixels[py * size + px] = packArgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    /**
     * Per-arm approach apron: v=0 is junction side, v=1 is outgoing road side.
     * Transparent/asphalt-matched margins with crisp white edge lines, zebra crosswalks, and STOP bar.
     */
    private fun generateJunctionArmBitmap(size: Int): Bitmap {
        val pixels = IntArray(size * size)
        for (py in 0 until size) {
            val v = py.toFloat() / size.toFloat()
            for (px in 0 until size) {
                val u = px.toFloat() / size.toFloat()
                val grain = (hash2(px, py) - 0.5f) * 14f
                val coarse = (hash2(px / 3, py / 3) - 0.5f) * 6f

                var r = 46f + grain + coarse
                var g = 49f + grain + coarse
                var b = 55f + grain + coarse

                val outerLine = u in 0.02f..0.048f || u in 0.952f..0.98f
                val stripePhase = ((u * 9f) % 1f) < 0.48f
                val crosswalk = v in 0.14f..0.46f && u in 0.09f..0.91f && stripePhase
                val stopBar = v in 0.62f..0.77f && u in 0.52f..0.93f
                val centerLine = v in 0.60f..0.98f && u in 0.484f..0.516f

                if (outerLine || crosswalk || stopBar) {
                    r = 230f + grain * 0.25f
                    g = 234f + grain * 0.25f
                    b = 238f + grain * 0.25f
                } else if (centerLine) {
                    r = 236f + grain * 0.25f
                    g = 178f + grain * 0.25f
                    b = 46f + grain * 0.2f
                }

                pixels[py * size + px] = packArgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    private fun generateBuildingBitmap(size: Int): Bitmap {
        val pixels = IntArray(size * size)
        for (py in 0 until size) {
            val v = (py * 2) % size / size.toFloat()
            for (px in 0 until size) {
                val u = (px * 2) % size / size.toFloat()
                val grain = (hash2(px, py) - 0.5f) * 10f

                val isWindow = (u in 0.15f..0.85f) && (v in 0.18f..0.76f) &&
                    !(u in 0.47f..0.53f)
                val r: Float
                val g: Float
                val b: Float
                if (isWindow) {
                    val skyRefl = (1f - v) * 34f
                    r = 66f + skyRefl + grain * 0.4f
                    g = 86f + skyRefl + grain * 0.4f
                    b = 110f + skyRefl + grain * 0.4f
                } else {
                    val slabEdge = if (v < 0.08f || v > 0.92f) -14f else 0f
                    r = 214f + grain + slabEdge
                    g = 217f + grain + slabEdge
                    b = 222f + grain + slabEdge
                }
                pixels[py * size + px] = packArgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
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
