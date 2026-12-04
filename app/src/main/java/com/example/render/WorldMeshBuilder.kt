package com.example.render

import com.example.physics.CustomWorldData
import com.example.physics.RoadIntersection
import com.example.physics.RoadPolyline
import com.example.physics.RoadType
import com.example.physics.Vec2
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class CustomWorldMeshes(
    val roadVertsByType: Map<RoadType, FloatArray>,
    val junctionPlazaVerts: FloatArray,
    val junctionArmVerts: FloatArray
)

object WorldMeshBuilder {

    const val ROAD_DECK_Y = 0.14f
    const val JUNCTION_ARM_Y = 0.146f

    fun buildWorldMeshes(data: CustomWorldData): CustomWorldMeshes {
        val grouped = HashMap<RoadType, FloatArray>(RoadType.entries.size)
        for (type in RoadType.entries) {
            val roadsOfType = data.roads.filter { it.roadType == type }
            grouped[type] = buildRoadsMesh(roadsOfType, data.intersections)
        }
        return CustomWorldMeshes(
            roadVertsByType = grouped,
            junctionPlazaVerts = buildJunctionPlazaMesh(data.intersections),
            junctionArmVerts = buildJunctionArmsMesh(data.intersections)
        )
    }

    fun buildRoadsMesh(
        roads: List<RoadPolyline>,
        intersections: List<RoadIntersection> = emptyList()
    ): FloatArray {
        if (roads.isEmpty()) return FloatArray(0)

        // Trim road runs outside every intersection circle so crossing roads NEVER overlap inside junctions
        val trimmedRuns = ArrayList<TrimmedRun>()
        for (road in roads) {
            if (road.points.size < 2) continue
            val tileLen = when (road.roadType) {
                RoadType.TWO_LANE -> 8.0f
                RoadType.FOUR_LANE -> 9.5f
                RoadType.HIGHWAY -> 10.5f
                RoadType.ALLEY -> 6.0f
            }
            val runs = trimPolylineOutsideIntersections(road.points, intersections)
            for (run in runs) {
                if (run.size >= 2) {
                    trimmedRuns.add(TrimmedRun(run, road.width, tileLen))
                }
            }
        }
        if (trimmedRuns.isEmpty()) return FloatArray(0)

        // Each segment emits 1 top deck quad (6 verts) + 2 outer concrete curb bevel skirts (12 verts) = 18 verts
        var totalVerts = 0
        for (r in trimmedRuns) {
            totalVerts += (r.points.size - 1) * 18
        }
        if (totalVerts == 0) return FloatArray(0)

        val out = FloatArray(totalVerts * 8)
        var idx = 0

        for (run in trimmedRuns) {
            val pts = run.points
            val halfW = run.width * 0.5f
            val skirtOut = 0.24f

            val rx = FloatArray(pts.size)
            val rz = FloatArray(pts.size)
            val vCoords = FloatArray(pts.size)
            var arcLen = 0f

            for (i in pts.indices) {
                if (i > 0) {
                    val ddx = pts[i].x - pts[i - 1].x
                    val ddz = pts[i].z - pts[i - 1].z
                    arcLen += sqrt(ddx * ddx + ddz * ddz)
                }
                vCoords[i] = arcLen / run.tileLengthMeters

                val nX: Float
                val nZ: Float
                when (i) {
                    0 -> {
                        val dx = pts[1].x - pts[0].x
                        val dz = pts[1].z - pts[0].z
                        val l = sqrt(dx * dx + dz * dz).coerceAtLeast(0.001f)
                        nX = -dz / l
                        nZ = dx / l
                    }
                    pts.lastIndex -> {
                        val dx = pts[i].x - pts[i - 1].x
                        val dz = pts[i].z - pts[i - 1].z
                        val l = sqrt(dx * dx + dz * dz).coerceAtLeast(0.001f)
                        nX = -dz / l
                        nZ = dx / l
                    }
                    else -> {
                        val ax = pts[i].x - pts[i - 1].x
                        val az = pts[i].z - pts[i - 1].z
                        val al = sqrt(ax * ax + az * az).coerceAtLeast(0.001f)
                        val n0x = -az / al
                        val n0z = ax / al

                        val bx = pts[i + 1].x - pts[i].x
                        val bz = pts[i + 1].z - pts[i].z
                        val bl = sqrt(bx * bx + bz * bz).coerceAtLeast(0.001f)
                        val n1x = -bz / bl
                        val n1z = bx / bl

                        val mx = n0x + n1x
                        val mz = n0z + n1z
                        val mLen = sqrt(mx * mx + mz * mz)
                        if (mLen < 0.05f) {
                            nX = n0x
                            nZ = n0z
                        } else {
                            val ux = mx / mLen
                            val uz = mz / mLen
                            val dot = (ux * n0x + uz * n0z).coerceAtLeast(0.72f)
                            val miterScale = (1f / dot).coerceIn(1f, 1.38f)
                            nX = ux * miterScale
                            nZ = uz * miterScale
                        }
                    }
                }
                rx[i] = nX
                rz[i] = nZ
            }

            for (i in 0 until pts.lastIndex) {
                val p0 = pts[i]
                val p1 = pts[i + 1]

                val l0x = p0.x - rx[i] * halfW
                val l0z = p0.z - rz[i] * halfW
                val r0x = p0.x + rx[i] * halfW
                val r0z = p0.z + rz[i] * halfW

                val l1x = p1.x - rx[i + 1] * halfW
                val l1z = p1.z - rz[i + 1] * halfW
                val r1x = p1.x + rx[i + 1] * halfW
                val r1z = p1.z + rz[i + 1] * halfW

                val v0 = vCoords[i]
                val v1 = vCoords[i + 1]

                // 1. Road top deck (CCW from +Y)
                idx = pushUpwardQuad(
                    out, idx,
                    l0x, l0z, 0f, v0,
                    r0x, r0z, 1f, v0,
                    r1x, r1z, 1f, v1,
                    l1x, l1z, 0f, v1,
                    ROAD_DECK_Y
                )

                // 2. Left 3D concrete curb bevel skirt down to Y=0
                val l0bX = p0.x - rx[i] * (halfW + skirtOut)
                val l0bZ = p0.z - rz[i] * (halfW + skirtOut)
                val l1bX = p1.x - rx[i + 1] * (halfW + skirtOut)
                val l1bZ = p1.z - rz[i + 1] * (halfW + skirtOut)
                idx = pushSideQuad(
                    out, idx,
                    l0x, ROAD_DECK_Y, l0z, 0.02f, v0,
                    l1x, ROAD_DECK_Y, l1z, 0.02f, v1,
                    l1bX, 0f, l1bZ, 0.05f, v1,
                    l0bX, 0f, l0bZ, 0.05f, v0,
                    outwardHintX = -rx[i], outwardHintZ = -rz[i]
                )

                // 3. Right 3D concrete curb bevel skirt down to Y=0
                val r0bX = p0.x + rx[i] * (halfW + skirtOut)
                val r0bZ = p0.z + rz[i] * (halfW + skirtOut)
                val r1bX = p1.x + rx[i + 1] * (halfW + skirtOut)
                val r1bZ = p1.z + rz[i + 1] * (halfW + skirtOut)
                idx = pushSideQuad(
                    out, idx,
                    r0x, ROAD_DECK_Y, r0z, 0.98f, v0,
                    r0bX, 0f, r0bZ, 0.95f, v0,
                    r1bX, 0f, r1bZ, 0.95f, v1,
                    r1x, ROAD_DECK_Y, r1z, 0.98f, v1,
                    outwardHintX = rx[i], outwardHintZ = rz[i]
                )
            }
        }
        return if (idx == out.size) out else out.copyOf(idx)
    }

