package com.example.render

import com.example.physics.BuildingShape
import com.example.physics.CustomWorldData
import com.example.physics.RoadIntersection
import com.example.physics.RoadPolyline
import com.example.physics.RoadSurfaceSampler
import com.example.physics.RoadType
import com.example.physics.TerrainField
import com.example.physics.Vec2
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class TerrainMeshBuffers(
    val vertices: FloatArray,
    val indices: ShortArray
)

data class CustomWorldMeshes(
    val roadVertsByType: Map<RoadType, FloatArray>,
    val junctionPlazaVerts: FloatArray,
    val mudJunctionPlazaVerts: FloatArray,
    val junctionArmVerts: FloatArray,
    val bridgeStructureVerts: FloatArray,
    val terrainMesh: TerrainMeshBuffers
)

object WorldMeshBuilder {

    const val ROAD_DECK_Y = 0.045f
    const val JUNCTION_ARM_Y = 0.053f

    fun buildWorldMeshes(data: CustomWorldData): CustomWorldMeshes {
        val grouped = HashMap<RoadType, FloatArray>(RoadType.entries.size)
        for (type in RoadType.entries) {
            val roadsOfType = data.roads.filter { it.roadType == type }
            grouped[type] = buildRoadsMesh(roadsOfType, data.intersections, data.terrain)
        }
        val groundRoads = data.roads.filter { !it.isBridge }
        return CustomWorldMeshes(
            roadVertsByType = grouped,
            junctionPlazaVerts = buildJunctionPlazaMesh(data.intersections, unpavedOnly = false, terrain = data.terrain),
            mudJunctionPlazaVerts = buildJunctionPlazaMesh(data.intersections, unpavedOnly = true, terrain = data.terrain),
            junctionArmVerts = buildJunctionArmsMesh(data.intersections, data.terrain),
            bridgeStructureVerts = buildBridgeStructuresMesh(data.roads, groundRoads, data.terrain),
            terrainMesh = buildTerrainMesh(data.terrain)
        )
    }

    /**
     * Indexed heightfield mesh (121x121 vertices, 8 floats/vert: pos3 + norm3 + uv2) for TerrainField.
     */
    fun buildTerrainMesh(terrain: TerrainField): TerrainMeshBuffers {
        if (terrain.isFlat) return TerrainMeshBuffers(FloatArray(0), ShortArray(0))
        val g = TerrainField.GRID_SIZE
        val verts = FloatArray(g * g * 8)
        var vIdx = 0
        for (iz in 0 until g) {
            val z = terrain.gridZ(iz)
            val vTex = iz.toFloat() * 0.5f
            for (ix in 0 until g) {
                val x = terrain.gridX(ix)
                val y = terrain.sampleHeight(x, z)
                val (nx, ny, nz) = terrain.sampleNormal(x, z)
                verts[vIdx++] = x
                verts[vIdx++] = y
                verts[vIdx++] = z
                verts[vIdx++] = nx
                verts[vIdx++] = ny
                verts[vIdx++] = nz
                verts[vIdx++] = ix.toFloat() * 0.5f
                verts[vIdx++] = vTex
            }
        }
        val quadCount = (g - 1) * (g - 1)
        val indices = ShortArray(quadCount * 6)
        var iIdx = 0
        for (iz in 0 until g - 1) {
            val row0 = iz * g
            val row1 = (iz + 1) * g
            for (ix in 0 until g - 1) {
                val i00 = (row0 + ix).toShort()
                val i10 = (row0 + ix + 1).toShort()
                val i01 = (row1 + ix).toShort()
                val i11 = (row1 + ix + 1).toShort()
                // CCW outward (+Y) winding
                indices[iIdx++] = i00
                indices[iIdx++] = i01
                indices[iIdx++] = i11
                indices[iIdx++] = i00
                indices[iIdx++] = i11
                indices[iIdx++] = i10
            }
        }
        return TerrainMeshBuffers(verts, indices)
    }

    private fun junctionDeckY(inter: RoadIntersection, terrain: TerrainField): Float {
        val base = terrain.sampleHeight(inter.x, inter.z)
        return if (inter.isBridgeDeck) base + 6.55f else base + ROAD_DECK_Y
    }

    fun buildRoadsMesh(
        roads: List<RoadPolyline>,
        intersections: List<RoadIntersection> = emptyList(),
        terrain: TerrainField = TerrainField.FLAT
    ): FloatArray {
        if (roads.isEmpty()) return FloatArray(0)

        val runSpecs = ArrayList<TrimmedRun3D>()
        for (road in roads) {
            if (road.points.size < 2) continue
            val tileLen = when (road.roadType) {
                RoadType.NORMAL -> 8.5f
                RoadType.PITCH -> 8.0f
                RoadType.MUD -> 6.5f
                RoadType.HIGHWAY -> 11.0f
                RoadType.NATIONAL_WAY -> 12.5f
            }

            val fullPts = if (road.isBridge) {
                RoadSurfaceSampler.subdivideForTerrain(road.points, stepMeters = 3.5f)
            } else {
                RoadSurfaceSampler.subdivideForTerrain(road.points, stepMeters = 4.0f)
            }
            val cumDist = RoadSurfaceSampler.computeCumulativeDistances(fullPts)
            val totalLen = cumDist.lastOrNull()?.coerceAtLeast(0.1f) ?: 1f
            val startGroundY = terrain.sampleHeight(fullPts.first().x, fullPts.first().z)
            val endGroundY = terrain.sampleHeight(fullPts.last().x, fullPts.last().z)

            // Filter applicable intersections for this road:
            // Ground roads interact with ground hubs; bridges interact with bridge-deck hubs or ground hubs ONLY near endpoints.
            val relevantInters = intersections.filter { inter ->
                if (!road.isBridge) {
                    !inter.isBridgeDeck
                } else {
                    if (inter.isBridgeDeck) true
                    else {
                        val dStart = dist2(fullPts.first(), Vec2(inter.x, inter.z))
                        val dEnd = dist2(fullPts.last(), Vec2(inter.x, inter.z))
                        val lim = inter.trimRadius + 5.0f
                        dStart <= lim * lim || dEnd <= lim * lim
                    }
                }
            }

            val trimmedRuns = trimPolylineOutsideIntersections(fullPts, relevantInters)
            for (tr in trimmedRuns) {
                if (tr.points.size < 2) continue
                runSpecs.add(
                    TrimmedRun3D(
                        points = tr.points,
                        startSeam = tr.startSeam,
                        endSeam = tr.endSeam,
                        road = road,
                        totalRoadLen = totalLen,
                        fullStartPt = fullPts.first(),
                        fullCumDist = cumDist,
                        fullPts = fullPts,
                        startGroundY = startGroundY,
                        endGroundY = endGroundY,
                        tileLengthMeters = tileLen,
                        includeCurbs = road.roadType != RoadType.MUD && !road.isBridge
                    )
                )
            }
        }
        if (runSpecs.isEmpty()) return FloatArray(0)

        var totalVerts = 0
        for (r in runSpecs) {
            totalVerts += (r.points.size - 1) * (if (r.includeCurbs) 18 else 6)
        }
        if (totalVerts == 0) return FloatArray(0)

        val out = ArrayList<Float>(totalVerts * 8)

        for (run in runSpecs) {
            val pts = run.points
            val n = pts.size
            val halfW = run.road.width * 0.5f
            val skirtOut = 0.28f

            val lX = FloatArray(n); val lY = FloatArray(n); val lZ = FloatArray(n)
            val rX = FloatArray(n); val rY = FloatArray(n); val rZ = FloatArray(n)
            val cY = FloatArray(n)
            val rightX = FloatArray(n); val rightZ = FloatArray(n)
            val vCoords = FloatArray(n)

            var arcLen = 0f
            for (i in 0 until n) {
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
                        nX = -dz / l; nZ = dx / l
                    }
                    n - 1 -> {
                        val dx = pts[i].x - pts[i - 1].x
                        val dz = pts[i].z - pts[i - 1].z
                        val l = sqrt(dx * dx + dz * dz).coerceAtLeast(0.001f)
                        nX = -dz / l; nZ = dx / l
                    }
                    else -> {
                        val ax = pts[i].x - pts[i - 1].x; val az = pts[i].z - pts[i - 1].z
                        val al = sqrt(ax * ax + az * az).coerceAtLeast(0.001f)
                        val n0x = -az / al; val n0z = ax / al

                        val bx = pts[i + 1].x - pts[i].x; val bz = pts[i + 1].z - pts[i].z
                        val bl = sqrt(bx * bx + bz * bz).coerceAtLeast(0.001f)
                        val n1x = -bz / bl; val n1z = bx / bl

                        val mx = n0x + n1x; val mz = n0z + n1z
                        val mLen = sqrt(mx * mx + mz * mz)
                        if (mLen < 0.05f) {
                            nX = n0x; nZ = n0z
                        } else {
                            val ux = mx / mLen; val uz = mz / mLen
                            val dot = (ux * n0x + uz * n0z).coerceAtLeast(0.72f)
                            val miterScale = (1f / dot).coerceIn(1f, 1.38f)
                            nX = ux * miterScale; nZ = uz * miterScale
                        }
                    }
                }
                rightX[i] = nX
                rightZ[i] = nZ

                val distOnRoad = projectDistAlongPolyline(pts[i], run.fullPts, run.fullCumDist)
                val baseY = RoadSurfaceSampler.sampleRoadCenterY(
                    road = run.road,
                    terrain = terrain,
                    wx = pts[i].x,
                    wz = pts[i].z,
                    distAlong = distOnRoad,
                    totalLen = run.totalRoadLen,
                    startGroundY = run.startGroundY,
                    endGroundY = run.endGroundY
                )

                // Compute left/right edge positions (snapped identically to intersection arm seam at i=0 / i=last!)
                val seam = when (i) {
                    0 -> run.startSeam
                    n - 1 -> run.endSeam
                    else -> null
                }

                if (seam != null) {
                    val seamY = junctionDeckY(seam.inter, terrain)
                    cY[i] = seamY
                    // Match road left/right orientation to hub seam L/R
                    val dotR = nX * seam.armRightX + nZ * seam.armRightZ
                    if (dotR >= 0f) {
                        lX[i] = seam.armLeftX; lZ[i] = seam.armLeftZ; lY[i] = seamY
                        rX[i] = seam.armRightX; rZ[i] = seam.armRightZ; rY[i] = seamY
                    } else {
                        lX[i] = seam.armRightX; lZ[i] = seam.armRightZ; lY[i] = seamY
                        rX[i] = seam.armLeftX; rZ[i] = seam.armLeftZ; rY[i] = seamY
                    }
                } else {
                    // Blend smoothly toward attached start/end junction hub elevations over ~10m
                    var yBlend = baseY
                    run.startSeam?.let { sSeam ->
                        val dS = sqrt(dist2(pts[i], Vec2(sSeam.armCenterX, sSeam.armCenterZ)))
                        if (dS < 10f) {
                            val w = (1f - dS / 10f)
                            yBlend = yBlend + (junctionDeckY(sSeam.inter, terrain) - yBlend) * w
                        }
                    }
                    run.endSeam?.let { eSeam ->
                        val dE = sqrt(dist2(pts[i], Vec2(eSeam.armCenterX, eSeam.armCenterZ)))
                        if (dE < 10f) {
                            val w = (1f - dE / 10f)
                            yBlend = yBlend + (junctionDeckY(eSeam.inter, terrain) - yBlend) * w
                        }
                    }
                    cY[i] = yBlend
                    lX[i] = pts[i].x - nX * halfW
                    lZ[i] = pts[i].z - nZ * halfW
                    rX[i] = pts[i].x + nX * halfW
                    rZ[i] = pts[i].z + nZ * halfW
                    if (run.road.isBridge) {
                        lY[i] = yBlend
                        rY[i] = yBlend
                    } else {
                        // Gentle hillside camber clamp (max ~11% cross-slope)
                        val maxCross = run.road.width * 0.10f
                        val rawLY = terrain.sampleHeight(lX[i], lZ[i]) + ROAD_DECK_Y
                        val rawRY = terrain.sampleHeight(rX[i], rZ[i]) + ROAD_DECK_Y
                        lY[i] = rawLY.coerceIn(yBlend - maxCross, yBlend + maxCross)
                        rY[i] = rawRY.coerceIn(yBlend - maxCross, yBlend + maxCross)
                    }
                }
            }

