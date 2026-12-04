package com.example.render

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES20
import android.opengl.GLUtils
import com.example.physics.ParsedGlbModel
import com.example.physics.ParsedGlbTexture
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class GlbGpuBatch(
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
    val indexCount: Int,
    val vertexCount: Int,
    val isTransparent: Boolean,
    val isDoubleSided: Boolean
)

class RuntimeGlbGpuModel(
    val modelId: String,
    val textures: IntArray,
    val batches: List<GlbGpuBatch>
) {
    fun release() {
        val vboIds = batches.map { it.vboId }.filter { it != 0 }.toIntArray()
        if (vboIds.isNotEmpty()) GLES20.glDeleteBuffers(vboIds.size, vboIds, 0)
        val iboIds = batches.map { it.iboId }.filter { it != 0 }.toIntArray()
        if (iboIds.isNotEmpty()) GLES20.glDeleteBuffers(iboIds.size, iboIds, 0)
        val texIds = textures.filter { it != 0 }.toIntArray()
        if (texIds.isNotEmpty()) GLES20.glDeleteTextures(texIds.size, texIds, 0)
    }
}

/**
 * Uploads ParsedGlbModel geometry + decoded PNG/JPG/WebP textures into OpenGL ES 2.0 VBOs/textures.
 * Decodes disk-backed textures lazily one by one and adapts texture resolution caps for
 * large multi-texture full-map GLBs so VRAM usage stays smooth on mobile GPUs.
 */
object RuntimeGlbLoader {

    fun uploadToGpu(modelId: String, parsed: ParsedGlbModel): RuntimeGlbGpuModel {
        val texIds = IntArray(parsed.textures.size)
        val maxTexDim = when {
            parsed.textures.size > 24 -> 256
            parsed.textures.size > 8 -> 512
            else -> 1024
        }
        for (i in parsed.textures.indices) {
            texIds[i] = uploadTexture(parsed.textures[i], maxTexDim)
        }

        val gpuBatches = ArrayList<GlbGpuBatch>(parsed.batches.size)
        for (b in parsed.batches) {
            val vBytes = ByteBuffer.allocateDirect(b.vertices.size * 4)
                .order(ByteOrder.nativeOrder())
            vBytes.asFloatBuffer().put(b.vertices)
            vBytes.position(0)

            val vboArr = IntArray(1)
            GLES20.glGenBuffers(1, vboArr, 0)
            val vboId = vboArr[0]
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, b.vertices.size * 4, vBytes, GLES20.GL_STATIC_DRAW)

            var iboId = 0
            var idxCount = 0
            if (b.indices != null && b.indices.isNotEmpty()) {
                val iBytes = ByteBuffer.allocateDirect(b.indices.size * 2)
                    .order(ByteOrder.nativeOrder())
                iBytes.asShortBuffer().put(b.indices)
                iBytes.position(0)

                val iboArr = IntArray(1)
                GLES20.glGenBuffers(1, iboArr, 0)
                iboId = iboArr[0]
                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, iboId)
                GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, b.indices.size * 2, iBytes, GLES20.GL_STATIC_DRAW)
                idxCount = b.indices.size
            }

            val texId = if (b.textureIndex in texIds.indices) texIds[b.textureIndex] else 0

            gpuBatches.add(
                GlbGpuBatch(
                    texId = texId,
                    r = b.baseR,
                    g = b.baseG,
                    b = b.baseB,
                    a = b.baseA,
                    er = b.emissiveR,
                    eg = b.emissiveG,
                    eb = b.emissiveB,
                    shininess = b.shininess,
                    specStrength = b.specStrength,
                    vboId = vboId,
                    iboId = iboId,
                    indexCount = idxCount,
                    vertexCount = b.vertexCount,
                    isTransparent = b.isTransparent,
                    isDoubleSided = b.isDoubleSided
                )
            )
        }

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        return RuntimeGlbGpuModel(modelId, texIds, gpuBatches)
    }

    private fun uploadTexture(tex: ParsedGlbTexture, maxDim: Int): Int {
        val texFile = tex.file
        val rawBytes = tex.bytes

        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        if (texFile != null && texFile.exists()) {
            BitmapFactory.decodeFile(texFile.absolutePath, opts)
        } else if (rawBytes.isNotEmpty()) {
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
        } else {
            return 0
        }
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return 0

        var sample = 1
        while ((opts.outWidth / sample) > maxDim * 2 || (opts.outHeight / sample) > maxDim * 2) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = if (texFile != null && texFile.exists()) {
            BitmapFactory.decodeFile(texFile.absolutePath, decodeOpts)
        } else {
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
        } ?: return 0

        val targetW = clampPow2(decoded.width, maxDim)
        val targetH = clampPow2(decoded.height, maxDim)
        val uploadBmp = if (decoded.width != targetW || decoded.height != targetH) {
            Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        val texIds = IntArray(1)
        GLES20.glGenTextures(1, texIds, 0)
        val texId = texIds[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, uploadBmp, 0)
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        uploadBmp.recycle()
        return texId
    }

    private fun clampPow2(value: Int, maxDim: Int): Int {
        var p = 1
        while (p < value && p < maxDim) {
            p *= 2
        }
        return p.coerceIn(16, maxDim)
    }
}
