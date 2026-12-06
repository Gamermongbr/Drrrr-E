package com.example.render

import android.content.Context
import android.graphics.BitmapFactory
import android.opengl.GLES20
import android.opengl.GLUtils
import com.example.physics.CarPreset
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class FerrariGpuBatch(
    val groupId: Int,
    val isGlass: Boolean,
    val texName: String,
    val texId: Int,
    val r: Float,
    val g: Float,
    val b: Float,
    val a: Float,
    val er: Float,
    val eg: Float,
    val eb: Float,
    val shininess: Float,
    val specStrength: Float,
    val vboId: Int,
    val iboId: Int,
    val indexCount: Int
)

data class FerrariF50Model(
    val batches: List<FerrariGpuBatch>,
    val frontHubX: Float = FRONT_HUB_X,
    val frontHubY: Float = FRONT_HUB_Y,
    val frontHubZ: Float = FRONT_HUB_Z,
    val frontRadius: Float = DEFAULT_FRONT_RADIUS,
    val rearHubX: Float = REAR_HUB_X,
    val rearHubY: Float = REAR_HUB_Y,
    val rearHubZ: Float = REAR_HUB_Z,
    val rearRadius: Float = DEFAULT_REAR_RADIUS,
    val rearBumperZ: Float = 2.164f,
    val tailSpanX: Float = 0.74f
) {
    fun release() {
        val bufIds = IntArray(batches.size * 2)
        val texIds = HashSet<Int>()
        var idx = 0
        for (b in batches) {
            if (b.vboId != 0) bufIds[idx++] = b.vboId
            if (b.iboId != 0) bufIds[idx++] = b.iboId
            if (b.texId != 0) texIds.add(b.texId)
        }
        if (idx > 0) GLES20.glDeleteBuffers(idx, bufIds, 0)
        if (texIds.isNotEmpty()) {
            val texArr = texIds.toIntArray()
            GLES20.glDeleteTextures(texArr.size, texArr, 0)
        }
    }

    companion object {
        const val GROUP_BODY = 0
        const val GROUP_FL_WHEEL = 1
        const val GROUP_FR_WHEEL = 2
        const val GROUP_RL_WHEEL = 3
        const val GROUP_RR_WHEEL = 4
        const val GROUP_FL_CALIPER = 5
        const val GROUP_FR_CALIPER = 6

        // Exact hub centers extracted from 1995_Ferrari_F50_-_Patrol.usdz
        const val FRONT_HUB_X = 0.795f
        const val FRONT_HUB_Y = 0.314f
        const val FRONT_HUB_Z = -1.290f
        const val DEFAULT_FRONT_RADIUS = 0.314f
        const val REAR_HUB_X = 0.787f
        const val REAR_HUB_Y = 0.330f
        const val REAR_HUB_Z = 1.289f
        const val DEFAULT_REAR_RADIUS = 0.330f

        fun tailSpanXForPreset(preset: CarPreset): Float = when (preset) {
            CarPreset.FERRARI_F50 -> 0.74f
            CarPreset.LAMBORGHINI_COUNTACH -> 0.68f
            CarPreset.BUGATTI_EB110 -> 0.61f
            CarPreset.FERRARI_550_BARCHETTA -> 0.54f
            CarPreset.PORSCHE_CARRERA_4S -> 0.56f
            CarPreset.PORSCHE_930_TURBO -> 0.56f
            CarPreset.JIOTTO_CASPITA -> 0.66f
        }
    }
}

object FerrariAssetLoader {

