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
    val width: Float = 8.0f,
    val roadType: RoadType = RoadType.TWO_LANE
)

enum class IntersectionType(val label: String) {
    THREE_WAY("2-SIDE STOP"),
    FOUR_WAY("4-WAY STOP")
}

data class RoadIntersection(
    val x: Float,
    val z: Float,
    val halfSize: Float,
    val type: IntersectionType,
    val primaryAngleRad: Float,
    val armAnglesRad: List<Float>,
    val armWidths: List<Float> = armAnglesRad.map { (halfSize / 0.68f).coerceAtLeast(4.5f) },
    val trimRadius: Float = halfSize * 1.18f
)

enum class SnapKind {
    NONE,
    NODE,
    SEGMENT,
    GRID
}

data class SnapResult(
    val point: Vec2,
    val kind: SnapKind,
    val roadAngleRad: Float? = null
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
        BuildingStyle("Concrete", 0.76f, 0.78f, 0.82f),
        BuildingStyle("Glass", 0.44f, 0.64f, 0.80f),
        BuildingStyle("Brick", 0.78f, 0.40f, 0.32f),
        BuildingStyle("Sand", 0.84f, 0.76f, 0.60f),
        BuildingStyle("Slate", 0.34f, 0.39f, 0.46f),
        BuildingStyle("Mint", 0.45f, 0.70f, 0.62f)
    )

    fun get(index: Int): BuildingStyle = styles[index.coerceIn(0, styles.lastIndex)]
}

data class BuildingPreset(
    val id: String,
    val name: String,
    val width: Float,
    val length: Float,
    val height: Float,
    val colorIndex: Int
)