    /**
     * Exact road-trimming outside every junction trim circle so two intersecting roads
     * meet edge-to-edge with ZERO coplanar overlapping triangles inside intersections.
     */
    private fun trimPolylineOutsideIntersections(
        points: List<Vec2>,
        intersections: List<RoadIntersection>
    ): List<List<Vec2>> {
        if (intersections.isEmpty()) return listOf(points)

        val runs = ArrayList<MutableList<Vec2>>()
        var current = ArrayList<Vec2>()

        for (i in 0 until points.lastIndex) {
            val a = points[i]
            val b = points[i + 1]
            val dx = b.x - a.x
            val dz = b.z - a.z
            val segLenSq = dx * dx + dz * dz
            if (segLenSq < 1e-6f) continue

            // Collect blocked intervals [t0, t1] along segment (a -> b) inside any junction circle
            val blocked = ArrayList<Pair<Float, Float>>()
            for (inter in intersections) {
                val r = inter.trimRadius
                val fx = a.x - inter.x
                val fz = a.z - inter.z
                val bb = 2f * (fx * dx + fz * dz)
                val cc = fx * fx + fz * fz - r * r
                val disc = bb * bb - 4f * segLenSq * cc
                if (disc <= 0f) continue
                val sqrtDisc = sqrt(disc)
                val t0 = ((-bb - sqrtDisc) / (2f * segLenSq)).coerceIn(0f, 1f)
                val t1 = ((-bb + sqrtDisc) / (2f * segLenSq)).coerceIn(0f, 1f)
                if (t1 > t0 + 0.001f) {
                    blocked.add(Pair(t0, t1))
                }
            }

            if (blocked.isEmpty()) {
                if (current.isEmpty()) current.add(a)
                current.add(b)
                continue
            }

            blocked.sortBy { it.first }
            val mergedBlocked = ArrayList<Pair<Float, Float>>()
            for (iv in blocked) {
                if (mergedBlocked.isEmpty() || iv.first > mergedBlocked.last().second + 0.002f) {
                    mergedBlocked.add(iv)
                } else {
                    val prev = mergedBlocked.last()
                    mergedBlocked[mergedBlocked.lastIndex] = Pair(prev.first, max(prev.second, iv.second))
                }
            }

            var cursor = 0f
            for (iv in mergedBlocked) {
                if (iv.first > cursor + 0.004f) {
                    val pStart = Vec2(a.x + dx * cursor, a.z + dz * cursor)
                    val pEnd = Vec2(a.x + dx * iv.first, a.z + dz * iv.first)
                    if (current.isEmpty() || distSq(current.last(), pStart) > 0.04f) {
                        if (current.size >= 2) runs.add(current)
                        current = ArrayList()
                        current.add(pStart)
                    }
                    current.add(pEnd)
                    if (iv.first < 0.996f) {
                        if (current.size >= 2) runs.add(current)
                        current = ArrayList()
                    }
                }
                cursor = max(cursor, iv.second)
            }
            if (cursor < 0.996f) {
                val pStart = Vec2(a.x + dx * cursor, a.z + dz * cursor)
                if (current.isEmpty() || distSq(current.last(), pStart) > 0.04f) {
                    if (current.size >= 2) runs.add(current)
                    current = ArrayList()
                    current.add(pStart)
                }
                current.add(b)
            } else {
                if (current.size >= 2) runs.add(current)
                current = ArrayList()
            }
        }
        if (current.size >= 2) runs.add(current)
        return runs
    }

