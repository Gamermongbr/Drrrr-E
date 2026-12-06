package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import com.example.ui.theme.AppIcons
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.physics.BuilderTool
import com.example.physics.BuildingCategory
import com.example.physics.BuildingPalette
import com.example.physics.BuildingPreset
import com.example.physics.CustomBuilding
import com.example.physics.RoadDrawMode
import com.example.physics.RoadNetworkGenerator
import com.example.physics.RoadType
import com.example.physics.SnapKind
import com.example.physics.SnapResult
import com.example.physics.TerrainBrushMode
import com.example.physics.TestBuildingPresets
import com.example.physics.Vec2
import com.example.render.BuilderPreviewData
import com.example.ui.theme.ApexCyan
import com.example.ui.theme.ApexOrange
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BrakeCrimson
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TelemetrySurfaceGlass
import com.example.ui.theme.ThrottleEmerald
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun WorldBuilderOverlay(
    state: RacingUiState,
    onSelectTool: (BuilderTool) -> Unit,
    onSelectRoadDrawMode: (RoadDrawMode) -> Unit,
    onSelectRoadType: (RoadType) -> Unit,
    onToggleBridgeDrawMode: () -> Unit,
    onSelectTerrainBrushMode: (TerrainBrushMode) -> Unit,
    onSetTerrainBrushRadius: (Float) -> Unit,
    onSetTerrainBrushStrength: (Float) -> Unit,
    onBeginTerrainStroke: () -> Unit,
    onSculptTerrainAt: (Float, Float, Float) -> Unit,
    onApplyTerrainMountain: () -> Unit,
    onApplyTerrainHills: () -> Unit,
    onResetTerrainFlat: () -> Unit,
    onToggleSnapRoads: () -> Unit,
    onToggleSnapAngle: () -> Unit,
    onToggleSnapToGrid: () -> Unit,
    onToggleSnapBuildingToRoad: () -> Unit,
    onCycleStepSize: () -> Unit,
    onScreenToGround: (Float, Float, Float, Float) -> Vec2,
    onBuilderPreviewChanged: (BuilderPreviewData) -> Unit,
    onCommitRoadPoints: (List<Vec2>, RoadType, Boolean, Boolean) -> Unit,
    onUpgradeRoadAt: (Float, Float) -> Unit,
    onBulldozeAt: (Float, Float) -> Unit,
    onTapBuildingMap: (Float, Float) -> Unit,
    onPlaceBuildingAtCenter: () -> Unit,
    onDuplicateSelectedBuilding: () -> Unit,
    onMoveSelectedBuildingTo: (Float, Float) -> Unit,
    onStepSelectedBuildingRelative: (Float, Float) -> Unit,
    onApplyBuildingPreset: (BuildingPreset) -> Unit,
    onUpdateBuildingCustomizer: ((CustomBuilding) -> CustomBuilding) -> Unit,
    onDeleteSelectedBuilding: () -> Unit,
    onSetCarSpawnAt: (Float, Float) -> Unit,
    onUpdateCarSpawnYaw: (Float) -> Unit,
    onResetCarSpawn: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClearAll: () -> Unit,
    onOpenFiles: () -> Unit,
    onDriveHere: () -> Unit,
    onBackToTestTrack: () -> Unit,
    onBuilderOrbitDrag: (Float, Float) -> Unit,
    onBuilderPanDrag: (Float, Float) -> Unit,
    onBuilderZoom: (Float) -> Unit,
    onStep3dView: (Float, Float) -> Unit,
    onResetBuilderView: () -> Unit
) {
    BackHandler(onBack = onDriveHere)

    var pan3dMode by remember { mutableStateOf(false) }
    var stepTargetBuilding by remember { mutableStateOf(false) }
    var lastPanTapMs by remember { mutableLongStateOf(0L) }

    // Cities: Skylines curve multi-step state (0=idle, 1=start locked, 2=control locked)
    var curveStage by remember { mutableIntStateOf(0) }
    var curveStart by remember { mutableStateOf<Vec2?>(null) }
    var curveStartRefAngle by remember { mutableStateOf<Float?>(null) }
    var curveControl by remember { mutableStateOf<Vec2?>(null) }

    // Draft road liner staging & magnetic section branching
    var stagedRoadPoints by remember { mutableStateOf<List<Vec2>>(emptyList()) }
    var magneticAnchor by remember { mutableStateOf<SnapResult?>(null) }

    // Live measurement badge text while drawing/snapping
    var liveMeasureBadge by remember { mutableStateOf<String?>(null) }
    val liveFreeformStroke = remember { mutableStateListOf<Vec2>() }

    val latestState by rememberUpdatedState(state)
    val latestStagedPoints by rememberUpdatedState(stagedRoadPoints)
    val latestMagneticAnchor by rememberUpdatedState(magneticAnchor)

    fun resetActiveRoadDraft() {
        curveStage = 0
        curveStart = null
        curveStartRefAngle = null
        curveControl = null
        stagedRoadPoints = emptyList()
        magneticAnchor = null
        liveFreeformStroke.clear()
        liveMeasureBadge = null
        onBuilderPreviewChanged(BuilderPreviewData())
    }

    LaunchedEffect(state.builderTool, state.roadDrawMode) {
        resetActiveRoadDraft()
    }

    LaunchedEffect(
        stagedRoadPoints,
        state.roadType,
        state.isBridgeDrawMode,
        magneticAnchor,
        state.builderTool,
        state.terrainBrushMode,
        state.terrainBrushRadius,
        state.telemetry.camFocusX,
        state.telemetry.camFocusZ
    ) {
        if (state.builderTool == BuilderTool.SCULPT_TERRAIN) {
            onBuilderPreviewChanged(
                BuilderPreviewData(
                    terrainBrushCenter = Vec2(state.telemetry.camFocusX, state.telemetry.camFocusZ),
                    terrainBrushRadius = state.terrainBrushRadius,
                    terrainBrushMode = state.terrainBrushMode
                )
            )
        } else if (state.builderTool == BuilderTool.DRAW_ROAD &&
            liveFreeformStroke.isEmpty() &&
            curveStage == 0
        ) {
            if (stagedRoadPoints.isNotEmpty() || magneticAnchor != null) {
                onBuilderPreviewChanged(
                    BuilderPreviewData(
                        strokePoints = stagedRoadPoints,
                        strokeWidth = state.roadType.widthMeters,
                        isBridgeDraft = state.isBridgeDrawMode,
                        magneticAnchor = magneticAnchor?.point
                    )
                )
            } else {
                onBuilderPreviewChanged(BuilderPreviewData())
            }
        }
    }

    val selectedBuilding = state.customWorld.buildings.firstOrNull { it.id == state.selectedBuildingId }
    val activeBuildingSpec = selectedBuilding ?: state.buildingTemplate

    fun stepRelative(forwardMeters: Float, rightMeters: Float) {
        if (stepTargetBuilding && selectedBuilding != null) {
            onStepSelectedBuildingRelative(forwardMeters, rightMeters)
        } else {
            onStep3dView(forwardMeters, rightMeters)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // FULLSCREEN DIRECT 3D CANVAS SURFACE
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("world_builder_3d_surface")
                .pointerInput(
                    state.builderTool,
                    state.roadDrawMode,
                    pan3dMode
                ) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        down.consume()

                        val curState = latestState
                        val startRaw = onScreenToGround(down.position.x, down.position.y, w, h)
                        val snapCfg = curState.snapConfig
                        val existingRoads = curState.customWorld.roads
                        val roadWidth = curState.roadType.widthMeters
                        val lockedMag = latestMagneticAnchor

                        val downSnap = RoadNetworkGenerator.findSnapTarget(
                            pt = startRaw,
                            existingRoads = existingRoads,
                            snapToRoads = snapCfg.snapToRoads && !curState.isBridgeDrawMode,
                            snapToGrid = snapCfg.snapToGrid,
                            roadSnapRadius = roadWidth * 1.18f
                        )

                        val currentSelected = curState.customWorld.buildings.firstOrNull {
                            it.id == curState.selectedBuildingId
                        }
                        val draggingSelectedBuilding = curState.builderTool == BuilderTool.PLACE_BUILDING &&
                            currentSelected != null &&
                            isPointInBuilding(currentSelected, startRaw.x, startRaw.z)

                        var multiTouchActive = false
                        var prevCentroid: Offset? = null
                        var prevSpread = 0f
                        var prevSinglePos = down.position
                        var movedPx = 0f

                        // Per-gesture active road draft state
                        var straightStart: Vec2? = null
                        var straightRefAngle: Float? = null
                        var straightEnd: Vec2? = null

                        // Per-gesture active terrain sculpt state
                        var terrainStrokeStarted = false
                        var terrainFlattenTargetY = curState.customWorld.terrain.sampleHeight(startRaw.x, startRaw.z)
                        var lastSculptPt: Vec2? = null

                        if (curState.builderTool == BuilderTool.DRAW_ROAD) {
                            when (curState.roadDrawMode) {
                                RoadDrawMode.STRAIGHT -> {
                                    val anchorPt = lockedMag?.point ?: downSnap.point
                                    val anchorAng = lockedMag?.roadAngleRad ?: downSnap.roadAngleRad
                                    straightStart = anchorPt
                                    straightRefAngle = anchorAng
                                    straightEnd = anchorPt
                                    liveMeasureBadge = if (lockedMag != null) {
                                        "BRANCHING FROM MAGNET"
                                    } else {
                                        snapBadgeLabel(downSnap.kind)
                                    }
                                }
                                RoadDrawMode.CURVE -> {
                                    if (curveStage == 0) {
                                        val anchorPt = lockedMag?.point ?: downSnap.point
                                        val anchorAng = lockedMag?.roadAngleRad ?: downSnap.roadAngleRad
                                        curveStart = anchorPt
                                        curveStartRefAngle = anchorAng
                                        curveControl = anchorPt
                                        onBuilderPreviewChanged(
                                            BuilderPreviewData(
                                                strokePoints = latestStagedPoints,
                                                strokeWidth = roadWidth,
                                                isBridgeDraft = curState.isBridgeDrawMode,
                                                snapPoint = anchorPt,
                                                snapKind = lockedMag?.kind ?: downSnap.kind,
                                                magneticAnchor = lockedMag?.point,
                                                curveStart = anchorPt,
                                                curveControl = anchorPt
                                            )
                                        )
                                        liveMeasureBadge = if (lockedMag != null) {
                                            "MAGNET CURVE START • DRAG/TAP BEND"
                                        } else {
                                            "CURVE START • ${snapBadgeLabel(downSnap.kind) ?: "DRAG/TAP BEND"}"
                                        }
                                    } else if (curveStage == 1) {
                                        val s = curveStart ?: (lockedMag?.point ?: downSnap.point)
                                        val ctrl = if (snapCfg.snapAngle) {
                                            RoadNetworkGenerator.applyAngleSnap(s, downSnap.point, curveStartRefAngle)
                                        } else downSnap.point
                                        curveControl = ctrl
                                        onBuilderPreviewChanged(
                                            BuilderPreviewData(
                                                strokeWidth = roadWidth,
                                                isBridgeDraft = curState.isBridgeDrawMode,
                                                snapPoint = ctrl,
                                                snapKind = downSnap.kind,
                                                magneticAnchor = lockedMag?.point,
                                                curveStart = s,
                                                curveControl = ctrl
                                            )
                                        )
                                        liveMeasureBadge = formatMeasureBadge(s, ctrl, SnapKind.NONE, prefix = "BEND")
                                    } else {
                                        val s = curveStart ?: downSnap.point
                                        val ctrl = curveControl ?: s
                                        val endPt = downSnap.point
                                        val previewPts = RoadNetworkGenerator.generateBezierCurveRoad(
                                            start = s,
                                            control = ctrl,
                                            end = endPt,
                                            existingRoads = existingRoads,
                                            roadWidth = roadWidth,
                                            snapToRoads = snapCfg.snapToRoads && !curState.isBridgeDrawMode,
                                            snapToGrid = snapCfg.snapToGrid
                                        )
                                        onBuilderPreviewChanged(
                                            BuilderPreviewData(
                                                strokePoints = previewPts,
                                                strokeWidth = roadWidth,
                                                isBridgeDraft = curState.isBridgeDrawMode,
                                                snapPoint = downSnap.point,
                                                snapKind = downSnap.kind,
                                                magneticAnchor = lockedMag?.point,
                                                curveStart = s,
                                                curveControl = ctrl
                                            )
                                        )
                                        liveMeasureBadge = formatPolylineBadge(previewPts, downSnap.kind)
                                    }
                                }
                                RoadDrawMode.FREEFORM -> {
                                    val anchorPt = lockedMag?.point ?: downSnap.point
                                    liveFreeformStroke.clear()
                                    liveFreeformStroke.add(anchorPt)
                                }
                            }
                        } else if (curState.builderTool == BuilderTool.SCULPT_TERRAIN) {
                            onBuilderPreviewChanged(
                                BuilderPreviewData(
                                    terrainBrushCenter = startRaw,
                                    terrainBrushRadius = curState.terrainBrushRadius,
                                    terrainBrushMode = curState.terrainBrushMode
                                )
                            )
                            liveMeasureBadge = "${curState.terrainBrushMode.label.uppercase()} • ALT ${terrainFlattenTargetY.roundToInt()}m"
                        } else if (curState.builderTool == BuilderTool.UPGRADE_ROAD) {
                            val hi = RoadNetworkGenerator.hitTestRoad(startRaw, existingRoads)
                            onBuilderPreviewChanged(BuilderPreviewData(highlightedRoad = hi, highlightIsDelete = false))
                        } else if (curState.builderTool == BuilderTool.BULLDOZE) {
                            val bHi = RoadNetworkGenerator.hitTestBuilding(startRaw, curState.customWorld.buildings)
                            val rHi = if (bHi == null) RoadNetworkGenerator.hitTestRoad(startRaw, existingRoads) else null
                            onBuilderPreviewChanged(BuilderPreviewData(highlightedRoad = rHi, highlightIsDelete = true))
                        }

                        while (true) {
                            val ev = awaitPointerEvent()
                            val pressed = ev.changes.filter { it.pressed }
                            if (pressed.isEmpty() || (ev.type == PointerEventType.Release && pressed.isEmpty())) {
                                break
                            }

                            if (pressed.size >= 2) {
                                if (!multiTouchActive) {
                                    multiTouchActive = true
                                    liveFreeformStroke.clear()
                                    if (curState.builderTool != BuilderTool.DRAW_ROAD || (curState.roadDrawMode == RoadDrawMode.CURVE && curveStage == 0)) {
                                        onBuilderPreviewChanged(
                                            BuilderPreviewData(
                                                strokePoints = latestStagedPoints,
                                                strokeWidth = latestState.roadType.widthMeters,
                                                magneticAnchor = latestMagneticAnchor?.point
                                            )
                                        )
                                        liveMeasureBadge = null
                                    }
                                    val c = Offset(
                                        (pressed[0].position.x + pressed[1].position.x) * 0.5f,
                                        (pressed[0].position.y + pressed[1].position.y) * 0.5f
                                    )
                                    prevCentroid = c
                                    prevSpread = hypot2(
                                        pressed[1].position.x - pressed[0].position.x,
                                        pressed[1].position.y - pressed[0].position.y
                                    ).coerceAtLeast(10f)
                                } else {
                                    val c = Offset(
                                        (pressed[0].position.x + pressed[1].position.x) * 0.5f,
                                        (pressed[0].position.y + pressed[1].position.y) * 0.5f
                                    )
                                    val spread = hypot2(
                                        pressed[1].position.x - pressed[0].position.x,
                                        pressed[1].position.y - pressed[0].position.y
                                    ).coerceAtLeast(10f)
                                    val pc = prevCentroid ?: c
                                    val panDx = c.x - pc.x
                                    val panDy = c.y - pc.y
                                    if (panDx != 0f || panDy != 0f) {
                                        onBuilderPanDrag(panDx, panDy)
                                    }
                                    val zoomScale = (spread / prevSpread).coerceIn(0.75f, 1.35f)
                                    if (zoomScale < 0.995f || zoomScale > 1.005f) {
                                        onBuilderZoom(zoomScale)
                                    }
                                    prevCentroid = c
                                    prevSpread = spread
                                }
                                pressed.forEach { it.consume() }
                                continue
                            }

                            if (multiTouchActive) {
                                pressed.forEach { it.consume() }
                                continue
                            }

                            val ch = pressed.first()
                            val dx = ch.position.x - prevSinglePos.x
                            val dy = ch.position.y - prevSinglePos.y
                            movedPx += hypot2(dx, dy)
                            val wp = onScreenToGround(ch.position.x, ch.position.y, w, h)
                            val moveRoadW = latestState.roadType.widthMeters

                            when (curState.builderTool) {
                                BuilderTool.DRAW_ROAD -> {
                                    when (curState.roadDrawMode) {
                                        RoadDrawMode.STRAIGHT -> {
                                            if (movedPx >= 10f) {
                                                val s = straightStart ?: startRaw
                                                val angled = if (snapCfg.snapAngle) {
                                                    RoadNetworkGenerator.applyAngleSnap(s, wp, straightRefAngle)
                                                } else wp
                                                val endSnap = RoadNetworkGenerator.findSnapTarget(
                                                    pt = angled,
                                                    existingRoads = existingRoads,
                                                    snapToRoads = snapCfg.snapToRoads && !curState.isBridgeDrawMode,
                                                    snapToGrid = snapCfg.snapToGrid,
                                                    roadSnapRadius = moveRoadW * 1.18f
                                                )
                                                straightEnd = endSnap.point
                                                onBuilderPreviewChanged(
                                                    BuilderPreviewData(
                                                        strokePoints = listOf(s, endSnap.point),
                                                        strokeWidth = moveRoadW,
                                                        isBridgeDraft = curState.isBridgeDrawMode,
                                                        snapPoint = endSnap.point,
                                                        snapKind = endSnap.kind,
                                                        magneticAnchor = lockedMag?.point
                                                    )
                                                )
                                                liveMeasureBadge = formatMeasureBadge(s, endSnap.point, endSnap.kind)
                                            }
                                        }
                                        RoadDrawMode.CURVE -> {
                                            if (curveStage == 0) {
                                                val s = curveStart ?: downSnap.point
                                                val angled = if (snapCfg.snapAngle) {
                                                    RoadNetworkGenerator.applyAngleSnap(s, wp, curveStartRefAngle)
                                                } else wp
                                                val snapC = RoadNetworkGenerator.findSnapTarget(
                                                    pt = angled,
                                                    existingRoads = existingRoads,
                                                    snapToRoads = false,
                                                    snapToGrid = snapCfg.snapToGrid
                                                )
                                                curveControl = snapC.point
                                                onBuilderPreviewChanged(
                                                    BuilderPreviewData(
                                                        strokeWidth = moveRoadW,
                                                        isBridgeDraft = curState.isBridgeDrawMode,
                                                        snapPoint = snapC.point,
                                                        snapKind = snapC.kind,
                                                        magneticAnchor = lockedMag?.point,
                                                        curveStart = s,
                                                        curveControl = snapC.point
                                                    )
                                                )
                                                liveMeasureBadge = formatMeasureBadge(s, snapC.point, SnapKind.NONE, prefix = "BEND")
                                            } else if (curveStage == 1) {
                                                val s = curveStart ?: downSnap.point
                                                val angled = if (snapCfg.snapAngle) {
                                                    RoadNetworkGenerator.applyAngleSnap(s, wp, curveStartRefAngle)
                                                } else wp
                                                val snapC = RoadNetworkGenerator.findSnapTarget(
                                                    pt = angled,
                                                    existingRoads = existingRoads,
                                                    snapToRoads = false,
                                                    snapToGrid = snapCfg.snapToGrid
                                                )
                                                curveControl = snapC.point
                                                onBuilderPreviewChanged(
                                                    BuilderPreviewData(
                                                        strokeWidth = moveRoadW,
                                                        isBridgeDraft = curState.isBridgeDrawMode,
                                                        snapPoint = snapC.point,
                                                        snapKind = snapC.kind,
                                                        magneticAnchor = lockedMag?.point,
                                                        curveStart = s,
                                                        curveControl = snapC.point
                                                    )
                                                )
                                                liveMeasureBadge = formatMeasureBadge(s, snapC.point, SnapKind.NONE, prefix = "BEND")
                                            } else {
                                                val s = curveStart ?: downSnap.point
                                                val ctrl = curveControl ?: s
                                                val endSnap = RoadNetworkGenerator.findSnapTarget(
                                                    pt = wp,
                                                    existingRoads = existingRoads,
                                                    snapToRoads = snapCfg.snapToRoads && !curState.isBridgeDrawMode,
                                                    snapToGrid = snapCfg.snapToGrid,
                                                    roadSnapRadius = moveRoadW * 1.18f
                                                )
                                                val previewPts = RoadNetworkGenerator.generateBezierCurveRoad(
                                                    start = s,
                                                    control = ctrl,
                                                    end = endSnap.point,
                                                    existingRoads = existingRoads,
                                                    roadWidth = moveRoadW,
                                                    snapToRoads = snapCfg.snapToRoads && !curState.isBridgeDrawMode,
                                                    snapToGrid = snapCfg.snapToGrid
                                                )
                                                onBuilderPreviewChanged(
                                                    BuilderPreviewData(
                                                        strokePoints = previewPts,
                                                        strokeWidth = moveRoadW,
                                                        isBridgeDraft = curState.isBridgeDrawMode,
                                                        snapPoint = endSnap.point,
                                                        snapKind = endSnap.kind,
                                                        magneticAnchor = lockedMag?.point,
                                                        curveStart = s,
                                                        curveControl = ctrl
                                                    )
                                                )
                                                liveMeasureBadge = formatPolylineBadge(previewPts, endSnap.kind)
                                            }
                                        }
                                        RoadDrawMode.FREEFORM -> {
                                            if (movedPx >= 10f) {
                                                val last = liveFreeformStroke.lastOrNull()
                                                if (last == null || hypot2(wp.x - last.x, wp.z - last.z) >= 1.2f) {
                                                    val endSnap = RoadNetworkGenerator.findSnapTarget(
                                                        pt = wp,
                                                        existingRoads = existingRoads,
                                                        snapToRoads = snapCfg.snapToRoads && !curState.isBridgeDrawMode,
                                                        snapToGrid = snapCfg.snapToGrid,
                                                        roadSnapRadius = moveRoadW * 1.15f
                                                    )
                                                    liveFreeformStroke.add(wp)
                                                    onBuilderPreviewChanged(
                                                        BuilderPreviewData(
                                                            strokePoints = liveFreeformStroke.toList(),
                                                            strokeWidth = moveRoadW,
                                                            isBridgeDraft = curState.isBridgeDrawMode,
                                                            snapPoint = endSnap.point,
                                                            snapKind = endSnap.kind,
                                                            magneticAnchor = lockedMag?.point
                                                        )
                                                    )
                                                    liveMeasureBadge = formatPolylineBadge(liveFreeformStroke, endSnap.kind)
                                                }
                                            }
                                        }
                                    }
                                }
                                BuilderTool.SCULPT_TERRAIN -> {
                                    if (movedPx >= 4f) {
                                        if (!terrainStrokeStarted) {
                                            onBeginTerrainStroke()
                                            terrainStrokeStarted = true
                                            onSculptTerrainAt(startRaw.x, startRaw.z, terrainFlattenTargetY)
                                            lastSculptPt = startRaw
                                        }
                                        val prevPt = lastSculptPt
                                        if (prevPt == null || hypot2(wp.x - prevPt.x, wp.z - prevPt.z) >= 4.5f) {
                                            onSculptTerrainAt(wp.x, wp.z, terrainFlattenTargetY)
                                            lastSculptPt = wp
                                        }
                                        val sNow = latestState
                                        onBuilderPreviewChanged(
                                            BuilderPreviewData(
                                                terrainBrushCenter = wp,
                                                terrainBrushRadius = sNow.terrainBrushRadius,
                                                terrainBrushMode = sNow.terrainBrushMode
                                            )
                                        )
                                        val altNow = sNow.customWorld.terrain.sampleHeight(wp.x, wp.z)
                                        liveMeasureBadge = "${sNow.terrainBrushMode.label.uppercase()} • ALT ${altNow.roundToInt()}m"
                                    }
                                }
                                BuilderTool.PLACE_BUILDING -> {
                                    if (draggingSelectedBuilding && movedPx > 8f) {
                                        onMoveSelectedBuildingTo(wp.x, wp.z)
                                    }
                                }
                                BuilderTool.SET_SPAWN -> {
                                    // Single tap sets car spawn point
                                }
                                BuilderTool.UPGRADE_ROAD -> {
                                    val hi = RoadNetworkGenerator.hitTestRoad(wp, existingRoads)
                                    onBuilderPreviewChanged(BuilderPreviewData(highlightedRoad = hi, highlightIsDelete = false))
                                }
                                BuilderTool.BULLDOZE -> {
                                    val bHi = RoadNetworkGenerator.hitTestBuilding(wp, latestState.customWorld.buildings)
                                    val rHi = if (bHi == null) RoadNetworkGenerator.hitTestRoad(wp, existingRoads) else null
                                    onBuilderPreviewChanged(BuilderPreviewData(highlightedRoad = rHi, highlightIsDelete = true))
                                }
                                BuilderTool.PAN_MAP -> {
                                    if (dx != 0f || dy != 0f) {
                                        if (pan3dMode) {
                                            onBuilderPanDrag(dx, dy)
                                        } else {
                                            onBuilderOrbitDrag(dx, dy)
                                        }
                                    }
                                }
                            }

                            prevSinglePos = ch.position
                            ch.consume()
                        }

                        val activeRoadW = latestState.roadType.widthMeters
                        if (!multiTouchActive) {
                            val endRaw = onScreenToGround(prevSinglePos.x, prevSinglePos.y, w, h)
                            when (curState.builderTool) {
                                BuilderTool.DRAW_ROAD -> {
                                    when (curState.roadDrawMode) {
                                        RoadDrawMode.STRAIGHT -> {
                                            if (movedPx < 24f) {
                                                val hitMagnet = RoadNetworkGenerator.findMagneticSectionAnchor(endRaw, existingRoads)
                                                if (hitMagnet != null) {
                                                    magneticAnchor = hitMagnet
                                                    liveMeasureBadge = "MAGNET LOCKED • DRAG TO BRANCH"
                                                    onBuilderPreviewChanged(
                                                        BuilderPreviewData(
                                                            strokePoints = latestStagedPoints,
                                                            strokeWidth = activeRoadW,
                                                            snapPoint = hitMagnet.point,
                                                            snapKind = hitMagnet.kind,
                                                            magneticAnchor = hitMagnet.point
                                                        )
                                                    )
                                                } else if (latestStagedPoints.isEmpty()) {
                                                    magneticAnchor = null
                                                    liveMeasureBadge = null
                                                    onBuilderPreviewChanged(BuilderPreviewData())
                                                }
                                            } else {
                                                val s = straightStart
                                                val e = straightEnd
                                                if (s != null && e != null && hypot2(e.x - s.x, e.z - s.z) >= 3.0f) {
                                                    val draft = listOf(s, e)
                                                    stagedRoadPoints = draft
                                                    liveMeasureBadge = "${formatMeasureBadge(s, e, SnapKind.NONE)} • TAP GENERATE"
                                                    onBuilderPreviewChanged(
                                                        BuilderPreviewData(
                                                            strokePoints = draft,
                                                            strokeWidth = activeRoadW,
                                                            isBridgeDraft = latestState.isBridgeDrawMode,
                                                            snapPoint = e,
                                                            magneticAnchor = lockedMag?.point
                                                        )
                                                    )
                                                } else {
                                                    liveMeasureBadge = if (lockedMag != null) "BRANCH TOO SHORT • DRAG AGAIN" else null
                                                }
                                            }
                                        }
                                        RoadDrawMode.CURVE -> {
                                            if (curveStage == 0) {
                                                if (movedPx < 24f) {
                                                    val hitMagnet = RoadNetworkGenerator.findMagneticSectionAnchor(endRaw, existingRoads)
                                                    if (hitMagnet != null && lockedMag == null) {
                                                        magneticAnchor = hitMagnet
                                                        curveStart = hitMagnet.point
                                                        curveStartRefAngle = hitMagnet.roadAngleRad
                                                        curveControl = hitMagnet.point
                                                        liveMeasureBadge = "MAGNET LOCKED • DRAG/TAP BEND"
                                                        onBuilderPreviewChanged(
                                                            BuilderPreviewData(
                                                                strokePoints = latestStagedPoints,
                                                                strokeWidth = activeRoadW,
                                                                isBridgeDraft = latestState.isBridgeDrawMode,
                                                                snapPoint = hitMagnet.point,
                                                                snapKind = hitMagnet.kind,
                                                                magneticAnchor = hitMagnet.point
                                                            )
                                                        )
                                                    } else {
                                                        curveStage = 1
                                                        liveMeasureBadge = "STEP 2/3: DRAG OR TAP CURVE BEND"
                                                    }
                                                } else {
                                                    val s = curveStart ?: downSnap.point
                                                    val ctrl = curveControl ?: s
                                                    if (hypot2(ctrl.x - s.x, ctrl.z - s.z) >= 3.5f) {
                                                        curveStage = 2
                                                        liveMeasureBadge = "STEP 3/3: DRAG OR TAP CURVE END"
                                                    } else {
                                                        curveStage = 1
                                                        liveMeasureBadge = "STEP 2/3: DRAG OR TAP CURVE BEND"
                                                    }
                                                }
                                            } else if (curveStage == 1) {
                                                curveStage = 2
                                                liveMeasureBadge = "STEP 3/3: DRAG OR TAP CURVE END"
                                            } else {
                                                val s = curveStart
                                                val ctrl = curveControl ?: s
                                                val finalEndSnap = RoadNetworkGenerator.findSnapTarget(
                                                    pt = endRaw,
                                                    existingRoads = existingRoads,
                                                    snapToRoads = snapCfg.snapToRoads && !latestState.isBridgeDrawMode,
                                                    snapToGrid = snapCfg.snapToGrid,
                                                    roadSnapRadius = activeRoadW * 1.18f
                                                )
                                                if (s != null && ctrl != null && hypot2(finalEndSnap.point.x - s.x, finalEndSnap.point.z - s.z) >= 3.5f) {
                                                    val pts = RoadNetworkGenerator.generateBezierCurveRoad(
                                                        start = s,
                                                        control = ctrl,
                                                        end = finalEndSnap.point,
                                                        existingRoads = existingRoads,
                                                        roadWidth = activeRoadW,
                                                        snapToRoads = snapCfg.snapToRoads && !latestState.isBridgeDrawMode,
                                                        snapToGrid = snapCfg.snapToGrid
                                                    )
                                                    if (pts.size >= 2) {
                                                        stagedRoadPoints = pts
                                                        curveStage = 0
                                                        curveStart = null
                                                        curveStartRefAngle = null
                                                        curveControl = null
                                                        liveMeasureBadge = "${formatPolylineBadge(pts, finalEndSnap.kind)} • TAP GENERATE"
                                                        onBuilderPreviewChanged(
                                                            BuilderPreviewData(
                                                                strokePoints = pts,
                                                                strokeWidth = activeRoadW,
                                                                isBridgeDraft = latestState.isBridgeDrawMode,
                                                                snapPoint = finalEndSnap.point,
                                                                snapKind = finalEndSnap.kind,
                                                                magneticAnchor = lockedMag?.point
                                                            )
                                                        )
                                                    } else {
                                                        resetActiveRoadDraft()
                                                    }
                                                } else {
                                                    resetActiveRoadDraft()
                                                }
                                            }
                                        }
                                        RoadDrawMode.FREEFORM -> {
                                            val rawStroke = liveFreeformStroke.toList()
                                            liveFreeformStroke.clear()
                                            if (movedPx < 24f) {
                                                val hitMagnet = RoadNetworkGenerator.findMagneticSectionAnchor(endRaw, existingRoads)
                                                if (hitMagnet != null) {
                                                    magneticAnchor = hitMagnet
                                                    liveMeasureBadge = "MAGNET LOCKED • DRAW TO BRANCH"
                                                    onBuilderPreviewChanged(
                                                        BuilderPreviewData(
                                                            strokePoints = latestStagedPoints,
                                                            strokeWidth = activeRoadW,
                                                            isBridgeDraft = latestState.isBridgeDrawMode,
                                                            snapPoint = hitMagnet.point,
                                                            snapKind = hitMagnet.kind,
                                                            magneticAnchor = hitMagnet.point
                                                        )
                                                    )
                                                } else if (latestStagedPoints.isEmpty()) {
                                                    magneticAnchor = null
                                                    liveMeasureBadge = null
                                                    onBuilderPreviewChanged(BuilderPreviewData())
                                                }
                                            } else if (rawStroke.size >= 2) {
                                                val smoothed = RoadNetworkGenerator.smoothAndSimplifyStroke(
                                                    rawPoints = rawStroke,
                                                    existingRoads = if (latestState.isBridgeDrawMode) emptyList() else existingRoads,
                                                    roadWidth = activeRoadW
                                                )
                                                val draft = if (smoothed.size >= 2 && lockedMag != null) {
                                                    listOf(lockedMag.point) + smoothed.drop(1)
                                                } else smoothed
                                                if (draft.size >= 2) {
                                                    stagedRoadPoints = draft
                                                    liveMeasureBadge = "${formatPolylineBadge(draft, SnapKind.NONE)} • TAP GENERATE"
                                                    onBuilderPreviewChanged(
                                                        BuilderPreviewData(
                                                            strokePoints = draft,
                                                            strokeWidth = activeRoadW,
                                                            isBridgeDraft = latestState.isBridgeDrawMode,
                                                            snapPoint = draft.last(),
                                                            magneticAnchor = lockedMag?.point
                                                        )
                                                    )
                                                } else {
                                                    liveMeasureBadge = null
                                                }
                                            }
                                        }
                                    }
                                }
                                BuilderTool.SCULPT_TERRAIN -> {
                                    if (!terrainStrokeStarted && movedPx < 24f) {
                                        onBeginTerrainStroke()
                                        onSculptTerrainAt(endRaw.x, endRaw.z, terrainFlattenTargetY)
                                    }
                                    liveMeasureBadge = null
                                    val sNow = latestState
                                    onBuilderPreviewChanged(
                                        BuilderPreviewData(
                                            terrainBrushCenter = Vec2(sNow.telemetry.camFocusX, sNow.telemetry.camFocusZ),
                                            terrainBrushRadius = sNow.terrainBrushRadius,
                                            terrainBrushMode = sNow.terrainBrushMode
                                        )
                                    )
                                }
                                BuilderTool.PLACE_BUILDING -> {
                                    if (!draggingSelectedBuilding && movedPx < 28f) {
                                        onTapBuildingMap(endRaw.x, endRaw.z)
                                    }
                                }
                                BuilderTool.SET_SPAWN -> {
                                    if (movedPx < 32f) {
                                        onSetCarSpawnAt(endRaw.x, endRaw.z)
                                    }
                                }
                                BuilderTool.UPGRADE_ROAD -> {
                                    onBuilderPreviewChanged(BuilderPreviewData())
                                    if (movedPx < 32f) {
                                        onUpgradeRoadAt(endRaw.x, endRaw.z)
                                    }
                                }
                                BuilderTool.BULLDOZE -> {
                                    onBuilderPreviewChanged(BuilderPreviewData())
                                    if (movedPx < 32f) {
                                        onBulldozeAt(endRaw.x, endRaw.z)
                                    }
                                }
                                BuilderTool.PAN_MAP -> {
                                    if (movedPx < 18f) {
                                        val now = System.currentTimeMillis()
                                        if (now - lastPanTapMs < 300L) {
                                            onResetBuilderView()
                                            lastPanTapMs = 0L
                                        } else {
                                            lastPanTapMs = now
                                        }
                                    }
                                }
                            }
                        } else {
                            liveFreeformStroke.clear()
                            if (curState.builderTool == BuilderTool.SCULPT_TERRAIN) {
                                val sNow = latestState
                                onBuilderPreviewChanged(
                                    BuilderPreviewData(
                                        terrainBrushCenter = Vec2(sNow.telemetry.camFocusX, sNow.telemetry.camFocusZ),
                                        terrainBrushRadius = sNow.terrainBrushRadius,
                                        terrainBrushMode = sNow.terrainBrushMode
                                    )
                                )
                            } else if (curState.builderTool != BuilderTool.DRAW_ROAD || (curState.roadDrawMode == RoadDrawMode.CURVE && curveStage == 0)) {
                                onBuilderPreviewChanged(
                                    BuilderPreviewData(
                                        strokePoints = latestStagedPoints,
                                        strokeWidth = activeRoadW,
                                        isBridgeDraft = latestState.isBridgeDrawMode,
                                        magneticAnchor = latestMagneticAnchor?.point
                                    )
                                )
                            }
                        }
                    }
                }
        )

        // FLOATING CITIES: SKYLINES EDGE HUD OVER LIVE 3D VIEWPORT
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            // TOP-CENTER: TELEMETRY + CONTEXTUAL ROAD MODE / TYPE PICKER + DRAFT GENERATE BAR
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(start = 118.dp, end = 122.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val hint = liveMeasureBadge ?: when (state.builderTool) {
                    BuilderTool.DRAW_ROAD -> when {
                        stagedRoadPoints.size >= 2 -> if (state.isBridgeDrawMode) {
                            "OVERBRIDGE STAGED • TAP GENERATE"
                        } else {
                            "LINE STAGED • CHANGE TYPE OR TAP GENERATE"
                        }
                        magneticAnchor != null -> "MAGNET LOCKED • DRAG OUT FROM RING TO BRANCH"
                        state.isBridgeDrawMode -> "OVERBRIDGE MODE • DRAG OVER ROADS OR VALLEYS"
                        state.roadDrawMode == RoadDrawMode.STRAIGHT -> "DRAG LINE TO STAGE • TAP ROAD FOR MAGNET"
                        state.roadDrawMode == RoadDrawMode.CURVE -> when (curveStage) {
                            1 -> "STEP 2/3: TAP OR DRAG CURVE BEND"
                            2 -> "STEP 3/3: TAP OR DRAG CURVE END"
                            else -> "TAP ROAD FOR MAGNET OR DRAG START→BEND"
                        }
                        else -> "DRAW LINE TO STAGE • TAP ROAD FOR MAGNET"
                    }
                    BuilderTool.SCULPT_TERRAIN -> "TAP OR DRAG IN 3D TO ${state.terrainBrushMode.label.uppercase()} TERRAIN"
                    BuilderTool.PLACE_BUILDING -> if (state.snapConfig.snapBuildingToRoad) "TAP GROUND • AUTO-ALIGNS TO ROAD" else "TAP GROUND TO PLACE / DRAG BUILDING"
                    BuilderTool.SET_SPAWN -> "TAP ANYWHERE IN 3D TO SET CAR SPAWN POINT"
                    BuilderTool.UPGRADE_ROAD -> "TAP ANY ROAD IN 3D TO SWITCH TO ${state.roadType.shortLabel}"
                    BuilderTool.BULLDOZE -> "TAP ANY ROAD OR BUILDING TO DEMOLISH"
                    BuilderTool.PAN_MAP -> if (pan3dMode) "DRAG TO PAN 3D • DOUBLE-TAP CENTER" else "DRAG TO ORBIT 3D • 2-FINGER PAN/ZOOM"
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(TelemetrySurfaceGlass)
                        .border(
                            1.dp,
                            if (stagedRoadPoints.size >= 2) ThrottleEmerald.copy(alpha = 0.9f)
                            else if (liveMeasureBadge != null) SignalAmber.copy(alpha = 0.85f)
                            else ApexCyan.copy(alpha = 0.5f),
                            RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${state.currentMapName.uppercase()} • ${state.customWorld.roads.size}R • ${state.customWorld.intersections.size}J • ${state.customWorld.buildings.size}B",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = CrispWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = hint,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (stagedRoadPoints.size >= 2) ThrottleEmerald else if (liveMeasureBadge != null) SignalAmber else ApexCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (state.builderTool == BuilderTool.DRAW_ROAD || state.builderTool == BuilderTool.UPGRADE_ROAD) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(TelemetrySurfaceGlass)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state.builderTool == BuilderTool.DRAW_ROAD) {
                            RoadDrawMode.entries.forEach { mode ->
                                val active = state.roadDrawMode == mode
                                MiniSelectorChip(
                                    label = mode.label,
                                    selected = active,
                                    accent = ApexCyan,
                                    tag = "road_mode_${mode.name.lowercase()}",
                                    onClick = { onSelectRoadDrawMode(mode) }
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(18.dp)
                                    .background(BorderSubtle)
                            )
                        } else {
                            Text(
                                text = "UPGRADE TO:",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = ThrottleEmerald,
                                modifier = Modifier.padding(horizontal = 2.dp)
                            )
                        }

                        RoadType.entries.forEach { rType ->
                            val active = state.roadType == rType
                            MiniSelectorChip(
                                label = "${rType.shortLabel} ${rType.widthMeters.roundToInt()}m",
                                selected = active,
                                accent = ApexOrange,
                                tag = "road_type_${rType.name.lowercase()}",
                                onClick = { onSelectRoadType(rType) }
                            )
                        }

                        if (state.builderTool == BuilderTool.DRAW_ROAD) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(18.dp)
                                    .background(BorderSubtle)
                            )
                            MiniSelectorChip(
                                label = stringResource(R.string.bridge_mode_label),
                                selected = state.isBridgeDrawMode,
                                accent = SignalAmber,
                                tag = "toggle_bridge_draw_mode",
                                onClick = onToggleBridgeDrawMode
                            )
                        }

                        if (state.builderTool == BuilderTool.DRAW_ROAD && state.roadDrawMode == RoadDrawMode.CURVE && curveStage > 0) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(BrakeCrimson.copy(alpha = 0.30f))
                                    .border(1.dp, BrakeCrimson, RoundedCornerShape(7.dp))
                                    .clickable { resetActiveRoadDraft() }
                                    .padding(horizontal = 7.dp, vertical = 3.dp)
                                    .testTag("cancel_curve_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Cancel curve", tint = CrispWhite, modifier = Modifier.size(12.dp))
                                Text("Cancel", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = CrispWhite)
                            }
                        }
                    }
                } else if (state.builderTool == BuilderTool.SCULPT_TERRAIN) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(TelemetrySurfaceGlass)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TerrainBrushMode.entries.forEach { mode ->
                            val accent = when (mode) {
                                TerrainBrushMode.RAISE -> ThrottleEmerald
                                TerrainBrushMode.LOWER -> ApexOrange
                                TerrainBrushMode.FLATTEN -> SignalAmber
                                TerrainBrushMode.SMOOTH -> ApexCyan
                            }
                            MiniSelectorChip(
                                label = mode.label,
                                selected = state.terrainBrushMode == mode,
                                accent = accent,
                                tag = "terrain_mode_${mode.name.lowercase()}",
                                onClick = { onSelectTerrainBrushMode(mode) }
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(18.dp)
                                .background(BorderSubtle)
                        )
                        MiniSelectorChip(
                            label = stringResource(R.string.terrain_preset_mountain),
                            selected = false,
                            accent = ThrottleEmerald,
                            tag = "terrain_preset_mountain",
                            onClick = onApplyTerrainMountain
                        )
                        MiniSelectorChip(
                            label = stringResource(R.string.terrain_preset_hills),
                            selected = false,
                            accent = ApexCyan,
                            tag = "terrain_preset_hills",
                            onClick = onApplyTerrainHills
                        )
                        MiniSelectorChip(
                            label = stringResource(R.string.terrain_preset_flat),
                            selected = state.customWorld.terrain.isFlat,
                            accent = BrakeCrimson,
                            tag = "terrain_preset_flat",
                            onClick = onResetTerrainFlat
                        )
                    }
                }

                // GENERATE / CLEAR DRAFT + MAGNET LOCK CONTROLS
                if (state.builderTool == BuilderTool.DRAW_ROAD && (stagedRoadPoints.size >= 2 || magneticAnchor != null)) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(TelemetrySurfaceGlass)
                            .border(
                                1.2.dp,
                                if (stagedRoadPoints.size >= 2) ThrottleEmerald else ApexCyan,
                                RoundedCornerShape(10.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (stagedRoadPoints.size >= 2) {
                            Row(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ThrottleEmerald.copy(alpha = 0.34f))
                                    .border(1.4.dp, ThrottleEmerald, RoundedCornerShape(8.dp))
                                    .clickable {
                                        val committed = stagedRoadPoints
                                        onCommitRoadPoints(committed, state.roadType, true, state.isBridgeDrawMode)
                                        resetActiveRoadDraft()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                                    .testTag("generate_road_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = "Generate road", tint = CrispWhite, modifier = Modifier.size(15.dp))
                                Text(
                                    text = "GENERATE",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = CrispWhite
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(BrakeCrimson.copy(alpha = 0.25f))
                                    .border(1.dp, BrakeCrimson, RoundedCornerShape(8.dp))
                                    .clickable { resetActiveRoadDraft() }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                                    .testTag("clear_road_draft_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear draft road", tint = CrispWhite, modifier = Modifier.size(13.dp))
                                Text("CLEAR", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = CrispWhite)
                            }
                        }

                        if (magneticAnchor != null) {
                            Row(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ApexCyan.copy(alpha = 0.24f))
                                    .border(1.dp, ApexCyan, RoundedCornerShape(8.dp))
                                    .clickable {
                                        magneticAnchor = null
                                        if (stagedRoadPoints.isEmpty()) {
                                            liveMeasureBadge = null
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("clear_magnet_anchor_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("MAGNET LOCKED", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = ApexCyan)
                                Icon(Icons.Rounded.Close, contentDescription = "Unlock magnetic anchor", tint = CrispWhite, modifier = Modifier.size(12.dp))
                            }
                        }
                    }
                }
            }

            // LEFT RAIL: Cities: Skylines Builder Tools, Files, Undo/Redo/Clear
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .width(110.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "CITY BUILDER",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = ThrottleEmerald,
                    modifier = Modifier.padding(start = 2.dp)
                )
                BuilderToolButton(
                    icon = AppIcons.EditRoad,
                    label = "Roads",
                    selected = state.builderTool == BuilderTool.DRAW_ROAD,
                    accent = ApexCyan,
                    tag = "tool_draw_road",
                    onClick = { onSelectTool(BuilderTool.DRAW_ROAD) }
                )
                BuilderToolButton(
                    icon = AppIcons.Terrain,
                    label = stringResource(R.string.tool_terrain),
                    selected = state.builderTool == BuilderTool.SCULPT_TERRAIN,
                    accent = ThrottleEmerald,
                    tag = "tool_sculpt_terrain",
                    onClick = { onSelectTool(BuilderTool.SCULPT_TERRAIN) }
                )
                BuilderToolButton(
                    icon = AppIcons.Apartment,
                    label = "Buildings",
                    selected = state.builderTool == BuilderTool.PLACE_BUILDING,
                    accent = ApexOrange,
                    tag = "tool_place_building",
                    onClick = { onSelectTool(BuilderTool.PLACE_BUILDING) }
                )
                BuilderToolButton(
                    icon = AppIcons.Flag,
                    label = "Car Spawn",
                    selected = state.builderTool == BuilderTool.SET_SPAWN,
                    accent = ThrottleEmerald,
                    tag = "tool_set_spawn",
                    onClick = { onSelectTool(BuilderTool.SET_SPAWN) }
                )
                BuilderToolButton(
                    icon = AppIcons.AutoFixHigh,
                    label = "Upgrade",
                    selected = state.builderTool == BuilderTool.UPGRADE_ROAD,
                    accent = ThrottleEmerald,
                    tag = "tool_upgrade_road",
                    onClick = { onSelectTool(BuilderTool.UPGRADE_ROAD) }
                )
                BuilderToolButton(
                    icon = AppIcons.Construction,
                    label = "Bulldoze",
                    selected = state.builderTool == BuilderTool.BULLDOZE,
                    accent = BrakeCrimson,
                    tag = "tool_bulldoze",
                    onClick = { onSelectTool(BuilderTool.BULLDOZE) }
                )
                BuilderToolButton(
                    icon = AppIcons.OpenWith,
                    label = "Camera",
                    selected = state.builderTool == BuilderTool.PAN_MAP,
                    accent = SignalAmber,
                    tag = "tool_pan_map",
                    onClick = { onSelectTool(BuilderTool.PAN_MAP) }
                )
                BuilderToolButton(
                    icon = AppIcons.FolderOpen,
                    label = "Files/Save",
                    selected = state.isWorldFileSheetOpen,
                    accent = ApexOrange,
                    tag = "builder_files_button",
                    onClick = onOpenFiles
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SmallSquareIconButton(
                        icon = AppIcons.Undo,
                        contentDescription = "Undo step",
                        tint = if (state.canUndo) CrispWhite else MutedSlate.copy(alpha = 0.45f),
                        tag = "builder_undo_button",
                        modifier = Modifier.weight(1f),
                        onClick = onUndo
                    )
                    SmallSquareIconButton(
                        icon = AppIcons.Redo,
                        contentDescription = "Redo step",
                        tint = if (state.canRedo) CrispWhite else MutedSlate.copy(alpha = 0.45f),
                        tag = "builder_redo_button",
                        modifier = Modifier.weight(1f),
                        onClick = onRedo
                    )
                    SmallSquareIconButton(
                        icon = Icons.Rounded.Delete,
                        contentDescription = "Clear World",
                        tint = BrakeCrimson,
                        tag = "builder_clear_button",
                        modifier = Modifier.weight(1f),
                        onClick = onClearAll
                    )
                }
            }

            // TOP-RIGHT: Exit to Drive Here / Test Track
            Column(
                modifier = Modifier.align(Alignment.TopEnd),
                verticalArrangement = Arrangement.spacedBy(5.dp),
                horizontalAlignment = Alignment.End
            ) {
                BuilderActionPill(
                    icon = AppIcons.DirectionsCar,
                    label = "DRIVE HERE",
                    accent = ThrottleEmerald,
                    tag = "builder_drive_here_button",
                    onClick = onDriveHere
                )
                BuilderActionPill(
                    icon = AppIcons.Public,
                    label = "TEST TRACK",
                    accent = MutedSlate,
                    tag = "builder_test_track_button",
                    onClick = onBackToTestTrack
                )
            }

            // BOTTOM-CENTER: Cities: Skylines Snapping Toggles Strip
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(TelemetrySurfaceGlass)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SnapToggleChip(
                    icon = AppIcons.AddRoad,
                    label = "Snap",
                    enabled = state.snapConfig.snapToRoads,
                    accent = ThrottleEmerald,
                    tag = "toggle_snap_roads",
                    onClick = onToggleSnapRoads
                )
                SnapToggleChip(
                    icon = AppIcons.Straighten,
                    label = "45°",
                    enabled = state.snapConfig.snapAngle,
                    accent = ApexCyan,
                    tag = "toggle_snap_angle",
                    onClick = onToggleSnapAngle
                )
                SnapToggleChip(
                    icon = AppIcons.GridOn,
                    label = "Grid",
                    enabled = state.snapConfig.snapToGrid,
                    accent = SignalAmber,
                    tag = "toggle_snap_grid",
                    onClick = onToggleSnapToGrid
                )
                SnapToggleChip(
                    icon = AppIcons.HomeWork,
                    label = "Curb",
                    enabled = state.snapConfig.snapBuildingToRoad,
                    accent = ApexOrange,
                    tag = "toggle_snap_roadside",
                    onClick = onToggleSnapBuildingToRoad
                )
            }

            // BOTTOM-LEFT: 3D Step Pad + Orbit/Pan Mode + Center 3D
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                StepMovePad(
                    stepSizeMeters = state.stepSizeMeters,
                    hasSelectedBuilding = selectedBuilding != null,
                    stepTargetBuilding = stepTargetBuilding,
                    onToggleTarget = { stepTargetBuilding = !stepTargetBuilding },
                    onCycleStepSize = onCycleStepSize,
                    onStepRelative = { fwd, right -> stepRelative(fwd, right) }
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    BuilderTogglePill(
                        icon = if (pan3dMode) AppIcons.OpenWith else AppIcons.ViewInAr,
                        label = if (pan3dMode) "3D PAN" else "3D ORBIT",
                        accent = if (pan3dMode) ApexCyan else ApexOrange,
                        tag = "toggle_3d_move_orbit",
                        onClick = { pan3dMode = !pan3dMode }
                    )
                    BuilderTogglePill(
                        icon = AppIcons.CenterFocusStrong,
                        label = "CENTER 3D",
                        accent = CrispWhite,
                        tag = "reset_3d_view_button",
                        onClick = onResetBuilderView
                    )
                }
            }

            // BOTTOM-RIGHT: Car Spawn Inspector OR Terrain Inspector OR Buildings Customizer Panel
            if (state.builderTool == BuilderTool.SET_SPAWN) {
                CarSpawnInspectorPanel(
                    spawnX = state.customWorld.carSpawnX,
                    spawnZ = state.customWorld.carSpawnZ,
                    spawnYawRad = state.customWorld.carSpawnYaw,
                    onSetAtViewCenter = {
                        onSetCarSpawnAt(state.telemetry.camFocusX, state.telemetry.camFocusZ)
                    },
                    onUpdateYaw = onUpdateCarSpawnYaw,
                    onResetSpawn = onResetCarSpawn,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .width(226.dp)
                        .padding(top = 86.dp)
                )
            } else if (state.builderTool == BuilderTool.SCULPT_TERRAIN) {
                val centerAlt = state.customWorld.terrain.sampleHeight(
                    state.telemetry.camFocusX,
                    state.telemetry.camFocusZ
                )
                TerrainInspectorPanel(
                    brushMode = state.terrainBrushMode,
                    brushRadius = state.terrainBrushRadius,
                    brushStrength = state.terrainBrushStrength,
                    centerAltMeters = centerAlt,
                    minAltMeters = state.customWorld.terrain.minHeight,
                    maxAltMeters = state.customWorld.terrain.maxHeight,
                    onRadiusChange = onSetTerrainBrushRadius,
                    onStrengthChange = onSetTerrainBrushStrength,
                    onApplyMountain = onApplyTerrainMountain,
                    onApplyHills = onApplyTerrainHills,
                    onResetFlat = onResetTerrainFlat,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .width(226.dp)
                        .padding(top = 86.dp)
                )
            } else if (state.builderTool == BuilderTool.PLACE_BUILDING ||
                (selectedBuilding != null && state.builderTool != BuilderTool.BULLDOZE)
            ) {
                BuildingCustomizerPanel(
                    building = activeBuildingSpec,
                    hasSelection = selectedBuilding != null,
                    onApplyPreset = onApplyBuildingPreset,
                    onDropAtCenter = onPlaceBuildingAtCenter,
                    onDuplicate = onDuplicateSelectedBuilding,
                    onUpdate = onUpdateBuildingCustomizer,
                    onDelete = onDeleteSelectedBuilding,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .width(232.dp)
                        .padding(top = 86.dp)
                )
            }
        }
    }
}

