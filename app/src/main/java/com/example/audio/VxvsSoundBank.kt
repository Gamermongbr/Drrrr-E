package com.example.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder

data class VxvsSegment(
    val id: Int,
    val sampleRate: Int,
    val oggBytes: ByteArray
)

data class VxvsEngineBand(
    val name: String,
    val segId: Int,
    val nativeRpm: Float,
    val fadeInStartRpm: Float,
    val fadeOutEndRpm: Float,
    val fadeInFullRpm: Float,
    val fadeOutStartRpm: Float,
    val isOffLoad: Boolean
) {
    fun weightAt(rpm: Float): Float {
        if (rpm <= fadeInStartRpm || rpm >= fadeOutEndRpm) return 0f
        val inW = if (fadeInFullRpm > fadeInStartRpm) {
            ((rpm - fadeInStartRpm) / (fadeInFullRpm - fadeInStartRpm)).coerceIn(0f, 1f)
        } else {
            1f
        }
        val outW = if (fadeOutEndRpm > fadeOutStartRpm) {
            ((fadeOutEndRpm - rpm) / (fadeOutEndRpm - fadeOutStartRpm)).coerceIn(0f, 1f)
        } else {
            1f
        }
        return minOf(inW, outW)
    }
}

class VxvsSoundBank(
    val minRpm: Float,
    val maxRpm: Float,
    val segments: Map<Int, VxvsSegment>,
    val onLoadBands: List<VxvsEngineBand>,
    val offLoadBands: List<VxvsEngineBand>
) {
    companion object {
        fun parse(bytes: ByteArray): VxvsSoundBank? {
            if (bytes.size < 32) return null
            if (bytes[0] != 'V'.code.toByte() ||
                bytes[1] != 'x'.code.toByte() ||
                bytes[2] != 'v'.code.toByte() ||
                bytes[3] != 's'.code.toByte()
            ) {
                return null
            }

            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val hdrEnd = bb.getInt(16)
            if (hdrEnd <= 24 || hdrEnd >= bytes.size) return null

            var segChunk: ByteArray? = null
            var confChunk: ByteArray? = null
            var pos = 24
            while (pos + 8 <= hdrEnd) {
                val tag = String(bytes, pos, 4, Charsets.US_ASCII)
                val sz = bb.getInt(pos + 4)
                val payloadStart = pos + 8
                val payloadEnd = payloadStart + sz
                if (sz < 0 || payloadEnd > hdrEnd) break
                when (tag) {
                    "Segm" -> segChunk = bytes.copyOfRange(payloadStart, payloadEnd)
                    "Conf" -> confChunk = bytes.copyOfRange(payloadStart, payloadEnd)
                }
                pos = payloadEnd
            }

            val segBytes = segChunk ?: return null
            val confBytes = confChunk ?: return null
            if (segBytes.size < 32 || confBytes.size < 360) return null

            // Parse Segm table -> raw Ogg Vorbis byte slices
            val segBb = ByteBuffer.wrap(segBytes).order(ByteOrder.LITTLE_ENDIAN)
            val nSeg = segBb.getInt(0)
            if (nSeg <= 0) return null
            val stride = (segBytes.size - 4) / nSeg
            if (stride < 24) return null

            val segMap = LinkedHashMap<Int, VxvsSegment>(nSeg)
            for (i in 0 until nSeg) {
                val off = 4 + i * stride
                val segId = segBb.getInt(off)
                val sampleRate = segBb.getInt(off + 8).coerceIn(8000, 48000)
                val dataOff = segBb.getInt(off + 12)
                val dataLen = segBb.getInt(off + 16)
                val absStart = hdrEnd + dataOff
                val absEnd = absStart + dataLen
                if (dataLen > 0 && absStart >= hdrEnd && absEnd <= bytes.size) {
                    segMap[segId] = VxvsSegment(
                        id = segId,
                        sampleRate = sampleRate,
                        oggBytes = bytes.copyOfRange(absStart, absEnd)
                    )
                }
            }
            if (segMap.isEmpty()) return null

            // Parse Conf RPM curve & ON/OFF band table
            val confBb = ByteBuffer.wrap(confBytes).order(ByteOrder.LITTLE_ENDIAN)
            val minRpm = confBb.getInt(4).coerceIn(600, 2000).toFloat()
            val maxRpm = confBb.getInt(8).coerceIn(5000, 14000).toFloat()

            val offSoundsIdx = indexOfAscii(confBytes, "offsounds")
            if (offSoundsIdx < 0) return null
            val countOffset = offSoundsIdx + 136
            if (countOffset + 4 >= confBytes.size) return null

            val bandCount = confBb.getInt(countOffset)
            if (bandCount <= 0 || bandCount > 64) return null
            val entriesStart = countOffset + 4
            val entrySize = (confBytes.size - entriesStart) / bandCount
            if (entrySize < 64) return null

            val rawBands = ArrayList<VxvsEngineBand>(bandCount)
            var splitToOffLoad = false
            for (i in 0 until bandCount) {
                val eOff = entriesStart + i * entrySize
                if (eOff + 60 > confBytes.size) break
                val name = readNullTerminatedAscii(confBytes, eOff, 36)
                val segId = confBb.getInt(eOff + 36)
                val nativeRpm = confBb.getInt(eOff + 40).coerceAtLeast(500).toFloat()
                val fadeInStart = confBb.getInt(eOff + 44).toFloat()
                val fadeOutEnd = confBb.getInt(eOff + 48).toFloat()
                val fadeInFull = confBb.getInt(eOff + 52).toFloat()
                val fadeOutStart = confBb.getInt(eOff + 56).toFloat()

                if (i > 0 && (name.contains("off", ignoreCase = true) || name.contains("idle", ignoreCase = true))) {
                    splitToOffLoad = true
                }

                if (segMap.containsKey(segId)) {
                    rawBands.add(
                        VxvsEngineBand(
                            name = name,
                            segId = segId,
                            nativeRpm = nativeRpm,
                            fadeInStartRpm = fadeInStart,
                            fadeOutEndRpm = fadeOutEnd,
                            fadeInFullRpm = fadeInFull,
                            fadeOutStartRpm = fadeOutStart,
                            isOffLoad = splitToOffLoad
                        )
                    )
                }
            }

            val onList = rawBands.filter { !it.isOffLoad }
            val offList = rawBands.filter { it.isOffLoad }.ifEmpty { onList }
            if (onList.isEmpty()) return null

            return VxvsSoundBank(
                minRpm = minRpm,
                maxRpm = maxRpm,
                segments = segMap,
                onLoadBands = onList,
                offLoadBands = offList
            )
        }

        private fun indexOfAscii(haystack: ByteArray, needle: String): Int {
            val target = needle.toByteArray(Charsets.US_ASCII)
            if (target.isEmpty() || haystack.size < target.size) return -1
            outer@ for (i in 0..(haystack.size - target.size)) {
                for (j in target.indices) {
                    if (haystack[i + j] != target[j]) continue@outer
                }
                return i
            }
            return -1
        }

        private fun readNullTerminatedAscii(bytes: ByteArray, offset: Int, maxLen: Int): String {
            var end = offset
            val limit = minOf(bytes.size, offset + maxLen)
            while (end < limit && bytes[end] != 0.toByte()) {
                end++
            }
            return String(bytes, offset, end - offset, Charsets.US_ASCII)
        }
    }
}