    /**
     * Exact polygon-fan asphalt junction hub bridging every incoming road's exact arm width
     * at trimRadius, with smooth curved curb corners between adjacent arms and zero Z-fighting.
     */
    private fun buildJunctionPlazaMesh(intersections: List<RoadIntersection>): FloatArray {
        if (intersections.isEmpty()) return FloatArray(0)

        val out = ArrayList<Float>(intersections.size * 48 * 8)

        for (inter in intersections) {
            val arms = inter.armAnglesRad
            if (arms.isEmpty()) continue
            val armWidths = inter.armWidths
            val dEnd = inter.trimRadius + 0.04f

            // Build sorted ring vertices around the junction perimeter
            val ringX = ArrayList<Float>(arms.size * 4)
            val ringZ = ArrayList<Float>(arms.size * 4)

            val sortedIndices = arms.indices.sortedBy { arms[it] }
            for (k in sortedIndices.indices) {
                val idxA = sortedIndices[k]
                val idxB = sortedIndices[(k + 1) % sortedIndices.size]
                val angA = arms[idxA]
                val angB = arms[idxB]
                val wA = (armWidths.getOrNull(idxA) ?: (inter.halfSize / 0.68f)) * 0.5f
                val wB = (armWidths.getOrNull(idxB) ?: (inter.halfSize / 0.68f)) * 0.5f

                val fxA = cos(angA); val fzA = sin(angA)
                val rxA = -fzA; val rzA = fxA

                // Left & Right edge of Arm A at trim boundary
                val lAx = inter.x + fxA * dEnd - rxA * wA
                val lAz = inter.z + fzA * dEnd - rzA * wA
                val rAx = inter.x + fxA * dEnd + rxA * wA
                val rAz = inter.z + fzA * dEnd + rzA * wA

                ringX.add(lAx); ringZ.add(lAz)
                ringX.add(rAx); ringZ.add(rAz)

                // Insert rounded fillet midpoint between Right corner of Arm A and Left corner of Arm B
                val fxB = cos(angB); val fzB = sin(angB)
                val rxB = -fzB; val rzB = fxB
                val lBx = inter.x + fxB * dEnd - rxB * wB
                val lBz = inter.z + fzB * dEnd - rzB * wB

                var delta = angB - angA
                if (delta <= 0f) delta += (2f * PI.toFloat())
                if (delta > 0.35f) {
                    val midAng = angA + delta * 0.5f
                    val filletR = min(dEnd, max(wA, wB) * 1.18f)
                    val mx = (rAx + lBx) * 0.5f * 0.55f + (inter.x + cos(midAng) * filletR) * 0.45f
                    val mz = (rAz + lBz) * 0.5f * 0.55f + (inter.z + sin(midAng) * filletR) * 0.45f
                    ringX.add(mx); ringZ.add(mz)
                }
            }

            // Fan triangles from junction center to perimeter ring (strictly +Y normal)
            for (i in ringX.indices) {
                val j = (i + 1) % ringX.size
                val ax = ringX[i]; val az = ringZ[i]
                val bx = ringX[j]; val bz = ringZ[j]

                val e1x = ax - inter.x; val e1z = az - inter.z
                val e2x = bx - inter.x; val e2z = bz - inter.z
                val crossY = e1z * e2x - e1x * e2z
                val u0 = 0.5f + ((ax - inter.x) / (dEnd * 2.2f)).coerceIn(-0.48f, 0.48f)
                val v0 = 0.5f + ((az - inter.z) / (dEnd * 2.2f)).coerceIn(-0.48f, 0.48f)
                val u1 = 0.5f + ((bx - inter.x) / (dEnd * 2.2f)).coerceIn(-0.48f, 0.48f)
                val v1 = 0.5f + ((bz - inter.z) / (dEnd * 2.2f)).coerceIn(-0.48f, 0.48f)

                if (crossY >= 0f) {
                    addVert(out, inter.x, ROAD_DECK_Y, inter.z, 0f, 1f, 0f, 0.5f, 0.5f)
                    addVert(out, ax, ROAD_DECK_Y, az, 0f, 1f, 0f, u0, v0)
                    addVert(out, bx, ROAD_DECK_Y, bz, 0f, 1f, 0f, u1, v1)
                } else {
                    addVert(out, inter.x, ROAD_DECK_Y, inter.z, 0f, 1f, 0f, 0.5f, 0.5f)
                    addVert(out, bx, ROAD_DECK_Y, bz, 0f, 1f, 0f, u1, v1)
                    addVert(out, ax, ROAD_DECK_Y, az, 0f, 1f, 0f, u0, v0)
                }
            }
        }
        return out.toFloatArray()
    }

