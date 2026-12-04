package com.example.render

import android.content.Context
import android.graphics.BitmapFactory
import android.opengl.GLES20
import android.opengl.GLUtils
import android.opengl.Matrix
import com.example.physics.CharacterAnimState
import com.example.physics.WeaponType
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.floor
import kotlin.math.sqrt

data class TrevorGpuBatch(
    val texName: String,
    val texId: Int,
    val vboId: Int,
    val iboId: Int,
    val indexCount: Int
)

class AnimClipData(
    val name: String,
    val duration: Float,
    val numFrames: Int,
    val numBones: Int,
    // Flat [frame * numBones * 7 + bone * 7 + (tx,ty,tz,qx,qy,qz,qw)]
    val samples: FloatArray
)

class TrevorModel(
    val numBones: Int,
    val boneParents: IntArray,
    val invBindMatrices: FloatArray, // numBones * 16 (column-major)
    val batches: List<TrevorGpuBatch>,
    val clips: Map<String, AnimClipData>
)

class TrevorAnimator(private val model: TrevorModel) {

    private val numBones = model.numBones
    private val localPoseA = FloatArray(numBones * 7)
    private val localPoseB = FloatArray(numBones * 7)
    private val upperPose = FloatArray(numBones * 7)
    private val blendedPose = FloatArray(numBones * 7)
    private val localMat = FloatArray(16)
    private val worldMats = FloatArray(numBones * 16)
    val skinMatrices = FloatArray(numBones * 16)

    // Hand matrices in Trevor model local space (RightHand = bone 13, LeftHand = bone 9)
    val rightHandModelMat = FloatArray(16)
    val leftHandModelMat = FloatArray(16)
    val leftHandModelPos = FloatArray(3)

    private var activeClipName = CharacterAnimState.IDLE.clipName
    private var prevClipName = CharacterAnimState.IDLE.clipName
    private var activeTime = 0f
    private var prevTime = 0f
    private var blendWeight = 1f // 1f = full activeClipName
    private var blendDuration = 0.18f

    private var activeUpperClipName: String? = null
    private var activeUpperState: CharacterAnimState? = null
    private var upperTime = 0f
    private var upperWeight = 0f

    fun reset() {
        activeClipName = CharacterAnimState.IDLE.clipName
        prevClipName = CharacterAnimState.IDLE.clipName
        activeTime = 0f
        prevTime = 0f
        blendWeight = 1f
        activeUpperClipName = null
        activeUpperState = null
        upperTime = 0f
        upperWeight = 0f
        evaluate(0f, CharacterAnimState.IDLE, null, 1f)
    }