            for (i in 0 until n - 1) {
                val v0 = vCoords[i]
                val v1 = vCoords[i + 1]

                // 1. Sloped 3D Road top deck (CCW from +Y, true surface normal!)
                pushQuad3D(
                    out,
                    lX[i], lY[i], lZ[i], 0f, v0,
                    rX[i], rY[i], rZ[i], 1f, v0,
                    rX[i + 1], rY[i + 1], rZ[i + 1], 1f, v1,
                    lX[i + 1], lY[i + 1], lZ[i + 1], 0f, v1
                )

                if (run.includeCurbs) {
                    // 2. Left embankment / curb skirt embedded deep into hillside terrain
                    val l0bX = lX[i] - rightX[i] * skirtOut
                    val l0bZ = lZ[i] - rightZ[i] * skirtOut
                    val l1bX = lX[i + 1] - rightX[i + 1] * skirtOut
                    val l1bZ = lZ[i + 1] - rightZ[i + 1] * skirtOut
                    val l0bY = min(lY[i] - 0.15f, terrain.sampleHeight(l0bX, l0bZ) - 1.25f)
                    val l1bY = min(lY[i + 1] - 0.15f, terrain.sampleHeight(l1bX, l1bZ) - 1.25f)
                    val tmp = FloatArray(6 * 8)
                    pushSideQuad(
                        tmp, 0,
                        lX[i], lY[i], lZ[i], 0.02f, v0,
                        lX[i + 1], lY[i + 1], lZ[i + 1], 0.02f, v1,
                        l1bX, l1bY, l1bZ, 0.05f, v1,
                        l0bX, l0bY, l0bZ, 0.05f, v0,
                        outwardHintX = -rightX[i], outwardHintZ = -rightZ[i]
                    )
                    for (f in tmp) out.add(f)

                    // 3. Right embankment / curb skirt embedded deep into hillside terrain
                    val r0bX = rX[i] + rightX[i] * skirtOut
                    val r0bZ = rZ[i] + rightZ[i] * skirtOut
                    val r1bX = rX[i + 1] + rightX[i + 1] * skirtOut
                    val r1bZ = rZ[i + 1] + rightZ[i + 1] * skirtOut
                    val r0bY = min(rY[i] - 0.15f, terrain.sampleHeight(r0bX, r0bZ) - 1.25f)
                    val r1bY = min(rY[i + 1] - 0.15f, terrain.sampleHeight(r1bX, r1bZ) - 1.25f)
                    pushSideQuad(
                        tmp, 0,
                        rX[i], rY[i], rZ[i], 0.98f, v0,
                        r0bX, r0bY, r0bZ, 0.95f, v0,
                        r1bX, r1bY, r1bZ, 0.95f, v1,
                        rX[i + 1], rY[i + 1], rZ[i + 1], 0.98f, v1,
                        outwardHintX = rightX[i], outwardHintZ = rightZ[i]
                    )
                    for (f in tmp) out.add(f)
                }
            }
        }
        return out.toFloatArray()
    }

    /**
     * Generates concrete bridge underside soffit, side safety parapets, and straddling support piers
     * for every `RoadPolyline` marked `isBridge = true`.
     */
    private fun buildBridgeStructuresMesh(
        allRoads: List<RoadPolyline>,
        groundRoads: List<RoadPolyline>,
        terrain: TerrainField
    ): FloatArray {
        val bridges = allRoads.filter { it.isBridge && it.points.size >= 2 }
        if (bridges.isEmpty()) return FloatArray(0)

        val out = ArrayList<Float>(bridges.size * 600)
        val cU0 = 0.001f; val cU1 = 0.003f

        for (bridge in bridges) {
            val pts = RoadSurfaceSampler.subdivideForTerrain(bridge.points, stepMeters = 3.5f)
            if (pts.size < 2) continue
            val cumDist = RoadSurfaceSampler.computeCumulativeDistances(pts)
            val totalLen = cumDist.lastOrNull()?.coerceAtLeast(0.1f) ?: 1f
            val startGY = terrain.sampleHeight(pts.first().x, pts.first().z)
            val endGY = terrain.sampleHeight(pts.last().x, pts.last().z)

            val n = pts.size
            val halfW = bridge.width * 0.5f
            val deckY = FloatArray(n)
            val ramp = FloatArray(n)
            val rightX = FloatArray(n)
            val rightZ = FloatArray(n)

            for (i in 0 until n) {
                ramp[i] = RoadSurfaceSampler.bridgeRampFactor(cumDist[i], totalLen)
                deckY[i] = RoadSurfaceSampler.sampleRoadCenterY(
                    bridge, terrain, pts[i].x, pts[i].z, cumDist[i], totalLen, startGY, endGY
                )
                val dx: Float; val dz: Float
                when (i) {
                    0 -> { dx = pts[1].x - pts[0].x; dz = pts[1].z - pts[0].z }
                    n - 1 -> { dx = pts[i].x - pts[i - 1].x; dz = pts[i].z - pts[i - 1].z }
                    else -> { dx = pts[i + 1].x - pts[i - 1].x; dz = pts[i + 1].z - pts[i - 1].z }
                }
                val l = sqrt(dx * dx + dz * dz).coerceAtLeast(0.001f)
                rightX[i] = -dz / l
                rightZ[i] = dx / l
            }

            val tmp = FloatArray(6 * 8)
            var nextPierDist = 18.0f

            for (i in 0 until n - 1) {
                val rAvg = (ramp[i] + ramp[i + 1]) * 0.5f
                if (rAvg <= 0.06f) continue

                val wallH = (0.88f * min(1f, rAvg * 2.4f)).coerceAtLeast(0.18f)
                val slabThick = 0.72f
                val wIn = halfW
                val wOut = halfW + 0.42f

                val l0inX = pts[i].x - rightX[i] * wIn; val l0inZ = pts[i].z - rightZ[i] * wIn
                val l0outX = pts[i].x - rightX[i] * wOut; val l0outZ = pts[i].z - rightZ[i] * wOut
                val r0inX = pts[i].x + rightX[i] * wIn; val r0inZ = pts[i].z + rightZ[i] * wIn
                val r0outX = pts[i].x + rightX[i] * wOut; val r0outZ = pts[i].z + rightZ[i] * wOut

                val l1inX = pts[i + 1].x - rightX[i + 1] * wIn; val l1inZ = pts[i + 1].z - rightZ[i + 1] * wIn
                val l1outX = pts[i + 1].x - rightX[i + 1] * wOut; val l1outZ = pts[i + 1].z - rightZ[i + 1] * wOut
                val r1inX = pts[i + 1].x + rightX[i + 1] * wIn; val r1inZ = pts[i + 1].z + rightZ[i + 1] * wIn
                val r1outX = pts[i + 1].x + rightX[i + 1] * wOut; val r1outZ = pts[i + 1].z + rightZ[i + 1] * wOut

                val y0 = deckY[i]; val y1 = deckY[i + 1]
                val y0Top = y0 + wallH; val y1Top = y1 + wallH
                val y0Bot = y0 - slabThick; val y1Bot = y1 - slabThick

                // Left parapet inner face (+right), top coping (+Y), outer beam (-right)
                pushSideQuad(tmp, 0, l0inX, y0, l0inZ, cU0, cU0, l0inX, y0Top, l0inZ, cU1, cU0, l1inX, y1Top, l1inZ, cU1, cU1, l1inX, y1, l1inZ, cU0, cU1, rightX[i], rightZ[i])
                for (f in tmp) out.add(f)
                pushQuad3D(out, l0outX, y0Top, l0outZ, cU0, cU0, l0inX, y0Top, l0inZ, cU1, cU0, l1inX, y1Top, l1inZ, cU1, cU1, l1outX, y1Top, l1outZ, cU0, cU1)
                pushSideQuad(tmp, 0, l0outX, y0Top, l0outZ, cU0, cU0, l0outX, y0Bot, l0outZ, cU1, cU0, l1outX, y1Bot, l1outZ, cU1, cU1, l1outX, y1Top, l1outZ, cU0, cU1, -rightX[i], -rightZ[i])
                for (f in tmp) out.add(f)

                // Right parapet inner face (-right), top coping (+Y), outer beam (+right)
                pushSideQuad(tmp, 0, r0inX, y0Top, r0inZ, cU0, cU0, r0inX, y0, r0inZ, cU1, cU0, r1inX, y1, r1inZ, cU1, cU1, r1inX, y1Top, r1inZ, cU0, cU1, -rightX[i], -rightZ[i])
                for (f in tmp) out.add(f)
                pushQuad3D(out, r0inX, y0Top, r0inZ, cU0, cU0, r0outX, y0Top, r0outZ, cU1, cU0, r1outX, y1Top, r1outZ, cU1, cU1, r1inX, y1Top, r1inZ, cU0, cU1)
                pushSideQuad(tmp, 0, r0outX, y0Bot, r0outZ, cU0, cU0, r0outX, y0Top, r0outZ, cU1, cU0, r1outX, y1Top, r1outZ, cU1, cU1, r1outX, y1Bot, r1outZ, cU0, cU1, rightX[i], rightZ[i])
                for (f in tmp) out.add(f)

                // Bridge underside concrete soffit (facing -Y so visible from ground underneath!)
                pushQuad3D(
                    out,
                    r0outX, y0Bot, r0outZ, cU0, cU0,
                    l0outX, y0Bot, l0outZ, cU1, cU0,
                    l1outX, y1Bot, l1outZ, cU1, cU1,
                    r1outX, y1Bot, r1outZ, cU0, cU1
                )

                // Twin concrete support piers straddling safely clear of any crossed ground road
                if (cumDist[i] >= nextPierDist && ramp[i] > 0.52f && cumDist[i] < totalLen - 16f) {
                    nextPierDist = cumDist[i] + 22.0f
                    for (side in floatArrayOf(-1f, 1f)) {
                        val px = pts[i].x + rightX[i] * side * (halfW - 0.25f)
                        val pz = pts[i].z + rightZ[i] * side * (halfW - 0.25f)
                        if (!isPointNearAnyRoad(px, pz, groundRoads, margin = 1.6f)) {
                            val botY = terrain.sampleHeight(px, pz) - 1.5f
                            val topY = deckY[i] - slabThick + 0.1f
                            if (topY > botY + 1.2f) {
                                addConcreteColumn(out, px, pz, botY, topY, halfSize = 0.58f)
                            }
                        }
                    }
                }
            }
        }
        return out.toFloatArray()
    }

    private fun isPointNearAnyRoad(wx: Float, wz: Float, roads: List<RoadPolyline>, margin: Float): Boolean {
        for (road in roads) {
            val pts = road.points
            if (pts.size < 2) continue
            val limit = road.width * 0.5f + margin
            val limitSq = limit * limit
            for (i in 0 until pts.lastIndex) {
                val a = pts[i]; val b = pts[i + 1]
                val abx = b.x - a.x; val abz = b.z - a.z
                val lenSq = abx * abx + abz * abz
                if (lenSq < 1e-6f) continue
                val t = (((wx - a.x) * abx + (wz - a.z) * abz) / lenSq).coerceIn(0f, 1f)
                val cx = a.x + abx * t; val cz = a.z + abz * t
                val dx = wx - cx; val dz = wz - cz
                if (dx * dx + dz * dz <= limitSq) return true
            }
        }
        return false
    }

    private fun addConcreteColumn(
        out: ArrayList<Float>,
        cx: Float, cz: Float,
        minY: Float, maxY: Float,
        halfSize: Float
    ) {
        val u0 = 0.001f; val u1 = 0.003f
        val x0 = cx - halfSize; val x1 = cx + halfSize
        val z0 = cz - halfSize; val z1 = cz + halfSize
        val tmp = FloatArray(6 * 8)
        pushSideQuad(tmp, 0, x0, minY, z1, u0, u0, x1, minY, z1, u1, u0, x1, maxY, z1, u1, u1, x0, maxY, z1, u0, u1, 0f, 1f)
        for (f in tmp) out.add(f)
        pushSideQuad(tmp, 0, x1, minY, z0, u0, u0, x0, minY, z0, u1, u0, x0, maxY, z0, u1, u1, x1, maxY, z0, u0, u1, 0f, -1f)
        for (f in tmp) out.add(f)
        pushSideQuad(tmp, 0, x1, minY, z1, u0, u0, x1, minY, z0, u1, u0, x1, maxY, z0, u1, u1, x1, maxY, z1, u0, u1, 1f, 0f)
        for (f in tmp) out.add(f)
        pushSideQuad(tmp, 0, x0, minY, z0, u0, u0, x0, minY, z1, u1, u0, x0, maxY, z1, u1, u1, x0, maxY, z0, u0, u1, -1f, 0f)
        for (f in tmp) out.add(f)
    }

    /**
     * Exact per-arm directional trimming outside every intersection hub, snapping cut endpoints
     * cleanly to exact intersection arm seam coordinates (`SeamHook`) so adjacent polygons share
     * identical IEEE-754 vertex positions with 0 gap and 0 Z-fighting overlap.
     */
    private fun trimPolylineOutsideIntersections(
        points: List<Vec2>,
        intersections: List<RoadIntersection>
    ): List<ClippedRun> {
        if (intersections.isEmpty()) return listOf(ClippedRun(points, null, null))

        val runs = ArrayList<ClippedRun>()
        var currentPts = ArrayList<Vec2>()
        var currentStartSeam: SeamHook? = null

        for (i in 0 until points.lastIndex) {
            val a = points[i]
            val b = points[i + 1]
            val dx = b.x - a.x
            val dz = b.z - a.z
            val segLenSq = dx * dx + dz * dz
            if (segLenSq < 1e-6f) continue
            val segLen = sqrt(segLenSq)
            val segAng = atan2(dz, dx)

            val blocked = ArrayList<BlockedInterval>()
            for (inter in intersections) {
                val outerR = inter.trimRadius + 1.5f
                val fx = a.x - inter.x
                val fz = a.z - inter.z
                val bb = 2f * (fx * dx + fz * dz)
                val cc = fx * fx + fz * fz - outerR * outerR
                val disc = bb * bb - 4f * segLenSq * cc
                if (disc <= 0f) continue

                val sqrtDisc = sqrt(disc)
                val tMid = ((-bb / (2f * segLenSq))).coerceIn(0f, 1f)
                val midX = a.x + dx * tMid
                val midZ = a.z + dz * tMid

                val t0Outer = ((-bb - sqrtDisc) / (2f * segLenSq)).coerceIn(0f, 1f)
                val t1Outer = ((-bb + sqrtDisc) / (2f * segLenSq)).coerceIn(0f, 1f)
                if (t1Outer <= t0Outer + 0.001f) continue

                // Outward angle from hub back toward A (entry) and from hub forward toward B (exit)
                val entryOutAng = atan2(-dz, -dx)
                val exitOutAng = segAng
                val entryArmIdx = inter.matchArmIndex(entryOutAng)
                val exitArmIdx = inter.matchArmIndex(exitOutAng)

                val rEntry = if (entryArmIdx >= 0) inter.armTrimDistances[entryArmIdx] else inter.trimDistanceForDirection(entryOutAng)
                val rExit = if (exitArmIdx >= 0) inter.armTrimDistances[exitArmIdx] else inter.trimDistanceForDirection(exitOutAng)
                val rExact = max(rEntry, rExit)

                val ccExact = fx * fx + fz * fz - rExact * rExact
                val discExact = bb * bb - 4f * segLenSq * ccExact
                if (discExact <= 0f) {
                    val dMid = sqrt((midX - inter.x) * (midX - inter.x) + (midZ - inter.z) * (midZ - inter.z))
                    if (dMid >= rExact) continue
                }
                val sqE = if (discExact > 0f) sqrt(discExact) else 0f
                val t0 = if (discExact > 0f) ((-bb - sqE) / (2f * segLenSq)).coerceIn(0f, 1f) else tMid
                val t1 = if (discExact > 0f) ((-bb + sqE) / (2f * segLenSq)).coerceIn(0f, 1f) else tMid

                val dA = sqrt(fx * fx + fz * fz)
                val dB = sqrt((b.x - inter.x) * (b.x - inter.x) + (b.z - inter.z) * (b.z - inter.z))
                val t0Final = if (dA > rEntry && t0 > 0f) {
                    val ccIn = fx * fx + fz * fz - rEntry * rEntry
                    val discIn = bb * bb - 4f * segLenSq * ccIn
                    if (discIn > 0f) ((-bb - sqrt(discIn)) / (2f * segLenSq)).coerceIn(0f, 1f) else t0
                } else if (dA <= rEntry) 0f else t0

                val t1Final = if (dB > rExit && t1 < 1f) {
                    val ccOut = fx * fx + fz * fz - rExit * rExit
                    val discOut = bb * bb - 4f * segLenSq * ccOut
                    if (discOut > 0f) ((-bb + sqrt(discOut)) / (2f * segLenSq)).coerceIn(0f, 1f) else t1
                } else if (dB <= rExit) 1f else t1

                if (t1Final > t0Final + (0.05f / segLen).coerceAtLeast(0.001f)) {
                    val endSeamHook = if (entryArmIdx >= 0) buildSeamHook(inter, entryArmIdx) else null
                    val startSeamHook = if (exitArmIdx >= 0) buildSeamHook(inter, exitArmIdx) else null
                    blocked.add(BlockedInterval(t0Final, t1Final, endSeamHook, startSeamHook))
                }
            }

            if (blocked.isEmpty()) {
                if (currentPts.isEmpty()) currentPts.add(a)
                currentPts.add(b)
                continue
            }

            blocked.sortBy { it.t0 }
            val merged = ArrayList<BlockedInterval>()
            for (iv in blocked) {
                if (merged.isEmpty() || iv.t0 > merged.last().t1 + 0.002f) {
                    merged.add(iv)
                } else {
                    val prev = merged.last()
                    merged[merged.lastIndex] = if (iv.t1 >= prev.t1) {
                        BlockedInterval(prev.t0, iv.t1, prev.endSeamAtT0, iv.startSeamAtT1)
                    } else {
                        prev
                    }
                }
            }

            var cursor = 0f
            var pendingStartSeam: SeamHook? = null
            for (iv in merged) {
                if (iv.t0 > cursor + 0.004f) {
                    val pStart = pendingStartSeam?.let { Vec2(it.armCenterX, it.armCenterZ) }
                        ?: Vec2(a.x + dx * cursor, a.z + dz * cursor)
                    val pEnd = iv.endSeamAtT0?.let { Vec2(it.armCenterX, it.armCenterZ) }
                        ?: Vec2(a.x + dx * iv.t0, a.z + dz * iv.t0)

                    if (currentPts.isEmpty() || dist2(currentPts.last(), pStart) > 0.04f) {
                        if (currentPts.size >= 2) {
                            runs.add(ClippedRun(currentPts, currentStartSeam, null))
                        }
                        currentPts = ArrayList()
                        currentStartSeam = pendingStartSeam
                        currentPts.add(pStart)
                    }
                    currentPts.add(pEnd)
                    if (iv.t0 < 0.996f) {
                        if (currentPts.size >= 2) {
                            runs.add(ClippedRun(currentPts, currentStartSeam, iv.endSeamAtT0))
                        }
                        currentPts = ArrayList()
                        currentStartSeam = null
                    }
                }
                if (iv.t1 >= cursor) {
                    cursor = iv.t1
                    pendingStartSeam = iv.startSeamAtT1
                }
            }
            if (cursor < 0.996f) {
                val pStart = pendingStartSeam?.let { Vec2(it.armCenterX, it.armCenterZ) }
                    ?: Vec2(a.x + dx * cursor, a.z + dz * cursor)
                if (currentPts.isEmpty() || dist2(currentPts.last(), pStart) > 0.04f) {
                    if (currentPts.size >= 2) {
                        runs.add(ClippedRun(currentPts, currentStartSeam, null))
                    }
                    currentPts = ArrayList()
                    currentStartSeam = pendingStartSeam
                    currentPts.add(pStart)
                }
                currentPts.add(b)
            } else {
                if (currentPts.size >= 2) {
                    runs.add(ClippedRun(currentPts, currentStartSeam, null))
                }
                currentPts = ArrayList()
                currentStartSeam = null
            }
        }
        if (currentPts.size >= 2) runs.add(ClippedRun(currentPts, currentStartSeam, null))
        return runs
    }

    private fun buildSeamHook(inter: RoadIntersection, armIdx: Int): SeamHook {
        val ang = inter.armAnglesRad[armIdx]
        val wHalf = (inter.armWidths.getOrNull(armIdx) ?: (inter.halfSize / 0.68f)) * 0.5f
        val dEnd = inter.armTrimDistances.getOrElse(armIdx) { inter.trimRadius } + 0.03f
        val fx = cos(ang); val fz = sin(ang)
        val rx = -fz; val rz = fx
        val cx = inter.x + fx * dEnd
        val cz = inter.z + fz * dEnd
        return SeamHook(
            inter = inter,
            armIdx = armIdx,
            armCenterX = cx,
            armCenterZ = cz,
            armRightX = rx,
            armRightZ = rz,
            armLeftX = cx - rx * wHalf,
            armLeftZ = cz - rz * wHalf,
            armRightXPt = cx + rx * wHalf,
            armRightZPt = cz + rz * wHalf
        )
    }

    /**
     * Exact polygon-fan junction hub using per-arm `armTrimDistances` so left/right edges
     * lock flush to trimmed road decks at the exact `junctionDeckY`, with curved corner fillets.
     */
    private fun buildJunctionPlazaMesh(
        intersections: List<RoadIntersection>,
        unpavedOnly: Boolean,
        terrain: TerrainField
    ): FloatArray {
        val matching = intersections.filter { it.isUnpaved == unpavedOnly }
        if (matching.isEmpty()) return FloatArray(0)

        val out = ArrayList<Float>(matching.size * 72 * 8)

        for (inter in matching) {
            val arms = inter.armAnglesRad
            if (arms.isEmpty()) continue
            val armWidths = inter.armWidths
            val maxR = max(inter.trimRadius + 0.2f, 2f)
            val hubY = junctionDeckY(inter, terrain)

            val ringX = ArrayList<Float>(arms.size * 5)
            val ringZ = ArrayList<Float>(arms.size * 5)
            val isCornerSegment = ArrayList<Boolean>(arms.size * 5)

            val sortedIndices = arms.indices.sortedBy { arms[it] }
            for (k in sortedIndices.indices) {
                val idxA = sortedIndices[k]
                val idxB = sortedIndices[(k + 1) % sortedIndices.size]
                val angA = arms[idxA]
                val angB = arms[idxB]
                val wA = (armWidths.getOrNull(idxA) ?: (inter.halfSize / 0.68f)) * 0.5f
                val wB = (armWidths.getOrNull(idxB) ?: (inter.halfSize / 0.68f)) * 0.5f
                val dEndA = inter.armTrimDistances.getOrElse(idxA) { inter.trimRadius } + 0.03f
                val dEndB = inter.armTrimDistances.getOrElse(idxB) { inter.trimRadius } + 0.03f

                val fxA = cos(angA); val fzA = sin(angA)
                val rxA = -fzA; val rzA = fxA
                val lAx = inter.x + fxA * dEndA - rxA * wA
                val lAz = inter.z + fzA * dEndA - rzA * wA
                val rAx = inter.x + fxA * dEndA + rxA * wA
                val rAz = inter.z + fzA * dEndA + rzA * wA

                ringX.add(lAx); ringZ.add(lAz); isCornerSegment.add(false)
                ringX.add(rAx); ringZ.add(rAz); isCornerSegment.add(true)

                val fxB = cos(angB); val fzB = sin(angB)
                val rxB = -fzB; val rzB = fxB
                val lBx = inter.x + fxB * dEndB - rxB * wB
                val lBz = inter.z + fzB * dEndB - rzB * wB

                var delta = angB - angA
                if (delta <= 0f) delta += (2f * PI.toFloat())
                if (delta > 0.30f) {
                    val cornerDist = sqrt((lBx - rAx) * (lBx - rAx) + (lBz - rAz) * (lBz - rAz))
                    if (cornerDist > 0.4f) {
                        val cMidX = (rAx + lBx) * 0.5f
                        val cMidZ = (rAz + lBz) * 0.5f
                        val midAng = angA + delta * 0.5f
                        val radialPull = min(min(dEndA, dEndB), max(wA, wB) * 1.15f)
                        val ctrlX = cMidX * 0.52f + (inter.x + cos(midAng) * radialPull) * 0.48f
                        val ctrlZ = cMidZ * 0.52f + (inter.z + sin(midAng) * radialPull) * 0.48f

                        for (t in listOf(0.333f, 0.667f)) {
                            val u = 1f - t
                            val bx = u * u * rAx + 2f * u * t * ctrlX + t * t * lBx
                            val bz = u * u * rAz + 2f * u * t * ctrlZ + t * t * lBz
                            ringX.add(bx); ringZ.add(bz); isCornerSegment.add(true)
                        }
                    }
                }
            }

            for (i in ringX.indices) {
                val j = (i + 1) % ringX.size
                val ax = ringX[i]; val az = ringZ[i]
                val bx = ringX[j]; val bz = ringZ[j]

                val e1x = ax - inter.x; val e1z = az - inter.z
                val e2x = bx - inter.x; val e2z = bz - inter.z
                val crossY = e1z * e2x - e1x * e2z
                val u0 = 0.5f + ((ax - inter.x) / (maxR * 2.2f)).coerceIn(-0.48f, 0.48f)
                val v0 = 0.5f + ((az - inter.z) / (maxR * 2.2f)).coerceIn(-0.48f, 0.48f)
                val u1 = 0.5f + ((bx - inter.x) / (maxR * 2.2f)).coerceIn(-0.48f, 0.48f)
                val v1 = 0.5f + ((bz - inter.z) / (maxR * 2.2f)).coerceIn(-0.48f, 0.48f)

                if (crossY >= 0f) {
                    addVert(out, inter.x, hubY, inter.z, 0f, 1f, 0f, 0.5f, 0.5f)
                    addVert(out, ax, hubY, az, 0f, 1f, 0f, u0, v0)
                    addVert(out, bx, hubY, bz, 0f, 1f, 0f, u1, v1)
                } else {
                    addVert(out, inter.x, hubY, inter.z, 0f, 1f, 0f, 0.5f, 0.5f)
                    addVert(out, bx, hubY, bz, 0f, 1f, 0f, u1, v1)
                    addVert(out, ax, hubY, az, 0f, 1f, 0f, u0, v0)
                }

                if (!unpavedOnly && isCornerSegment[i]) {
                    val segDx = bx - ax
                    val segDz = bz - az
                    val segLen = sqrt(segDx * segDx + segDz * segDz)
                    if (segLen > 0.08f) {
                        var nx = -segDz / segLen
                        var nz = segDx / segLen
                        val midOffX = (ax + bx) * 0.5f - inter.x
                        val midOffZ = (az + bz) * 0.5f - inter.z
                        if (nx * midOffX + nz * midOffZ < 0f) {
                            nx = -nx; nz = -nz
                        }
                        val skirtOut = 0.28f
                        val axB = ax + nx * skirtOut; val azB = az + nz * skirtOut
                        val bxB = bx + nx * skirtOut; val bzB = bz + nz * skirtOut
                        val aBotY = min(hubY - 0.15f, terrain.sampleHeight(axB, azB) - 1.25f)
                        val bBotY = min(hubY - 0.15f, terrain.sampleHeight(bxB, bzB) - 1.25f)
                        val tmp = FloatArray(6 * 8)
                        pushSideQuad(
                            tmp, 0,
                            ax, hubY, az, 0.05f, 0.5f,
                            bx, hubY, bz, 0.05f, 0.5f,
                            bxB, bBotY, bzB, 0.05f, 0.5f,
                            axB, aBotY, azB, 0.05f, 0.5f,
                            outwardHintX = nx, outwardHintZ = nz
                        )
                        for (f in tmp) out.add(f)
                    }
                }
            }
        }
        return out.toFloatArray()
    }

    /**
     * Per-arm crosswalk + white STOP bar pads + lane dividers for paved 3+ way intersections.
     */
    private fun buildJunctionArmsMesh(
        intersections: List<RoadIntersection>,
        terrain: TerrainField
    ): FloatArray {
        val pavedIntersections = intersections.filter { it.hasCrosswalkArms }
        var totalArms = 0
        for (inter in pavedIntersections) totalArms += inter.armAnglesRad.size
        if (totalArms == 0) return FloatArray(0)

        val out = ArrayList<Float>(totalArms * 6 * 8)

        for (inter in pavedIntersections) {
            val hubY = junctionDeckY(inter, terrain) + 0.008f
            inter.armAnglesRad.forEachIndexed { armIdx, armAngle ->
                val dInner = inter.armTrimDistances.getOrElse(armIdx) { inter.trimRadius } + 0.04f
                val dOuter = dInner + 3.05f
                val roadW = inter.armWidths.getOrNull(armIdx) ?: (inter.halfSize / 0.68f)
                val armHalfW = roadW * 0.425f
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

                val outerMidY = terrain.sampleHeight((l1x + r1x) * 0.5f, (l1z + r1z) * 0.5f) + ROAD_DECK_Y + 0.008f
                val yOuter = hubY + (outerMidY - hubY) * 0.305f // matches 10m road hub blend at d=3.05m

                pushQuad3D(
                    out,
                    l0x, hubY, l0z, 0f, 0f,
                    r0x, hubY, r0z, 1f, 0f,
                    r1x, yOuter, r1z, 1f, 1f,
                    l1x, yOuter, l1z, 0f, 1f
                )
            }
        }
        return out.toFloatArray()
    }

    private fun projectDistAlongPolyline(pt: Vec2, poly: List<Vec2>, cumDist: FloatArray): Float {
        if (poly.size < 2) return 0f
        var bestDistSq = Float.MAX_VALUE
        var bestS = 0f
        for (i in 0 until poly.lastIndex) {
            val a = poly[i]; val b = poly[i + 1]
            val abx = b.x - a.x; val abz = b.z - a.z
            val lenSq = abx * abx + abz * abz
            if (lenSq < 1e-6f) continue
            val t = (((pt.x - a.x) * abx + (pt.z - a.z) * abz) / lenSq).coerceIn(0f, 1f)
            val px = a.x + abx * t; val pz = a.z + abz * t
            val dx = pt.x - px; val dz = pt.z - pz
            val dSq = dx * dx + dz * dz
            if (dSq < bestDistSq) {
                bestDistSq = dSq
                bestS = cumDist[i] + t * (cumDist[i + 1] - cumDist[i])
            }
        }
        return bestS
    }

    private fun pushQuad3D(
        out: ArrayList<Float>,
        x0: Float, y0: Float, z0: Float, u0: Float, v0: Float,
        x1: Float, y1: Float, z1: Float, u1: Float, v1: Float,
        x2: Float, y2: Float, z2: Float, u2: Float, v2: Float,
        x3: Float, y3: Float, z3: Float, u3: Float, v3: Float
    ) {
        val ax = x1 - x0; val ay = y1 - y0; val az = z1 - z0
        val bx = x2 - x0; val by = y2 - y0; val bz = z2 - z0
        var nx = ay * bz - az * by
        var ny = az * bx - ax * bz
        var nz = ax * by - ay * bx
        val flip = ny < 0f
        if (flip) {
            nx = -nx; ny = -ny; nz = -nz
        }
        val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
        nx /= nLen; ny /= nLen; nz /= nLen

        if (!flip) {
            addVert(out, x0, y0, z0, nx, ny, nz, u0, v0)
            addVert(out, x1, y1, z1, nx, ny, nz, u1, v1)
            addVert(out, x2, y2, z2, nx, ny, nz, u2, v2)
            addVert(out, x0, y0, z0, nx, ny, nz, u0, v0)
            addVert(out, x2, y2, z2, nx, ny, nz, u2, v2)
            addVert(out, x3, y3, z3, nx, ny, nz, u3, v3)
        } else {
            addVert(out, x0, y0, z0, nx, ny, nz, u0, v0)
            addVert(out, x2, y2, z2, nx, ny, nz, u2, v2)
            addVert(out, x1, y1, z1, nx, ny, nz, u1, v1)
            addVert(out, x0, y0, z0, nx, ny, nz, u0, v0)
            addVert(out, x3, y3, z3, nx, ny, nz, u3, v3)
            addVert(out, x2, y2, z2, nx, ny, nz, u2, v2)
        }
    }

    private fun dist2(a: Vec2, b: Vec2): Float {
        val dx = b.x - a.x; val dz = b.z - a.z
        return dx * dx + dz * dz
    }

    private data class SeamHook(
        val inter: RoadIntersection,
        val armIdx: Int,
        val armCenterX: Float,
        val armCenterZ: Float,
        val armRightX: Float,
        val armRightZ: Float,
        val armLeftX: Float,
        val armLeftZ: Float,
        val armRightXPt: Float,
        val armRightZPt: Float
    ) {
        val armRightXRef = armRightXPt // alias clarity
    }

    private data class ClippedRun(
        val points: List<Vec2>,
        val startSeam: SeamHook?,
        val endSeam: SeamHook?
    )

    private data class BlockedInterval(
        val t0: Float,
        val t1: Float,
        val endSeamAtT0: SeamHook?,
        val startSeamAtT1: SeamHook?
    )

    private data class TrimmedRun3D(
        val points: List<Vec2>,
        val startSeam: SeamHook?,
        val endSeam: SeamHook?,
        val road: RoadPolyline,
        val totalRoadLen: Float,
        val fullStartPt: Vec2,
        val fullCumDist: FloatArray,
        val fullPts: List<Vec2>,
        val startGroundY: Float,
        val endGroundY: Float,
        val tileLengthMeters: Float,
        val includeCurbs: Boolean
    )

    /**
     * Unit building mesh spanning X:[-1..1], Y:[0..1], Z:[-1..1] with pos3+normal3+uv2 (32 bytes/vert).
     */
    fun buildTexturedUnitBuildingMesh(): FloatArray =
        buildBuildingShapeMeshes().getValue(BuildingShape.MODERN_FLAT)

    /**
     * Procedural normalized meshes for all 14 architectural BuildingShape presets, strictly bounded
     * within X:[-1..1], Y:[0..1], Z:[-1..1] with outward normals and 8 floats/vert (32 bytes/vert).
     * UV material channels:
     *   0 = solid concrete/metal at (0, 0)
     *   1 = tiled multi-story window facade [0..1]
     *   2 = illuminated showroom / garage / modern villa glass bay [-1.9..-1.1]
     *   3 = brushed metal crown / futuristic neon light strip [-3.9..-3.1]
     */
    fun buildBuildingShapeMeshes(): Map<BuildingShape, FloatArray> {
        return mapOf(
            BuildingShape.MODERN_GARAGE to buildModernGarageShape(),
            BuildingShape.HOUSE_GABLE to buildHouseGableShape(),
            BuildingShape.MODERN_VILLA to buildModernVillaShape(),
            BuildingShape.MODERN_FLAT to buildModernFlatShape(),
            BuildingShape.WTC_TWIN_TOWERS to buildWtcTwinTowersShape(),
            BuildingShape.DIAGRID_TOWER to buildDiagridTowerShape(),
            BuildingShape.GLASS_SKY_BRIDGE to buildSkyBridgeTowerShape(),
            BuildingShape.CYBER_HELIX to buildCyberHelixShape(),
            BuildingShape.GRAVITY_SPIRE to buildGravitySpireShape(),
            BuildingShape.FUEL_CANOPY to buildFuelCanopyShape(),
            BuildingShape.HIGHWAY_GANTRY to buildHighwayGantryShape(),
            BuildingShape.HOLO_PORTAL to buildHoloPortalShape(),
            BuildingShape.GRANDSTAND to buildGrandstandShape(),
            BuildingShape.BARRIER_WALL to buildBarrierWallShape()
        )
    }

    private class MeshAcc {
        val data = ArrayList<Float>(768)

        fun v(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, vCoord: Float) {
            data.add(x); data.add(y); data.add(z)
            data.add(nx); data.add(ny); data.add(nz)
            data.add(u); data.add(vCoord)
        }

        fun quad(
            x0: Float, y0: Float, z0: Float, u0: Float, v0: Float,
            x1: Float, y1: Float, z1: Float, u1: Float, v1: Float,
            x2: Float, y2: Float, z2: Float, u2: Float, v2: Float,
            x3: Float, y3: Float, z3: Float, u3: Float, v3: Float,
            nx: Float, ny: Float, nz: Float
        ) {
            v(x0, y0, z0, nx, ny, nz, u0, v0)
            v(x1, y1, z1, nx, ny, nz, u1, v1)
            v(x2, y2, z2, nx, ny, nz, u2, v2)

            v(x0, y0, z0, nx, ny, nz, u0, v0)
            v(x2, y2, z2, nx, ny, nz, u2, v2)
            v(x3, y3, z3, nx, ny, nz, u3, v3)
        }

        fun tri(
            x0: Float, y0: Float, z0: Float, u0: Float, v0: Float,
            x1: Float, y1: Float, z1: Float, u1: Float, v1: Float,
            x2: Float, y2: Float, z2: Float, u2: Float, v2: Float,
            nx: Float, ny: Float, nz: Float
        ) {
            v(x0, y0, z0, nx, ny, nz, u0, v0)
            v(x1, y1, z1, nx, ny, nz, u1, v1)
            v(x2, y2, z2, nx, ny, nz, u2, v2)
        }

        /**
         * Adds a closed box inside [minX..maxX] x [minY..maxY] x [minZ..maxZ].
         * uvMode: 0 = solid concrete/metal, 1 = tiled facade windows, 2 = glass bay, 3 = neon/crown trim.
         */
        fun addBox(
            minX: Float, maxX: Float,
            minY: Float, maxY: Float,
            minZ: Float, maxZ: Float,
            uvMode: Int = 1
        ) {
            val (u0, u1, v1) = when (uvMode) {
                1 -> Triple(0f, 1f, 1f)
                2 -> Triple(-1.9f, -1.1f, 1f)
                3 -> Triple(-3.9f, -3.1f, 1f)
                else -> Triple(0f, 0f, 0f)
            }
            val topU0 = if (uvMode == 3) -3.9f else 0f
            val topU1 = if (uvMode == 3) -3.1f else 0f
            val topV1 = if (uvMode == 3) 1f else 0f

            // Front (+Z)
            quad(minX, minY, maxZ, u0, v1, maxX, minY, maxZ, u1, v1, maxX, maxY, maxZ, u1, 0f, minX, maxY, maxZ, u0, 0f, 0f, 0f, 1f)
            // Back (-Z)
            quad(maxX, minY, minZ, u0, v1, minX, minY, minZ, u1, v1, minX, maxY, minZ, u1, 0f, maxX, maxY, minZ, u0, 0f, 0f, 0f, -1f)
            // Right (+X)
            quad(maxX, minY, maxZ, u0, v1, maxX, minY, minZ, u1, v1, maxX, maxY, minZ, u1, 0f, maxX, maxY, maxZ, u0, 0f, 1f, 0f, 0f)
            // Left (-X)
            quad(minX, minY, minZ, u0, v1, minX, minY, maxZ, u1, v1, minX, maxY, maxZ, u1, 0f, minX, maxY, minZ, u0, 0f, -1f, 0f, 0f)
            // Top (+Y)
            quad(minX, maxY, maxZ, topU0, topU0 * 0f, maxX, maxY, maxZ, topU1, topU0 * 0f, maxX, maxY, minZ, topU1, topV1, minX, maxY, minZ, topU0, topV1, 0f, 1f, 0f)
            // Bottom (-Y)
            quad(minX, minY, minZ, 0f, 0f, maxX, minY, minZ, 0f, 0f, maxX, minY, maxZ, 0f, 0f, minX, minY, maxZ, 0f, 0f, 0f, -1f, 0f)
        }

        /**
         * Adds a Y-rotated box centered at (cx, _, cz) with half-extents (hx, hz) and height [minY..maxY].
         */
        fun addRotatedBox(
            cx: Float, cz: Float,
            hx: Float, hz: Float,
            minY: Float, maxY: Float,
            yawRad: Float,
            uvMode: Int = 1
        ) {
            val c = cos(yawRad)
            val s = sin(yawRad)
            fun wx(lx: Float, lz: Float) = cx + lx * c - lz * s
            fun wz(lx: Float, lz: Float) = cz + lx * s + lz * c
            fun nx(lnx: Float, lnz: Float) = lnx * c - lnz * s
            fun nz(lnx: Float, lnz: Float) = lnx * s + lnz * c

            val (u0, u1, v1) = when (uvMode) {
                1 -> Triple(0f, 1f, 1f)
                2 -> Triple(-1.9f, -1.1f, 1f)
                3 -> Triple(-3.9f, -3.1f, 1f)
                else -> Triple(0f, 0f, 0f)
            }
            val topU0 = if (uvMode == 3) -3.9f else 0f
            val topU1 = if (uvMode == 3) -3.1f else 0f
            val topV1 = if (uvMode == 3) 1f else 0f

            // +Z
            quad(wx(-hx, hz), minY, wz(-hx, hz), u0, v1, wx(hx, hz), minY, wz(hx, hz), u1, v1, wx(hx, hz), maxY, wz(hx, hz), u1, 0f, wx(-hx, hz), maxY, wz(-hx, hz), u0, 0f, nx(0f, 1f), 0f, nz(0f, 1f))
            // -Z
            quad(wx(hx, -hz), minY, wz(hx, -hz), u0, v1, wx(-hx, -hz), minY, wz(-hx, -hz), u1, v1, wx(-hx, -hz), maxY, wz(-hx, -hz), u1, 0f, wx(hx, -hz), maxY, wz(hx, -hz), u0, 0f, nx(0f, -1f), 0f, nz(0f, -1f))
            // +X
            quad(wx(hx, hz), minY, wz(hx, hz), u0, v1, wx(hx, -hz), minY, wz(hx, -hz), u1, v1, wx(hx, -hz), maxY, wz(hx, -hz), u1, 0f, wx(hx, hz), maxY, wz(hx, hz), u0, 0f, nx(1f, 0f), 0f, nz(1f, 0f))
            // -X
            quad(wx(-hx, -hz), minY, wz(-hx, -hz), u0, v1, wx(-hx, hz), minY, wz(-hx, hz), u1, v1, wx(-hx, hz), maxY, wz(-hx, hz), u1, 0f, wx(-hx, -hz), maxY, wz(-hx, -hz), u0, 0f, nx(-1f, 0f), 0f, nz(-1f, 0f))
            // Top
            quad(wx(-hx, hz), maxY, wz(-hx, hz), topU0, 0f, wx(hx, hz), maxY, wz(hx, hz), topU1, 0f, wx(hx, -hz), maxY, wz(hx, -hz), topU1, topV1, wx(-hx, -hz), maxY, wz(-hx, -hz), topU0, topV1, 0f, 1f, 0f)
            // Bottom
            quad(wx(-hx, -hz), minY, wz(-hx, -hz), 0f, 0f, wx(hx, -hz), minY, wz(hx, -hz), 0f, 0f, wx(hx, hz), minY, wz(hx, hz), 0f, 0f, wx(-hx, hz), minY, wz(-hx, hz), 0f, 0f, 0f, -1f, 0f)
        }

        fun toFloatArray(): FloatArray = data.toFloatArray()
    }

    /**
     * Modern Supercar Showroom & Detailing Garage: cantilevered roof slab, glowing twin glass roll-up bays,
     * angled side office lounge, neon signage strip, and rooftop HVAC equipment.
     */
    private fun buildModernGarageShape(): FloatArray {
        val m = MeshAcc()
        // Foundation plinth
        m.addBox(-1.0f, 1.0f, 0f, 0.08f, -0.96f, 0.96f, uvMode = 0)
        // Main concrete workshop core
        m.addBox(-0.92f, 0.56f, 0.08f, 0.78f, -0.86f, 0.78f, uvMode = 0)
        // Twin illuminated glass garage bay doors facing +Z
        m.addBox(-0.82f, -0.22f, 0.10f, 0.64f, 0.78f, 0.84f, uvMode = 2)
        m.addBox(-0.10f, 0.48f, 0.10f, 0.64f, 0.78f, 0.84f, uvMode = 2)
        // Modern side glass customer lounge (+X wing)
        m.addBox(0.56f, 0.92f, 0.08f, 0.68f, -0.62f, 0.70f, uvMode = 2)
        // Dramatic cantilevered overhanging fascia roof + thin neon dealership strip
        m.addBox(-1.0f, 1.0f, 0.78f, 0.92f, -0.94f, 0.98f, uvMode = 0)
        m.addBox(-0.98f, 0.98f, 0.81f, 0.87f, 0.97f, 1.0f, uvMode = 3)
        // Rooftop AC/exhaust unit + trim
        m.addBox(-0.62f, -0.22f, 0.92f, 1.0f, -0.45f, -0.10f, uvMode = 0)
        return m.toFloatArray()
    }

    /**
     * Classic Suburban House: main living volume, attached garage bay, covered front porch with columns,
     * pitched gable roof, and brick chimney.
     */
    private fun buildHouseGableShape(): FloatArray {
        val m = MeshAcc()
        // Main house body
        m.addBox(-0.90f, 0.42f, 0f, 0.64f, -0.84f, 0.72f, uvMode = 1)
        // Attached garage wing (+X side) with warm bay door
        m.addBox(0.42f, 0.92f, 0f, 0.52f, -0.62f, 0.80f, uvMode = 0)
        m.addBox(0.49f, 0.85f, 0.04f, 0.42f, 0.80f, 0.84f, uvMode = 2)
        // Front covered porch overhang & pillars
        m.addBox(-0.88f, 0.36f, 0.36f, 0.43f, 0.72f, 0.94f, uvMode = 0)
        m.addBox(-0.84f, -0.76f, 0f, 0.36f, 0.84f, 0.92f, uvMode = 0)
        m.addBox(0.24f, 0.32f, 0f, 0.36f, 0.84f, 0.92f, uvMode = 0)
        // Pitched gable roof spanning X in [-0.98..0.52], Y in [0.63..1.0], Z in [-0.92..0.90]
        val eaveL = -0.98f
        val eaveR = 0.52f
        val midX = (eaveL + eaveR) * 0.5f
        val halfSpan = (eaveR - eaveL) * 0.5f
        val ridgeY = 1.0f
        val eaveY = 0.63f
        val zFront = 0.90f
        val zBack = -0.92f
        val rLen = sqrt(halfSpan * halfSpan + (ridgeY - eaveY) * (ridgeY - eaveY))
        val rnx = (ridgeY - eaveY) / rLen
        val rny = halfSpan / rLen
        m.quad(
            eaveR, eaveY, zFront, 0f, 0f,
            eaveR, eaveY, zBack, 0f, 0f,
            midX, ridgeY, zBack, 0f, 0f,
            midX, ridgeY, zFront, 0f, 0f,
            rnx, rny, 0f
        )
        m.quad(
            eaveL, eaveY, zBack, 0f, 0f,
            eaveL, eaveY, zFront, 0f, 0f,
            midX, ridgeY, zFront, 0f, 0f,
            midX, ridgeY, zBack, 0f, 0f,
            -rnx, rny, 0f
        )
        m.tri(eaveL, eaveY, zFront, 0f, 0f, eaveR, eaveY, zFront, 0f, 0f, midX, ridgeY, zFront, 0f, 0f, 0f, 0f, 1f)
        m.tri(eaveR, eaveY, zBack, 0f, 0f, eaveL, eaveY, zBack, 0f, 0f, midX, ridgeY, zBack, 0f, 0f, 0f, 0f, -1f)
        // Chimney
        m.addBox(0.02f, 0.22f, 0.72f, 0.99f, -0.46f, -0.18f, uvMode = 0)
        return m.toFloatArray()
    }

    /**
     * Modern Architectural Villa / House: staggered cantilevered flat volumes, floor-to-ceiling
     * patio glass, open balcony, and warm linear soffit accent strip.
     */
    private fun buildModernVillaShape(): FloatArray {
        val m = MeshAcc()
        // Lower ground patio plinth
        m.addBox(-1.0f, 1.0f, 0f, 0.08f, -0.95f, 0.95f, uvMode = 0)
        // Ground floor stone rear + panoramic floor-to-ceiling living room glazing
        m.addBox(-0.92f, 0.24f, 0.08f, 0.50f, -0.82f, 0.52f, uvMode = 0)
        m.addBox(-0.84f, 0.84f, 0.08f, 0.48f, -0.45f, 0.84f, uvMode = 2)
        // Cantilevered upper floor shifted left-forward with sleek slab roof
        m.addBox(-0.96f, 0.52f, 0.50f, 0.90f, -0.72f, 0.78f, uvMode = 1)
        m.addBox(-1.0f, 0.64f, 0.89f, 0.97f, -0.84f, 0.94f, uvMode = 0)
        // Sleek linear architectural light edge on overhang
        m.addBox(-0.98f, 0.62f, 0.86f, 0.90f, 0.91f, 0.95f, uvMode = 3)
        // Rooftop pergola parapet frame
        m.addBox(-0.55f, 0.35f, 0.97f, 1.0f, -0.45f, 0.35f, uvMode = 0)
        return m.toFloatArray()
    }

    /**
     * Modern Terraced Flat / Apartment Complex: glowing retail/lobby podium, recessed glazing with
     * projecting balcony slabs on every level, and penthouse terrace crown.
     */
    private fun buildModernFlatShape(): FloatArray {
        val m = MeshAcc()
        // Ground modern lobby & storefront glazing
        m.addBox(-0.96f, 0.96f, 0f, 0.18f, -0.92f, 0.92f, uvMode = 2)
        // Main recessed windowed apartment tower core
        m.addBox(-0.86f, 0.86f, 0.18f, 0.86f, -0.82f, 0.82f, uvMode = 1)
        // Projecting horizontal modern balcony terraces
        m.addBox(-1.0f, 1.0f, 0.17f, 0.21f, -0.96f, 0.96f, uvMode = 0)
        m.addBox(-1.0f, 1.0f, 0.39f, 0.43f, -0.96f, 0.96f, uvMode = 0)
        m.addBox(-1.0f, 1.0f, 0.61f, 0.65f, -0.96f, 0.96f, uvMode = 0)
        m.addBox(-1.0f, 1.0f, 0.83f, 0.87f, -0.98f, 0.98f, uvMode = 0)
        // Illuminated terrace trim strip & rooftop penthouse
        m.addBox(-0.96f, 0.96f, 0.87f, 0.90f, -0.95f, 0.95f, uvMode = 3)
        m.addBox(-0.54f, 0.54f, 0.90f, 1.0f, -0.50f, 0.50f, uvMode = 1)
        return m.toFloatArray()
    }

    /**
     * Iconic WTC-inspired Twin Trade Towers (9/11 memorial architectural tribute):
     * Raised granite plaza podium, vertical colonnade bases, twin tall monolithic shafts with
     * mechanical sky-lobby recessed bands at 1/3 and 2/3 heights, rooftop observation crowns,
     * and the iconic tall North Tower spire.
     */
    private fun buildWtcTwinTowersShape(): FloatArray {
        val m = MeshAcc()
        // Grand Austin/Tobin plaza podium
        m.addBox(-1.0f, 1.0f, 0f, 0.055f, -1.0f, 1.0f, uvMode = 0)

        fun buildMonolithShaft(minX: Float, maxX: Float) {
            val midX = (minX + maxX) * 0.5f
            val hw = (maxX - minX) * 0.5f
            val minZ = -0.84f
            val maxZ = 0.84f
            // Gothic trident colonnade base (0.055 -> 0.125)
            m.addBox(minX, maxX, 0.055f, 0.125f, minZ, maxZ, uvMode = 2)
            // Lower pinstripe office shaft (0.125 -> 0.355)
            m.addBox(minX + 0.02f, maxX - 0.02f, 0.125f, 0.355f, minZ + 0.02f, maxZ - 0.02f, uvMode = 1)
            // Lower mechanical sky-lobby recessed band (0.355 -> 0.388)
            m.addBox(minX + 0.03f, maxX - 0.03f, 0.355f, 0.388f, minZ + 0.03f, maxZ - 0.03f, uvMode = 0)
            // Middle office shaft (0.388 -> 0.625)
            m.addBox(minX + 0.02f, maxX - 0.02f, 0.388f, 0.625f, minZ + 0.02f, maxZ - 0.02f, uvMode = 1)
            // Upper mechanical sky-lobby recessed band (0.625 -> 0.658)
            m.addBox(minX + 0.03f, maxX - 0.03f, 0.625f, 0.658f, minZ + 0.03f, maxZ - 0.03f, uvMode = 0)
            // Upper office shaft + Windows-on-the-World observation floors (0.658 -> 0.845)
            m.addBox(minX + 0.02f, maxX - 0.02f, 0.658f, 0.845f, minZ + 0.02f, maxZ - 0.02f, uvMode = 1)
            // Corner structural aluminum chamfer ribs
            m.addBox(minX, minX + 0.06f, 0.055f, 0.86f, maxZ - 0.08f, maxZ, uvMode = 0)
            m.addBox(maxX - 0.06f, maxX, 0.055f, 0.86f, maxZ - 0.08f, maxZ, uvMode = 0)
            m.addBox(minX, minX + 0.06f, 0.055f, 0.86f, minZ, minZ + 0.08f, uvMode = 0)
            m.addBox(maxX - 0.06f, maxX, 0.055f, 0.86f, minZ, minZ + 0.08f, uvMode = 0)
            // Crown cornice & subtle roof beacon frame
            m.addBox(minX + 0.01f, maxX - 0.01f, 0.845f, 0.865f, minZ + 0.01f, maxZ - 0.01f, uvMode = 3)
            // Rooftop mechanical parapet
            m.addBox(midX - hw * 0.58f, midX + hw * 0.58f, 0.865f, 0.885f, -0.45f, 0.45f, uvMode = 0)
        }

        // North Tower (1 WTC) & South Tower (2 WTC)
        buildMonolithShaft(-0.92f, -0.16f)
        buildMonolithShaft(0.16f, 0.92f)

        // Iconic North Tower broadcast spire reaching Y = 1.0
        m.addBox(-0.60f, -0.48f, 0.885f, 0.935f, -0.07f, 0.07f, uvMode = 0)
        m.addBox(-0.56f, -0.52f, 0.935f, 1.0f, -0.035f, 0.035f, uvMode = 3)
        return m.toFloatArray()
    }

    /**
     * Modern Chamfered Diagrid Tower: wide glass atrium base, chamfered crystal shaft with
     * rotated overlapping glass core, and glowing angled crown crest.
     */
    private fun buildDiagridTowerShape(): FloatArray {
        val m = MeshAcc()
        m.addBox(-1.0f, 1.0f, 0f, 0.14f, -1.0f, 1.0f, uvMode = 2)
        // Lower chamfered twin interlocking squares (octagonal silhouette)
        m.addBox(-0.88f, 0.88f, 0.14f, 0.56f, -0.88f, 0.88f, uvMode = 1)
        m.addRotatedBox(0f, 0f, 0.68f, 0.68f, 0.14f, 0.56f, PI.toFloat() * 0.25f, uvMode = 1)
        // Upper tapered crystal tower
        m.addBox(-0.68f, 0.68f, 0.56f, 0.86f, -0.68f, 0.68f, uvMode = 1)
        m.addRotatedBox(0f, 0f, 0.54f, 0.54f, 0.56f, 0.86f, PI.toFloat() * 0.25f, uvMode = 1)
        // Illuminated crown ring & twin fins
        m.addBox(-0.64f, 0.64f, 0.86f, 0.90f, -0.64f, 0.64f, uvMode = 3)
        m.addBox(-0.50f, -0.34f, 0.90f, 1.0f, -0.10f, 0.10f, uvMode = 3)
        m.addBox(0.34f, 0.50f, 0.90f, 0.97f, -0.10f, 0.10f, uvMode = 3)
        return m.toFloatArray()
    }

    /**
     * SkyBridge Plaza Towers: asymmetric cantilevered modern glass towers joined by an
     * illuminated multi-level skybridge atrium.
     */
    private fun buildSkyBridgeTowerShape(): FloatArray {
        val m = MeshAcc()
        m.addBox(-1.0f, 1.0f, 0f, 0.14f, -1.0f, 1.0f, uvMode = 2)
        // Left & Right sleek glass shafts
        m.addBox(-0.92f, -0.24f, 0.14f, 0.92f, -0.82f, 0.82f, uvMode = 1)
        m.addBox(0.24f, 0.92f, 0.14f, 0.82f, -0.82f, 0.82f, uvMode = 1)
        // Mid-air illuminated glass skybridge
        m.addBox(-0.28f, 0.28f, 0.46f, 0.60f, -0.46f, 0.46f, uvMode = 2)
        m.addBox(-0.26f, 0.26f, 0.44f, 0.47f, -0.49f, 0.49f, uvMode = 3)
        // Crown fins
        m.addBox(-0.88f, -0.28f, 0.92f, 0.96f, -0.78f, 0.78f, uvMode = 3)
        m.addBox(-0.64f, -0.52f, 0.96f, 1.0f, -0.06f, 0.06f, uvMode = 3)
        return m.toFloatArray()
    }

    /**
     * Futuristic Helix HyperTower: 5 twisting rotated glass tiers wrapped in vertical glowing neon ribs.
     */
    private fun buildCyberHelixShape(): FloatArray {
        val m = MeshAcc()
        m.addBox(-0.98f, 0.98f, 0f, 0.12f, -0.98f, 0.98f, uvMode = 2)
        val tiers = 5
        val baseY = 0.12f
        val topY = 0.88f
        val stepH = (topY - baseY) / tiers
        for (i in 0 until tiers) {
            val y0 = baseY + i * stepH
            val y1 = y0 + stepH - 0.015f
            val scale = 0.68f - i * 0.06f
            val angle = i * 0.26f
            m.addRotatedBox(0f, 0f, scale, scale, y0, y1, angle, uvMode = 1)
            // Illuminated ring deck separating every rotating floorplate
            m.addRotatedBox(0f, 0f, scale + 0.03f, scale + 0.03f, y1, y1 + 0.018f, angle, uvMode = 3)
        }
        // Hyper-crown spire
        m.addBox(-0.26f, 0.26f, 0.88f, 0.94f, -0.26f, 0.26f, uvMode = 3)
        m.addBox(-0.05f, 0.05f, 0.94f, 1.0f, -0.05f, 0.05f, uvMode = 3)
        return m.toFloatArray()
    }

    /**
     * "Unrealistic" Floating Gravity Spire: ground containment pylons flanking an empty open-air core,
     * with a levitating diamond-rotated monolith and hovering concentric anti-gravity halo rings!
     */
    private fun buildGravitySpireShape(): FloatArray {
        val m = MeshAcc()
        // Ground containment pad + glowing launch emitter ring
        m.addBox(-0.96f, 0.96f, 0f, 0.08f, -0.96f, 0.96f, uvMode = 0)
        m.addBox(-0.56f, 0.56f, 0.08f, 0.12f, -0.56f, 0.56f, uvMode = 3)
        // 4 outer anchor pylons
        m.addBox(-0.94f, -0.68f, 0.08f, 0.34f, -0.94f, -0.68f, uvMode = 0)
        m.addBox(0.68f, 0.94f, 0.08f, 0.34f, -0.94f, -0.68f, uvMode = 0)
        m.addBox(-0.94f, -0.68f, 0.08f, 0.34f, 0.68f, 0.94f, uvMode = 0)
        m.addBox(0.68f, 0.94f, 0.08f, 0.34f, 0.68f, 0.94f, uvMode = 0)

        // FLOATING RING 1 (empty space from Y = 0.12 .. 0.26 underneath!)
        m.addRotatedBox(0f, 0f, 0.68f, 0.68f, 0.26f, 0.32f, PI.toFloat() * 0.25f, uvMode = 3)

        // FLOATING MAIN OBELISK SHAFT (hovering at Y = 0.34 .. 0.80)
        m.addBox(-0.56f, 0.56f, 0.34f, 0.78f, -0.56f, 0.56f, uvMode = 1)
        m.addRotatedBox(0f, 0f, 0.44f, 0.44f, 0.38f, 0.74f, PI.toFloat() * 0.25f, uvMode = 2)

        // FLOATING UPPER RING & CROWN CRYSTAL (gap above shaft!)
        m.addRotatedBox(0f, 0f, 0.52f, 0.52f, 0.83f, 0.88f, 0.22f, uvMode = 3)
        m.addRotatedBox(0f, 0f, 0.22f, 0.22f, 0.91f, 1.0f, PI.toFloat() * 0.25f, uvMode = 3)
        return m.toFloatArray()
    }

    private fun buildFuelCanopyShape(): FloatArray {
        val m = MeshAcc()
        // Sculpted left & right wing piers (wide drive-under bay)
        m.addBox(-0.92f, -0.74f, 0f, 0.76f, -0.40f, 0.40f, uvMode = 0)
        m.addBox(0.74f, 0.92f, 0f, 0.76f, -0.40f, 0.40f, uvMode = 0)
        m.addBox(-0.96f, -0.70f, 0f, 0.14f, -0.66f, 0.66f, uvMode = 2)
        m.addBox(0.70f, 0.96f, 0f, 0.14f, -0.66f, 0.66f, uvMode = 2)
        // Sleek floating roof fascia + illuminated perimeter neon ribbon
        m.addBox(-1.0f, 1.0f, 0.80f, 1.0f, -1.0f, 1.0f, uvMode = 0)
        m.addBox(-0.98f, 0.98f, 0.76f, 0.81f, -0.98f, 0.98f, uvMode = 3)
        return m.toFloatArray()
    }

    private fun buildHighwayGantryShape(): FloatArray {
        val m = MeshAcc()
        m.addBox(-1.0f, -0.82f, 0f, 0.92f, -0.65f, 0.65f, uvMode = 0)
        m.addBox(0.82f, 1.0f, 0f, 0.92f, -0.65f, 0.65f, uvMode = 0)
        m.addBox(-1.0f, 1.0f, 0.76f, 0.88f, -0.48f, 0.48f, uvMode = 0)
        m.addBox(-0.74f, 0.74f, 0.70f, 1.0f, -0.92f, 0.92f, uvMode = 3)
        return m.toFloatArray()
    }

    /**
     * Futuristic "Hyper Portal" Drive-Under Arch: monumental piers with glowing energy strips
     * and levitating illuminated keystone span.
     */
    private fun buildHoloPortalShape(): FloatArray {
        val m = MeshAcc()
        // Twin monolithic gate piers
        m.addBox(-1.0f, -0.75f, 0f, 0.76f, -0.88f, 0.88f, uvMode = 0)
        m.addBox(0.75f, 1.0f, 0f, 0.76f, -0.88f, 0.88f, uvMode = 0)
        // Inner vertical energy light ribs
        m.addBox(-0.75f, -0.71f, 0.05f, 0.74f, -0.58f, 0.58f, uvMode = 3)
        m.addBox(0.71f, 0.75f, 0.05f, 0.74f, -0.58f, 0.58f, uvMode = 3)
        // Overarching portal span + glowing crown bar
        m.addBox(-1.0f, 1.0f, 0.76f, 0.90f, -0.92f, 0.92f, uvMode = 0)
        m.addBox(-0.76f, 0.76f, 0.92f, 1.0f, -0.56f, 0.56f, uvMode = 3)
        return m.toFloatArray()
    }

    private fun buildGrandstandShape(): FloatArray {
        val m = MeshAcc()
        m.addBox(-1f, 1f, 0f, 0.22f, -1.0f, -0.45f, uvMode = 0)
        m.addBox(-1f, 1f, 0f, 0.40f, -0.45f, 0.05f, uvMode = 0)
        m.addBox(-1f, 1f, 0f, 0.58f, 0.05f, 0.55f, uvMode = 0)
        m.addBox(-1f, 1f, 0f, 0.76f, 0.55f, 1.0f, uvMode = 2)
        m.addBox(-0.96f, -0.82f, 0.76f, 0.94f, 0.65f, 0.96f, uvMode = 0)
        m.addBox(0.82f, 0.96f, 0.76f, 0.94f, 0.65f, 0.96f, uvMode = 0)
        m.addBox(-1f, 1f, 0.92f, 1.0f, -0.65f, 1.0f, uvMode = 0)
        m.addBox(-0.96f, 0.96f, 0.89f, 0.92f, -0.65f, -0.52f, uvMode = 3)
        return m.toFloatArray()
    }

    private fun buildBarrierWallShape(): FloatArray {
        val m = MeshAcc()
        m.addBox(-1f, 1f, 0f, 0.34f, -1.0f, 1.0f, uvMode = 0)
        m.addBox(-0.98f, 0.98f, 0.34f, 0.90f, -0.62f, 0.62f, uvMode = 0)
        m.addBox(-0.98f, 0.98f, 0.90f, 1.0f, -0.58f, 0.58f, uvMode = 3)
        return m.toFloatArray()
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
        val tileLengthMeters: Float,
        val includeCurbs: Boolean
    )
}
