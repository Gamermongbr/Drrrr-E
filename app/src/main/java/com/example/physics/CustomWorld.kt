package com.example.physics

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec2(val x: Float, val z: Float)

data class RoadPolyline(
    val id: Long,
    val points: List<Vec2>,
    val width: Float = RoadType.NORMAL.widthMeters,
    val roadType: RoadType = RoadType.NORMAL,
    val isBridge: Boolean = false,
    val bridgeHeight: Float = 6.5f
)

enum class IntersectionType(val label: String) {
    TWO_WAY_BEND("CORNER / JOIN"),
    THREE_WAY("3-WAY JUNCTION"),
    FOUR_WAY("4-WAY JUNCTION")
}

data class RoadIntersection(
    val x: Float,
    val z: Float,
    val halfSize: Float,
    val type: IntersectionType,
    val primaryAngleRad: Float,
    val armAnglesRad: List<Float>,
    val armWidths: List<Float> = armAnglesRad.map { (halfSize / 0.68f).coerceAtLeast(4.5f) },
    val armTrimDistances: List<Float> = armAnglesRad.map { halfSize * 1.18f },
    val trimRadius: Float = armTrimDistances.maxOrNull() ?: (halfSize * 1.18f),
    val isUnpaved: Boolean = false,
    val hasCrosswalkArms: Boolean = armAnglesRad.size >= 3 && !isUnpaved,
    val isBridgeDeck: Boolean = false
) {
    fun trimDistanceForDirection(dirAngleRad: Float): Float {
        if (armAnglesRad.isEmpty()) return trimRadius
        var bestIdx = 0
        var bestDiff = Float.MAX_VALUE
        for (i in armAnglesRad.indices) {
            var d = abs(dirAngleRad - armAnglesRad[i]) % (2f * PI.toFloat())
            if (d > PI.toFloat()) d = (2f * PI.toFloat()) - d
            if (d < bestDiff) {
                bestDiff = d
                bestIdx = i
            }
        }
        return armTrimDistances.getOrElse(bestIdx) { trimRadius }
    }

    fun matchArmIndex(dirAngleRad: Float, maxAngleDiffRad: Float = 0.65f): Int {
        if (armAnglesRad.isEmpty()) return -1
        var bestIdx = -1
        var bestDiff = maxAngleDiffRad
        for (i in armAnglesRad.indices) {
            var d = abs(dirAngleRad - armAnglesRad[i]) % (2f * PI.toFloat())
            if (d > PI.toFloat()) d = (2f * PI.toFloat()) - d
            if (d < bestDiff) {
                bestDiff = d
                bestIdx = i
            }
        }
        return bestIdx
    }
}

enum class SnapKind {
    NONE,
    NODE,
    SEGMENT,
    GRID
}

data class SnapResult(
    val point: Vec2,
    val kind: SnapKind,
    val roadAngleRad: Float? = null,
    val roadId: Long? = null
)

data class RoadsideSnapResult(
    val x: Float,
    val z: Float,
    val yawRad: Float,
    val snappedToRoad: Boolean
)

data class BuildingStyle(
    val label: String,
    val r: Float,
    val g: Float,
    val b: Float
)

object BuildingPalette {
    val styles = listOf(
        BuildingStyle("Concrete", 0.78f, 0.80f, 0.84f),
        BuildingStyle("Glass", 0.44f, 0.66f, 0.84f),
        BuildingStyle("Brick", 0.80f, 0.41f, 0.32f),
        BuildingStyle("Sand", 0.86f, 0.78f, 0.62f),
        BuildingStyle("Slate", 0.36f, 0.42f, 0.50f),
        BuildingStyle("Mint", 0.46f, 0.74f, 0.64f)
    )

    fun get(index: Int): BuildingStyle = styles[index.coerceIn(0, styles.lastIndex)]
}

enum class BuildingCategory(val label: String) {
    BUILDING("Buildings"),
    STRUCTURE("Structures")
}

enum class BuildingShape(
    val label: String,
    val driveUnder: Boolean = false
) {
    MODERN_GARAGE("Modern Garage"),
    HOUSE_GABLE("Classic House"),
    MODERN_VILLA("Modern House"),
    MODERN_FLAT("Modern Flat"),
    WTC_TWIN_TOWERS("Twin Towers"),
    DIAGRID_TOWER("Modern Tower"),
    GLASS_SKY_BRIDGE("SkyBridge Twr"),
    CYBER_HELIX("Helix Tower"),
    GRAVITY_SPIRE("Gravity Spire"),
    FUEL_CANOPY("HyperFuel", driveUnder = true),
    HIGHWAY_GANTRY("Smart Gantry", driveUnder = true),
    HOLO_PORTAL("Hyper Portal", driveUnder = true),
    GRANDSTAND("Grandstand"),
    BARRIER_WALL("Track Barrier")
}

data class BuildingPreset(
    val id: String,
    val name: String,
    val width: Float,
    val length: Float,
    val height: Float,
    val colorIndex: Int,
    val shape: BuildingShape = BuildingShape.MODERN_FLAT,
    val category: BuildingCategory = BuildingCategory.BUILDING
)

object TestBuildingPresets {
    val all = listOf(
        // Buildings (Modern Garages, Houses, Flats, Twin Towers, Futuristic/Unrealistic Styles)
        BuildingPreset("modern_garage", "Modern Garage", 12f, 9f, 5.2f, 4, BuildingShape.MODERN_GARAGE, BuildingCategory.BUILDING),
        BuildingPreset("classic_house", "Classic House", 13f, 11f, 6.8f, 3, BuildingShape.HOUSE_GABLE, BuildingCategory.BUILDING),
        BuildingPreset("modern_house", "Modern House", 15f, 12f, 7.4f, 0, BuildingShape.MODERN_VILLA, BuildingCategory.BUILDING),
        BuildingPreset("modern_flat", "Modern Flat", 18f, 14f, 21f, 2, BuildingShape.MODERN_FLAT, BuildingCategory.BUILDING),
        BuildingPreset("wtc_twin_towers", "Twin Towers", 28f, 16f, 88f, 0, BuildingShape.WTC_TWIN_TOWERS, BuildingCategory.BUILDING),
        BuildingPreset("modern_tower", "Modern Tower", 18f, 18f, 52f, 1, BuildingShape.DIAGRID_TOWER, BuildingCategory.BUILDING),
        BuildingPreset("skybridge_twr", "SkyBridge Twr", 26f, 14f, 58f, 1, BuildingShape.GLASS_SKY_BRIDGE, BuildingCategory.BUILDING),
        BuildingPreset("helix_tower", "Helix Tower", 20f, 20f, 74f, 4, BuildingShape.CYBER_HELIX, BuildingCategory.BUILDING),
        BuildingPreset("gravity_spire", "Gravity Spire", 18f, 18f, 68f, 4, BuildingShape.GRAVITY_SPIRE, BuildingCategory.BUILDING),

        // Structures
        BuildingPreset("fuel_canopy", "HyperFuel", 16f, 11f, 6.0f, 5, BuildingShape.FUEL_CANOPY, BuildingCategory.STRUCTURE),
        BuildingPreset("hwy_gantry", "Smart Gantry", 18f, 3.6f, 8.4f, 4, BuildingShape.HIGHWAY_GANTRY, BuildingCategory.STRUCTURE),
        BuildingPreset("holo_portal", "Hyper Portal", 18f, 5.0f, 11.5f, 4, BuildingShape.HOLO_PORTAL, BuildingCategory.STRUCTURE),
        BuildingPreset("grandstand", "Grandstand", 28f, 14f, 12.5f, 2, BuildingShape.GRANDSTAND, BuildingCategory.STRUCTURE),
        BuildingPreset("barrier_wall", "Track Barrier", 18f, 2.2f, 3.0f, 0, BuildingShape.BARRIER_WALL, BuildingCategory.STRUCTURE)
    )
}