    /**
     * Per-arm aligned crosswalk + white STOP bar pads oriented strictly along each incoming road arm
     * and scaled to that arm's exact road width.
     */
    private fun buildJunctionArmsMesh(intersections: List<RoadIntersection>): FloatArray {
        var totalArms = 0
        for (inter in intersections) totalArms += inter.armAnglesRad.size
        if (totalArms == 0) return FloatArray(0)

        val out = FloatArray(totalArms * 6 * 8)
        var idx = 0

        for (inter in intersections) {
            val dInner = inter.trimRadius + 0.06f
            val dOuter = dInner + 3.15f

            inter.armAnglesRad.forEachIndexed { armIdx, armAngle ->
                val roadW = inter.armWidths.getOrNull(armIdx) ?: (inter.halfSize / 0.68f)
                val armHalfW = roadW * 0.415f
                val fx = cos(armAngle)
                val fz = sin(armAngle)
                val rx = -fz
                val rz = fx

                val l0x = inter.x + fx * dInner - rx * armHalfW
                val l0z = inter.z + fz * dInner - rz * armHalfW
                val r0x = inter.x + fx * dInner + rx * armHalfW
                val r0z = inter.z + fz * dInner + rz * armHalfW

                val l1x = inter.x + fx * dOuter - rx * armHalfW
                val l1z = inter.z + fz * dOuter - rz * armHalfW
                val r1x = inter.x + fx * dOuter + rx * armHalfW
                val r1z = inter.z + fz * dOuter + rz * armHalfW

                idx = pushUpwardQuad(
                    out, idx,
                    l0x, l0z, 0f, 0f,
                    r0x, r0z, 1f, 0f,
                    r1x, r1z, 1f, 1f,
                    l1x, l1z, 0f, 1f,
                    JUNCTION_ARM_Y
                )
            }
        }
        return out
    }