    fun evaluate(
        dt: Float,
        desiredState: CharacterAnimState,
        upperBodyState: CharacterAnimState? = null,
        speedScale: Float = 1f,
        equippedWeapon: WeaponType = WeaponType.UNARMED
    ) {
        val desiredClip = desiredState.clipName
        if (desiredClip != activeClipName) {
            prevClipName = activeClipName
            prevTime = activeTime
            activeClipName = desiredClip
            activeTime = 0f
            blendWeight = 0f
            blendDuration = when (desiredState) {
                CharacterAnimState.RUN, CharacterAnimState.RIFLE_RUN_FWD, CharacterAnimState.RIFLE_SPRINT_FWD -> 0.14f
                CharacterAnimState.STOP_WALK, CharacterAnimState.JUMP -> 0.15f
                else -> 0.18f
            }
        }

        val clipA = model.clips[activeClipName]
            ?: model.clips[CharacterAnimState.IDLE.clipName]
            ?: model.clips.values.first()
        val rate = when (desiredState) {
            CharacterAnimState.WALK, CharacterAnimState.RUN,
            CharacterAnimState.RIFLE_WALK_FWD, CharacterAnimState.RIFLE_WALK_BWD,
            CharacterAnimState.RIFLE_WALK_LEFT, CharacterAnimState.RIFLE_WALK_RIGHT,
            CharacterAnimState.RIFLE_RUN_FWD, CharacterAnimState.RIFLE_SPRINT_FWD ->
                speedScale.coerceIn(0.65f, 1.45f)
            CharacterAnimState.STOP_WALK -> 1.45f
            CharacterAnimState.JUMP -> 1.15f
            else -> 1f
        }
        activeTime += dt * rate
        activeTime = wrapOrClampTime(desiredState, activeTime, clipA.duration)

        if (blendWeight < 1f) {
            blendWeight = (blendWeight + dt / blendDuration).coerceAtMost(1f)
            val clipB = model.clips[prevClipName] ?: clipA
            prevTime += dt
            if (clipB.duration > 0f) prevTime %= clipB.duration
            sampleClip(clipB, prevTime, localPoseB)
            sampleClip(clipA, activeTime, localPoseA)
            blendPoses(localPoseB, localPoseA, blendWeight, blendedPose)
        } else {
            sampleClip(clipA, activeTime, blendedPose)
        }

        // Optional upper-body layer for shooting, reloading, grenade throw, and organic gestures
        if (upperBodyState != null) {
            val upperClipName = upperBodyState.clipName
            if (upperClipName != activeUpperClipName) {
                activeUpperClipName = upperClipName
                activeUpperState = upperBodyState
                upperTime = if (upperBodyState == CharacterAnimState.TOSS_GRENADE) 0.92f else 0f
            }
            upperWeight = (upperWeight + dt / 0.10f).coerceAtMost(1f)
        } else if (upperWeight > 0f) {
            upperWeight = (upperWeight - dt / 0.16f).coerceAtLeast(0f)
            if (upperWeight <= 0f) {
                activeUpperClipName = null
                activeUpperState = null
            }
        }

        val uClipName = activeUpperClipName
        val uState = activeUpperState
        if (uClipName != null && uState != null && upperWeight > 0.001f) {
            val uClip = model.clips[uClipName]
            if (uClip != null) {
                val upperRate = when (uState) {
                    CharacterAnimState.RIFLE_FIRE -> 1.25f
                    CharacterAnimState.RIFLE_RELOAD -> (uClip.duration / 2.0f).coerceIn(1.0f, 1.8f)
                    CharacterAnimState.TOSS_GRENADE -> 1.85f
                    else -> 1.0f
                }
                upperTime += dt * upperRate
                upperTime = wrapOrClampTime(uState, upperTime, uClip.duration)
                sampleClip(uClip, upperTime, upperPose)

                val isIdleBase = desiredState == CharacterAnimState.IDLE || desiredState == CharacterAnimState.RIFLE_IDLE
                val startBone = if (isIdleBase) 1 else 2
                val endBone = minOf(13, numBones - 1)
                for (b in startBone..endBone) {
                    val bOff = b * 7
                    blendedPose[bOff] = blendedPose[bOff] + (upperPose[bOff] - blendedPose[bOff]) * upperWeight
                    blendedPose[bOff + 1] = blendedPose[bOff + 1] + (upperPose[bOff + 1] - blendedPose[bOff + 1]) * upperWeight
                    blendedPose[bOff + 2] = blendedPose[bOff + 2] + (upperPose[bOff + 2] - blendedPose[bOff + 2]) * upperWeight
                    nlerpQuat(
                        blendedPose[bOff + 3], blendedPose[bOff + 4], blendedPose[bOff + 5], blendedPose[bOff + 6],
                        upperPose[bOff + 3], upperPose[bOff + 4], upperPose[bOff + 5], upperPose[bOff + 6],
                        upperWeight,
                        blendedPose, bOff + 3
                    )
                }
            }
        }

        // For one-handed Pistol, let the left arm swing/rest naturally instead of gripping empty air ahead of the barrel
        val usingTwoHandedUpper = uState == CharacterAnimState.RIFLE_RELOAD ||
            uState == CharacterAnimState.TOSS_GRENADE ||
            (uState != null && uState != CharacterAnimState.RIFLE_FIRE && uState != CharacterAnimState.HIT_REACTION)
        if (equippedWeapon == WeaponType.PISTOL && !usingTwoHandedUpper && numBones > 9) {
            val leftArmClipName = when (desiredState) {
                CharacterAnimState.RIFLE_RUN_FWD, CharacterAnimState.RIFLE_SPRINT_FWD -> CharacterAnimState.RUN.clipName
                CharacterAnimState.RIFLE_WALK_FWD,
                CharacterAnimState.RIFLE_WALK_BWD,
                CharacterAnimState.RIFLE_WALK_LEFT,
                CharacterAnimState.RIFLE_WALK_RIGHT -> CharacterAnimState.WALK.clipName
                else -> CharacterAnimState.IDLE.clipName
            }
            val lClip = model.clips[leftArmClipName]
            if (lClip != null) {
                val basePhase = if (clipA.duration > 0.001f) (activeTime / clipA.duration) else 0f
                val lTime = (basePhase * lClip.duration) % lClip.duration.coerceAtLeast(0.001f)
                sampleClip(lClip, lTime, upperPose)
                for (b in 6..9) {
                    val bOff = b * 7
                    blendedPose[bOff] = upperPose[bOff]
                    blendedPose[bOff + 1] = upperPose[bOff + 1]
                    blendedPose[bOff + 2] = upperPose[bOff + 2]
                    blendedPose[bOff + 3] = upperPose[bOff + 3]
                    blendedPose[bOff + 4] = upperPose[bOff + 4]
                    blendedPose[bOff + 5] = upperPose[bOff + 5]
                    blendedPose[bOff + 6] = upperPose[bOff + 6]
                }
            }
        }

        // Compute world matrices & final skin matrices (worldMat * invBindMat)
        for (b in 0 until numBones) {
            val base = b * 7
            quatToMatrix(
                blendedPose[base + 3],
                blendedPose[base + 4],
                blendedPose[base + 5],
                blendedPose[base + 6],
                blendedPose[base],
                blendedPose[base + 1],
                blendedPose[base + 2],
                localMat
            )

            val parent = model.boneParents[b]
            val worldOff = b * 16
            if (parent >= 0) {
                Matrix.multiplyMM(worldMats, worldOff, worldMats, parent * 16, localMat, 0)
            } else {
                System.arraycopy(localMat, 0, worldMats, worldOff, 16)
            }

            Matrix.multiplyMM(skinMatrices, worldOff, worldMats, worldOff, model.invBindMatrices, worldOff)
        }

        if (numBones > 13) {
            System.arraycopy(worldMats, 13 * 16, rightHandModelMat, 0, 16)
            System.arraycopy(worldMats, 9 * 16, leftHandModelMat, 0, 16)
            leftHandModelPos[0] = worldMats[9 * 16 + 12]
            leftHandModelPos[1] = worldMats[9 * 16 + 13]
            leftHandModelPos[2] = worldMats[9 * 16 + 14]
        }
    }