@Composable
private fun MiniSelectorChip(
    label: String,
    selected: Boolean,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = 28.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) accent.copy(alpha = 0.28f) else Color(0x441B2432))
            .border(1.dp, if (selected) accent else BorderSubtle, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) CrispWhite else MutedSlate
        )
    }
}

@Composable
private fun SnapToggleChip(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) accent.copy(alpha = 0.26f) else Color(0x441B2432))
            .border(1.dp, if (enabled) accent else BorderSubtle, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) accent else MutedSlate,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = if (enabled) CrispWhite else MutedSlate
        )
    }
}

@Composable
private fun StepMovePad(
    stepSizeMeters: Float,
    hasSelectedBuilding: Boolean,
    stepTargetBuilding: Boolean,
    onToggleTarget: () -> Unit,
    onCycleStepSize: () -> Unit,
    onStepRelative: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeBuildingMode = hasSelectedBuilding && stepTargetBuilding
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(TelemetrySurfaceGlass)
            .border(
                1.dp,
                if (activeBuildingMode) ApexOrange.copy(alpha = 0.75f) else BorderSubtle,
                RoundedCornerShape(12.dp)
            )
            .padding(5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(ApexCyan.copy(alpha = 0.22f))
                    .border(1.dp, ApexCyan.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                    .clickable(onClick = onCycleStepSize)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("step_size_button")
            ) {
                Text(
                    text = "${stepSizeMeters.roundToInt()}m STEP",
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = CrispWhite
                )
            }
            if (hasSelectedBuilding) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (activeBuildingMode) ApexOrange.copy(alpha = 0.28f) else Color(0x441B2432))
                        .border(1.dp, if (activeBuildingMode) ApexOrange else BorderSubtle, RoundedCornerShape(6.dp))
                        .clickable(onClick = onToggleTarget)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                        .testTag("toggle_step_target_button")
                ) {
                    Text(
                        text = if (activeBuildingMode) "BLDG" else "VIEW",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = CrispWhite
                    )
                }
            }
        }

        StepArrowBtn(
            icon = AppIcons.ArrowUpward,
            cd = "Step forward in 3D view",
            tag = "step_forward_button",
            onClick = { onStepRelative(stepSizeMeters, 0f) }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            StepArrowBtn(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                cd = "Step left in 3D view",
                tag = "step_left_button",
                onClick = { onStepRelative(0f, -stepSizeMeters) }
            )
            StepArrowBtn(
                icon = AppIcons.ArrowDownward,
                cd = "Step backward in 3D view",
                tag = "step_backward_button",
                onClick = { onStepRelative(-stepSizeMeters, 0f) }
            )
            StepArrowBtn(
                icon = Icons.AutoMirrored.Rounded.ArrowForward,
                cd = "Step right in 3D view",
                tag = "step_right_button",
                onClick = { onStepRelative(0f, stepSizeMeters) }
            )
        }
    }
}