object TestBuildingPresets {
    val all = listOf(
        BuildingPreset("garage", "Garage", 8f, 6f, 4f, 4),
        BuildingPreset("house", "House", 12f, 10f, 6f, 3),
        BuildingPreset("shop", "Shop", 14f, 12f, 8f, 2),
        BuildingPreset("hangar", "Warehouse", 24f, 14f, 9f, 0),
        BuildingPreset("office", "Office", 16f, 14f, 20f, 1),
        BuildingPreset("tower", "Tower", 14f, 14f, 36f, 1),
        BuildingPreset("wall", "Wall", 20f, 2.5f, 3.5f, 5)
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
    val label: String = "Building"
) {
    fun toSolidBarrier(): SolidBarrier = SolidBarrier(
        x = x,
        z = z,
        halfW = width * 0.5f,
        halfL = length * 0.5f,
        height = height,
        yawRad = yawRad
    )
}

data class CustomGlbPlacement(
    val id: Long,
    val modelId: String,
    val label: String,
    val x: Float,
    val z: Float,
    val scale: Float = 1.0f,
    val yawRad: Float = 0f,
    val baseWidth: Float = 8f,
    val baseLength: Float = 8f,
    val baseHeight: Float = 8f,
    val solidCollision: Boolean = true,
    val offsetY: Float = 0f,
    val suggestedOffsetY: Float = 0f
) {
    val effectiveWidth: Float get() = (baseWidth * scale).coerceIn(0.5f, 25000f)
    val effectiveLength: Float get() = (baseLength * scale).coerceIn(0.5f, 25000f)
    val effectiveHeight: Float get() = (baseHeight * scale).coerceIn(0.5f, 25000f)

    fun toSolidBarrier(): SolidBarrier = SolidBarrier(
        x = x,
        z = z,
        halfW = effectiveWidth * 0.5f,
        halfL = effectiveLength * 0.5f,
        height = effectiveHeight + max(0f, offsetY),
        yawRad = yawRad
    )
}

data class ImportedGlbSummary(
    val modelId: String,
    val name: String,
    val baseWidth: Float,
    val baseLength: Float,
    val baseHeight: Float,
    val triangleCount: Int,
    val textureCount: Int,
    val addedAtMs: Long,
    val suggestedOffsetY: Float = 0f
)

data class CustomWorldData(
    val roads: List<RoadPolyline> = emptyList(),
    val intersections: List<RoadIntersection> = emptyList(),
    val buildings: List<CustomBuilding> = emptyList(),
    val customModels: List<CustomGlbPlacement> = emptyList(),
    val carSpawnX: Float = 0f,
    val carSpawnZ: Float = 0f,
    val carSpawnYaw: Float = 0f,
    val version: Int = 0
) {
    fun toBarriers(): List<SolidBarrier> =
        buildings.map { it.toSolidBarrier() } + customModels.filter { it.solidCollision }.map { it.toSolidBarrier() }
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
     * Starter block featuring a 4-lane avenue crossing a 2-lane street, a T-junction,
     * and roadside-aligned test buildings so players can inspect junctions & build immediately.
     */
    fun createTestDistrict(startId: Long = 100L): CustomWorldData {
        var id = startId
        val roads = listOf(
            RoadPolyline(
                id = id++,
                points = listOf(Vec2(-65f, -20f), Vec2(65f, -20f)),
                width = RoadType.FOUR_LANE.widthMeters,
                roadType = RoadType.FOUR_LANE
            ),
            RoadPolyline(
                id = id++,
                points = listOf(Vec2(0f, -75f), Vec2(0f, 45f)),
                width = RoadType.TWO_LANE.widthMeters,
                roadType = RoadType.TWO_LANE
            ),
            RoadPolyline(
                id = id++,
                points = listOf(Vec2(0f, -52f), Vec2(50f, -52f)),
                width = RoadType.TWO_LANE.widthMeters,
                roadType = RoadType.TWO_LANE
            )
        )
        val buildings = listOf(
            CustomBuilding(id++, -18f, -34f, 12f, 10f, 6f, 0f, 3, "House"),
            CustomBuilding(id++, 20f, -35f, 14f, 12f, 8f, 0f, 2, "Shop"),
            CustomBuilding(id++, -22f, -3f, 24f, 14f, 9f, 0f, 0, "Warehouse"),
            CustomBuilding(id++, 20f, -3f, 16f, 14f, 20f, 0f, 1, "Office"),
            CustomBuilding(id++, 24f, -66f, 14f, 14f, 36f, 0f, 1, "Tower"),
            CustomBuilding(id++, -16f, -62f, 8f, 6f, 4f, 0f, 4, "Garage")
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
        sb.append("  \"schema\": 3,\n")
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
                .append(", \"pts\": [")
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
                .append("}")
            if (bIdx < data.buildings.lastIndex) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ],\n")

        sb.append("  \"customModels\": [\n")
        data.customModels.forEachIndexed { mIdx, m ->
            sb.append("    {\"id\": ").append(m.id)
                .append(", \"modelId\": ").append(quoteJson(m.modelId))
                .append(", \"label\": ").append(quoteJson(m.label))
                .append(", \"x\": ").append(fmt(m.x))
                .append(", \"z\": ").append(fmt(m.z))
                .append(", \"oy\": ").append(fmt(m.offsetY))
                .append(", \"soy\": ").append(fmt(m.suggestedOffsetY))
                .append(", \"scale\": ").append(fmt(m.scale))
                .append(", \"yaw\": ").append(fmt(m.yawRad))
                .append(", \"bw\": ").append(fmt(m.baseWidth))
                .append(", \"bl\": ").append(fmt(m.baseLength))
                .append(", \"bh\": ").append(fmt(m.baseHeight))
                .append(", \"col\": ").append(m.solidCollision)
                .append("}")
            if (mIdx < data.customModels.lastIndex) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ]\n")
        sb.append("}\n")
        return sb.toString()
    }

    fun decodeWorldFile(rawJson: String): Result<CustomWorldFile> {
        return try {
            val trimmed = rawJson.trim()
            if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Empty map file"))
            val root = MiniJsonParser(trimmed).parseValue() as? Map<*, *>
                ?: return Result.failure(IllegalArgumentException("Map file root must be a JSON object"))

            if (!root.containsKey("roads") && !root.containsKey("buildings") && !root.containsKey("customModels")) {
                return Result.failure(IllegalArgumentException("File does not contain map roads, buildings, or models"))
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
                val roadType = RoadType.entries.firstOrNull { it.name == typeStr } ?: RoadType.TWO_LANE
                val width = ((obj["width"] as? Number)?.toFloat() ?: roadType.widthMeters).coerceIn(3f, 32f)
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
                    roads.add(RoadPolyline(id = id, points = pts, width = width, roadType = roadType))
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
                            label = label
                        )
                    )
                }
            }