    private fun wrapOrClampTime(state: CharacterAnimState, t: Float, duration: Float): Float {
        if (duration <= 0.001f) return 0f
        return when (state) {
            CharacterAnimState.STOP_WALK,
            CharacterAnimState.JUMP,
            CharacterAnimState.RIFLE_RELOAD,
            CharacterAnimState.TOSS_GRENADE,
            CharacterAnimState.HIT_REACTION,
            CharacterAnimState.GESTURE_LOOK_AWAY,
            CharacterAnimState.GESTURE_BEING_COCKY,
            CharacterAnimState.GESTURE_ANGRY,
            CharacterAnimState.GESTURE_HAPPY,
            CharacterAnimState.GESTURE_ACKNOWLEDGE,
            CharacterAnimState.GESTURE_SHAKE_NO -> t.coerceAtMost(duration)
            else -> t % duration
        }
    }

    private fun sampleClip(clip: AnimClipData, t: Float, outPose: FloatArray) {
        val norm = if (clip.duration > 0.0001f) (t / clip.duration).coerceIn(0f, 1f) else 0f
        val fExact = norm * (clip.numFrames - 1)
        val f0 = floor(fExact).toInt().coerceIn(0, clip.numFrames - 1)
        val f1 = (f0 + 1).coerceAtMost(clip.numFrames - 1)
        val alpha = fExact - f0

        val stride = numBones * 7
        val off0 = f0 * stride
        val off1 = f1 * stride
        val s = clip.samples

        for (b in 0 until numBones) {
            val bOff = b * 7
            val p0 = off0 + bOff
            val p1 = off1 + bOff

            outPose[bOff] = s[p0] + (s[p1] - s[p0]) * alpha
            outPose[bOff + 1] = s[p0 + 1] + (s[p1 + 1] - s[p0 + 1]) * alpha
            outPose[bOff + 2] = s[p0 + 2] + (s[p1 + 2] - s[p0 + 2]) * alpha

            nlerpQuat(
                s[p0 + 3], s[p0 + 4], s[p0 + 5], s[p0 + 6],
                s[p1 + 3], s[p1 + 4], s[p1 + 5], s[p1 + 6],
                alpha,
                outPose, bOff + 3
            )
        }
    }