    fun loadToGpu(context: Context, carPreset: CarPreset = CarPreset.FERRARI_F50): FerrariF50Model {
        val texCache = HashMap<String, Int>()
        val batches = ArrayList<FerrariGpuBatch>(40)

        var frontHubX = FerrariF50Model.FRONT_HUB_X
        var frontHubY = FerrariF50Model.FRONT_HUB_Y
        var frontHubZ = FerrariF50Model.FRONT_HUB_Z
        var frontRadius = FerrariF50Model.DEFAULT_FRONT_RADIUS
        var rearHubX = FerrariF50Model.REAR_HUB_X
        var rearHubY = FerrariF50Model.REAR_HUB_Y
        var rearHubZ = FerrariF50Model.REAR_HUB_Z
        var rearRadius = FerrariF50Model.DEFAULT_REAR_RADIUS
        var maxBodyZ = 1.85f

        context.assets.open(carPreset.assetPath).use { rawIn ->
            val dis = DataInputStream(BufferedInputStream(rawIn, 65536))
            val magicBytes = ByteArray(4)
            dis.readFully(magicBytes)
            val magic = String(magicBytes)
            require(magic == "F50B" || magic == "CAR2" || magic == "CAR3") { "Invalid car mesh magic: $magic" }

            if (magic == "CAR2" || magic == "CAR3") {
                frontHubX = readFloatLE(dis)
                frontHubY = readFloatLE(dis)
                frontHubZ = readFloatLE(dis)
                frontRadius = readFloatLE(dis).coerceIn(0.20f, 0.55f)
                rearHubX = readFloatLE(dis)
                rearHubY = readFloatLE(dis)
                rearHubZ = readFloatLE(dis)
                rearRadius = readFloatLE(dis).coerceIn(0.20f, 0.55f)
            }

            val isCar3 = magic == "CAR3"
            val numBatches = readIntLE(dis)
            for (b in 0 until numBatches) {
                val groupId = dis.readUnsignedByte()
                val isGlass = dis.readUnsignedByte() != 0
                val texLen = readShortLE(dis)
                val texBytes = ByteArray(texLen)
                if (texLen > 0) dis.readFully(texBytes)
                val texName = String(texBytes, Charsets.UTF_8)

                val r = readFloatLE(dis); val g = readFloatLE(dis); val bl = readFloatLE(dis); val a = readFloatLE(dis)
                val er = readFloatLE(dis); val eg = readFloatLE(dis); val eb = readFloatLE(dis)
                val shininess = readFloatLE(dis)
                val specStrength = readFloatLE(dis)
                val numVerts = readIntLE(dis)
                val numIndices = readIntLE(dis)

                val vBuf = if (isCar3) {
                    val minX = readFloatLE(dis); val sX = readFloatLE(dis)
                    val minY = readFloatLE(dis); val sY = readFloatLE(dis)
                    val minZ = readFloatLE(dis); val sZ = readFloatLE(dis)
                    val minU = readFloatLE(dis); val sU = readFloatLE(dis)
                    val minV = readFloatLE(dis); val sV = readFloatLE(dis)
                    val packed = ByteArray(numVerts * 14)
                    dis.readFully(packed)
                    val pBb = ByteBuffer.wrap(packed).order(ByteOrder.LITTLE_ENDIAN)
                    val outVerts = ByteBuffer.allocateDirect(numVerts * 8 * 4).order(ByteOrder.nativeOrder())
                    val fOut = outVerts.asFloatBuffer()
                    for (vi in 0 until numVerts) {
                        val qx = pBb.short.toInt() and 0xFFFF
                        val qy = pBb.short.toInt() and 0xFFFF
                        val qz = pBb.short.toInt() and 0xFFFF
                        val nx = pBb.get() / 127f
                        val ny = pBb.get() / 127f
                        val nz = pBb.get() / 127f
                        pBb.get() // reserved pad byte
                        val qu = pBb.short.toInt() and 0xFFFF
                        val qv = pBb.short.toInt() and 0xFFFF
                        val wz = minZ + qz * sZ
                        if (groupId == FerrariF50Model.GROUP_BODY && wz > maxBodyZ) {
                            maxBodyZ = wz
                        }
                        fOut.put(minX + qx * sX)
                        fOut.put(minY + qy * sY)
                        fOut.put(wz)
                        fOut.put(nx)
                        fOut.put(ny)
                        fOut.put(nz)
                        fOut.put(minU + qu * sU)
                        fOut.put(minV + qv * sV)
                    }
                    outVerts.position(0)
                    outVerts
                } else {
                    val vBytes = ByteArray(numVerts * 8 * 4)
                    dis.readFully(vBytes)
                    if (groupId == FerrariF50Model.GROUP_BODY) {
                        val leBb = ByteBuffer.wrap(vBytes).order(ByteOrder.LITTLE_ENDIAN)
                        for (vi in 0 until numVerts) {
                            val wz = leBb.getFloat(vi * 32 + 8)
                            if (wz > maxBodyZ) maxBodyZ = wz
                        }
                    }
                    ByteBuffer.allocateDirect(vBytes.size).order(ByteOrder.nativeOrder()).apply {
                        put(vBytes)
                        position(0)
                    }
                }

                val iBytes = ByteArray(numIndices * 2)
                dis.readFully(iBytes)
                val iBuf = ByteBuffer.allocateDirect(iBytes.size).order(ByteOrder.nativeOrder())
                iBuf.put(iBytes).position(0)

                val glIds = IntArray(2)
                GLES20.glGenBuffers(2, glIds, 0)
                val vboId = glIds[0]
                val iboId = glIds[1]

                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
                GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, numVerts * 8 * 4, vBuf, GLES20.GL_STATIC_DRAW)

                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, iboId)
                GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, iBytes.size, iBuf, GLES20.GL_STATIC_DRAW)

                val texId = if (texName.isNotEmpty()) {
                    texCache.getOrPut(texName) { loadTexture(context, "${carPreset.assetDir}/$texName") }
                } else 0

                batches.add(
                    FerrariGpuBatch(
                        groupId = groupId,
                        isGlass = isGlass,
                        texName = texName,
                        texId = texId,
                        r = r, g = g, b = bl, a = a,
                        er = er, eg = eg, eb = eb,
                        shininess = shininess,
                        specStrength = specStrength,
                        vboId = vboId,
                        iboId = iboId,
                        indexCount = numIndices
                    )
                )
            }
        }

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        return FerrariF50Model(
            batches = batches,
            frontHubX = frontHubX,
            frontHubY = frontHubY,
            frontHubZ = frontHubZ,
            frontRadius = frontRadius,
            rearHubX = rearHubX,
            rearHubY = rearHubY,
            rearHubZ = rearHubZ,
            rearRadius = rearRadius,
            rearBumperZ = maxBodyZ.coerceIn(1.85f, 2.75f),
            tailSpanX = FerrariF50Model.tailSpanXForPreset(carPreset)
        )
    }

    private fun loadTexture(context: Context, assetPath: String): Int {
        val texIds = IntArray(1)
        GLES20.glGenTextures(1, texIds, 0)
        val texId = texIds[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)

        context.assets.open(assetPath).use { stream ->
            val bmp = BitmapFactory.decodeStream(stream)
            if (bmp != null) {
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
                GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
                bmp.recycle()
            }
        }
        return texId
    }

    private fun readIntLE(dis: DataInputStream): Int {
        val b0 = dis.readUnsignedByte()
        val b1 = dis.readUnsignedByte()
        val b2 = dis.readUnsignedByte()
        val b3 = dis.readUnsignedByte()
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }

    private fun readShortLE(dis: DataInputStream): Int {
        val b0 = dis.readUnsignedByte()
        val b1 = dis.readUnsignedByte()
        return b0 or (b1 shl 8)
    }

    private fun readFloatLE(dis: DataInputStream): Float {
        return java.lang.Float.intBitsToFloat(readIntLE(dis))
    }
}