@Composable
private fun StepArrowBtn(
    icon: ImageVector,
    cd: String,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF1B2433))
            .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = cd, tint = CrispWhite, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun BuildingCustomizerPanel(
    building: CustomBuilding,
    hasSelection: Boolean,
    onApplyPreset: (BuildingPreset) -> Unit,
    onDropAtCenter: () -> Unit,
    onDuplicate: () -> Unit,
    onUpdate: ((CustomBuilding) -> CustomBuilding) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember {
        mutableStateOf(
            TestBuildingPresets.all.firstOrNull { it.shape == building.shape && it.name == building.label }?.category
                ?: TestBuildingPresets.all.firstOrNull { it.shape == building.shape }?.category
                ?: BuildingCategory.BUILDING
        )
    }
    LaunchedEffect(building.label, building.shape) {
        TestBuildingPresets.all.firstOrNull { it.shape == building.shape && it.name == building.label }?.category?.let {
            selectedCategory = it
        }
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(TelemetrySurfaceGlass)
            .border(1.2.dp, ApexOrange.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
            .padding(horizontal = 9.dp, vertical = 7.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (hasSelection) "EDIT ${building.label.uppercase()}" else "CITY ASSETS",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = ApexOrange,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (building.shape.driveUnder) {
                    Text(
                        text = "DRIVE-UNDER • ROADS SNAP",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ThrottleEmerald
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(ThrottleEmerald.copy(alpha = 0.25f))
                        .border(1.dp, ThrottleEmerald, RoundedCornerShape(7.dp))
                        .clickable(onClick = onDropAtCenter)
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                        .testTag("drop_building_at_center_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("+ DROP", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = CrispWhite)
                }
                if (hasSelection) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(ApexCyan.copy(alpha = 0.22f))
                            .border(1.dp, ApexCyan.copy(alpha = 0.7f), RoundedCornerShape(7.dp))
                            .clickable(onClick = onDuplicate)
                            .testTag("duplicate_building_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.ContentCopy,
                            contentDescription = "Duplicate building",
                            tint = ApexCyan,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(BrakeCrimson.copy(alpha = 0.25f))
                            .clickable(onClick = onDelete)
                            .testTag("delete_selected_building_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Delete building",
                            tint = BrakeCrimson,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        // Category Switcher: Buildings vs Structures
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            BuildingCategory.entries.forEach { cat ->
                val isCat = selectedCategory == cat
                val accent = if (cat == BuildingCategory.BUILDING) ApexOrange else ApexCyan
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (isCat) accent.copy(alpha = 0.28f) else Color(0xFF1A2230))
                        .border(1.dp, if (isCat) accent else BorderSubtle, RoundedCornerShape(7.dp))
                        .clickable { selectedCategory = cat }
                        .padding(vertical = 4.dp)
                        .testTag("category_${cat.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = cat.label.uppercase(),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isCat) CrispWhite else MutedSlate
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TestBuildingPresets.all.filter { it.category == selectedCategory }.forEach { preset ->
                val isMatch = building.label == preset.name
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (isMatch) ApexOrange.copy(alpha = 0.30f) else Color(0xFF1A2230))
                        .border(
                            1.dp,
                            if (isMatch) ApexOrange else BorderSubtle,
                            RoundedCornerShape(7.dp)
                        )
                        .clickable { onApplyPreset(preset) }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                        .testTag("preset_${preset.id}")
                ) {
                    Text(
                        text = preset.name,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CrispWhite
                    )
                }
            }
        }

        CompactSlider(
            label = "W: ${building.width.roundToInt()}m",
            value = building.width,
            range = 2.5f..150f,
            onValueChange = { v -> onUpdate { it.copy(width = v) } }
        )
        CompactSlider(
            label = "L: ${building.length.roundToInt()}m",
            value = building.length,
            range = 2.5f..150f,
            onValueChange = { v -> onUpdate { it.copy(length = v) } }
        )
        CompactSlider(
            label = "H: ${building.height.roundToInt()}m",
            value = building.height,
            range = 3f..240f,
            onValueChange = { v -> onUpdate { it.copy(height = v) } }
        )
        val deg = ((Math.toDegrees(building.yawRad.toDouble()).toFloat() % 180f) + 180f) % 180f
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "Rot: ${deg.roundToInt()}°", fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = CrispWhite)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF1E293B))
                        .border(1.dp, BorderSubtle, RoundedCornerShape(5.dp))
                        .clickable {
                            onUpdate { b -> b.copy(yawRad = b.yawRad - (PI.toFloat() / 4f)) }
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .testTag("rotate_building_ccw45")
                ) {
                    Text("-45°", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = ApexCyan)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF1E293B))
                        .border(1.dp, BorderSubtle, RoundedCornerShape(5.dp))
                        .clickable {
                            onUpdate { b -> b.copy(yawRad = b.yawRad + (PI.toFloat() / 4f)) }
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .testTag("rotate_building_cw45")
                ) {
                    Text("+45°", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = ApexCyan)
                }
            }
        }
        Slider(
            value = deg.coerceIn(0f, 180f),
            onValueChange = { d ->
                val rad = Math.toRadians(d.toDouble()).toFloat()
                onUpdate { it.copy(yawRad = rad) }
            },
            valueRange = 0f..180f,
            modifier = Modifier.height(20.dp),
            colors = SliderDefaults.colors(
                thumbColor = ApexOrange,
                activeTrackColor = ApexOrange,
                inactiveTrackColor = BorderSubtle
            )
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            BuildingPalette.styles.forEachIndexed { idx, style ->
                val sel = building.colorIndex == idx
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color(style.r, style.g, style.b))
                        .border(if (sel) 2.dp else 1.dp, if (sel) CrispWhite else BorderSubtle, CircleShape)
                        .clickable { onUpdate { it.copy(colorIndex = idx) } }
                )
            }
        }
    }
}