    private fun blendPoses(poseA: FloatArray, poseB: FloatArray, alpha: Float, outPose: FloatArray) {
        for (b in 0 until numBones) {
            val bOff = b * 7
            outPose[bOff] = poseA[bOff] + (poseB[bOff] - poseA[bOff]) * alpha
            outPose[bOff + 1] = poseA[bOff + 1] + (poseB[bOff + 1] - poseA[bOff + 1]) * alpha
            outPose[bOff + 2] = poseA[bOff + 2] + (poseB[bOff + 2] - poseA[bOff + 2]) * alpha
            nlerpQuat(
                poseA[bOff + 3], poseA[bOff + 4], poseA[bOff + 5], poseA[bOff + 6],
                poseB[bOff + 3], poseB[bOff + 4], poseB[bOff + 5], poseB[bOff + 6],
                alpha,
                outPose, bOff + 3
            )
        }
    }

    private fun nlerpQuat(
        x0: Float, y0: Float, z0: Float, w0: Float,
        x1: Float, y1: Float, z1: Float, w1: Float,
        t: Float,
        out: FloatArray, outOff: Int
    ) {
        val dot = x0 * x1 + y0 * y1 + z0 * z1 + w0 * w1
        val sign = if (dot < 0f) -1f else 1f
        val x = x0 + (x1 * sign - x0) * t
        val y = y0 + (y1 * sign - y0) * t
        val z = z0 + (z1 * sign - z0) * t
        val w = w0 + (w1 * sign - w0) * t
        val invLen = 1f / sqrt(x * x + y * y + z * z + w * w).coerceAtLeast(1e-6f)
        out[outOff] = x * invLen
        out[outOff + 1] = y * invLen
        out[outOff + 2] = z * invLen
        out[outOff + 3] = w * invLen
    }

    private fun quatToMatrix(
        qx: Float, qy: Float, qz: Float, qw: Float,
        tx: Float, ty: Float, tz: Float,
        m: FloatArray
    ) {
        val xx = qx * qx; val yy = qy * qy; val zz = qz * qz
        val xy = qx * qy; val xz = qx * qz; val yz = qy * qz
        val wx = qw * qx; val wy = qw * qy; val wz = qw * qz

        // Column-major 4x4 matrix for OpenGL ES
        m[0] = 1f - 2f * (yy + zz); m[4] = 2f * (xy - wz);      m[8]  = 2f * (xz + wy);      m[12] = tx
        m[1] = 2f * (xy + wz);      m[5] = 1f - 2f * (xx + zz); m[9]  = 2f * (yz - wx);      m[13] = ty
        m[2] = 2f * (xz - wy);      m[6] = 2f * (yz + wx);      m[10] = 1f - 2f * (xx + yy); m[14] = tz
        m[3] = 0f;                  m[7] = 0f;                  m[11] = 0f;                  m[15] = 1f
    }
}

