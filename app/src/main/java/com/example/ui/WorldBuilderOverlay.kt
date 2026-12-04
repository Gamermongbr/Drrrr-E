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
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AddRoad
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.EditRoad
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.HomeWork
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.physics.BuilderTool
import com.example.physics.BuildingPalette
import com.example.physics.BuildingPreset
import com.example.physics.CustomBuilding
import com.example.physics.CustomGlbPlacement
import com.example.physics.ImportedGlbSummary
import com.example.physics.RoadDrawMode
import com.example.physics.RoadNetworkGenerator
import com.example.physics.RoadType
import com.example.physics.SnapKind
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
    onToggleSnapRoads: () -> Unit,
    onToggleSnapAngle: () -> Unit,
    onToggleSnapToGrid: () -> Unit,
    onToggleSnapBuildingToRoad: () -> Unit,
    onCycleStepSize: () -> Unit,
    onScreenToGround: (Float, Float, Float, Float) -> Vec2,
    onBuilderPreviewChanged: (BuilderPreviewData) -> Unit,
    onCommitRoadPoints: (List<Vec2>, RoadType, Boolean) -> Unit,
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
    onPickGlbPackageFile: () -> Unit,
    onImportGlbUrl: (String) -> Unit,
    onTapGlbMap: (Float, Float) -> Unit,
    onPlaceActiveGlbAtCenter: () -> Unit,
    onSelectGlbLibraryModel: (String) -> Unit,
    onDeleteGlbLibraryModel: (String) -> Unit,
    onDuplicateSelectedGlb: () -> Unit,
    onMoveSelectedGlbTo: (Float, Float) -> Unit,
    onStepSelectedGlbRelative: (Float, Float) -> Unit,
    onUpdateSelectedGlb: ((CustomGlbPlacement) -> CustomGlbPlacement) -> Unit,
    onDeleteSelectedGlb: () -> Unit,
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

    // Live measurement badge text while drawing/snapping
    var liveMeasureBadge by remember { mutableStateOf<String?>(null) }
    val liveFreeformStroke = remember { mutableStateListOf<Vec2>() }

    fun resetActiveRoadDraft() {
        curveStage = 0
        curveStart = null
        curveStartRefAngle = null
        curveControl = null
        liveFreeformStroke.clear()
        liveMeasureBadge = null
        onBuilderPreviewChanged(BuilderPreviewData())
    }

    LaunchedEffect(state.builderTool, state.roadDrawMode, state.roadType) {
        resetActiveRoadDraft()
    }

    val selectedBuilding = state.customWorld.buildings.firstOrNull { it.id == state.selectedBuildingId }
    val selectedGlb = state.customWorld.customModels.firstOrNull { it.id == state.selectedGlbPlacementId }
    val activeBuildingSpec = selectedBuilding ?: state.buildingTemplate

    fun stepRelative(forwardMeters: Float, rightMeters: Float) {
        if (stepTargetBuilding && selectedGlb != null) {
            onStepSelectedGlbRelative(forwardMeters, rightMeters)
        } else if (stepTargetBuilding && selectedBuilding != null) {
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
                    state.roadType,
                    state.snapConfig,
                    state.selectedBuildingId,
                    state.selectedGlbPlacementId,
                    state.activeGlbModelId,
                    state.customWorld.roads,
                    state.customWorld.buildings,
                    state.customWorld.customModels,
                    pan3dMode
                ) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        down.consume()

                        val startRaw = onScreenToGround(down.position.x, down.position.y, w, h)
                        val snapCfg = state.snapConfig
                        val existingRoads = state.customWorld.roads
                        val roadWidth = state.roadType.widthMeters

                        val downSnap = RoadNetworkGenerator.findSnapTarget(
                            pt = startRaw,
                            existingRoads = existingRoads,
                            snapToRoads = snapCfg.snapToRoads,
                            snapToGrid = snapCfg.snapToGrid,
                            roadSnapRadius = roadWidth * 1.18f
                        )

                        val currentSelected = state.customWorld.buildings.firstOrNull {
                            it.id == state.selectedBuildingId
                        }
                        val draggingSelectedBuilding = state.builderTool == BuilderTool.PLACE_BUILDING &&
                            currentSelected != null &&
                            isPointInBuilding(currentSelected, startRaw.x, startRaw.z)

                        val currentSelectedGlb = state.customWorld.customModels.firstOrNull {
                            it.id == state.selectedGlbPlacementId
                        }
                        val draggingSelectedGlb = state.builderTool == BuilderTool.IMPORT_GLB &&
                            currentSelectedGlb != null &&
                            isPointInGlbPlacement(currentSelectedGlb, startRaw.x, startRaw.z)

                        var multiTouchActive = false
                        var prevCentroid: Offset? = null
                        var prevSpread = 0f
                        var prevSinglePos = down.position
                        var movedPx = 0f

                        // Per-gesture active road draft state
                        var straightStart: Vec2? = null
                        var straightRefAngle: Float? = null
                        var straightEnd: Vec2? = null

                        if (state.builderTool == BuilderTool.DRAW_ROAD) {
                            when (state.roadDrawMode) {
                                RoadDrawMode.STRAIGHT -> {
                                    straightStart = downSnap.point
                                    straightRefAngle = downSnap.roadAngleRad
                                    straightEnd = downSnap.point
                                    onBuilderPreviewChanged(
                                        BuilderPreviewData(
                                            strokePoints = listOf(downSnap.point),
                                            strokeWidth = roadWidth,
                                            snapPoint = downSnap.point,
                                            snapKind = downSnap.kind
                                        )
                                    )
                                    liveMeasureBadge = snapBadgeLabel(downSnap.kind)
                                }
                                RoadDrawMode.CURVE -> {
                                    if (curveStage == 0) {
                                        curveStart = downSnap.point
                                        curveStartRefAngle = downSnap.roadAngleRad
                                        curveControl = downSnap.point
                                        onBuilderPreviewChanged(
                                            BuilderPreviewData(
                                                strokeWidth = roadWidth,
                                                snapPoint = downSnap.point,
                                                snapKind = downSnap.kind,
                                                curveStart = downSnap.point,
                                                curveControl = downSnap.point
                                            )
                                        )
                                        liveMeasureBadge = "CURVE START • ${snapBadgeLabel(downSnap.kind) ?: "DRAG/TAP BEND"}"
                                    } else if (curveStage == 1) {
                                        val s = curveStart ?: downSnap.point
                                        val ctrl = if (snapCfg.snapAngle) {
                                            RoadNetworkGenerator.applyAngleSnap(s, downSnap.point, curveStartRefAngle)
                                        } else downSnap.point
                                        curveControl = ctrl
                                        onBuilderPreviewChanged(
                                            BuilderPreviewData(
                                                strokeWidth = roadWidth,
                                                snapPoint = ctrl,
                                                snapKind = downSnap.kind,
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
                                            snapToRoads = snapCfg.snapToRoads,
                                            snapToGrid = snapCfg.snapToGrid
                                        )
                                        onBuilderPreviewChanged(
                                            BuilderPreviewData(
                                                strokePoints = previewPts,
                                                strokeWidth = roadWidth,
                                                snapPoint = downSnap.point,
                                                snapKind = downSnap.kind,
                                                curveStart = s,
                                                curveControl = ctrl
                                            )
                                        )
                                        liveMeasureBadge = formatPolylineBadge(previewPts, downSnap.kind)
                                    }
                                }
                                RoadDrawMode.FREEFORM -> {
                                    liveFreeformStroke.clear()
                                    liveFreeformStroke.add(downSnap.point)
                                    onBuilderPreviewChanged(
                                        BuilderPreviewData(
                                            strokePoints = liveFreeformStroke.toList(),
                                            strokeWidth = roadWidth,
                                            snapPoint = downSnap.point,
                                            snapKind = downSnap.kind
                                        )
                                    )
                                }
                            }
                        } else if (state.builderTool == BuilderTool.UPGRADE_ROAD) {
                            val hi = RoadNetworkGenerator.hitTestRoad(startRaw, existingRoads)
                            onBuilderPreviewChanged(BuilderPreviewData(highlightedRoad = hi, highlightIsDelete = false))
                        } else if (state.builderTool == BuilderTool.BULLDOZE) {
                            val mHi = RoadNetworkGenerator.hitTestGlbPlacement(startRaw, state.customWorld.customModels)
                            val bHi = if (mHi == null) RoadNetworkGenerator.hitTestBuilding(startRaw, state.customWorld.buildings) else null
                            val rHi = if (mHi == null && bHi == null) RoadNetworkGenerator.hitTestRoad(startRaw, existingRoads) else null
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
                                    if (state.builderTool != BuilderTool.DRAW_ROAD || state.roadDrawMode != RoadDrawMode.CURVE || curveStage == 0) {
                                        onBuilderPreviewChanged(BuilderPreviewData())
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

                            when (state.builderTool) {
                                BuilderTool.DRAW_ROAD -> {
                                    when (state.roadDrawMode) {
                                        RoadDrawMode.STRAIGHT -> {
                                            val s = straightStart ?: startRaw
                                            val angled = if (snapCfg.snapAngle) {
                                                RoadNetworkGenerator.applyAngleSnap(s, wp, straightRefAngle)
                                            } else wp
                                            val endSnap = RoadNetworkGenerator.findSnapTarget(
                                                pt = angled,
                                                existingRoads = existingRoads,
                                                snapToRoads = snapCfg.snapToRoads,
                                                snapToGrid = snapCfg.snapToGrid,
                                                roadSnapRadius = roadWidth * 1.18f
                                            )
                                            straightEnd = endSnap.point
                                            onBuilderPreviewChanged(
                                                BuilderPreviewData(
                                                    strokePoints = listOf(s, endSnap.point),
                                                    strokeWidth = roadWidth,
                                                    snapPoint = endSnap.point,
                                                    snapKind = endSnap.kind
                                                )
                                            )
                                            liveMeasureBadge = formatMeasureBadge(s, endSnap.point, endSnap.kind)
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
                                                        strokeWidth = roadWidth,
                                                        snapPoint = snapC.point,
                                                        snapKind = snapC.kind,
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
                                                        strokeWidth = roadWidth,
                                                        snapPoint = snapC.point,
                                                        snapKind = snapC.kind,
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
                                                    snapToRoads = snapCfg.snapToRoads,
                                                    snapToGrid = snapCfg.snapToGrid,
                                                    roadSnapRadius = roadWidth * 1.18f
                                                )
                                                val previewPts = RoadNetworkGenerator.generateBezierCurveRoad(
                                                    start = s,
                                                    control = ctrl,
                                                    end = endSnap.point,
                                                    existingRoads = existingRoads,
                                                    roadWidth = roadWidth,
                                                    snapToRoads = snapCfg.snapToRoads,
                                                    snapToGrid = snapCfg.snapToGrid
                                                )
                                                onBuilderPreviewChanged(
                                                    BuilderPreviewData(
                                                        strokePoints = previewPts,
                                                        strokeWidth = roadWidth,
                                                        snapPoint = endSnap.point,
                                                        snapKind = endSnap.kind,
                                                        curveStart = s,
                                                        curveControl = ctrl
                                                    )
                                                )
                                                liveMeasureBadge = formatPolylineBadge(previewPts, endSnap.kind)
                                            }
                                        }
                                        RoadDrawMode.FREEFORM -> {
                                            val last = liveFreeformStroke.lastOrNull()
                                            if (last == null || hypot2(wp.x - last.x, wp.z - last.z) >= 1.2f) {
                                                val endSnap = RoadNetworkGenerator.findSnapTarget(
                                                    pt = wp,
                                                    existingRoads = existingRoads,
                                                    snapToRoads = snapCfg.snapToRoads,
                                                    snapToGrid = snapCfg.snapToGrid,
                                                    roadSnapRadius = roadWidth * 1.15f
                                                )
                                                liveFreeformStroke.add(wp)
                                                onBuilderPreviewChanged(
                                                    BuilderPreviewData(
                                                        strokePoints = liveFreeformStroke.toList(),
                                                        strokeWidth = roadWidth,
                                                        snapPoint = endSnap.point,
                                                        snapKind = endSnap.kind
                                                    )
                                                )
                                                liveMeasureBadge = formatPolylineBadge(liveFreeformStroke, endSnap.kind)
                                            }
                                        }
                                    }
                                }
                                BuilderTool.PLACE_BUILDING -> {
                                    if (draggingSelectedBuilding && movedPx > 8f) {
                                        onMoveSelectedBuildingTo(wp.x, wp.z)
                                    }
                                }
                                BuilderTool.IMPORT_GLB -> {
                                    if (draggingSelectedGlb && movedPx > 8f) {
                                        onMoveSelectedGlbTo(wp.x, wp.z)
                                    }
                                }
                                BuilderTool.SET_SPAWN -> {
                                    // Single tap places car spawn; drag pans or previews if needed
                                }
                                BuilderTool.UPGRADE_ROAD -> {
                                    val hi = RoadNetworkGenerator.hitTestRoad(wp, existingRoads)
                                    onBuilderPreviewChanged(BuilderPreviewData(highlightedRoad = hi, highlightIsDelete = false))
                                }
                                BuilderTool.BULLDOZE -> {
                                    val mHi = RoadNetworkGenerator.hitTestGlbPlacement(wp, state.customWorld.customModels)
                                    val bHi = if (mHi == null) RoadNetworkGenerator.hitTestBuilding(wp, state.customWorld.buildings) else null
                                    val rHi = if (mHi == null && bHi == null) RoadNetworkGenerator.hitTestRoad(wp, existingRoads) else null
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

                        if (!multiTouchActive) {
                            val endRaw = onScreenToGround(prevSinglePos.x, prevSinglePos.y, w, h)
                            when (state.builderTool) {
                                BuilderTool.DRAW_ROAD -> {
                                    when (state.roadDrawMode) {
                                        RoadDrawMode.STRAIGHT -> {
                                            val s = straightStart
                                            val e = straightEnd
                                            onBuilderPreviewChanged(BuilderPreviewData())
                                            liveMeasureBadge = null
                                            if (s != null && e != null && hypot2(e.x - s.x, e.z - s.z) >= 3.0f) {
                                                onCommitRoadPoints(listOf(s, e), state.roadType, true)
                                            }
                                        }
                                        RoadDrawMode.CURVE -> {
                                            if (curveStage == 0) {
                                                val s = curveStart ?: downSnap.point
                                                val ctrl = curveControl ?: s
                                                if (hypot2(ctrl.x - s.x, ctrl.z - s.z) >= 3.5f && movedPx >= 24f) {
                                                    curveStage = 2
                                                    liveMeasureBadge = "NOW DRAG / TAP CURVE END"
                                                } else {
                                                    curveStage = 1
                                                    liveMeasureBadge = "NOW DRAG / TAP CURVE BEND"
                                                }
                                            } else if (curveStage == 1) {
                                                curveStage = 2
                                                liveMeasureBadge = "NOW DRAG / TAP CURVE END"
                                            } else {
                                                val s = curveStart
                                                val ctrl = curveControl ?: s
                                                val finalEndSnap = RoadNetworkGenerator.findSnapTarget(
                                                    pt = endRaw,
                                                    existingRoads = existingRoads,
                                                    snapToRoads = snapCfg.snapToRoads,
                                                    snapToGrid = snapCfg.snapToGrid,
                                                    roadSnapRadius = roadWidth * 1.18f
                                                )
                                                if (s != null && ctrl != null && hypot2(finalEndSnap.point.x - s.x, finalEndSnap.point.z - s.z) >= 3.5f) {
                                                    val pts = RoadNetworkGenerator.generateBezierCurveRoad(
                                                        start = s,
                                                        control = ctrl,
                                                        end = finalEndSnap.point,
                                                        existingRoads = existingRoads,
                                                        roadWidth = roadWidth,
                                                        snapToRoads = snapCfg.snapToRoads,
                                                        snapToGrid = snapCfg.snapToGrid
                                                    )
                                                    if (pts.size >= 2) {
                                                        onCommitRoadPoints(pts, state.roadType, true)
                                                    }
                                                }
                                                resetActiveRoadDraft()
                                            }
                                        }
                                        RoadDrawMode.FREEFORM -> {
                                            val committed = liveFreeformStroke.toList()
                                            liveFreeformStroke.clear()
                                            liveMeasureBadge = null
                                            onBuilderPreviewChanged(BuilderPreviewData())
                                            if (committed.size >= 2) {
                                                onCommitRoadPoints(committed, state.roadType, false)
                                            }
                                        }
                                    }
                                }
                                BuilderTool.PLACE_BUILDING -> {
                                    if (!draggingSelectedBuilding && movedPx < 28f) {
                                        onTapBuildingMap(endRaw.x, endRaw.z)
                                    }
                                }
                                BuilderTool.IMPORT_GLB -> {
                                    if (!draggingSelectedGlb && movedPx < 28f) {
                                        onTapGlbMap(endRaw.x, endRaw.z)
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
                            if (state.builderTool != BuilderTool.DRAW_ROAD || state.roadDrawMode != RoadDrawMode.CURVE || curveStage == 0) {
                                onBuilderPreviewChanged(BuilderPreviewData())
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
            // TOP-CENTER: TELEMETRY + CONTEXTUAL ROAD MODE / TYPE PICKER
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(start = 118.dp, end = 122.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val hint = liveMeasureBadge ?: when (state.builderTool) {
                    BuilderTool.DRAW_ROAD -> when (state.roadDrawMode) {
                        RoadDrawMode.STRAIGHT -> "DRAG IN 3D TO BUILD STRAIGHT ROAD"
                        RoadDrawMode.CURVE -> when (curveStage) {
                            1 -> "STEP 2/3: TAP OR DRAG CURVE BEND"
                            2 -> "STEP 3/3: TAP OR DRAG CURVE END"
                            else -> "STEP 1/3: TAP START (OR DRAG START→BEND)"
                        }
                        RoadDrawMode.FREEFORM -> "DRAW SMOOTH ROAD DIRECTLY IN 3D"
                    }
                    BuilderTool.PLACE_BUILDING -> if (state.snapConfig.snapBuildingToRoad) "TAP GROUND • AUTO-ALIGNS TO NEAREST ROAD" else "TAP GROUND TO PLACE / DRAG BUILDING"
                    BuilderTool.IMPORT_GLB -> if (state.importedGlbModels.isEmpty()) "TAP FILE .GLB/.ZIP TO LOAD YOUR 3D MAP" else "TAP MAP TO SELECT OR PLACE 3D GLB"
                    BuilderTool.SET_SPAWN -> "TAP ANYWHERE IN 3D TO SET CAR SPAWN POINT"
                    BuilderTool.UPGRADE_ROAD -> "TAP ANY ROAD IN 3D TO UPGRADE TO ${state.roadType.shortLabel}"
                    BuilderTool.BULLDOZE -> "TAP ANY ROAD, BUILDING, OR GLB TO DEMOLISH"
                    BuilderTool.PAN_MAP -> if (pan3dMode) "DRAG TO PAN 3D • DOUBLE-TAP CENTER" else "DRAG TO ORBIT 3D • 2-FINGER PAN/ZOOM"
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(TelemetrySurfaceGlass)
                        .border(
                            1.dp,
                            if (liveMeasureBadge != null) SignalAmber.copy(alpha = 0.85f) else ApexCyan.copy(alpha = 0.5f),
                            RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val mBadge = if (state.customWorld.customModels.isNotEmpty()) " • ${state.customWorld.customModels.size}M" else ""
                    Text(
                        text = "${state.currentMapName.uppercase()} • ${state.customWorld.roads.size}R • ${state.customWorld.intersections.size}J • ${state.customWorld.buildings.size}B$mBadge",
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
                        color = if (liveMeasureBadge != null) SignalAmber else ApexCyan,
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
                    icon = Icons.Rounded.EditRoad,
                    label = "Roads",
                    selected = state.builderTool == BuilderTool.DRAW_ROAD,
                    accent = ApexCyan,
                    tag = "tool_draw_road",
                    onClick = { onSelectTool(BuilderTool.DRAW_ROAD) }
                )
                BuilderToolButton(
                    icon = Icons.Rounded.Apartment,
                    label = "Buildings",
                    selected = state.builderTool == BuilderTool.PLACE_BUILDING,
                    accent = ApexOrange,
                    tag = "tool_place_building",
                    onClick = { onSelectTool(BuilderTool.PLACE_BUILDING) }
                )
                BuilderToolButton(
                    icon = Icons.Rounded.ViewInAr,
                    label = "3D GLB",
                    selected = state.builderTool == BuilderTool.IMPORT_GLB,
                    accent = ApexCyan,
                    tag = "tool_import_glb",
                    onClick = { onSelectTool(BuilderTool.IMPORT_GLB) }
                )
                BuilderToolButton(
                    icon = Icons.Rounded.Flag,
                    label = "Car Spawn",
                    selected = state.builderTool == BuilderTool.SET_SPAWN,
                    accent = ThrottleEmerald,
                    tag = "tool_set_spawn",
                    onClick = { onSelectTool(BuilderTool.SET_SPAWN) }
                )
                BuilderToolButton(
                    icon = Icons.Rounded.AutoFixHigh,
                    label = "Upgrade",
                    selected = state.builderTool == BuilderTool.UPGRADE_ROAD,
                    accent = ThrottleEmerald,
                    tag = "tool_upgrade_road",
                    onClick = { onSelectTool(BuilderTool.UPGRADE_ROAD) }
                )
                BuilderToolButton(
                    icon = Icons.Rounded.Construction,
                    label = "Bulldoze",
                    selected = state.builderTool == BuilderTool.BULLDOZE,
                    accent = BrakeCrimson,
                    tag = "tool_bulldoze",
                    onClick = { onSelectTool(BuilderTool.BULLDOZE) }
                )
                BuilderToolButton(
                    icon = Icons.Rounded.OpenWith,
                    label = "Camera",
                    selected = state.builderTool == BuilderTool.PAN_MAP,
                    accent = SignalAmber,
                    tag = "tool_pan_map",
                    onClick = { onSelectTool(BuilderTool.PAN_MAP) }
                )
                BuilderToolButton(
                    icon = Icons.Rounded.FolderOpen,
                    label = "Files/Save",
                    selected = state.isWorldFileSheetOpen,
                    accent = ApexOrange,
                    tag = "builder_files_button",
                    onClick = onOpenFiles
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SmallSquareIconButton(
                        icon = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo step",
                        tint = if (state.canUndo) CrispWhite else MutedSlate.copy(alpha = 0.45f),
                        tag = "builder_undo_button",
                        modifier = Modifier.weight(1f),
                        onClick = onUndo
                    )
                    SmallSquareIconButton(
                        icon = Icons.AutoMirrored.Rounded.Redo,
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
                    icon = Icons.Rounded.DirectionsCar,
                    label = "DRIVE HERE",
                    accent = ThrottleEmerald,
                    tag = "builder_drive_here_button",
                    onClick = onDriveHere
                )
                BuilderActionPill(
                    icon = Icons.Rounded.Public,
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
                    icon = Icons.Rounded.AddRoad,
                    label = "Snap",
                    enabled = state.snapConfig.snapToRoads,
                    accent = ThrottleEmerald,
                    tag = "toggle_snap_roads",
                    onClick = onToggleSnapRoads
                )
                SnapToggleChip(
                    icon = Icons.Rounded.Straighten,
                    label = "45°",
                    enabled = state.snapConfig.snapAngle,
                    accent = ApexCyan,
                    tag = "toggle_snap_angle",
                    onClick = onToggleSnapAngle
                )
                SnapToggleChip(
                    icon = Icons.Rounded.GridOn,
                    label = "Grid",
                    enabled = state.snapConfig.snapToGrid,
                    accent = SignalAmber,
                    tag = "toggle_snap_grid",
                    onClick = onToggleSnapToGrid
                )
                SnapToggleChip(
                    icon = Icons.Rounded.HomeWork,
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
                    hasSelectedBuilding = selectedBuilding != null || selectedGlb != null,
                    stepTargetBuilding = stepTargetBuilding,
                    onToggleTarget = { stepTargetBuilding = !stepTargetBuilding },
                    onCycleStepSize = onCycleStepSize,
                    onStepRelative = { fwd, right -> stepRelative(fwd, right) }
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    BuilderTogglePill(
                        icon = if (pan3dMode) Icons.Rounded.OpenWith else Icons.Rounded.ViewInAr,
                        label = if (pan3dMode) "3D PAN" else "3D ORBIT",
                        accent = if (pan3dMode) ApexCyan else ApexOrange,
                        tag = "toggle_3d_move_orbit",
                        onClick = { pan3dMode = !pan3dMode }
                    )
                    BuilderTogglePill(
                        icon = Icons.Rounded.CenterFocusStrong,
                        label = "CENTER 3D",
                        accent = CrispWhite,
                        tag = "reset_3d_view_button",
                        onClick = onResetBuilderView
                    )
                }
            }

            // BOTTOM-RIGHT: Car Spawn Inspector OR GLB Loader & Inspector OR Test Buildings Customizer Panel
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
            } else if (state.builderTool == BuilderTool.IMPORT_GLB ||
                (selectedGlb != null && state.builderTool != BuilderTool.BULLDOZE)
            ) {
                GlbModelManagerPanel(
                    models = state.importedGlbModels,
                    activeModelId = state.activeGlbModelId,
                    selectedPlacement = selectedGlb,
                    templateScale = state.glbTemplateScale,
                    templateYawRad = state.glbTemplateYawRad,
                    isImporting = state.isImportingGlb,
                    statusMessage = state.glbImportStatusMessage,
                    onPickPackageFile = onPickGlbPackageFile,
                    onImportUrl = onImportGlbUrl,
                    onSelectModel = onSelectGlbLibraryModel,
                    onDeleteLibraryModel = onDeleteGlbLibraryModel,
                    onDropAtCenter = onPlaceActiveGlbAtCenter,
                    onDuplicate = onDuplicateSelectedGlb,
                    onUpdate = onUpdateSelectedGlb,
                    onDeletePlacement = onDeleteSelectedGlb,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .width(246.dp)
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
                        .width(216.dp)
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
            icon = Icons.Rounded.ArrowUpward,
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
                icon = Icons.Rounded.ArrowDownward,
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
            Text(
                text = if (hasSelection) "EDIT ${building.label.uppercase()}" else "BUILDINGS",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = ApexOrange,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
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
                            imageVector = Icons.Rounded.ContentCopy,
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TestBuildingPresets.all.forEach { preset ->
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

private fun isPointInGlbPlacement(m: CustomGlbPlacement, wx: Float, wz: Float): Boolean {
    val dx = wx - m.x
    val dz = wz - m.z
    val c = cos(m.yawRad)
    val s = sin(m.yawRad)
    val lx = dx * c - dz * s
    val lz = dx * s + dz * c
    return abs(lx) <= m.effectiveWidth * 0.5f + 2.4f && abs(lz) <= m.effectiveLength * 0.5f + 2.4f
}

private fun hypot2(dx: Float, dz: Float): Float = sqrt(dx * dx + dz * dz)

@Composable
private fun GlbModelManagerPanel(
    models: List<ImportedGlbSummary>,
    activeModelId: String?,
    selectedPlacement: CustomGlbPlacement?,
    templateScale: Float,
    templateYawRad: Float,
    isImporting: Boolean,
    statusMessage: String?,
    onPickPackageFile: () -> Unit,
    onImportUrl: (String) -> Unit,
    onSelectModel: (String) -> Unit,
    onDeleteLibraryModel: (String) -> Unit,
    onDropAtCenter: () -> Unit,
    onDuplicate: () -> Unit,
    onUpdate: ((CustomGlbPlacement) -> CustomGlbPlacement) -> Unit,
    onDeletePlacement: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeScale = selectedPlacement?.scale ?: templateScale
    val activeYawRad = selectedPlacement?.yawRad ?: templateYawRad
    val deg = ((Math.toDegrees(activeYawRad.toDouble()).toFloat() % 360f) + 360f) % 360f
    var showUrlBox by remember { mutableStateOf(false) }
    var urlInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(TelemetrySurfaceGlass)
            .border(1.2.dp, ApexCyan.copy(alpha = 0.72f), RoundedCornerShape(14.dp))
            .padding(horizontal = 9.dp, vertical = 8.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (selectedPlacement != null) "EDIT ${selectedPlacement.label.uppercase()}" else "3D GLB LOADER",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = ApexCyan,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (selectedPlacement != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(ApexCyan.copy(alpha = 0.22f))
                            .border(1.dp, ApexCyan.copy(alpha = 0.7f), RoundedCornerShape(7.dp))
                            .clickable(onClick = onDuplicate)
                            .testTag("duplicate_glb_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate 3D GLB", tint = ApexCyan, modifier = Modifier.size(14.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(BrakeCrimson.copy(alpha = 0.25f))
                            .clickable(onClick = onDeletePlacement)
                            .testTag("delete_selected_glb_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete 3D GLB", tint = BrakeCrimson, modifier = Modifier.size(15.dp))
                    }
                }
            }
        }

        // Primary Import Actions: Local Device File (.glb / .zip up to 256MB) + Direct HTTPS URL
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1.15f)
                    .defaultMinSize(minHeight = 36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(ApexCyan.copy(alpha = if (isImporting) 0.12f else 0.26f))
                    .border(1.2.dp, ApexCyan, RoundedCornerShape(9.dp))
                    .clickable(enabled = !isImporting, onClick = onPickPackageFile)
                    .padding(horizontal = 6.dp, vertical = 5.dp)
                    .testTag("import_glb_zip_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Rounded.UploadFile, contentDescription = "Import local GLB or ZIP", tint = CrispWhite, modifier = Modifier.size(14.dp))
                Text(
                    text = " FILE .GLB/.ZIP",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = CrispWhite,
                    maxLines = 1
                )
            }
            Row(
                modifier = Modifier
                    .weight(0.85f)
                    .defaultMinSize(minHeight = 36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (showUrlBox) SignalAmber.copy(alpha = 0.28f) else ApexOrange.copy(alpha = 0.22f))
                    .border(1.2.dp, if (showUrlBox) SignalAmber else ApexOrange, RoundedCornerShape(9.dp))
                    .clickable(enabled = !isImporting) { showUrlBox = !showUrlBox }
                    .padding(horizontal = 6.dp, vertical = 5.dp)
                    .testTag("toggle_import_glb_url_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Rounded.CloudDownload, contentDescription = "Import GLB from URL", tint = CrispWhite, modifier = Modifier.size(14.dp))
                Text(
                    text = " URL",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = CrispWhite,
                    maxLines = 1
                )
            }
        }

        if (showUrlBox) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color(0xFF131A26))
                    .border(1.dp, ApexOrange.copy(alpha = 0.65f), RoundedCornerShape(9.dp))
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    singleLine = true,
                    placeholder = { Text("https://.../map.glb or .zip", fontSize = 9.sp, color = MutedSlate) },
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 10.sp, color = CrispWhite),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ApexCyan,
                        unfocusedBorderColor = BorderSubtle,
                        cursorColor = ApexCyan
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("glb_url_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 30.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(ThrottleEmerald.copy(alpha = 0.28f))
                            .border(1.dp, ThrottleEmerald, RoundedCornerShape(7.dp))
                            .clickable(enabled = !isImporting && urlInput.isNotBlank()) {
                                showUrlBox = false
                                onImportUrl(urlInput)
                            }
                            .testTag("glb_url_download_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("DOWNLOAD", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = CrispWhite)
                    }
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 30.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color(0xFF1F2937))
                            .border(1.dp, BorderSubtle, RoundedCornerShape(7.dp))
                            .clickable { showUrlBox = false }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("CANCEL", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MutedSlate)
                    }
                }
            }
        }

        if (isImporting) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = ApexCyan,
                trackColor = BorderSubtle
            )
        }

        if (!statusMessage.isNullOrBlank()) {
            val isErr = statusMessage.startsWith("Import error")
            val bannerCol = when {
                isImporting -> ApexCyan
                isErr -> BrakeCrimson
                else -> ThrottleEmerald
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(bannerCol.copy(alpha = 0.22f))
                    .border(1.dp, bannerCol, RoundedCornerShape(8.dp))
                    .padding(horizontal = 7.dp, vertical = 4.dp)
            ) {
                Text(
                    text = statusMessage,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CrispWhite,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (models.isEmpty()) {
            Text(
                text = "Load any .glb or .zip (GLB + PNGs) straight from device storage or URL — supports 100-150 MB+ full maps at 1:1 driveable scale.",
                fontSize = 9.sp,
                color = MutedSlate,
                lineHeight = 12.sp
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                models.forEach { summary ->
                    val isSelected = summary.modelId == activeModelId
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) ApexCyan.copy(alpha = 0.26f) else Color(0xFF1A2230))
                            .border(1.dp, if (isSelected) ApexCyan else BorderSubtle, RoundedCornerShape(8.dp))
                            .clickable { onSelectModel(summary.modelId) }
                            .padding(start = 7.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                            .testTag("glb_model_chip_${summary.modelId}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Column {
                            Text(
                                text = summary.name.take(16),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = CrispWhite,
                                maxLines = 1
                            )
                            Text(
                                text = "${summary.triangleCount}t • ${summary.textureCount}tex",
                                fontSize = 8.sp,
                                color = MutedSlate
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .clickable { onDeleteLibraryModel(summary.modelId) }
                                .testTag("remove_glb_library_${summary.modelId}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove imported GLB", tint = MutedSlate, modifier = Modifier.size(12.dp))
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tap map or drop:",
                    fontSize = 9.sp,
                    color = MutedSlate
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(ThrottleEmerald.copy(alpha = 0.25f))
                        .border(1.dp, ThrottleEmerald, RoundedCornerShape(7.dp))
                        .clickable(onClick = onDropAtCenter)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("drop_glb_at_center_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("+ DROP GLB", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = CrispWhite)
                }
            }

            if (selectedPlacement != null) {
                val isSolid = selectedPlacement.solidCollision
                val activeOffsetY = selectedPlacement.offsetY
                val sizeLabel = "${selectedPlacement.effectiveWidth.roundToInt()}×${selectedPlacement.effectiveLength.roundToInt()}×${selectedPlacement.effectiveHeight.roundToInt()}m"

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSolid) ApexOrange.copy(alpha = 0.18f) else ThrottleEmerald.copy(alpha = 0.20f))
                        .border(1.dp, if (isSolid) ApexOrange else ThrottleEmerald, RoundedCornerShape(8.dp))
                        .clickable { onUpdate { m -> m.copy(solidCollision = !m.solidCollision) } }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                        .testTag("toggle_glb_collision_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = "Collision Mode",
                            tint = if (isSolid) ApexOrange else ThrottleEmerald,
                            modifier = Modifier.size(13.dp)
                        )
                        Column {
                            Text(
                                text = if (isSolid) "MODE: SOLID PROP" else "MODE: DRIVEABLE MAP",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = CrispWhite
                            )
                            Text(
                                text = sizeLabel,
                                fontSize = 8.sp,
                                color = MutedSlate
                            )
                        }
                    }
                    Text(
                        text = if (isSolid) "BOX" else "DRIVE",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isSolid) ApexOrange else ThrottleEmerald
                    )
                }

                // Vertical Ground Alignment (Height Y)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val yDisp = (activeOffsetY * 10f).roundToInt() / 10f
                    Text(
                        text = "Ground Y: ${yDisp}m",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CrispWhite
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(ThrottleEmerald.copy(alpha = 0.22f))
                                .border(1.dp, ThrottleEmerald, RoundedCornerShape(5.dp))
                                .clickable {
                                    onUpdate { m ->
                                        val auto = if (abs(m.suggestedOffsetY) > 0.05f) m.suggestedOffsetY * m.scale else 0f
                                        m.copy(offsetY = auto)
                                    }
                                }
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                                .testTag("auto_ground_glb_button")
                        ) {
                            Text("AUTO", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = ThrottleEmerald)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color(0xFF1E293B))
                                .border(1.dp, BorderSubtle, RoundedCornerShape(5.dp))
                                .clickable { onUpdate { m -> m.copy(offsetY = 0f) } }
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                                .testTag("zero_ground_glb_button")
                        ) {
                            Text("0m", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = ApexCyan)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(-10f to "-10", -1f to "-1", 1f to "+1", 10f to "+10").forEach { (delta, lbl) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color(0xFF1E293B))
                                .border(1.dp, BorderSubtle, RoundedCornerShape(5.dp))
                                .clickable { onUpdate { m -> m.copy(offsetY = m.offsetY + delta) } }
                                .padding(vertical = 2.dp)
                                .testTag("nudge_glb_y_$lbl"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(lbl, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = CrispWhite)
                        }
                    }
                }
                val yMin = minOf(-80f, activeOffsetY - 10f).coerceAtLeast(-500f)
                val yMax = maxOf(80f, activeOffsetY + 10f).coerceAtMost(500f)
                Slider(
                    value = activeOffsetY.coerceIn(yMin, yMax),
                    onValueChange = { v -> onUpdate { it.copy(offsetY = v) } },
                    valueRange = yMin..yMax,
                    modifier = Modifier.height(20.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = ThrottleEmerald,
                        activeTrackColor = ThrottleEmerald,
                        inactiveTrackColor = BorderSubtle
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Scale: ${((activeScale * 100f).roundToInt() / 100f)}x",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CrispWhite
                )
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF1E293B))
                            .border(1.dp, BorderSubtle, RoundedCornerShape(5.dp))
                            .clickable { onUpdate { m -> m.copy(scale = (m.scale * 0.5f).coerceAtLeast(0.05f)) } }
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                            .testTag("halve_glb_scale")
                    ) {
                        Text("÷2", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = CrispWhite)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF1E293B))
                            .border(1.dp, BorderSubtle, RoundedCornerShape(5.dp))
                            .clickable { onUpdate { m -> m.copy(scale = 1.0f) } }
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                            .testTag("reset_glb_scale_1x")
                    ) {
                        Text("1:1", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = ApexCyan)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF1E293B))
                            .border(1.dp, BorderSubtle, RoundedCornerShape(5.dp))
                            .clickable { onUpdate { m -> m.copy(scale = (m.scale * 2f).coerceAtMost(200f)) } }
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                            .testTag("double_glb_scale")
                    ) {
                        Text("×2", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = ApexOrange)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF1E293B))
                            .border(1.dp, BorderSubtle, RoundedCornerShape(5.dp))
                            .clickable { onUpdate { m -> m.copy(scale = (m.scale * 5f).coerceAtMost(200f)) } }
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                            .testTag("quintuple_glb_scale")
                    ) {
                        Text("×5", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = ThrottleEmerald)
                    }
                }
            }
            val scaleSliderMax = maxOf(25.0f, activeScale).coerceAtMost(200.0f)
            Slider(
                value = activeScale.coerceIn(0.05f, scaleSliderMax),
                onValueChange = { v -> onUpdate { it.copy(scale = v) } },
                valueRange = 0.05f..scaleSliderMax,
                modifier = Modifier.height(20.dp),
                colors = SliderDefaults.colors(
                    thumbColor = ApexCyan,
                    activeTrackColor = ApexCyan,
                    inactiveTrackColor = BorderSubtle
                )
            )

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
                            .clickable { onUpdate { m -> m.copy(yawRad = m.yawRad - (PI.toFloat() / 4f)) } }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .testTag("rotate_glb_ccw45")
                    ) {
                        Text("-45°", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = ApexCyan)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF1E293B))
                            .border(1.dp, BorderSubtle, RoundedCornerShape(5.dp))
                            .clickable { onUpdate { m -> m.copy(yawRad = m.yawRad + (PI.toFloat() / 4f)) } }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .testTag("rotate_glb_cw45")
                    ) {
                        Text("+45°", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = ApexCyan)
                    }
                }
            }
            Slider(
                value = deg.coerceIn(0f, 360f),
                onValueChange = { d ->
                    val rad = Math.toRadians(d.toDouble()).toFloat()
                    onUpdate { it.copy(yawRad = rad) }
                },
                valueRange = 0f..360f,
                modifier = Modifier.height(20.dp),
                colors = SliderDefaults.colors(
                    thumbColor = ApexCyan,
                    activeTrackColor = ApexCyan,
                    inactiveTrackColor = BorderSubtle
                )
            )
        }
    }
}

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
            text = "Tap any street or GLB surface in 3D to move spawn. Press DRIVE HERE to launch from this spot.",
            fontSize = 8.sp,
            color = MutedSlate,
            lineHeight = 11.sp
        )
    }
}