    /**
     * Unit building box spanning X:[-1..1], Y:[0..1], Z:[-1..1] with pos3+normal3+uv2 (32 bytes/vert).
     */
    fun buildTexturedUnitBuildingMesh(): FloatArray {
        val out = FloatArray(36 * 8)
        var idx = 0

        fun quad(
            x0: Float, y0: Float, z0: Float, u0: Float, v0: Float,
            x1: Float, y1: Float, z1: Float, u1: Float, v1: Float,
            x2: Float, y2: Float, z2: Float, u2: Float, v2: Float,
            x3: Float, y3: Float, z3: Float, u3: Float, v3: Float,
            nx: Float, ny: Float, nz: Float
        ) {
            idx = pushVert(out, idx, x0, y0, z0, nx, ny, nz, u0, v0)
            idx = pushVert(out, idx, x1, y1, z1, nx, ny, nz, u1, v1)
            idx = pushVert(out, idx, x2, y2, z2, nx, ny, nz, u2, v2)

            idx = pushVert(out, idx, x0, y0, z0, nx, ny, nz, u0, v0)
            idx = pushVert(out, idx, x2, y2, z2, nx, ny, nz, u2, v2)
            idx = pushVert(out, idx, x3, y3, z3, nx, ny, nz, u3, v3)
        }

        // Front (+Z)
        quad(-1f, 0f, 1f, 0f, 1f, 1f, 0f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 0f, -1f, 1f, 1f, 0f, 0f, 0f, 0f, 1f)
        // Back (-Z)
        quad(1f, 0f, -1f, 0f, 1f, -1f, 0f, -1f, 1f, 1f, -1f, 1f, -1f, 1f, 0f, 1f, 1f, -1f, 0f, 0f, 0f, 0f, -1f)
        // Right (+X)
        quad(1f, 0f, 1f, 0f, 1f, 1f, 0f, -1f, 1f, 1f, 1f, 1f, -1f, 1f, 0f, 1f, 1f, 1f, 0f, 0f, 1f, 0f, 0f)
        // Left (-X)
        quad(-1f, 0f, -1f, 0f, 1f, -1f, 0f, 1f, 1f, 1f, -1f, 1f, 1f, 1f, 0f, -1f, 1f, -1f, 0f, 0f, -1f, 0f, 0f)
        // Roof (+Y) — flat concrete slab UV region
        quad(-1f, 1f, 1f, 0.01f, 0.01f, 1f, 1f, 1f, 0.06f, 0.01f, 1f, 1f, -1f, 0.06f, 0.06f, -1f, 1f, -1f, 0.01f, 0.06f, 0f, 1f, 0f)
        // Bottom (-Y)
        quad(-1f, 0f, -1f, 0f, 0f, 1f, 0f, -1f, 0.05f, 0f, 1f, 0f, 1f, 0.05f, 0.05f, -1f, 0f, 1f, 0f, 0.05f, 0f, -1f, 0f)

        return out
    }