            val modelsRaw = root["customModels"] as? List<*> ?: emptyList<Any>()
            val customModels = ArrayList<CustomGlbPlacement>(modelsRaw.size)
            modelsRaw.forEachIndexed { idx, item ->
                val obj = item as? Map<*, *> ?: return@forEachIndexed
                val id = (obj["id"] as? Number)?.toLong() ?: (idx.toLong() + 1L)
                val modelId = (obj["modelId"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@forEachIndexed
                val label = (obj["label"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: "3D Model"
                val x = (obj["x"] as? Number)?.toFloat() ?: return@forEachIndexed
                val z = (obj["z"] as? Number)?.toFloat() ?: return@forEachIndexed
                val oy = ((obj["oy"] as? Number)?.toFloat() ?: 0f).let { if (it.isFinite()) it.coerceIn(-500f, 500f) else 0f }
                val soy = ((obj["soy"] as? Number)?.toFloat() ?: 0f).let { if (it.isFinite()) it.coerceIn(-500f, 500f) else 0f }
                val scale = ((obj["scale"] as? Number)?.toFloat() ?: 1.0f).coerceIn(0.02f, 200.0f)
                val yaw = (obj["yaw"] as? Number)?.toFloat() ?: 0f
                val bw = ((obj["bw"] as? Number)?.toFloat() ?: 8f).coerceIn(0.5f, 25000f)
                val bl = ((obj["bl"] as? Number)?.toFloat() ?: 8f).coerceIn(0.5f, 25000f)
                val bh = ((obj["bh"] as? Number)?.toFloat() ?: 8f).coerceIn(0.5f, 25000f)
                val col = (obj["col"] as? Boolean) ?: (max(bw * scale, bl * scale) < 60f)
                if (x.isFinite() && z.isFinite()) {
                    customModels.add(
                        CustomGlbPlacement(
                            id = id,
                            modelId = modelId,
                            label = label,
                            x = x.coerceIn(-5000f, 5000f),
                            z = z.coerceIn(-5000f, 5000f),
                            scale = scale,
                            yawRad = yaw,
                            baseWidth = bw,
                            baseLength = bl,
                            baseHeight = bh,
                            solidCollision = col,
                            offsetY = oy,
                            suggestedOffsetY = soy
                        )
                    )
                }
            }

            val intersections = RoadNetworkGenerator.detectIntersections(roads)
            val world = CustomWorldData(
                roads = roads,
                intersections = intersections,
                buildings = buildings,
                customModels = customModels,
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
     * Cities: Skylines style snap target lookup:
     * 1. Existing road endpoints (nodes) — tightest priority for clean multi-way hubs
     * 2. Existing road centerlines (segments) — for crisp T-junctions anywhere along a road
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

            for (road in existingRoads) {
                val pts = road.points
                if (pts.size < 2) continue
                val d0 = dist(pt, pts.first())
                if (d0 < bestEpDist) {
                    bestEpDist = d0
                    bestEp = pts.first()
                    bestEpAngle = atan2(pts[1].z - pts[0].z, pts[1].x - pts[0].x)
                }
                val d1 = dist(pt, pts.last())
                if (d1 < bestEpDist) {
                    bestEpDist = d1
                    bestEp = pts.last()
                    val last = pts.lastIndex
                    bestEpAngle = atan2(pts[last].z - pts[last - 1].z, pts[last].x - pts[last - 1].x)
                }
            }
            if (bestEp != null) {
                return SnapResult(bestEp, SnapKind.NODE, bestEpAngle)
            }

            var bestSegPt: Vec2? = null
            var bestSegDist = roadSnapRadius
            var bestSegAngle: Float? = null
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
                    }
                }
            }
            if (bestSegPt != null) {
                return SnapResult(bestSegPt, SnapKind.SEGMENT, bestSegAngle)
            }
        }

        if (snapToGrid) {
            return SnapResult(
                point = Vec2(round(pt.x / 5f) * 5f, round(pt.z / 5f) * 5f),
                kind = SnapKind.GRID,
                roadAngleRad = null
            )
        }
        return SnapResult(pt, SnapKind.NONE, null)
    }