data class CustomBuilding(
    val id: Long,
    val x: Float,
    val z: Float,
    val width: Float = 12f,
    val length: Float = 10f,
    val height: Float = 14f,
    val yawRad: Float = 0f,
    val colorIndex: Int = 0,
    val label: String = "Modern Flat",
    val shape: BuildingShape = BuildingShape.MODERN_FLAT
) {
    /**
     * Drive-under structures (gantries, arches, gas canopies) place collision barriers
     * strictly on their left/right support piers so vehicles can drive straight through.
     */
    fun toBarriers(): List<SolidBarrier> {
        val hw = width * 0.5f
        val hl = length * 0.5f
        if (!shape.driveUnder || width < 5.5f) {
            return listOf(
                SolidBarrier(
                    x = x,
                    z = z,
                    halfW = hw,
                    halfL = hl,
                    height = height,
                    yawRad = yawRad
                )
            )
        }
        val pierHalfW = (width * 0.11f).coerceIn(0.45f, 1.4f)
        val offsetLocalX = (hw - pierHalfW).coerceAtLeast(1.5f)
        val c = cos(yawRad)
        val s = sin(yawRad)
        val lxX = offsetLocalX * c
        val lxZ = offsetLocalX * s
        return listOf(
            SolidBarrier(
                x = x - lxX,
                z = z - lxZ,
                halfW = pierHalfW,
                halfL = hl,
                height = height,
                yawRad = yawRad
            ),
            SolidBarrier(
                x = x + lxX,
                z = z + lxZ,
                halfW = pierHalfW,
                halfL = hl,
                height = height,
                yawRad = yawRad
            )
        )
    }

    fun toSolidBarrier(): SolidBarrier = SolidBarrier(
        x = x,
        z = z,
        halfW = width * 0.5f,
        halfL = length * 0.5f,
        height = height,
        yawRad = yawRad
    )
}

data class CustomWorldData(
    val roads: List<RoadPolyline> = emptyList(),
    val intersections: List<RoadIntersection> = emptyList(),
    val buildings: List<CustomBuilding> = emptyList(),
    val terrain: TerrainField = TerrainField.FLAT,
    val carSpawnX: Float = 0f,
    val carSpawnZ: Float = 0f,
    val carSpawnYaw: Float = 0f,
    val version: Int = 0
) {
    fun toBarriers(): List<SolidBarrier> = buildings.flatMap { it.toBarriers() }
}

/**
 * Shared 3D road & overbridge elevation sampler used identically by BOTH mesh generation and vehicle physics.
 */
object RoadSurfaceSampler {

    fun computeCumulativeDistances(pts: List<Vec2>): FloatArray {
        val out = FloatArray(pts.size)
        for (i in 1 until pts.size) {
            val dx = pts[i].x - pts[i - 1].x
            val dz = pts[i].z - pts[i - 1].z
            out[i] = out[i - 1] + sqrt(dx * dx + dz * dz)
        }
        return out
    }

    fun subdivideForTerrain(pts: List<Vec2>, stepMeters: Float = 4.0f): List<Vec2> {
        if (pts.size < 2) return pts
        val out = ArrayList<Vec2>(pts.size * 2)
        out.add(pts.first())
        for (i in 0 until pts.lastIndex) {
            val a = pts[i]
            val b = pts[i + 1]
            val dx = b.x - a.x
            val dz = b.z - a.z
            val segLen = sqrt(dx * dx + dz * dz)
            if (segLen < 0.05f) continue
            val steps = max(1, kotlin.math.ceil(segLen / stepMeters).toInt())
            for (s in 1..steps) {
                val t = s.toFloat() / steps.toFloat()
                out.add(Vec2(a.x + dx * t, a.z + dz * t))
            }
        }
        return out
    }

    fun bridgeRampFactor(distAlong: Float, totalLen: Float): Float {
        if (totalLen <= 0.1f) return 0f
        val rampLen = min(24.0f, totalLen * 0.34f).coerceAtLeast(3.0f)
        val uStart = (distAlong / rampLen).coerceIn(0f, 1f)
        val uEnd = ((totalLen - distAlong) / rampLen).coerceIn(0f, 1f)
        val u = min(uStart, uEnd)
        return 0.5f - 0.5f * cos(PI.toFloat() * u)
    }

    fun effectiveBridgeClearance(road: RoadPolyline, totalLen: Float): Float {
        if (!road.isBridge) return 0f
        return min(road.bridgeHeight, max(3.6f, totalLen * 0.22f))
    }

    fun sampleRoadCenterY(
        road: RoadPolyline,
        terrain: TerrainField,
        wx: Float,
        wz: Float,
        distAlong: Float,
        totalLen: Float,
        startGroundY: Float,
        endGroundY: Float
    ): Float {
        val groundHere = terrain.sampleHeight(wx, wz)
        if (!road.isBridge) {
            return groundHere + 0.045f
        }
        val ramp = bridgeRampFactor(distAlong, totalLen)
        if (ramp <= 0.001f) return groundHere + 0.055f
        val uLen = (distAlong / max(totalLen, 0.1f)).coerceIn(0f, 1f)
        val baselineGround = startGroundY + (endGroundY - startGroundY) * uLen
        val clearance = effectiveBridgeClearance(road, totalLen)
        val deckPeakY = max(baselineGround, groundHere) + clearance
        return groundHere + (deckPeakY - groundHere) * ramp + 0.055f
    }
}

data class CustomWorldFile(
    val mapName: String,
    val savedAtMs: Long,
    val world: CustomWorldData
)

data class SavedWorldSummary(
    val fileName: String,
    val mapName: String,
    val roadCount: Int,
    val buildingCount: Int,
    val savedAtMs: Long
)