object TrevorAssetLoader {

    fun loadToGpu(context: Context): TrevorModel {
        val texCache = HashMap<String, Int>()
        val batches = ArrayList<TrevorGpuBatch>(8)
        val clips = HashMap<String, AnimClipData>(6)

        lateinit var boneParents: IntArray
        lateinit var invBindMatrices: FloatArray
        val numBones: Int

        context.assets.open("trevor/trevor.bin").use { rawIn ->
            val dis = DataInputStream(BufferedInputStream(rawIn, 65536))
            val magic = ByteArray(4)
            dis.readFully(magic)
            require(String(magic) == "TRV1") { "Invalid TRV1 asset magic" }

            numBones = readIntLE(dis)
            boneParents = IntArray(numBones)
            invBindMatrices = FloatArray(numBones * 16)
            for (b in 0 until numBones) {
                boneParents[b] = readIntLE(dis)
                for (k in 0 until 16) {
                    invBindMatrices[b * 16 + k] = readFloatLE(dis)
                }
            }

            val numBatches = readIntLE(dis)
            for (i in 0 until numBatches) {
                val texLen = readShortLE(dis)
                val texBytes = ByteArray(texLen)
                if (texLen > 0) dis.readFully(texBytes)
                val texName = String(texBytes, Charsets.UTF_8)

                val numVerts = readIntLE(dis)
                val numIndices = readIntLE(dis)

                val vBytes = ByteArray(numVerts * 16 * 4)
                dis.readFully(vBytes)
                val vBuf = ByteBuffer.allocateDirect(vBytes.size).order(ByteOrder.nativeOrder())
                vBuf.put(vBytes).position(0)

                val iBytes = ByteArray(numIndices * 2)
                dis.readFully(iBytes)
                val iBuf = ByteBuffer.allocateDirect(iBytes.size).order(ByteOrder.nativeOrder())
                iBuf.put(iBytes).position(0)

                val glIds = IntArray(2)
                GLES20.glGenBuffers(2, glIds, 0)
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, glIds[0])
                GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, vBytes.size, vBuf, GLES20.GL_STATIC_DRAW)
                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, glIds[1])
                GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, iBytes.size, iBuf, GLES20.GL_STATIC_DRAW)

                val texId = if (texName.isNotEmpty()) {
                    texCache.getOrPut(texName) { loadTexture(context, "trevor/$texName") }
                } else 0

                batches.add(
                    TrevorGpuBatch(
                        texName = texName,
                        texId = texId,
                        vboId = glIds[0],
                        iboId = glIds[1],
                        indexCount = numIndices
                    )
                )
            }

            val numClips = readIntLE(dis)
            for (c in 0 until numClips) {
                val nameLen = readShortLE(dis)
                val nameBytes = ByteArray(nameLen)
                dis.readFully(nameBytes)
                val clipName = String(nameBytes, Charsets.UTF_8)
                val duration = readFloatLE(dis)
                val numFrames = readIntLE(dis)
                val totalFloats = numFrames * numBones * 7
                val samples = FloatArray(totalFloats)
                val rawFloats = ByteArray(totalFloats * 4)
                dis.readFully(rawFloats)
                ByteBuffer.wrap(rawFloats).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(samples)
                clips[clipName] = AnimClipData(clipName, duration, numFrames, numBones, samples)
            }
        }

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        return TrevorModel(numBones, boneParents, invBindMatrices, batches, clips)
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