    /**
     * Cities: Skylines 45° / 90° angle snapping relative to a connected road (or world axes).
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

    /**
     * Cities: Skylines Straight Road generator with endpoint snapping.
     */
    fun generateStraightRoad(
        start: Vec2,
        end: Vec2,
        existingRoads: List<RoadPolyline> = emptyList(),
        roadWidth: Float = 8.0f,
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

    /**
     * Cities: Skylines Quadratic Bézier Curve Road generator (Start -> Control -> End)
     * producing smooth, kink-free geometry with clean endpoint tangents.
     */
    fun generateBezierCurveRoad(
        start: Vec2,
        control: Vec2,
        end: Vec2,
        existingRoads: List<RoadPolyline> = emptyList(),
        roadWidth: Float = 8.0f,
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

        // If control is nearly collinear, emit crisp 2-point straight road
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

    /**
     * Freeform stroke cleaner with straight-line detection, Chaikin smoothing, and
     * corner-angle safety resampling to prevent bowtie self-intersections.
     */
    fun smoothAndSimplifyStroke(
        rawPoints: List<Vec2>,
        existingRoads: List<RoadPolyline> = emptyList(),
        roadWidth: Float = 8.0f
    ): List<Vec2> {
        if (rawPoints.size < 2) return emptyList()

        // 1. Deduplicate overly dense raw samples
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

        // 2. Endpoint snapping onto nearby existing road endpoints or centerlines so junctions join cleanly
        val snapRadius = roadWidth * 1.25f
        val startSnapped = snapPointToRoads(filtered.first(), existingRoads, snapRadius) ?: filtered.first()
        val endSnapped = snapPointToRoads(filtered.last(), existingRoads, snapRadius) ?: filtered.last()
        filtered[0] = startSnapped
        filtered[filtered.lastIndex] = endSnapped

        // 3. Detect if user drew a straight line -> snap to crisp ruler-straight segment
        val maxDev = maxPerpendicularDeviation(filtered)
        val straightTolerance = max(1.25f, totalLen * 0.045f)
        if (maxDev <= straightTolerance) {
            return listOf(startSnapped, endSnapped)
        }

        // 4. Curved stroke: RDP simplification + 2 Chaikin smoothing passes + uniform resample
        val rdp = ramerDouglasPeucker(filtered, epsilon = 1.35f)
        val smoothed = chaikinSmooth(chaikinSmooth(rdp))
        return resamplePolyline(smoothed, stepMeters = 3.0f)
    }

    /**
     * Cities: Skylines roadside building placement & alignment:
     * Finds nearest road edge within maxDist and aligns building width parallel to road centerline.
     */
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
                    // Right normal of segment: (-fz, fx)
                    val nx = -fz
                    val nz = fx
                    val sideSign = if ((worldPt.x - proj.x) * nx + (worldPt.z - proj.z) * nz >= 0f) 1f else -1f

                    // Orient building width axis (cos yaw, -sin yaw) parallel to (fx, fz)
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

    /**
     * Hit-test nearest road within pickRadius for Upgrade & Bulldoze tools.
     */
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

    /**
     * Hit-test building footprint for Select, Drag, and Bulldoze tools.
     */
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
     * Hit-test placed GLB 3D model footprint for Select, Drag, and Bulldoze tools.
     */
    fun hitTestGlbPlacement(worldPt: Vec2, models: List<CustomGlbPlacement>, extraMargin: Float = 2.4f): CustomGlbPlacement? {
        for (i in models.indices.reversed()) {
            val m = models[i]
            val dx = worldPt.x - m.x
            val dz = worldPt.z - m.z
            val c = cos(m.yawRad)
            val s = sin(m.yawRad)
            val lx = dx * c - dz * s
            val lz = dx * s + dz * c
            if (abs(lx) <= m.effectiveWidth * 0.5f + extraMargin && abs(lz) <= m.effectiveLength * 0.5f + extraMargin) {
                return m
            }
        }
        return null
    }

    /**
     * Detects 3-way, 4-way, and multi-arm road intersections with per-arm angles & exact road widths
     * so WorldMeshBuilder can cleanly trim road segments at trimRadius and render zero-overlap junctions.
     */
    fun detectIntersections(roads: List<RoadPolyline>): List<RoadIntersection> {
        if (roads.isEmpty()) return emptyList()

        val rawCandidates = ArrayList<CandidateHit>()

        // A. Segment-Segment crossings between distinct roads (and distant self-loops)
        for (r1Idx in roads.indices) {
            val road1 = roads[r1Idx]
            val pts1 = road1.points
            if (pts1.size < 2) continue
            for (r2Idx in r1Idx until roads.size) {
                val road2 = roads[r2Idx]
                val pts2 = road2.points
                if (pts2.size < 2) continue
                val sameRoad = (r1Idx == r2Idx)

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
                                    arms = listOf(
                                        ArmSpec(angA, road1.width),
                                        ArmSpec(angA + PI.toFloat(), road1.width),
                                        ArmSpec(angB, road2.width),
                                        ArmSpec(angB + PI.toFloat(), road2.width)
                                    )
                                )
                            )
                        }
                    }
                }
            }
        }

        // B. T-Junctions & multi-arm hubs: road endpoints meeting interior or endpoints of another road
        for (rAIdx in roads.indices) {
            val roadA = roads[rAIdx]
            if (roadA.points.size < 2) continue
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

                        val arms = when {
                            nearBStart -> listOf(ArmSpec(angB, roadB.width), ArmSpec(outAngle, roadA.width))
                            nearBEnd -> listOf(ArmSpec(angB + PI.toFloat(), roadB.width), ArmSpec(outAngle, roadA.width))
                            else -> listOf(
                                ArmSpec(angB, roadB.width),
                                ArmSpec(angB + PI.toFloat(), roadB.width),
                                ArmSpec(outAngle, roadA.width)
                            )
                        }
                        rawCandidates.add(
                            CandidateHit(
                                x = bestProj.x,
                                z = bestProj.z,
                                width = wMax,
                                primaryAngle = angB,
                                arms = arms
                            )
                        )
                    }
                }
            }
        }

        // C. Cluster nearby candidates within ~1.5x road width, merge & sort arms CCW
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
            val clusterDist = c.width * 1.55f
            val combinedArms = ArrayList<ArmSpec>(c.arms)

            for (j in i + 1 until rawCandidates.size) {
                if (used[j]) continue
                val o = rawCandidates[j]
                val dx = o.x - c.x
                val dz = o.z - c.z
                if (dx * dx + dz * dz <= clusterDist * clusterDist) {
                    used[j] = true
                    sumX += o.x
                    sumZ += o.z
                    count++
                    if (o.width > maxW) maxW = o.width
                    combinedArms.addAll(o.arms)
                }
            }

            val dedupedArms = deduplicateArms(combinedArms, minGapRad = 0.45f)
            // Emit junction plaza whenever 3+ road arms meet OR 2 roads of different widths join
            val hasMixedWidths = dedupedArms.size == 2 && abs(dedupedArms[0].width - dedupedArms[1].width) > 1.2f
            if (dedupedArms.size >= 3 || hasMixedWidths) {
                val sorted = dedupedArms.sortedBy { it.angleRad }
                val halfSize = maxW * 0.68f
                val trimRadius = maxW * 0.78f
                val type = if (sorted.size >= 4) IntersectionType.FOUR_WAY else IntersectionType.THREE_WAY
                merged.add(
                    RoadIntersection(
                        x = sumX / count,
                        z = sumZ / count,
                        halfSize = halfSize,
                        type = type,
                        primaryAngleRad = c.primaryAngle,
                        armAnglesRad = sorted.map { it.angleRad },
                        armWidths = sorted.map { it.width },
                        trimRadius = trimRadius
                    )
                )
            }
        }
        return merged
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
                out.add(ArmSpec(a, raw.width))
            } else if (raw.width > out[matchedIdx].width) {
                out[matchedIdx] = ArmSpec(out[matchedIdx].angleRad, raw.width)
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
        val width: Float
    )

    private data class CandidateHit(
        val x: Float,
        val z: Float,
        val width: Float,
        val primaryAngle: Float,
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