object TestWorldTemplates {
    /**
     * Showcase city district featuring all 5 road classes (National Way, Highway, Normal, Pitch, Mud)
     * plus architectural buildings & drive-under structures.
     */
    fun createTestDistrict(startId: Long = 100L): CustomWorldData {
        var id = startId
        val roads = listOf(
            // Main east-west National Way arterial
            RoadPolyline(
                id = id++,
                points = listOf(Vec2(-85f, -22f), Vec2(85f, -22f)),
                width = RoadType.NATIONAL_WAY.widthMeters,
                roadType = RoadType.NATIONAL_WAY
            ),
            // North-south Highway corridor intersecting National Way
            RoadPolyline(
                id = id++,
                points = listOf(Vec2(0f, -85f), Vec2(0f, 58f)),
                width = RoadType.HIGHWAY.widthMeters,
                roadType = RoadType.HIGHWAY
            ),
            // Urban Normal Road branching east and turning south into Pitch Road
            RoadPolyline(
                id = id++,
                points = listOf(Vec2(0f, -58f), Vec2(56f, -58f)),
                width = RoadType.NORMAL.widthMeters,
                roadType = RoadType.NORMAL
            ),
            RoadPolyline(
                id = id++,
                points = listOf(Vec2(56f, -58f), Vec2(56f, 24f)),
                width = RoadType.PITCH.widthMeters,
                roadType = RoadType.PITCH
            ),
            // West rural Mud trail branching south off National Way
            RoadPolyline(
                id = id++,
                points = listOf(Vec2(-54f, -22f), Vec2(-54f, 34f)),
                width = RoadType.MUD.widthMeters,
                roadType = RoadType.MUD
            )
        )
        val buildings = listOf(
            CustomBuilding(id++, -24f, -42f, 13f, 11f, 6.8f, 0f, 3, "Classic House", BuildingShape.HOUSE_GABLE),
            CustomBuilding(id++, -44f, -42f, 15f, 12f, 7.4f, 0f, 0, "Modern House", BuildingShape.MODERN_VILLA),
            CustomBuilding(id++, 24f, -42f, 18f, 14f, 21f, 0f, 2, "Modern Flat", BuildingShape.MODERN_FLAT),
            CustomBuilding(id++, -24f, 2f, 12f, 9f, 5.2f, 0f, 4, "Modern Garage", BuildingShape.MODERN_GARAGE),
            CustomBuilding(id++, 24f, 4f, 18f, 18f, 52f, 0f, 1, "Modern Tower", BuildingShape.DIAGRID_TOWER),
            CustomBuilding(id++, 30f, -82f, 28f, 16f, 88f, 0f, 0, "Twin Towers", BuildingShape.WTC_TWIN_TOWERS),
            CustomBuilding(id++, -24f, -76f, 18f, 18f, 68f, 0f, 4, "Gravity Spire", BuildingShape.GRAVITY_SPIRE),
            CustomBuilding(id++, 72f, -42f, 20f, 20f, 74f, 0f, 4, "Helix Tower", BuildingShape.CYBER_HELIX),
            CustomBuilding(id++, -36f, -22f, 18f, 3.6f, 8.4f, PI.toFloat() * 0.5f, 4, "Smart Gantry", BuildingShape.HIGHWAY_GANTRY),
            CustomBuilding(id++, 0f, 22f, 18f, 5.0f, 11.5f, 0f, 4, "Hyper Portal", BuildingShape.HOLO_PORTAL),
            CustomBuilding(id++, -70f, 12f, 16f, 11f, 6.0f, PI.toFloat() * 0.5f, 5, "HyperFuel", BuildingShape.FUEL_CANOPY),
            CustomBuilding(id++, 76f, -18f, 28f, 14f, 12.5f, PI.toFloat() * 0.5f, 2, "Grandstand", BuildingShape.GRANDSTAND)
        )
        val intersections = RoadNetworkGenerator.detectIntersections(roads)
        return CustomWorldData(
            roads = roads,
            intersections = intersections,
            buildings = buildings,
            version = 1
        )
    }
}

object CustomWorldCodec {

    fun encodeWorldFile(mapName: String, data: CustomWorldData, savedAtMs: Long = System.currentTimeMillis()): String {
        val sb = StringBuilder(2048)
        sb.append("{\n")
        sb.append("  \"format\": \"apex_drive_world\",\n")
        sb.append("  \"schema\": 4,\n")
        sb.append("  \"mapName\": ").append(quoteJson(mapName.ifBlank { "Custom Map" })).append(",\n")
        sb.append("  \"savedAtMs\": ").append(savedAtMs).append(",\n")
        sb.append("  \"spawn\": {\"x\": ").append(fmt(data.carSpawnX))
            .append(", \"z\": ").append(fmt(data.carSpawnZ))
            .append(", \"yaw\": ").append(fmt(data.carSpawnYaw))
            .append("},\n")

        sb.append("  \"roads\": [\n")
        data.roads.forEachIndexed { rIdx, road ->
            sb.append("    {\"id\": ").append(road.id)
                .append(", \"width\": ").append(fmt(road.width))
                .append(", \"type\": ").append(quoteJson(road.roadType.name))
            if (road.isBridge) {
                sb.append(", \"bridge\": true, \"bridgeH\": ").append(fmt(road.bridgeHeight))
            }
            sb.append(", \"pts\": [")
            road.points.forEachIndexed { pIdx, pt ->
                if (pIdx > 0) sb.append(", ")
                sb.append("{\"x\": ").append(fmt(pt.x)).append(", \"z\": ").append(fmt(pt.z)).append("}")
            }
            sb.append("]}")
            if (rIdx < data.roads.lastIndex) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ],\n")

        sb.append("  \"buildings\": [\n")
        data.buildings.forEachIndexed { bIdx, b ->
            sb.append("    {\"id\": ").append(b.id)
                .append(", \"x\": ").append(fmt(b.x))
                .append(", \"z\": ").append(fmt(b.z))
                .append(", \"w\": ").append(fmt(b.width))
                .append(", \"l\": ").append(fmt(b.length))
                .append(", \"h\": ").append(fmt(b.height))
                .append(", \"yaw\": ").append(fmt(b.yawRad))
                .append(", \"color\": ").append(b.colorIndex)
                .append(", \"label\": ").append(quoteJson(b.label))
                .append(", \"shape\": ").append(quoteJson(b.shape.name))
                .append("}")
            if (bIdx < data.buildings.lastIndex) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ]")
        val sparseTerrain = data.terrain.encodeSparseEntries()
        if (sparseTerrain.isNotEmpty()) {
            sb.append(",\n  \"terrain\": [")
            sparseTerrain.forEachIndexed { idx, (cellIdx, h) ->
                if (idx > 0) sb.append(",")
                sb.append("[").append(cellIdx).append(",").append(fmt(h)).append("]")
            }
            sb.append("]\n")
        } else {
            sb.append("\n")
        }
        sb.append("}\n")
        return sb.toString()
    }