@Composable
private fun CompactSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Text(text = label, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = CrispWhite)
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.height(20.dp),
            colors = SliderDefaults.colors(
                thumbColor = ApexOrange,
                activeTrackColor = ApexOrange,
                inactiveTrackColor = BorderSubtle
            )
        )
    }
}

@Composable
private fun BuilderToolButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.28f) else TelemetrySurfaceGlass)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accent else BorderSubtle,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) accent else CrispWhite,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = CrispWhite
        )
    }
}

@Composable
private fun SmallSquareIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color = CrispWhite,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(TelemetrySurfaceGlass)
            .border(1.dp, BorderSubtle, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun BuilderActionPill(
    icon: ImageVector,
    label: String,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 38.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(accent.copy(alpha = 0.25f))
            .border(1.3.dp, accent, RoundedCornerShape(11.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = CrispWhite, modifier = Modifier.size(16.dp))
        Text(text = label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = CrispWhite)
    }
}

@Composable
private fun BuilderTogglePill(
    icon: ImageVector,
    label: String,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(TelemetrySurfaceGlass)
            .border(1.2.dp, accent.copy(alpha = 0.8f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = accent, modifier = Modifier.size(15.dp))
        Text(text = label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = CrispWhite)
    }
}

private fun snapBadgeLabel(kind: SnapKind): String? = when (kind) {
    SnapKind.NODE -> "NODE SNAP"
    SnapKind.SEGMENT -> "ROAD SNAP"
    SnapKind.GRID -> "GRID 5m"
    SnapKind.NONE -> null
}

private fun formatMeasureBadge(a: Vec2, b: Vec2, snapKind: SnapKind, prefix: String? = null): String {
    val len = hypot2(b.x - a.x, b.z - a.z)
    val angDeg = ((Math.toDegrees(atan2((b.z - a.z).toDouble(), (b.x - a.x).toDouble())).roundToInt() % 360) + 360) % 360
    val snap = snapBadgeLabel(snapKind)
    val lead = if (prefix != null) "$prefix " else ""
    return if (snap != null) "$lead${len.roundToInt()}m • ${angDeg}° • $snap" else "$lead${len.roundToInt()}m • ${angDeg}°"
}

private fun formatPolylineBadge(pts: List<Vec2>, snapKind: SnapKind): String {
    var len = 0f
    for (i in 0 until pts.lastIndex) {
        len += hypot2(pts[i + 1].x - pts[i].x, pts[i + 1].z - pts[i].z)
    }
    val snap = snapBadgeLabel(snapKind)
    return if (snap != null) "${len.roundToInt()}m • $snap" else "${len.roundToInt()}m"
}

private fun isPointInBuilding(b: CustomBuilding, wx: Float, wz: Float): Boolean {
    val dx = wx - b.x
    val dz = wz - b.z
    val c = cos(b.yawRad)
    val s = sin(b.yawRad)
    val lx = dx * c - dz * s
    val lz = dx * s + dz * c
    return abs(lx) <= b.width * 0.5f + 2.2f && abs(lz) <= b.length * 0.5f + 2.2f
}

private fun hypot2(dx: Float, dz: Float): Float = sqrt(dx * dx + dz * dz)

@Composable
private fun CarSpawnInspectorPanel(
    spawnX: Float,
    spawnZ: Float,
    spawnYawRad: Float,
    onSetAtViewCenter: () -> Unit,
    onUpdateYaw: (Float) -> Unit,
    onResetSpawn: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deg = ((Math.toDegrees(spawnYawRad.toDouble()).toFloat() % 360f) + 360f) % 360f
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(TelemetrySurfaceGlass)
            .border(1.2.dp, ThrottleEmerald.copy(alpha = 0.78f), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "CAR SPAWN POS",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = ThrottleEmerald
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF1E293B))
                    .border(1.dp, BorderSubtle, RoundedCornerShape(6.dp))
                    .clickable(onClick = onResetSpawn)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("reset_car_spawn_button")
            ) {
                Text("0,0", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = ApexCyan)
            }
        }

        Text(
            text = "Pos: X=${spawnX.roundToInt()}m, Z=${spawnZ.roundToInt()}m",
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            color = CrispWhite
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(ThrottleEmerald.copy(alpha = 0.25f))
                .border(1.dp, ThrottleEmerald, RoundedCornerShape(8.dp))
                .clickable(onClick = onSetAtViewCenter)
                .padding(horizontal = 8.dp, vertical = 5.dp)
                .testTag("set_spawn_at_center_button"),
            contentAlignment = Alignment.Center
        ) {
            Text("+ SET AT VIEW CENTER", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = CrispWhite)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Heading: ${deg.roundToInt()}°",
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                color = CrispWhite
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF1E293B))
                        .border(1.dp, BorderSubtle, RoundedCornerShape(5.dp))
                        .clickable { onUpdateYaw(spawnYawRad - (PI.toFloat() / 4f)) }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .testTag("rotate_spawn_ccw45")
                ) {
                    Text("-45°", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = ThrottleEmerald)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF1E293B))
                        .border(1.dp, BorderSubtle, RoundedCornerShape(5.dp))
                        .clickable { onUpdateYaw(spawnYawRad + (PI.toFloat() / 4f)) }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .testTag("rotate_spawn_cw45")
                ) {
                    Text("+45°", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = ThrottleEmerald)
                }
            }
        }
        Slider(
            value = deg.coerceIn(0f, 360f),
            onValueChange = { d ->
                val rad = Math.toRadians(d.toDouble()).toFloat()
                onUpdateYaw(rad)
            },
            valueRange = 0f..360f,
            modifier = Modifier.height(20.dp),
            colors = SliderDefaults.colors(
                thumbColor = ThrottleEmerald,
                activeTrackColor = ThrottleEmerald,
                inactiveTrackColor = BorderSubtle
            )
        )
        Text(
            text = "Tap any street or ground surface in 3D to move spawn. Press DRIVE HERE to launch from this spot.",
            fontSize = 8.sp,
            color = MutedSlate,
            lineHeight = 11.sp
        )
    }
}