    private fun pushUpwardQuad(
        out: FloatArray,
        startIdx: Int,
        x0: Float, z0: Float, u0: Float, v0: Float,
        x1: Float, z1: Float, u1: Float, v1: Float,
        x2: Float, z2: Float, u2: Float, v2: Float,
        x3: Float, z3: Float, u3: Float, v3: Float,
        y: Float
    ): Int {
        var idx = startIdx
        val e1x = x1 - x0
        val e1z = z1 - z0
        val e2x = x2 - x0
        val e2z = z2 - z0
        val crossY = e1z * e2x - e1x * e2z
        if (crossY >= 0f) {
            idx = pushVert(out, idx, x0, y, z0, 0f, 1f, 0f, u0, v0)
            idx = pushVert(out, idx, x1, y, z1, 0f, 1f, 0f, u1, v1)
            idx = pushVert(out, idx, x2, y, z2, 0f, 1f, 0f, u2, v2)

            idx = pushVert(out, idx, x0, y, z0, 0f, 1f, 0f, u0, v0)
            idx = pushVert(out, idx, x2, y, z2, 0f, 1f, 0f, u2, v2)
            idx = pushVert(out, idx, x3, y, z3, 0f, 1f, 0f, u3, v3)
        } else {
            idx = pushVert(out, idx, x0, y, z0, 0f, 1f, 0f, u0, v0)
            idx = pushVert(out, idx, x2, y, z2, 0f, 1f, 0f, u2, v2)
            idx = pushVert(out, idx, x1, y, z1, 0f, 1f, 0f, u1, v1)

            idx = pushVert(out, idx, x0, y, z0, 0f, 1f, 0f, u0, v0)
            idx = pushVert(out, idx, x3, y, z3, 0f, 1f, 0f, u3, v3)
            idx = pushVert(out, idx, x2, y, z2, 0f, 1f, 0f, u2, v2)
        }
        return idx
    }

    private fun pushSideQuad(
        out: FloatArray,
        startIdx: Int,
        x0: Float, y0: Float, z0: Float, u0: Float, v0: Float,
        x1: Float, y1: Float, z1: Float, u1: Float, v1: Float,
        x2: Float, y2: Float, z2: Float, u2: Float, v2: Float,
        x3: Float, y3: Float, z3: Float, u3: Float, v3: Float,
        outwardHintX: Float, outwardHintZ: Float
    ): Int {
        val ax = x1 - x0; val ay = y1 - y0; val az = z1 - z0
        val bx = x2 - x0; val by = y2 - y0; val bz = z2 - z0
        var nx = ay * bz - az * by
        var ny = az * bx - ax * bz
        var nz = ax * by - ay * bx
        val flip = nx * outwardHintX + nz * outwardHintZ < 0f
        if (flip) {
            nx = -nx; ny = -ny; nz = -nz
        }
        val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.001f)
        nx /= nLen; ny /= nLen; nz /= nLen

        var idx = startIdx
        if (!flip) {
            idx = pushVert(out, idx, x0, y0, z0, nx, ny, nz, u0, v0)
            idx = pushVert(out, idx, x1, y1, z1, nx, ny, nz, u1, v1)
            idx = pushVert(out, idx, x2, y2, z2, nx, ny, nz, u2, v2)

            idx = pushVert(out, idx, x0, y0, z0, nx, ny, nz, u0, v0)
            idx = pushVert(out, idx, x2, y2, z2, nx, ny, nz, u2, v2)
            idx = pushVert(out, idx, x3, y3, z3, nx, ny, nz, u3, v3)
        } else {
            idx = pushVert(out, idx, x0, y0, z0, nx, ny, nz, u0, v0)
            idx = pushVert(out, idx, x2, y2, z2, nx, ny, nz, u2, v2)
            idx = pushVert(out, idx, x1, y1, z1, nx, ny, nz, u1, v1)

            idx = pushVert(out, idx, x0, y0, z0, nx, ny, nz, u0, v0)
            idx = pushVert(out, idx, x3, y3, z3, nx, ny, nz, u3, v3)
            idx = pushVert(out, idx, x2, y2, z2, nx, ny, nz, u2, v2)
        }
        return idx
    }

    private fun pushVert(
        arr: FloatArray, startIdx: Int,
        x: Float, y: Float, z: Float,
        nx: Float, ny: Float, nz: Float,
        u: Float, v: Float
    ): Int {
        var i = startIdx
        arr[i++] = x; arr[i++] = y; arr[i++] = z
        arr[i++] = nx; arr[i++] = ny; arr[i++] = nz
        arr[i++] = u; arr[i++] = v
        return i
    }

    private fun addVert(
        out: ArrayList<Float>,
        x: Float, y: Float, z: Float,
        nx: Float, ny: Float, nz: Float,
        u: Float, v: Float
    ) {
        out.add(x); out.add(y); out.add(z)
        out.add(nx); out.add(ny); out.add(nz)
        out.add(u); out.add(v)
    }

    private fun distSq(a: Vec2, b: Vec2): Float {
        val dx = b.x - a.x
        val dz = b.z - a.z
        return dx * dx + dz * dz
    }

    private data class TrimmedRun(
        val points: List<Vec2>,
        val width: Float,
        val tileLengthMeters: Float
    )
}