    fun decodeWorldFile(rawJson: String): Result<CustomWorldFile> {
        return try {
            val trimmed = rawJson.trim()
            if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Empty map file"))
            val root = MiniJsonParser(trimmed).parseValue() as? Map<*, *>
                ?: return Result.failure(IllegalArgumentException("Map file root must be a JSON object"))

            if (!root.containsKey("roads") && !root.containsKey("buildings") && !root.containsKey("terrain")) {
                return Result.failure(IllegalArgumentException("File does not contain map roads, buildings, or terrain"))
            }

            val mapName = (root["mapName"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: "Imported Map"
            val savedAtMs = (root["savedAtMs"] as? Number)?.toLong() ?: System.currentTimeMillis()
            val spawnObj = root["spawn"] as? Map<*, *>
            val spawnX = ((spawnObj?.get("x") as? Number)?.toFloat() ?: 0f).let { if (it.isFinite()) it.coerceIn(-5000f, 5000f) else 0f }
            val spawnZ = ((spawnObj?.get("z") as? Number)?.toFloat() ?: 0f).let { if (it.isFinite()) it.coerceIn(-5000f, 5000f) else 0f }
            val spawnYaw = ((spawnObj?.get("yaw") as? Number)?.toFloat() ?: 0f).let { if (it.isFinite()) it else 0f }

            val roadsRaw = root["roads"] as? List<*> ?: emptyList<Any>()
            val roads = ArrayList<RoadPolyline>(roadsRaw.size)
            roadsRaw.forEachIndexed { idx, item ->
                val obj = item as? Map<*, *> ?: return@forEachIndexed
                val id = (obj["id"] as? Number)?.toLong() ?: (idx.toLong() + 1L)
                val typeStr = (obj["type"] as? String)?.trim()
                val roadType = parseRoadType(typeStr)
                val width = ((obj["width"] as? Number)?.toFloat() ?: roadType.widthMeters).coerceIn(3f, 32f)
                val isBridge = (obj["bridge"] as? Boolean) ?: false
                val bridgeH = ((obj["bridgeH"] as? Number)?.toFloat() ?: 6.5f).coerceIn(4.0f, 16.0f)
                val ptsRaw = obj["pts"] as? List<*> ?: emptyList<Any>()
                val pts = ArrayList<Vec2>(ptsRaw.size)
                for (pItem in ptsRaw) {
                    val pObj = pItem as? Map<*, *> ?: continue
                    val px = (pObj["x"] as? Number)?.toFloat() ?: continue
                    val pz = (pObj["z"] as? Number)?.toFloat() ?: continue
                    if (px.isFinite() && pz.isFinite()) {
                        pts.add(Vec2(px.coerceIn(-5000f, 5000f), pz.coerceIn(-5000f, 5000f)))
                    }
                }
                if (pts.size >= 2) {
                    roads.add(
                        RoadPolyline(
                            id = id,
                            points = pts,
                            width = width,
                            roadType = roadType,
                            isBridge = isBridge,
                            bridgeHeight = bridgeH
                        )
                    )
                }
            }

            val bldRaw = root["buildings"] as? List<*> ?: emptyList<Any>()
            val buildings = ArrayList<CustomBuilding>(bldRaw.size)
            bldRaw.forEachIndexed { idx, item ->
                val obj = item as? Map<*, *> ?: return@forEachIndexed
                val id = (obj["id"] as? Number)?.toLong() ?: (idx.toLong() + 1L)
                val x = (obj["x"] as? Number)?.toFloat() ?: return@forEachIndexed
                val z = (obj["z"] as? Number)?.toFloat() ?: return@forEachIndexed
                val w = ((obj["w"] as? Number)?.toFloat() ?: 12f).coerceIn(2f, 250f)
                val l = ((obj["l"] as? Number)?.toFloat() ?: 10f).coerceIn(2f, 250f)
                val h = ((obj["h"] as? Number)?.toFloat() ?: 14f).coerceIn(2f, 320f)
                val yaw = (obj["yaw"] as? Number)?.toFloat() ?: 0f
                val color = ((obj["color"] as? Number)?.toInt() ?: 0).coerceIn(0, BuildingPalette.styles.lastIndex)
                val label = (obj["label"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: "Building"
                val shapeStr = (obj["shape"] as? String)?.trim()
                val shape = parseBuildingShape(shapeStr)
                if (x.isFinite() && z.isFinite()) {
                    buildings.add(
                        CustomBuilding(
                            id = id,
                            x = x.coerceIn(-5000f, 5000f),
                            z = z.coerceIn(-5000f, 5000f),
                            width = w,
                            length = l,
                            height = h,
                            yawRad = yaw,
                            colorIndex = color,
                            label = label,
                            shape = shape
                        )
                    )
                }
            }

            val terrainRaw = root["terrain"] as? List<*> ?: emptyList<Any>()
            val sparseEntries = ArrayList<Pair<Int, Float>>(terrainRaw.size)
            for (item in terrainRaw) {
                val pairList = item as? List<*> ?: continue
                if (pairList.size < 2) continue
                val cellIdx = (pairList[0] as? Number)?.toInt() ?: continue
                val h = (pairList[1] as? Number)?.toFloat() ?: continue
                if (h.isFinite()) sparseEntries.add(cellIdx to h)
            }
            val terrain = TerrainField.fromSparseEntries(sparseEntries)

            val intersections = RoadNetworkGenerator.detectIntersections(roads)
            val world = CustomWorldData(
                roads = roads,
                intersections = intersections,
                buildings = buildings,
                terrain = terrain,
                carSpawnX = spawnX,
                carSpawnZ = spawnZ,
                carSpawnYaw = spawnYaw,
                version = 1
            )
            Result.success(CustomWorldFile(mapName = mapName, savedAtMs = savedAtMs, world = world))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseRoadType(raw: String?): RoadType {
        if (raw == null) return RoadType.NORMAL
        RoadType.entries.firstOrNull { it.name == raw }?.let { return it }
        return when (raw) {
            "TWO_LANE" -> RoadType.NORMAL
            "FOUR_LANE" -> RoadType.HIGHWAY
            "ALLEY" -> RoadType.MUD
            else -> RoadType.NORMAL
        }
    }

    fun parseBuildingShape(raw: String?): BuildingShape {
        if (raw == null) return BuildingShape.MODERN_FLAT
        BuildingShape.entries.firstOrNull { it.name == raw }?.let { return it }
        return when (raw) {
            "BOX" -> BuildingShape.MODERN_GARAGE
            "APARTMENT_BLOCK" -> BuildingShape.MODERN_FLAT
            "STEPPED_TOWER" -> BuildingShape.DIAGRID_TOWER
            "TWIN_TOWER" -> BuildingShape.WTC_TWIN_TOWERS
            "HANGAR_ARCH" -> BuildingShape.MODERN_GARAGE
            "CONTROL_TOWER" -> BuildingShape.GRAVITY_SPIRE
            "TOLL_ARCH" -> BuildingShape.HOLO_PORTAL
            else -> BuildingShape.MODERN_FLAT
        }
    }

    private fun fmt(v: Float): String {
        if (!v.isFinite()) return "0.0"
        val rounded = (v * 1000.0).roundToInt() / 1000.0
        return rounded.toString()
    }

    private fun quoteJson(s: String): String {
        val out = StringBuilder(s.length + 4)
        out.append('"')
        for (ch in s) {
            when (ch) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> out.append(ch)
            }
        }
        out.append('"')
        return out.toString()
    }

    private class MiniJsonParser(private val src: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWs()
            if (pos >= src.length) throw IllegalArgumentException("Unexpected end of JSON")
            return when (val ch = src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't', 'f' -> parseBoolean()
                'n' -> parseNull()
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected char '$ch' at $pos")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            expect('{')
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (peek('}')) {
                pos++
                return map
            }
            while (true) {
                skipWs()
                val key = parseString()
                skipWs()
                expect(':')
                val value = parseValue()
                map[key] = value
                skipWs()
                if (peek('}')) {
                    pos++
                    return map
                }
                expect(',')
            }
        }

        private fun parseArray(): List<Any?> {
            expect('[')
            val list = ArrayList<Any?>()
            skipWs()
            if (peek(']')) {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWs()
                if (peek(']')) {
                    pos++
                    return list
                }
                expect(',')
            }
        }

        private fun parseString(): String {
            expect('"')
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) throw IllegalArgumentException("Unterminated escape")
                        when (val esc = src[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) throw IllegalArgumentException("Invalid unicode escape")
                                val hex = src.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (src[pos] == '-') pos++
            while (pos < src.length && src[pos] in '0'..'9') pos++
            var isFloat = false
            if (pos < src.length && src[pos] == '.') {
                isFloat = true
                pos++
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            val token = src.substring(start, pos)
            return if (isFloat) token.toDouble() else token.toLong()
        }

        private fun parseBoolean(): Boolean {
            return if (src.startsWith("true", pos)) {
                pos += 4
                true
            } else if (src.startsWith("false", pos)) {
                pos += 5
                false
            } else {
                throw IllegalArgumentException("Invalid boolean at $pos")
            }
        }

        private fun parseNull(): Any? {
            if (src.startsWith("null", pos)) {
                pos += 4
                return null
            }
            throw IllegalArgumentException("Invalid literal at $pos")
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun peek(c: Char): Boolean = pos < src.length && src[pos] == c

        private fun expect(c: Char) {
            if (pos >= src.length || src[pos] != c) {
                throw IllegalArgumentException("Expected '$c' at $pos")
            }
            pos++
        }
    }
}

object RoadNetworkGenerator {

    /**
     * Magnetic snap target lookup:
     * 1. Existing road endpoints (nodes) — tightest priority for clean hubs
     * 2. Existing road centerlines (segments) — magnetic section branching anywhere along a road
     * 3. 5m grid snap if enabled
     */
    fun findSnapTarget(
        pt: Vec2,
        existingRoads: List<RoadPolyline>,
        snapToRoads: Boolean,
        snapToGrid: Boolean,
        roadSnapRadius: Float = 9.5f
    ): SnapResult {
        if (snapToRoads && existingRoads.isNotEmpty()) {
            var bestEp: Vec2? = null
            var bestEpDist = roadSnapRadius * 0.9f
            var bestEpAngle: Float? = null
            var bestEpRoadId: Long? = null

            for (road in existingRoads) {
                val pts = road.points
                if (pts.size < 2) continue
                val d0 = dist(pt, pts.first())
                if (d0 < bestEpDist) {
                    bestEpDist = d0
                    bestEp = pts.first()
                    bestEpAngle = atan2(pts[1].z - pts[0].z, pts[1].x - pts[0].x)
                    bestEpRoadId = road.id
                }
                val d1 = dist(pt, pts.last())
                if (d1 < bestEpDist) {
                    bestEpDist = d1
                    bestEp = pts.last()
                    val last = pts.lastIndex
                    bestEpAngle = atan2(pts[last].z - pts[last - 1].z, pts[last].x - pts[last - 1].x)
                    bestEpRoadId = road.id
                }
            }
            if (bestEp != null) {
                return SnapResult(bestEp, SnapKind.NODE, bestEpAngle, bestEpRoadId)
            }

            var bestSegPt: Vec2? = null
            var bestSegDist = roadSnapRadius
            var bestSegAngle: Float? = null
            var bestSegRoadId: Long? = null
            for (road in existingRoads) {
                val pts = road.points
                if (pts.size < 2) continue
                for (i in 0 until pts.lastIndex) {
                    val proj = projectPointOnSegment(pt, pts[i], pts[i + 1])
                    val d = dist(pt, proj)
                    if (d < bestSegDist) {
                        bestSegDist = d
                        bestSegPt = proj
                        bestSegAngle = atan2(pts[i + 1].z - pts[i].z, pts[i + 1].x - pts[i].x)
                        bestSegRoadId = road.id
                    }
                }
            }
            if (bestSegPt != null) {
                return SnapResult(bestSegPt, SnapKind.SEGMENT, bestSegAngle, bestSegRoadId)
            }
        }

        if (snapToGrid) {
            return SnapResult(
                point = Vec2(round(pt.x / 5f) * 5f, round(pt.z / 5f) * 5f),
                kind = SnapKind.GRID,
                roadAngleRad = null,
                roadId = null
            )
        }
        return SnapResult(pt, SnapKind.NONE, null, null)
    }

    /**
     * Magnetic click/branching helper: picks a finished road node or interior section centerline
     * within a generous tap margin so players can tap any road section and draw a branch out of it.
     */
    fun findMagneticSectionAnchor(
        pt: Vec2,
        existingRoads: List<RoadPolyline>,
        extraMargin: Float = 3.6f
    ): SnapResult? {
        if (existingRoads.isEmpty()) return null

        var bestNode: Vec2? = null
        var bestNodeDist = Float.MAX_VALUE
        var bestNodeAngle: Float? = null
        var bestNodeRoadId: Long? = null

        for (road in existingRoads) {
            val pts = road.points
            if (pts.size < 2) continue
            val limit = road.width * 0.5f + extraMargin
            val d0 = dist(pt, pts.first())
            if (d0 <= limit && d0 < bestNodeDist) {
                bestNodeDist = d0
                bestNode = pts.first()
                bestNodeAngle = atan2(pts[1].z - pts[0].z, pts[1].x - pts[0].x)
                bestNodeRoadId = road.id
            }
            val d1 = dist(pt, pts.last())
            if (d1 <= limit && d1 < bestNodeDist) {
                bestNodeDist = d1
                bestNode = pts.last()
                val last = pts.lastIndex
                bestNodeAngle = atan2(pts[last].z - pts[last - 1].z, pts[last].x - pts[last - 1].x)
                bestNodeRoadId = road.id
            }
        }
        if (bestNode != null) {
            return SnapResult(bestNode, SnapKind.NODE, bestNodeAngle, bestNodeRoadId)
        }

        var bestSegPt: Vec2? = null
        var bestSegDist = Float.MAX_VALUE
        var bestSegAngle: Float? = null
        var bestSegRoadId: Long? = null
        for (road in existingRoads) {
            val pts = road.points
            if (pts.size < 2) continue
            val limit = road.width * 0.5f + extraMargin
            for (i in 0 until pts.lastIndex) {
                val proj = projectPointOnSegment(pt, pts[i], pts[i + 1])
                val d = dist(pt, proj)
                if (d <= limit && d < bestSegDist) {
                    bestSegDist = d
                    bestSegPt = proj
                    bestSegAngle = atan2(pts[i + 1].z - pts[i].z, pts[i + 1].x - pts[i].x)
                    bestSegRoadId = road.id
                }
            }
        }
        return bestSegPt?.let { SnapResult(it, SnapKind.SEGMENT, bestSegAngle, bestSegRoadId) }
    }

    /**
     * 45° / 90° angle snapping relative to a connected road (or world axes).
     */
    fun applyAngleSnap(
        start: Vec2,
        rawEnd: Vec2,
        refAngleRad: Float? = null,
        stepDeg: Float = 45f
    ): Vec2 {
        val dx = rawEnd.x - start.x
        val dz = rawEnd.z - start.z
        val length = sqrt(dx * dx + dz * dz)
        if (length < 1.5f) return rawEnd

        val rawAngle = atan2(dz, dx)
        val base = refAngleRad ?: 0f
        val stepRad = Math.toRadians(stepDeg.toDouble()).toFloat()
        val snappedAngle = base + round((rawAngle - base) / stepRad) * stepRad
        return Vec2(
            x = (start.x + cos(snappedAngle) * length).coerceIn(-5000f, 5000f),
            z = (start.z + sin(snappedAngle) * length).coerceIn(-5000f, 5000f)
        )
    }

    fun generateStraightRoad(
        start: Vec2,
        end: Vec2,
        existingRoads: List<RoadPolyline> = emptyList(),
        roadWidth: Float = RoadType.NORMAL.widthMeters,
        snapToRoads: Boolean = true,
        snapToGrid: Boolean = false
    ): List<Vec2> {
        val s0 = if (snapToRoads || snapToGrid) {
            findSnapTarget(start, existingRoads, snapToRoads, snapToGrid, roadWidth * 1.15f).point
        } else start
        val s1 = if (snapToRoads || snapToGrid) {
            findSnapTarget(end, existingRoads, snapToRoads, snapToGrid, roadWidth * 1.15f).point
        } else end
        if (dist(s0, s1) < 3.0f) return emptyList()
        return listOf(s0, s1)
    }

    fun generateBezierCurveRoad(
        start: Vec2,
        control: Vec2,
        end: Vec2,
        existingRoads: List<RoadPolyline> = emptyList(),
        roadWidth: Float = RoadType.NORMAL.widthMeters,
        snapToRoads: Boolean = true,
        snapToGrid: Boolean = false
    ): List<Vec2> {
        val s0 = if (snapToRoads || snapToGrid) {
            findSnapTarget(start, existingRoads, snapToRoads, snapToGrid, roadWidth * 1.15f).point
        } else start
        val s2 = if (snapToRoads || snapToGrid) {
            findSnapTarget(end, existingRoads, snapToRoads, snapToGrid, roadWidth * 1.15f).point
        } else end

        val chordLen = dist(s0, s2)
        if (chordLen < 3.5f) return emptyList()

        val dev = maxPerpendicularDeviation(listOf(s0, control, s2))
        if (dev < 0.9f) return listOf(s0, s2)

        val approxArc = dist(s0, control) + dist(control, s2)
        val segCount = (approxArc / 3.0f).roundToInt().coerceIn(8, 42)
        val out = ArrayList<Vec2>(segCount + 1)
        for (i in 0..segCount) {
            val t = i.toFloat() / segCount.toFloat()
            val u = 1f - t
            val x = u * u * s0.x + 2f * u * t * control.x + t * t * s2.x
            val z = u * u * s0.z + 2f * u * t * control.z + t * t * s2.z
            out.add(Vec2(x, z))
        }
        return out
    }

    fun smoothAndSimplifyStroke(
        rawPoints: List<Vec2>,
        existingRoads: List<RoadPolyline> = emptyList(),
        roadWidth: Float = RoadType.NORMAL.widthMeters
    ): List<Vec2> {
        if (rawPoints.size < 2) return emptyList()

        val filtered = ArrayList<Vec2>(rawPoints.size)
        filtered.add(rawPoints.first())
        for (i in 1 until rawPoints.size) {
            val prev = filtered.last()
            val cur = rawPoints[i]
            if (dist(prev, cur) >= 1.5f || i == rawPoints.lastIndex) {
                if (dist(prev, cur) >= 0.6f) {
                    filtered.add(cur)
                }
            }
        }
        if (filtered.size < 2) return emptyList()

        var totalLen = 0f
        for (i in 0 until filtered.lastIndex) {
            totalLen += dist(filtered[i], filtered[i + 1])
        }
        if (totalLen < 3.0f) return emptyList()

        val snapRadius = roadWidth * 1.25f
        val startSnapped = snapPointToRoads(filtered.first(), existingRoads, snapRadius) ?: filtered.first()
        val endSnapped = snapPointToRoads(filtered.last(), existingRoads, snapRadius) ?: filtered.last()
        filtered[0] = startSnapped
        filtered[filtered.lastIndex] = endSnapped

        val maxDev = maxPerpendicularDeviation(filtered)
        val straightTolerance = max(1.25f, totalLen * 0.045f)
        if (maxDev <= straightTolerance) {
            return listOf(startSnapped, endSnapped)
        }

        val rdp = ramerDouglasPeucker(filtered, epsilon = 1.35f)
        val smoothed = chaikinSmooth(chaikinSmooth(rdp))
        return resamplePolyline(smoothed, stepMeters = 3.0f)
    }

    fun computeRoadSideSnap(
        worldPt: Vec2,
        buildingWidth: Float,
        buildingLength: Float,
        roads: List<RoadPolyline>,
        maxSnapDist: Float = 24f
    ): RoadsideSnapResult {
        var bestDist = maxSnapDist
        var bestResult: RoadsideSnapResult? = null

        for (road in roads) {
            val pts = road.points
            if (pts.size < 2) continue
            val curbClearance = road.width * 0.5f + 1.35f + buildingLength * 0.5f
            for (i in 0 until pts.lastIndex) {
                val a = pts[i]
                val b = pts[i + 1]
                val proj = projectPointOnSegment(worldPt, a, b)
                val d = dist(worldPt, proj)
                if (d < bestDist) {
                    val tx = b.x - a.x
                    val tz = b.z - a.z
                    val tLen = sqrt(tx * tx + tz * tz)
                    if (tLen < 0.05f) continue
                    val fx = tx / tLen
                    val fz = tz / tLen
                    val nx = -fz
                    val nz = fx
                    val sideSign = if ((worldPt.x - proj.x) * nx + (worldPt.z - proj.z) * nz >= 0f) 1f else -1f

                    val yaw = atan2(-fz, fx)
                    val bx = (proj.x + nx * sideSign * curbClearance).coerceIn(-5000f, 5000f)
                    val bz = (proj.z + nz * sideSign * curbClearance).coerceIn(-5000f, 5000f)

                    bestDist = d
                    bestResult = RoadsideSnapResult(bx, bz, yaw, snappedToRoad = true)
                }
            }
        }
        return bestResult ?: RoadsideSnapResult(worldPt.x, worldPt.z, 0f, snappedToRoad = false)
    }

    fun hitTestRoad(worldPt: Vec2, roads: List<RoadPolyline>, extraMargin: Float = 2.4f): RoadPolyline? {
        var bestRoad: RoadPolyline? = null
        var bestDist = Float.MAX_VALUE
        for (road in roads) {
            val pts = road.points
            if (pts.size < 2) continue
            val limit = road.width * 0.5f + extraMargin
            for (i in 0 until pts.lastIndex) {
                val proj = projectPointOnSegment(worldPt, pts[i], pts[i + 1])
                val d = dist(worldPt, proj)
                if (d <= limit && d < bestDist) {
                    bestDist = d
                    bestRoad = road
                }
            }
        }
        return bestRoad
    }

    fun hitTestBuilding(worldPt: Vec2, buildings: List<CustomBuilding>, extraMargin: Float = 2.2f): CustomBuilding? {
        for (i in buildings.indices.reversed()) {
            val b = buildings[i]
            val dx = worldPt.x - b.x
            val dz = worldPt.z - b.z
            val c = cos(b.yawRad)
            val s = sin(b.yawRad)
            val lx = dx * c - dz * s
            val lz = dx * s + dz * c
            if (abs(lx) <= b.width * 0.5f + extraMargin && abs(lz) <= b.length * 0.5f + extraMargin) {
                return b
            }
        }
        return null
    }

    /**
     * Detects 2-arm bends/mixed-width joins, 3-way T/Y junctions, and 4+ way intersections
     * with exact per-arm trim distances computed from adjacent arm half-widths & angles so
     * joined roads meet seamlessly edge-to-edge without gaps or corner overlap.
     * Bridges (`isBridge == true`) never spawn ground intersections where they fly over other roads;
     * they only join ground roads at their ground-level approach endpoints.
     */
    fun detectIntersections(roads: List<RoadPolyline>): List<RoadIntersection> {
        if (roads.isEmpty()) return emptyList()

        val rawCandidates = ArrayList<CandidateHit>()

        // A. Segment-Segment crossings between distinct roads (and distant self-loops)
        for (r1Idx in roads.indices) {
            val road1 = roads[r1Idx]
            val pts1 = road1.points
            if (pts1.size < 2) continue
            val r1Mud = road1.roadType == RoadType.MUD
            for (r2Idx in r1Idx until roads.size) {
                val road2 = roads[r2Idx]
                // Ground road crossing beneath an overbridge does NOT form an intersection!
                if (road1.isBridge != road2.isBridge) continue
                val pts2 = road2.points
                if (pts2.size < 2) continue
                val sameRoad = (r1Idx == r2Idx)
                val r2Mud = road2.roadType == RoadType.MUD

                for (i in 0 until pts1.lastIndex) {
                    val a0 = pts1[i]
                    val a1 = pts1[i + 1]
                    val jStart = if (sameRoad) i + 4 else 0
                    for (j in jStart until pts2.lastIndex) {
                        val b0 = pts2[j]
                        val b1 = pts2[j + 1]
                        val hit = segmentIntersection(a0, a1, b0, b1)
                        if (hit != null) {
                            val angA = atan2(a1.z - a0.z, a1.x - a0.x)
                            val angB = atan2(b1.z - b0.z, b1.x - b0.x)
                            val wMax = max(road1.width, road2.width)
                            rawCandidates.add(
                                CandidateHit(
                                    x = hit.x,
                                    z = hit.z,
                                    width = wMax,
                                    primaryAngle = angA,
                                    isBridgeDeck = road1.isBridge && road2.isBridge,
                                    arms = listOf(
                                        ArmSpec(angA, road1.width, r1Mud),
                                        ArmSpec(angA + PI.toFloat(), road1.width, r1Mud),
                                        ArmSpec(angB, road2.width, r2Mud),
                                        ArmSpec(angB + PI.toFloat(), road2.width, r2Mud)
                                    )
                                )
                            )
                        }
                    }
                }
            }
        }

        // B. Endpoints meeting interior or endpoints of another road (T/Y junctions & 2-arm bends)
        for (rAIdx in roads.indices) {
            val roadA = roads[rAIdx]
            if (roadA.points.size < 2) continue
            val rAMud = roadA.roadType == RoadType.MUD
            val endpoints = listOf(
                Pair(roadA.points.first(), roadA.points[1]),
                Pair(roadA.points.last(), roadA.points[roadA.points.lastIndex - 1])
            )
            for ((ep, neighbor) in endpoints) {
                val outAngle = atan2(neighbor.z - ep.z, neighbor.x - ep.x)
                for (rBIdx in roads.indices) {
                    if (rAIdx == rBIdx) continue
                    val roadB = roads[rBIdx]
                    if (roadB.points.size < 2) continue
                    val rBMud = roadB.roadType == RoadType.MUD
                    val wMax = max(roadA.width, roadB.width)
                    val snapThreshold = wMax * 0.78f
                    var bestProj: Vec2? = null
                    var bestDist = snapThreshold
                    var bestSegIdx = 0

                    for (j in 0 until roadB.points.lastIndex) {
                        val b0 = roadB.points[j]
                        val b1 = roadB.points[j + 1]
                        val proj = projectPointOnSegment(ep, b0, b1)
                        val d = dist(ep, proj)
                        if (d < bestDist) {
                            bestDist = d
                            bestProj = proj
                            bestSegIdx = j
                        }
                    }

                    if (bestProj != null) {
                        val b0 = roadB.points[bestSegIdx]
                        val b1 = roadB.points[bestSegIdx + 1]
                        val angB = atan2(b1.z - b0.z, b1.x - b0.x)
                        val nearBStart = bestSegIdx == 0 && dist(bestProj, roadB.points.first()) < wMax * 0.55f
                        val nearBEnd = bestSegIdx == roadB.points.lastIndex - 1 && dist(bestProj, roadB.points.last()) < wMax * 0.55f

                        // If roadA is an overbridge or roadB is an overbridge, their endpoints are at ground level,
                        // whereas interior points of an overbridge are high in the air — skip bridge interior!
                        if (roadB.isBridge && !nearBStart && !nearBEnd) continue

                        val arms = when {
                            nearBStart -> listOf(
                                ArmSpec(angB, roadB.width, rBMud),
                                ArmSpec(outAngle, roadA.width, rAMud)
                            )
                            nearBEnd -> listOf(
                                ArmSpec(angB + PI.toFloat(), roadB.width, rBMud),
                                ArmSpec(outAngle, roadA.width, rAMud)
                            )
                            else -> listOf(
                                ArmSpec(angB, roadB.width, rBMud),
                                ArmSpec(angB + PI.toFloat(), roadB.width, rBMud),
                                ArmSpec(outAngle, roadA.width, rAMud)
                            )
                        }
                        val hubX = when {
                            nearBStart -> (roadB.points.first().x + ep.x) * 0.5f
                            nearBEnd -> (roadB.points.last().x + ep.x) * 0.5f
                            else -> bestProj.x
                        }
                        val hubZ = when {
                            nearBStart -> (roadB.points.first().z + ep.z) * 0.5f
                            nearBEnd -> (roadB.points.last().z + ep.z) * 0.5f
                            else -> bestProj.z
                        }
                        rawCandidates.add(
                            CandidateHit(
                                x = hubX,
                                z = hubZ,
                                width = wMax,
                                primaryAngle = angB,
                                isBridgeDeck = roadA.isBridge && roadB.isBridge && !nearBStart && !nearBEnd,
                                arms = arms
                            )
                        )
                    }
                }
            }
        }

        // C. Cluster nearby candidates, merge & sort arms CCW, compute exact per-arm trim distances
        val merged = ArrayList<RoadIntersection>()
        val used = BooleanArray(rawCandidates.size)
        for (i in rawCandidates.indices) {
            if (used[i]) continue
            used[i] = true
            val c = rawCandidates[i]
            var sumX = c.x
            var sumZ = c.z
            var count = 1
            var maxW = c.width
            var anyBridge = c.isBridgeDeck
            val clusterDist = min(15.5f, c.width * 1.12f)
            val combinedArms = ArrayList<ArmSpec>(c.arms)

            for (j in i + 1 until rawCandidates.size) {
                if (used[j]) continue
                val o = rawCandidates[j]
                if (o.isBridgeDeck != c.isBridgeDeck) continue
                val dx = o.x - c.x
                val dz = o.z - c.z
                if (dx * dx + dz * dz <= clusterDist * clusterDist) {
                    used[j] = true
                    sumX += o.x
                    sumZ += o.z
                    count++
                    if (o.width > maxW) maxW = o.width
                    anyBridge = anyBridge || o.isBridgeDeck
                    combinedArms.addAll(o.arms)
                }
            }

            val dedupedArms = deduplicateArms(combinedArms, minGapRad = 0.22f)
            val isMultiWay = dedupedArms.size >= 3
            val isTwoArmJoin = dedupedArms.size == 2 && run {
                val hasMixedWidths = abs(dedupedArms[0].width - dedupedArms[1].width) > 0.45f
                val hasMixedSurface = dedupedArms[0].isMud != dedupedArms[1].isMud
                val straightGap = angleDiff(dedupedArms[0].angleRad, normalizeAngle(dedupedArms[1].angleRad + PI.toFloat()))
                val isBend = straightGap > 0.035f
                hasMixedWidths || hasMixedSurface || isBend
            }

            if (isMultiWay || isTwoArmJoin) {
                val sorted = dedupedArms.sortedBy { it.angleRad }
                val allMud = sorted.all { it.isMud }
                val armTrims = computePerArmTrimDistances(sorted)
                val maxTrim = armTrims.maxOrNull() ?: (maxW * 0.78f)
                val halfSize = maxW * 0.68f
                val type = when {
                    sorted.size >= 4 -> IntersectionType.FOUR_WAY
                    sorted.size == 3 -> IntersectionType.THREE_WAY
                    else -> IntersectionType.TWO_WAY_BEND
                }
                merged.add(
                    RoadIntersection(
                        x = sumX / count,
                        z = sumZ / count,
                        halfSize = halfSize,
                        type = type,
                        primaryAngleRad = c.primaryAngle,
                        armAnglesRad = sorted.map { it.angleRad },
                        armWidths = sorted.map { it.width },
                        armTrimDistances = armTrims,
                        trimRadius = maxTrim,
                        isUnpaved = allMud,
                        hasCrosswalkArms = sorted.size >= 3 && !allMud && !anyBridge,
                        isBridgeDeck = anyBridge
                    )
                )
            }
        }
        return merged
    }

    /**
     * Exact analytical ray-offset trim per arm against both CCW neighbors:
     * Prevents adjacent road edges from overlapping inside acute forks, L-corners,
     * and mixed-width intersections while eliminating triangular outer gaps.
     */
    private fun computePerArmTrimDistances(sortedArms: List<ArmSpec>): List<Float> {
        val n = sortedArms.size
        val maxHalfW = sortedArms.maxOf { it.width } * 0.5f
        val trims = ArrayList<Float>(n)

        for (k in 0 until n) {
            val armK = sortedArms[k]
            val hwK = armK.width * 0.5f

            val next = sortedArms[(k + 1) % n]
            var gNext = next.angleRad - armK.angleRad
            if (gNext <= 0f) gNext += 2f * PI.toFloat()

            val prev = sortedArms[(k - 1 + n) % n]
            var gPrev = armK.angleRad - prev.angleRad
            if (gPrev <= 0f) gPrev += 2f * PI.toFloat()

            var requiredCut = 0f
            if (gNext < PI.toFloat() - 0.08f) {
                val hwN = next.width * 0.5f
                val dSide = (hwK * cos(gNext) + hwN) / max(0.32f, sin(gNext))
                if (dSide > requiredCut) requiredCut = dSide
            }
            if (gPrev < PI.toFloat() - 0.08f) {
                val hwP = prev.width * 0.5f
                val dSide = (hwK * cos(gPrev) + hwP) / max(0.32f, sin(gPrev))
                if (dSide > requiredCut) requiredCut = dSide
            }

            val minFloor = if (requiredCut <= 0.01f) {
                // Near-180° mixed-width/surface colinear transition
                maxHalfW * 0.72f + 1.0f
            } else {
                hwK * 0.92f + 0.45f
            }
            val dCut = max(minFloor, min(maxHalfW * 2.55f, requiredCut + 0.55f))
            trims.add(dCut)
        }
        return trims
    }

    private fun deduplicateArms(arms: List<ArmSpec>, minGapRad: Float): List<ArmSpec> {
        val out = ArrayList<ArmSpec>()
        for (raw in arms) {
            val a = normalizeAngle(raw.angleRad)
            var matchedIdx = -1
            for (i in out.indices) {
                if (angleDiff(a, out[i].angleRad) < minGapRad) {
                    matchedIdx = i
                    break
                }
            }
            if (matchedIdx < 0) {
                out.add(ArmSpec(a, raw.width, raw.isMud))
            } else {
                val keepMud = out[matchedIdx].isMud && raw.isMud
                val bestW = max(out[matchedIdx].width, raw.width)
                // Smoothly average angle between coincident arms to eliminate slight asymmetric seam twist
                var diff = a - out[matchedIdx].angleRad
                if (diff > PI.toFloat()) diff -= 2f * PI.toFloat()
                if (diff < -PI.toFloat()) diff += 2f * PI.toFloat()
                val avgAng = normalizeAngle(out[matchedIdx].angleRad + diff * 0.5f)
                out[matchedIdx] = ArmSpec(avgAng, bestW, keepMud)
            }
        }
        return out
    }

    private fun normalizeAngle(a: Float): Float {
        var r = a % (2f * PI.toFloat())
        if (r > PI.toFloat()) r -= 2f * PI.toFloat()
        if (r < -PI.toFloat()) r += 2f * PI.toFloat()
        return r
    }

    private fun angleDiff(a: Float, b: Float): Float {
        var d = abs(a - b) % (2f * PI.toFloat())
        if (d > PI.toFloat()) d = (2f * PI.toFloat()) - d
        return d
    }

    private data class ArmSpec(
        val angleRad: Float,
        val width: Float,
        val isMud: Boolean = false
    )

    private data class CandidateHit(
        val x: Float,
        val z: Float,
        val width: Float,
        val primaryAngle: Float,
        val isBridgeDeck: Boolean = false,
        val arms: List<ArmSpec>
    )

    private fun snapPointToRoads(
        pt: Vec2,
        roads: List<RoadPolyline>,
        maxRadius: Float
    ): Vec2? {
        var bestEndpoint: Vec2? = null
        var bestEndpointDist = maxRadius * 0.95f
        for (road in roads) {
            if (road.points.size < 2) continue
            for (ep in listOf(road.points.first(), road.points.last())) {
                val d = dist(pt, ep)
                if (d < bestEndpointDist) {
                    bestEndpointDist = d
                    bestEndpoint = ep
                }
            }
        }
        if (bestEndpoint != null) return bestEndpoint

        var best: Vec2? = null
        var bestDist = maxRadius
        for (road in roads) {
            val pts = road.points
            if (pts.size < 2) continue
            for (i in 0 until pts.lastIndex) {
                val proj = projectPointOnSegment(pt, pts[i], pts[i + 1])
                val d = dist(pt, proj)
                if (d < bestDist) {
                    bestDist = d
                    best = proj
                }
            }
        }
        return best
    }

    private fun maxPerpendicularDeviation(pts: List<Vec2>): Float {
        if (pts.size <= 2) return 0f
        val a = pts.first()
        val b = pts.last()
        val abx = b.x - a.x
        val abz = b.z - a.z
        val len = sqrt(abx * abx + abz * abz).coerceAtLeast(0.001f)
        var maxD = 0f
        for (i in 1 until pts.lastIndex) {
            val p = pts[i]
            val cross = abs(abx * (p.z - a.z) - abz * (p.x - a.x))
            val d = cross / len
            if (d > maxD) maxD = d
        }
        return maxD
    }

    private fun ramerDouglasPeucker(pts: List<Vec2>, epsilon: Float): List<Vec2> {
        if (pts.size <= 2) return pts
        var maxDist = 0f
        var index = 0
        val a = pts.first()
        val b = pts.last()
        val abx = b.x - a.x
        val abz = b.z - a.z
        val len = sqrt(abx * abx + abz * abz)

        for (i in 1 until pts.lastIndex) {
            val p = pts[i]
            val d = if (len < 0.001f) {
                dist(a, p)
            } else {
                abs(abx * (p.z - a.z) - abz * (p.x - a.x)) / len
            }
            if (d > maxDist) {
                maxDist = d
                index = i
            }
        }

        return if (maxDist > epsilon) {
            val left = ramerDouglasPeucker(pts.subList(0, index + 1), epsilon)
            val right = ramerDouglasPeucker(pts.subList(index, pts.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(a, b)
        }
    }

    private fun chaikinSmooth(pts: List<Vec2>): List<Vec2> {
        if (pts.size <= 2) return pts
        val out = ArrayList<Vec2>(pts.size * 2)
        out.add(pts.first())
        for (i in 0 until pts.lastIndex) {
            val p0 = pts[i]
            val p1 = pts[i + 1]
            out.add(Vec2(p0.x * 0.75f + p1.x * 0.25f, p0.z * 0.75f + p1.z * 0.25f))
            out.add(Vec2(p0.x * 0.25f + p1.x * 0.75f, p0.z * 0.25f + p1.z * 0.75f))
        }
        out.add(pts.last())
        return out
    }

    private fun resamplePolyline(pts: List<Vec2>, stepMeters: Float): List<Vec2> {
        if (pts.size < 2) return pts
        val out = ArrayList<Vec2>()
        out.add(pts.first())
        for (i in 0 until pts.lastIndex) {
            val a = pts[i]
            val b = pts[i + 1]
            val segLen = dist(a, b)
            if (segLen < 0.05f) continue
            val steps = max(1, (segLen / stepMeters).toInt())
            for (s in 1..steps) {
                val t = s.toFloat() / steps.toFloat()
                out.add(Vec2(a.x + (b.x - a.x) * t, a.z + (b.z - a.z) * t))
            }
        }
        return out
    }

    private fun projectPointOnSegment(p: Vec2, a: Vec2, b: Vec2): Vec2 {
        val abx = b.x - a.x
        val abz = b.z - a.z
        val lenSq = abx * abx + abz * abz
        if (lenSq < 1e-6f) return a
        val t = (((p.x - a.x) * abx + (p.z - a.z) * abz) / lenSq).coerceIn(0f, 1f)
        return Vec2(a.x + abx * t, a.z + abz * t)
    }

    private fun segmentIntersection(a0: Vec2, a1: Vec2, b0: Vec2, b1: Vec2): Vec2? {
        val rX = a1.x - a0.x
        val rZ = a1.z - a0.z
        val sX = b1.x - b0.x
        val sZ = b1.z - b0.z
        val denom = rX * sZ - rZ * sX
        if (abs(denom) < 1e-4f) return null

        val qpx = b0.x - a0.x
        val qpz = b0.z - a0.z
        val t = (qpx * sZ - qpz * sX) / denom
        val u = (qpx * rZ - qpz * rX) / denom
        if (t in 0.001f..0.999f && u in 0.001f..0.999f) {
            return Vec2(a0.x + t * rX, a0.z + t * rZ)
        }
        return null
    }

    private fun dist(a: Vec2, b: Vec2): Float {
        val dx = b.x - a.x
        val dz = b.z - a.z
        return sqrt(dx * dx + dz * dz)
    }
}