@Composable
private fun TerrainInspectorPanel(
    brushMode: TerrainBrushMode,
    brushRadius: Float,
    brushStrength: Float,
    centerAltMeters: Float,
    minAltMeters: Float,
    maxAltMeters: Float,
    onRadiusChange: (Float) -> Unit,
    onStrengthChange: (Float) -> Unit,
    onApplyMountain: () -> Unit,
    onApplyHills: () -> Unit,
    onResetFlat: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(TelemetrySurfaceGlass)
            .border(1.2.dp, ThrottleEmerald.copy(alpha = 0.78f), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = stringResource(R.string.terrain_inspector_title),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = ThrottleEmerald
        )
        Text(
            text = "Alt: ${centerAltMeters.roundToInt()}m • Range: ${minAltMeters.roundToInt()}..${maxAltMeters.roundToInt()}m",
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            color = CrispWhite
        )
        CompactSlider(
            label = "Radius: ${brushRadius.roundToInt()}m",
            value = brushRadius,
            range = 8f..80f,
            onValueChange = onRadiusChange
        )
        CompactSlider(
            label = "Strength: ${String.format("%.1f", brushStrength)}m",
            value = brushStrength,
            range = 0.5f..8.0f,
            onValueChange = onStrengthChange
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MiniSelectorChip(
                label = stringResource(R.string.terrain_preset_mountain),
                selected = false,
                accent = ThrottleEmerald,
                tag = "inspector_preset_mountain",
                onClick = onApplyMountain
            )
            MiniSelectorChip(
                label = stringResource(R.string.terrain_preset_hills),
                selected = false,
                accent = ApexCyan,
                tag = "inspector_preset_hills",
                onClick = onApplyHills
            )
            MiniSelectorChip(
                label = stringResource(R.string.terrain_preset_flat),
                selected = false,
                accent = BrakeCrimson,
                tag = "inspector_preset_flat",
                onClick = onResetFlat
            )
        }
        Text(
            text = "Mode: ${brushMode.label}. Draw roads across hills or toggle BRIDGE in Roads to span valleys.",
            fontSize = 8.sp,
            color = MutedSlate,
            lineHeight = 11.sp
        )
    }
}


