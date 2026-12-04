package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.GlbModelRepository
import com.example.data.SettingsRepository
import com.example.physics.AtmospherePreset
import com.example.physics.BuilderSnapConfig
import com.example.physics.BuilderTool
import com.example.physics.BuildingPreset
import com.example.physics.CameraMode
import com.example.physics.CarLivery
import com.example.physics.CarPreset
import com.example.physics.CharacterInputs
import com.example.physics.ControlInputs
import com.example.physics.ControlScheme
import com.example.physics.CustomBuilding
import com.example.physics.CustomGlbPlacement
import com.example.physics.CustomWorldData
import com.example.physics.DriveMode
import com.example.physics.EnhancedGraphicsPreset
import com.example.physics.GraphicsSettings
import com.example.physics.ImportedGlbSummary
import com.example.physics.ParsedGlbModel
import com.example.physics.PlayerMode
import com.example.physics.RoadDrawMode
import com.example.physics.RoadNetworkGenerator
import com.example.physics.RoadPolyline
import com.example.physics.RoadType
import com.example.physics.SavedWorldSummary
import com.example.physics.TelemetryState
import com.example.physics.TestWorldTemplates
import com.example.physics.TuningParams
import com.example.physics.Vec2
import com.example.physics.WeaponType
import com.example.physics.WorldMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.InputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.round
import kotlin.math.sin

data class RacingUiState(
    val telemetry: TelemetryState = TelemetryState(),
    val driveMode: DriveMode = DriveMode.TRACK,
    val controlScheme: ControlScheme = ControlScheme.BUTTONS,
    val cameraMode: CameraMode = CameraMode.FREE_ORBIT,
    val livery: CarLivery = CarLivery.PATROL_SPEC,
    val tuning: TuningParams = TuningParams(),
    val settings: GraphicsSettings = GraphicsSettings(),
    val playerMode: PlayerMode = PlayerMode.DRIVING,
    val worldMode: WorldMode = WorldMode.PROVING_GROUND,
    val customWorld: CustomWorldData = CustomWorldData(),
    val isWorldBuilderOpen: Boolean = false,
    val builderTool: BuilderTool = BuilderTool.DRAW_ROAD,
    val roadDrawMode: RoadDrawMode = RoadDrawMode.STRAIGHT,
    val roadType: RoadType = RoadType.TWO_LANE,
    val snapConfig: BuilderSnapConfig = BuilderSnapConfig(),
    val stepSizeMeters: Float = 10f,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val selectedBuildingId: Long? = null,
    val buildingTemplate: CustomBuilding = CustomBuilding(
        id = 0L,
        x = 0f,
        z = 0f,
        width = 14f,
        length = 10f,
        height = 14f,
        yawRad = 0f,
        colorIndex = 0,
        label = "Custom"
    ),
    val currentMapName: String = "My Map",
    val savedWorlds: List<SavedWorldSummary> = emptyList(),
    val importedGlbModels: List<ImportedGlbSummary> = emptyList(),
    val activeGlbModelId: String? = null,
    val selectedGlbPlacementId: Long? = null,
    val glbTemplateScale: Float = 1.0f,
    val glbTemplateYawRad: Float = 0f,
    val glbImportStatusMessage: String? = null,
    val isImportingGlb: Boolean = false,
    val isWorldFileSheetOpen: Boolean = false,
    val fileStatusMessage: String? = null,
    val isMuted: Boolean = false,
    val isTuningOpen: Boolean = false,
    val isSettingsOpen: Boolean = false,
    val isEnhancedGraphicsOpen: Boolean = false,
    val equippedWeapon: WeaponType = WeaponType.UNARMED,
    val isWeaponWheelOpen: Boolean = false
)

class RacingViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = SettingsRepository(application)
    private val glbRepo = GlbModelRepository(application)

    private val initialCustomWorld = repo.loadCustomWorld()
    private val initialGlbModels = glbRepo.listImportedModels()
    private var nextEntityId: Long = computeNextId(initialCustomWorld)

    private val undoHistory = ArrayDeque<CustomWorldData>()
    private val redoHistory = ArrayDeque<CustomWorldData>()

    private val _uiState = MutableStateFlow(
        RacingUiState(
            driveMode = repo.loadDriveMode(),
            controlScheme = repo.loadControlScheme(),
            cameraMode = CameraMode.FREE_ORBIT,
            livery = repo.loadLivery(),
            tuning = repo.loadTuning(),
            settings = repo.loadGraphicsSettings(),
            worldMode = repo.loadWorldMode(),
            customWorld = initialCustomWorld,
            currentMapName = repo.loadCurrentMapName(),
            savedWorlds = repo.listSavedWorldFiles(),
            importedGlbModels = initialGlbModels,
            activeGlbModelId = initialGlbModels.firstOrNull()?.modelId,
            isMuted = repo.loadMuted()
        )
    )
    val uiState: StateFlow<RacingUiState> = _uiState.asStateFlow()

    @Volatile var leftPressed: Boolean = false
    @Volatile var rightPressed: Boolean = false
    @Volatile var tiltSteer: Float = 0f
    @Volatile var keySteer: Float = 0f

    @Volatile var touchThrottle: Float = 0f
    @Volatile var keyThrottle: Float = 0f
    @Volatile var touchBrake: Float = 0f
    @Volatile var keyBrake: Float = 0f
    @Volatile var touchHandbrake: Boolean = false
    @Volatile var keyHandbrake: Boolean = false

    // Character on-foot inputs
    @Volatile var charJoyX: Float = 0f
    @Volatile var charJoyY: Float = 0f
    @Volatile var charWalkPressed: Boolean = false
    @Volatile var charRunPressed: Boolean = false
    @Volatile var charBackPressed: Boolean = false
    @Volatile var charTurnLeftPressed: Boolean = false
    @Volatile var charTurnRightPressed: Boolean = false
    @Volatile var charFireHeld: Boolean = false
    @Volatile var keyCharSprint: Boolean = false

    fun buildControlInputs(): ControlInputs {
        if (_uiState.value.playerMode == PlayerMode.ON_FOOT || _uiState.value.isWorldBuilderOpen) {
            return ControlInputs()
        }
        val scheme = _uiState.value.controlScheme
        val buttonSteer = (if (rightPressed) 1f else 0f) - (if (leftPressed) 1f else 0f)
        val activeSteer = when {
            keySteer != 0f -> keySteer
            scheme == ControlScheme.BUTTONS -> buttonSteer
            scheme == ControlScheme.TILT -> tiltSteer
            else -> 0f
        }.coerceIn(-1f, 1f)

        return ControlInputs(
            steer = activeSteer,
            throttle = maxOf(touchThrottle, keyThrottle).coerceIn(0f, 1f),
            brake = maxOf(touchBrake, keyBrake).coerceIn(0f, 1f),
            handbrake = touchHandbrake || keyHandbrake
        )
    }

    fun buildCharacterInputs(): CharacterInputs {
        if (_uiState.value.isWorldBuilderOpen) return CharacterInputs()
        val fwdFromButtons = when {
            charRunPressed || charWalkPressed -> 1f
            charBackPressed -> -1f
            else -> 0f
        }
        val fwdFromKeys = when {
            keyThrottle > 0.1f -> 1f
            keyBrake > 0.1f -> -1f
            else -> 0f
        }
        val turnFromButtons = (if (charTurnRightPressed) 1f else 0f) - (if (charTurnLeftPressed) 1f else 0f)
        val turn = if (keySteer != 0f) keySteer else turnFromButtons
        val sprint = charRunPressed || keyCharSprint

        return CharacterInputs(
            moveForward = if (fwdFromKeys != 0f) fwdFromKeys else fwdFromButtons,
            turn = turn.coerceIn(-1f, 1f),
            joyX = charJoyX.coerceIn(-1f, 1f),
            joyY = charJoyY.coerceIn(-1f, 1f),
            sprint = sprint,
            equippedWeapon = _uiState.value.equippedWeapon,
            fireHeld = charFireHeld
        )
    }

    fun clearAllInputs() {
        leftPressed = false; rightPressed = false
        touchThrottle = 0f; touchBrake = 0f; touchHandbrake = false
        charJoyX = 0f; charJoyY = 0f
        charWalkPressed = false; charRunPressed = false; charBackPressed = false
        charTurnLeftPressed = false; charTurnRightPressed = false
        charFireHeld = false
    }

    fun updateTelemetry(telemetry: TelemetryState) {
        _uiState.update {
            it.copy(
                telemetry = telemetry,
                playerMode = telemetry.playerMode,
                isWeaponWheelOpen = if (telemetry.playerMode == PlayerMode.DRIVING) false else it.isWeaponWheelOpen
            )
        }
    }

    fun openWeaponWheel() {
        clearAllInputs()
        _uiState.update { it.copy(isWeaponWheelOpen = true) }
    }

    fun closeWeaponWheel() {
        _uiState.update { it.copy(isWeaponWheelOpen = false) }
    }

    fun selectWeapon(weapon: WeaponType) {
        _uiState.update { it.copy(equippedWeapon = weapon, isWeaponWheelOpen = false) }
    }

    fun cycleDriveMode() {
        val all = DriveMode.entries
        _uiState.update { state ->
            val next = all[(all.indexOf(state.driveMode) + 1) % all.size]
            repo.saveDriveMode(next)
            state.copy(driveMode = next)
        }
    }

    fun setDriveMode(mode: DriveMode) {
        repo.saveDriveMode(mode)
        _uiState.update { it.copy(driveMode = mode) }
    }

    fun cycleControlScheme() {
        val all = ControlScheme.entries
        _uiState.update { state ->
            val next = all[(all.indexOf(state.controlScheme) + 1) % all.size]
            leftPressed = false
            rightPressed = false
            tiltSteer = 0f
            repo.saveControlScheme(next)
            state.copy(controlScheme = next)
        }
    }

    fun setControlScheme(scheme: ControlScheme) {
        leftPressed = false
        rightPressed = false
        tiltSteer = 0f
        repo.saveControlScheme(scheme)
        _uiState.update { it.copy(controlScheme = scheme) }
    }

    fun setLivery(livery: CarLivery) {
        repo.saveLivery(livery)
        _uiState.update { it.copy(livery = livery) }
    }

    fun selectCarPreset(preset: CarPreset) {
        updateTuning { it.copy(carPreset = preset) }
    }

    fun updateTuning(transform: (TuningParams) -> TuningParams) {
        _uiState.update { state ->
            val updated = transform(state.tuning)
            repo.saveTuning(updated)
            state.copy(tuning = updated)
        }
    }

    fun resetTuningDefaults() {
        val defaults = TuningParams()
        repo.saveTuning(defaults)
        _uiState.update { it.copy(tuning = defaults) }
    }

    fun updateSettings(transform: (GraphicsSettings) -> GraphicsSettings) {
        _uiState.update { state ->
            val updated = transform(state.settings)
            repo.saveGraphicsSettings(updated)
            state.copy(settings = updated)
        }
    }

    fun selectAtmosphere(preset: AtmospherePreset) {
        updateSettings {
            it.copy(
                atmosphere = preset,
                sunElevationDeg = preset.defaultElevationDeg,
                sunAzimuthDeg = preset.defaultAzimuthDeg
            )
        }
    }

    fun applyEnhancedGraphicsPreset(preset: EnhancedGraphicsPreset) {
        updateSettings { it.withEnhancedPreset(preset) }
    }

    fun resetSettingsDefaults() {
        val defaults = GraphicsSettings()
        repo.saveGraphicsSettings(defaults)
        _uiState.update { it.copy(settings = defaults) }
    }

    fun toggleMute() {
        _uiState.update { state ->
            val next = !state.isMuted
            repo.saveMuted(next)
            state.copy(isMuted = next)
        }
    }

    fun setMuted(muted: Boolean) {
        repo.saveMuted(muted)
        _uiState.update { it.copy(isMuted = muted) }
    }

    fun setTuningOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                isTuningOpen = open,
                isSettingsOpen = if (open) false else it.isSettingsOpen,
                isEnhancedGraphicsOpen = if (open) false else it.isEnhancedGraphicsOpen
            )
        }
    }

    fun setSettingsOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                isSettingsOpen = open,
                isTuningOpen = if (open) false else it.isTuningOpen,
                isEnhancedGraphicsOpen = if (!open) false else it.isEnhancedGraphicsOpen
            )
        }
    }

    fun setEnhancedGraphicsOpen(open: Boolean) {
        _uiState.update { it.copy(isEnhancedGraphicsOpen = open) }
    }

    // ---- World Builder Actions ----

    fun openWorldBuilder() {
        clearAllInputs()
        _uiState.update { state ->
            repo.saveWorldMode(WorldMode.CUSTOM_WORLD)
            state.copy(
                worldMode = WorldMode.CUSTOM_WORLD,
                isWorldBuilderOpen = true,
                isTuningOpen = false,
                isSettingsOpen = false,
                isEnhancedGraphicsOpen = false,
                isWorldFileSheetOpen = false,
                savedWorlds = repo.listSavedWorldFiles()
            )
        }
    }

    fun closeWorldBuilderAndDriveCustomWorld() {
        clearAllInputs()
        _uiState.update { state ->
            repo.saveWorldMode(WorldMode.CUSTOM_WORLD)
            state.copy(
                worldMode = WorldMode.CUSTOM_WORLD,
                isWorldBuilderOpen = false,
                isWorldFileSheetOpen = false,
                selectedBuildingId = null,
                selectedGlbPlacementId = null
            )
        }
    }

    fun switchToTestTrack() {
        clearAllInputs()
        _uiState.update { state ->
            repo.saveWorldMode(WorldMode.PROVING_GROUND)
            state.copy(
                worldMode = WorldMode.PROVING_GROUND,
                isWorldBuilderOpen = false,
                isWorldFileSheetOpen = false,
                selectedBuildingId = null
            )
        }
    }

    fun toggleWorldModeInPlay() {
        clearAllInputs()
        _uiState.update { state ->
            val next = if (state.worldMode == WorldMode.PROVING_GROUND) {
                WorldMode.CUSTOM_WORLD
            } else {
                WorldMode.PROVING_GROUND
            }
            repo.saveWorldMode(next)
            state.copy(worldMode = next)
        }
    }

    fun setBuilderTool(tool: BuilderTool) {
        _uiState.update { it.copy(builderTool = tool) }
    }

    fun setRoadDrawMode(mode: RoadDrawMode) {
        _uiState.update { it.copy(roadDrawMode = mode, builderTool = BuilderTool.DRAW_ROAD) }
    }

    fun setRoadType(type: RoadType) {
        _uiState.update { it.copy(roadType = type) }
    }

    fun toggleSnapRoads() {
        _uiState.update { it.copy(snapConfig = it.snapConfig.copy(snapToRoads = !it.snapConfig.snapToRoads)) }
    }

    fun toggleSnapAngle() {
        _uiState.update { it.copy(snapConfig = it.snapConfig.copy(snapAngle = !it.snapConfig.snapAngle)) }
    }

    fun toggleSnapToGrid() {
        _uiState.update { it.copy(snapConfig = it.snapConfig.copy(snapToGrid = !it.snapConfig.snapToGrid)) }
    }

    fun toggleSnapBuildingToRoad() {
        _uiState.update { it.copy(snapConfig = it.snapConfig.copy(snapBuildingToRoad = !it.snapConfig.snapBuildingToRoad)) }
    }

    fun cycleStepSize() {
        _uiState.update { state ->
            val next = when (state.stepSizeMeters.toInt()) {
                5 -> 10f
                10 -> 20f
                else -> 5f
            }
            state.copy(stepSizeMeters = next)
        }
    }

    fun commitRoadPoints(
        rawPoints: List<Vec2>,
        roadType: RoadType = _uiState.value.roadType,
        alreadyProcessed: Boolean = false
    ) {
        val state = _uiState.value
        val current = state.customWorld
        val finalPoints = if (alreadyProcessed) {
            rawPoints
        } else {
            val processedRaw = if (state.snapConfig.snapToGrid) {
                rawPoints.map { snapVec(it, 5f) }
            } else {
                rawPoints
            }
            RoadNetworkGenerator.smoothAndSimplifyStroke(
                rawPoints = processedRaw,
                existingRoads = if (state.snapConfig.snapToRoads) current.roads else emptyList(),
                roadWidth = roadType.widthMeters
            )
        }
        if (finalPoints.size < 2) return

        pushUndo(current)
        val newRoad = RoadPolyline(
            id = nextEntityId++,
            points = finalPoints,
            width = roadType.widthMeters,
            roadType = roadType
        )
        val newRoads = current.roads + newRoad
        val newIntersections = RoadNetworkGenerator.detectIntersections(newRoads)
        val updated = current.copy(
            roads = newRoads,
            intersections = newIntersections,
            version = current.version + 1
        )
        repo.saveCustomWorld(updated, state.currentMapName)
        _uiState.update {
            it.copy(
                customWorld = updated,
                canUndo = undoHistory.isNotEmpty(),
                canRedo = redoHistory.isNotEmpty()
            )
        }
    }

    fun upgradeRoadAt(worldX: Float, worldZ: Float): Boolean {
        val state = _uiState.value
        val current = state.customWorld
        val hit = RoadNetworkGenerator.hitTestRoad(Vec2(worldX, worldZ), current.roads) ?: return false
        val targetType = state.roadType
        if (hit.roadType == targetType && abs(hit.width - targetType.widthMeters) < 0.05f) return false

        pushUndo(current)
        val newRoads = current.roads.map { r ->
            if (r.id == hit.id) r.copy(roadType = targetType, width = targetType.widthMeters) else r
        }
        val newIntersections = RoadNetworkGenerator.detectIntersections(newRoads)
        val updated = current.copy(
            roads = newRoads,
            intersections = newIntersections,
            version = current.version + 1
        )
        repo.saveCustomWorld(updated, state.currentMapName)
        _uiState.update {
            it.copy(
                customWorld = updated,
                canUndo = undoHistory.isNotEmpty(),
                canRedo = redoHistory.isNotEmpty()
            )
        }
        return true
    }

    fun bulldozeAt(worldX: Float, worldZ: Float): Boolean {
        val state = _uiState.value
        val current = state.customWorld
        val pt = Vec2(worldX, worldZ)

        val glbHit = RoadNetworkGenerator.hitTestGlbPlacement(pt, current.customModels)
        if (glbHit != null) {
            pushUndo(current)
            val remainingM = current.customModels.filterNot { it.id == glbHit.id }
            val updated = current.copy(
                customModels = remainingM,
                version = current.version + 1
            )
            repo.saveCustomWorld(updated, state.currentMapName)
            _uiState.update {
                it.copy(
                    customWorld = updated,
                    selectedGlbPlacementId = if (it.selectedGlbPlacementId == glbHit.id) null else it.selectedGlbPlacementId,
                    canUndo = undoHistory.isNotEmpty(),
                    canRedo = redoHistory.isNotEmpty()
                )
            }
            return true
        }

        val bHit = RoadNetworkGenerator.hitTestBuilding(pt, current.buildings)
        if (bHit != null) {
            pushUndo(current)
            val remainingB = current.buildings.filterNot { it.id == bHit.id }
            val updated = current.copy(
                buildings = remainingB,
                version = current.version + 1
            )
            repo.saveCustomWorld(updated, state.currentMapName)
            _uiState.update {
                it.copy(
                    customWorld = updated,
                    selectedBuildingId = if (it.selectedBuildingId == bHit.id) null else it.selectedBuildingId,
                    canUndo = undoHistory.isNotEmpty(),
                    canRedo = redoHistory.isNotEmpty()
                )
            }
            return true
        }

        val rHit = RoadNetworkGenerator.hitTestRoad(pt, current.roads) ?: return false
        pushUndo(current)
        val remainingR = current.roads.filterNot { it.id == rHit.id }
        val newIntersections = RoadNetworkGenerator.detectIntersections(remainingR)
        val updated = current.copy(
            roads = remainingR,
            intersections = newIntersections,
            version = current.version + 1
        )
        repo.saveCustomWorld(updated, state.currentMapName)
        _uiState.update {
            it.copy(
                customWorld = updated,
                canUndo = undoHistory.isNotEmpty(),
                canRedo = redoHistory.isNotEmpty()
            )
        }
        return true
    }

    fun tapMapInBuildingMode(worldX: Float, worldZ: Float) {
        val state = _uiState.value
        val existingHit = RoadNetworkGenerator.hitTestBuilding(Vec2(worldX, worldZ), state.customWorld.buildings)
        if (existingHit != null) {
            _uiState.update {
                it.copy(
                    selectedBuildingId = existingHit.id,
                    selectedGlbPlacementId = null,
                    buildingTemplate = existingHit
                )
            }
            return
        }
        placeBuildingAt(worldX, worldZ)
    }

    fun placeBuildingAt(worldX: Float, worldZ: Float) {
        val state = _uiState.value
        val tpl = state.buildingTemplate
        val roadSnap = if (state.snapConfig.snapBuildingToRoad && state.customWorld.roads.isNotEmpty()) {
            RoadNetworkGenerator.computeRoadSideSnap(
                worldPt = Vec2(worldX, worldZ),
                buildingWidth = tpl.width,
                buildingLength = tpl.length,
                roads = state.customWorld.roads
            )
        } else null

        val px: Float
        val pz: Float
        val yaw: Float
        if (roadSnap != null && roadSnap.snappedToRoad) {
            px = roadSnap.x
            pz = roadSnap.z
            yaw = roadSnap.yawRad
        } else {
            px = if (state.snapConfig.snapToGrid) snapScalar(worldX, 5f) else worldX
            pz = if (state.snapConfig.snapToGrid) snapScalar(worldZ, 5f) else worldZ
            yaw = tpl.yawRad
        }

        pushUndo(state.customWorld)
        val created = CustomBuilding(
            id = nextEntityId++,
            x = px.coerceIn(-5000f, 5000f),
            z = pz.coerceIn(-5000f, 5000f),
            width = tpl.width,
            length = tpl.length,
            height = tpl.height,
            yawRad = yaw,
            colorIndex = tpl.colorIndex,
            label = tpl.label
        )
        val updated = state.customWorld.copy(
            buildings = state.customWorld.buildings + created,
            version = state.customWorld.version + 1
        )
        repo.saveCustomWorld(updated, state.currentMapName)
        _uiState.update {
            it.copy(
                customWorld = updated,
                selectedBuildingId = created.id,
                selectedGlbPlacementId = null,
                buildingTemplate = created,
                canUndo = undoHistory.isNotEmpty(),
                canRedo = redoHistory.isNotEmpty()
            )
        }
    }

    fun duplicateSelectedBuilding() {
        val state = _uiState.value
        val sel = state.customWorld.buildings.firstOrNull { it.id == state.selectedBuildingId } ?: return
        val step = sel.width + 3.0f
        val nx = (sel.x + cos(sel.yawRad) * step).coerceIn(-5000f, 5000f)
        val nz = (sel.z - sin(sel.yawRad) * step).coerceIn(-5000f, 5000f)
        pushUndo(state.customWorld)
        val copy = sel.copy(id = nextEntityId++, x = nx, z = nz)
        val updated = state.customWorld.copy(
            buildings = state.customWorld.buildings + copy,
            version = state.customWorld.version + 1
        )
        repo.saveCustomWorld(updated, state.currentMapName)
        _uiState.update {
            it.copy(
                customWorld = updated,
                selectedBuildingId = copy.id,
                buildingTemplate = copy,
                canUndo = undoHistory.isNotEmpty(),
                canRedo = redoHistory.isNotEmpty()
            )
        }
    }

    fun applyBuildingPreset(preset: BuildingPreset) {
        updateBuildingCustomizer { b ->
            b.copy(
                width = preset.width,
                length = preset.length,
                height = preset.height,
                colorIndex = preset.colorIndex,
                label = preset.name
            )
        }
    }

    fun stepSelectedBuilding(dx: Float, dz: Float) {
        val state = _uiState.value
        val selId = state.selectedBuildingId ?: return
        pushUndo(state.customWorld)
        val updatedList = state.customWorld.buildings.map { b ->
            if (b.id == selId) {
                b.copy(
                    x = (b.x + dx).coerceIn(-5000f, 5000f),
                    z = (b.z + dz).coerceIn(-5000f, 5000f)
                )
            } else b
        }
        val updatedWorld = state.customWorld.copy(
            buildings = updatedList,
            version = state.customWorld.version + 1
        )
        repo.saveCustomWorld(updatedWorld, state.currentMapName)
        _uiState.update {
            it.copy(
                customWorld = updatedWorld,
                canUndo = undoHistory.isNotEmpty(),
                canRedo = redoHistory.isNotEmpty()
            )
        }
    }

    fun stepSelectedBuildingRelative(forwardMeters: Float, rightMeters: Float, camYaw: Float) {
        val rightX = cos(camYaw)
        val rightZ = -sin(camYaw)
        val fwdX = -sin(camYaw)
        val fwdZ = -cos(camYaw)
        stepSelectedBuilding(
            dx = fwdX * forwardMeters + rightX * rightMeters,
            dz = fwdZ * forwardMeters + rightZ * rightMeters
        )
    }

    fun moveSelectedBuildingTo(worldX: Float, worldZ: Float) {
        val state = _uiState.value
        val selId = state.selectedBuildingId ?: return
        val sel = state.customWorld.buildings.firstOrNull { it.id == selId } ?: return

        val roadSnap = if (state.snapConfig.snapBuildingToRoad && state.customWorld.roads.isNotEmpty()) {
            RoadNetworkGenerator.computeRoadSideSnap(
                worldPt = Vec2(worldX, worldZ),
                buildingWidth = sel.width,
                buildingLength = sel.length,
                roads = state.customWorld.roads
            )
        } else null

        val px: Float
        val pz: Float
        val newYaw: Float
        if (roadSnap != null && roadSnap.snappedToRoad) {
            px = roadSnap.x
            pz = roadSnap.z
            newYaw = roadSnap.yawRad
        } else {
            px = if (state.snapConfig.snapToGrid) snapScalar(worldX, 5f) else worldX
            pz = if (state.snapConfig.snapToGrid) snapScalar(worldZ, 5f) else worldZ
            newYaw = sel.yawRad
        }

        val updatedList = state.customWorld.buildings.map { b ->
            if (b.id == selId) b.copy(x = px.coerceIn(-5000f, 5000f), z = pz.coerceIn(-5000f, 5000f), yawRad = newYaw) else b
        }
        val updatedWorld = state.customWorld.copy(
            buildings = updatedList,
            version = state.customWorld.version + 1
        )
        repo.saveCustomWorld(updatedWorld, state.currentMapName)
        _uiState.update {
            it.copy(
                customWorld = updatedWorld,
                buildingTemplate = updatedList.firstOrNull { b -> b.id == selId } ?: it.buildingTemplate
            )
        }
    }

    fun updateBuildingCustomizer(transform: (CustomBuilding) -> CustomBuilding) {
        _uiState.update { state ->
            val selId = state.selectedBuildingId
            val updatedTemplate = transform(state.buildingTemplate)
            if (selId == null) {
                state.copy(buildingTemplate = updatedTemplate)
            } else {
                val updatedList = state.customWorld.buildings.map { b ->
                    if (b.id == selId) transform(b).copy(id = b.id, x = b.x, z = b.z) else b
                }
                val updatedWorld = state.customWorld.copy(
                    buildings = updatedList,
                    version = state.customWorld.version + 1
                )
                repo.saveCustomWorld(updatedWorld, state.currentMapName)
                state.copy(
                    customWorld = updatedWorld,
                    buildingTemplate = updatedTemplate
                )
            }
        }
    }

    fun deleteSelectedBuilding() {
        val state = _uiState.value
        val selId = state.selectedBuildingId ?: return
        val remaining = state.customWorld.buildings.filterNot { it.id == selId }
        if (remaining.size == state.customWorld.buildings.size) return
        pushUndo(state.customWorld)
        val updated = state.customWorld.copy(
            buildings = remaining,
            version = state.customWorld.version + 1
        )
        repo.saveCustomWorld(updated, state.currentMapName)
        _uiState.update {
            it.copy(
                customWorld = updated,
                selectedBuildingId = null,
                canUndo = undoHistory.isNotEmpty(),
                canRedo = redoHistory.isNotEmpty()
            )
        }
    }

    fun undoCustomWorld() {
        if (undoHistory.isEmpty()) return
        val current = _uiState.value.customWorld
        redoHistory.addLast(current)
        if (redoHistory.size > 25) redoHistory.removeFirst()

        val prev = undoHistory.removeLast()
        val restored = prev.copy(version = current.version + 1)
        repo.saveCustomWorld(restored, _uiState.value.currentMapName)
        _uiState.update {
            it.copy(
                customWorld = restored,
                selectedBuildingId = null,
                selectedGlbPlacementId = null,
                canUndo = undoHistory.isNotEmpty(),
                canRedo = redoHistory.isNotEmpty()
            )
        }
    }

    fun redoCustomWorld() {
        if (redoHistory.isEmpty()) return
        val current = _uiState.value.customWorld
        undoHistory.addLast(current)
        if (undoHistory.size > 25) undoHistory.removeFirst()

        val next = redoHistory.removeLast()
        val restored = next.copy(version = current.version + 1)
        repo.saveCustomWorld(restored, _uiState.value.currentMapName)
        _uiState.update {
            it.copy(
                customWorld = restored,
                selectedBuildingId = null,
                selectedGlbPlacementId = null,
                canUndo = undoHistory.isNotEmpty(),
                canRedo = redoHistory.isNotEmpty()
            )
        }
    }

    fun clearCustomWorld() {
        val current = _uiState.value.customWorld
        if (current.roads.isEmpty() && current.buildings.isEmpty() && current.customModels.isEmpty()) return
        pushUndo(current)
        val cleared = CustomWorldData(version = current.version + 1)
        repo.saveCustomWorld(cleared, _uiState.value.currentMapName)
        _uiState.update {
            it.copy(
                customWorld = cleared,
                selectedBuildingId = null,
                selectedGlbPlacementId = null,
                canUndo = undoHistory.isNotEmpty(),
                canRedo = redoHistory.isNotEmpty()
            )
        }
    }

    // ---- Local 3D GLB / ZIP Loader Actions ----

    fun loadParsedGlbModel(modelId: String): ParsedGlbModel? = glbRepo.loadParsedModel(modelId)

    fun importGlbPackageStream(
        openStream: () -> InputStream?,
        fileNameHint: String,
        dropX: Float,
        dropZ: Float
    ) {
        if (_uiState.value.isImportingGlb) return
        _uiState.update {
            it.copy(
                builderTool = BuilderTool.IMPORT_GLB,
                isImportingGlb = true,
                glbImportStatusMessage = "Reading $fileNameHint..."
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val result = try {
                val input = openStream() ?: throw IllegalStateException("Could not open selected file.")
                input.use { stream ->
                    glbRepo.importPackageStream(stream, fileNameHint) { status ->
                        _uiState.update { it.copy(glbImportStatusMessage = status) }
                    }
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
            handleGlbImportResult(result, dropX, dropZ)
        }
    }

    fun importGlbFromUrl(
        rawUrl: String,
        dropX: Float,
        dropZ: Float
    ) {
        if (_uiState.value.isImportingGlb) return
        val cleanUrl = rawUrl.trim()
        if (cleanUrl.isEmpty()) {
            reportGlbImportError("Paste a direct .glb or .zip download URL.")
            return
        }
        _uiState.update {
            it.copy(
                builderTool = BuilderTool.IMPORT_GLB,
                isImportingGlb = true,
                glbImportStatusMessage = "Starting URL download..."
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val result = glbRepo.importPackageFromUrl(cleanUrl) { status ->
                _uiState.update { it.copy(glbImportStatusMessage = status) }
            }
            handleGlbImportResult(result, dropX, dropZ)
        }
    }

    fun importGlbPackageBytes(
        rawBytes: ByteArray,
        fileNameHint: String,
        dropX: Float,
        dropZ: Float
    ) {
        val result = glbRepo.importPackageBytes(rawBytes, fileNameHint)
        handleGlbImportResult(result, dropX, dropZ)
    }

    @Synchronized
    private fun handleGlbImportResult(
        result: Result<ImportedGlbSummary>,
        dropX: Float,
        dropZ: Float
    ) {
        result.fold(
            onSuccess = { summary ->
                val state = _uiState.value
                val current = state.customWorld
                pushUndo(current)
                val isDriveableMap = max(summary.baseWidth, summary.baseLength) >= 60f
                val px = if (isDriveableMap) 0f else dropX.coerceIn(-5000f, 5000f)
                val pz = if (isDriveableMap) 0f else dropZ.coerceIn(-5000f, 5000f)
                val placed = CustomGlbPlacement(
                    id = nextEntityId++,
                    modelId = summary.modelId,
                    label = summary.name,
                    x = px,
                    z = pz,
                    scale = 1.0f,
                    yawRad = 0f,
                    baseWidth = summary.baseWidth,
                    baseLength = summary.baseLength,
                    baseHeight = summary.baseHeight,
                    solidCollision = !isDriveableMap,
                    offsetY = summary.suggestedOffsetY,
                    suggestedOffsetY = summary.suggestedOffsetY
                )
                val updated = current.copy(
                    customModels = current.customModels + placed,
                    version = current.version + 1
                )
                repo.saveCustomWorld(updated, state.currentMapName)
                val modeTag = if (isDriveableMap) "Driveable Map 1:1" else "Solid Prop"
                val groundNote = if (abs(summary.suggestedOffsetY) > 0.25f) " • Auto-grounded" else ""
                _uiState.update {
                    it.copy(
                        builderTool = BuilderTool.IMPORT_GLB,
                        customWorld = updated,
                        importedGlbModels = glbRepo.listImportedModels(),
                        activeGlbModelId = summary.modelId,
                        selectedGlbPlacementId = placed.id,
                        selectedBuildingId = null,
                        glbTemplateScale = 1.0f,
                        glbTemplateYawRad = 0f,
                        isImportingGlb = false,
                        glbImportStatusMessage = "Loaded ${summary.name} ($modeTag$groundNote, ${summary.triangleCount} tris)",
                        canUndo = undoHistory.isNotEmpty(),
                        canRedo = redoHistory.isNotEmpty()
                    )
                }
            },
            onFailure = { err ->
                _uiState.update {
                    it.copy(
                        builderTool = BuilderTool.IMPORT_GLB,
                        isImportingGlb = false,
                        glbImportStatusMessage = "Import error: ${err.message ?: "Invalid GLB/ZIP file"}"
                    )
                }
            }
        )
    }

    fun reportGlbImportError(message: String) {
        _uiState.update {
            it.copy(
                builderTool = BuilderTool.IMPORT_GLB,
                isImportingGlb = false,
                glbImportStatusMessage = "Import error: $message"
            )
        }
    }

    fun selectGlbLibraryModel(modelId: String) {
        _uiState.update {
            it.copy(
                activeGlbModelId = modelId,
                selectedGlbPlacementId = null,
                glbImportStatusMessage = null
            )
        }
    }

    fun deleteGlbFromLibrary(modelId: String) {
        glbRepo.deleteImportedModel(modelId)
        val updatedLibrary = glbRepo.listImportedModels()
        val state = _uiState.value
        val remainingPlaced = state.customWorld.customModels.filterNot { it.modelId == modelId }
        val updatedWorld = if (remainingPlaced.size != state.customWorld.customModels.size) {
            pushUndo(state.customWorld)
            state.customWorld.copy(
                customModels = remainingPlaced,
                version = state.customWorld.version + 1
            ).also { repo.saveCustomWorld(it, state.currentMapName) }
        } else {
            state.customWorld
        }
        _uiState.update {
            it.copy(
                customWorld = updatedWorld,
                importedGlbModels = updatedLibrary,
                activeGlbModelId = if (it.activeGlbModelId == modelId) updatedLibrary.firstOrNull()?.modelId else it.activeGlbModelId,
                selectedGlbPlacementId = null,
                selectedBuildingId = null,
                glbImportStatusMessage = "Removed model from library.",
                canUndo = undoHistory.isNotEmpty(),
                canRedo = redoHistory.isNotEmpty()
            )
        }
    }

    fun tapMapInGlbMode(worldX: Float, worldZ: Float) {
        val state = _uiState.value
        val hit = RoadNetworkGenerator.hitTestGlbPlacement(Vec2(worldX, worldZ), state.customWorld.customModels)
        if (hit != null) {
            _uiState.update {
                it.copy(
                    selectedGlbPlacementId = hit.id,
                    selectedBuildingId = null,
                    activeGlbModelId = hit.modelId,
                    glbTemplateScale = hit.scale,
                    glbTemplateYawRad = hit.yawRad
                )
            }
            return
        }
        placeActiveGlbAt(worldX, worldZ)
    }

    fun placeActiveGlbAt(worldX: Float, worldZ: Float) {
        val state = _uiState.value
        val targetModelId = state.activeGlbModelId ?: state.importedGlbModels.firstOrNull()?.modelId ?: return
        val summary = state.importedGlbModels.firstOrNull { it.modelId == targetModelId } ?: return
        val px = if (state.snapConfig.snapToGrid) snapScalar(worldX, 5f) else worldX
        val pz = if (state.snapConfig.snapToGrid) snapScalar(worldZ, 5f) else worldZ
        val scaleClamped = state.glbTemplateScale.coerceIn(0.05f, 200.0f)
        val isDriveableMap = max(summary.baseWidth * scaleClamped, summary.baseLength * scaleClamped) >= 60f

        pushUndo(state.customWorld)
        val placed = CustomGlbPlacement(
            id = nextEntityId++,
            modelId = summary.modelId,
            label = summary.name,
            x = px.coerceIn(-5000f, 5000f),
            z = pz.coerceIn(-5000f, 5000f),
            scale = scaleClamped,
            yawRad = state.glbTemplateYawRad,
            baseWidth = summary.baseWidth,
            baseLength = summary.baseLength,
            baseHeight = summary.baseHeight,
            solidCollision = !isDriveableMap,
            offsetY = summary.suggestedOffsetY * scaleClamped,
            suggestedOffsetY = summary.suggestedOffsetY
        )
        val updated = state.customWorld.copy(
            customModels = state.customWorld.customModels + placed,
            version = state.customWorld.version + 1
        )
        repo.saveCustomWorld(updated, state.currentMapName)
        _uiState.update {
            it.copy(
                customWorld = updated,
                activeGlbModelId = summary.modelId,
                selectedGlbPlacementId = placed.id,
                selectedBuildingId = null,
                canUndo = undoHistory.isNotEmpty(),
                canRedo = redoHistory.isNotEmpty()
            )
        }
    }

    fun duplicateSelectedGlb() {
        val state = _uiState.value
        val sel = state.customWorld.customModels.firstOrNull { it.id == state.selectedGlbPlacementId } ?: return
        val step = sel.effectiveWidth + 3.0f
        val nx = (sel.x + cos(sel.yawRad) * step).coerceIn(-5000f, 5000f)
        val nz = (sel.z - sin(sel.yawRad) * step).coerceIn(-5000f, 5000f)
        pushUndo(state.customWorld)
        val copy = sel.copy(id = nextEntityId++, x = nx, z = nz)
        val updated = state.customWorld.copy(
            customModels = state.customWorld.customModels + copy,
            version = state.customWorld.version + 1
        )
        repo.saveCustomWorld(updated, state.currentMapName)
        _uiState.update {
            it.copy(
                customWorld = updated,
                selectedGlbPlacementId = copy.id,
                selectedBuildingId = null,
                canUndo = undoHistory.isNotEmpty(),
                canRedo = redoHistory.isNotEmpty()
            )
        }
    }

    fun stepSelectedGlbRelative(forwardMeters: Float, rightMeters: Float, camYaw: Float) {
        val state = _uiState.value
        val selId = state.selectedGlbPlacementId ?: return
        val rightX = cos(camYaw); val rightZ = -sin(camYaw)
        val fwdX = -sin(camYaw); val fwdZ = -cos(camYaw)
        val dx = fwdX * forwardMeters + rightX * rightMeters
        val dz = fwdZ * forwardMeters + rightZ * rightMeters
        pushUndo(state.customWorld)
        val updatedList = state.customWorld.customModels.map { m ->
            if (m.id == selId) m.copy(x = (m.x + dx).coerceIn(-5000f, 5000f), z = (m.z + dz).coerceIn(-5000f, 5000f)) else m
        }
        val updatedWorld = state.customWorld.copy(customModels = updatedList, version = state.customWorld.version + 1)
        repo.saveCustomWorld(updatedWorld, state.currentMapName)
        _uiState.update {
            it.copy(
                customWorld = updatedWorld,
                canUndo = undoHistory.isNotEmpty(),
                canRedo = redoHistory.isNotEmpty()
            )
        }
    }

    fun moveSelectedGlbTo(worldX: Float, worldZ: Float) {
        val state = _uiState.value
        val selId = state.selectedGlbPlacementId ?: return
        val px = if (state.snapConfig.snapToGrid) snapScalar(worldX, 5f) else worldX
        val pz = if (state.snapConfig.snapToGrid) snapScalar(worldZ, 5f) else worldZ
        val updatedList = state.customWorld.customModels.map { m ->
            if (m.id == selId) m.copy(x = px.coerceIn(-5000f, 5000f), z = pz.coerceIn(-5000f, 5000f)) else m
        }
        val updatedWorld = state.customWorld.copy(customModels = updatedList, version = state.customWorld.version + 1)
        repo.saveCustomWorld(updatedWorld, state.currentMapName)
        _uiState.update { it.copy(customWorld = updatedWorld) }
    }

    fun updateSelectedGlb(transform: (CustomGlbPlacement) -> CustomGlbPlacement) {
        _uiState.update { state ->
            val selId = state.selectedGlbPlacementId
            if (selId == null) {
                val dummy = CustomGlbPlacement(0L, "", "", 0f, 0f, scale = state.glbTemplateScale, yawRad = state.glbTemplateYawRad)
                val next = transform(dummy)
                state.copy(
                    glbTemplateScale = next.scale.coerceIn(0.05f, 200.0f),
                    glbTemplateYawRad = next.yawRad
                )
            } else {
                val updatedList = state.customWorld.customModels.map { m ->
                    if (m.id == selId) {
                        val t = transform(m)
                        val clampedScale = t.scale.coerceIn(0.05f, 200.0f)
                        val oldMaxFootprint = max(m.effectiveWidth, m.effectiveLength)
                        val newMaxFootprint = max(m.baseWidth * clampedScale, m.baseLength * clampedScale)
                        val autoDriveable = if (t.solidCollision == m.solidCollision &&
                            m.solidCollision && oldMaxFootprint < 55f && newMaxFootprint >= 55f
                        ) {
                            false
                        } else {
                            t.solidCollision
                        }
                        t.copy(
                            id = m.id,
                            modelId = m.modelId,
                            label = m.label,
                            x = m.x,
                            z = m.z,
                            scale = clampedScale,
                            offsetY = t.offsetY.coerceIn(-500f, 500f),
                            solidCollision = autoDriveable
                        )
                    } else m
                }
                val updatedTarget = updatedList.firstOrNull { it.id == selId }
                val updatedWorld = state.customWorld.copy(
                    customModels = updatedList,
                    version = state.customWorld.version + 1
                )
                repo.saveCustomWorld(updatedWorld, state.currentMapName)
                state.copy(
                    customWorld = updatedWorld,
                    glbTemplateScale = updatedTarget?.scale ?: state.glbTemplateScale,
                    glbTemplateYawRad = updatedTarget?.yawRad ?: state.glbTemplateYawRad
                )
            }
        }
    }

    // ---- Custom Car Spawn Position ----

    fun setCarSpawnAt(worldX: Float, worldZ: Float) {
        val state = _uiState.value
        val current = state.customWorld
        val px = if (state.snapConfig.snapToGrid) snapScalar(worldX, 5f) else worldX
        val pz = if (state.snapConfig.snapToGrid) snapScalar(worldZ, 5f) else worldZ
        pushUndo(current)
        val updated = current.copy(
            carSpawnX = px.coerceIn(-5000f, 5000f),
            carSpawnZ = pz.coerceIn(-5000f, 5000f),
            version = current.version + 1
        )
        repo.saveCustomWorld(updated, state.currentMapName)
        _uiState.update {
            it.copy(
                customWorld = updated,
                canUndo = undoHistory.isNotEmpty(),
                canRedo = redoHistory.isNotEmpty()
            )
        }
    }

    fun updateCarSpawnYaw(yawRad: Float) {
        val state = _uiState.value
        val current = state.customWorld
        val updated = current.copy(
            carSpawnYaw = yawRad,
            version = current.version + 1
        )
        repo.saveCustomWorld(updated, state.currentMapName)
        _uiState.update { it.copy(customWorld = updated) }
    }

    fun resetCarSpawn() {
        val state = _uiState.value
        val current = state.customWorld
        pushUndo(current)
        val updated = current.copy(
            carSpawnX = 0f,
            carSpawnZ = 0f,
            carSpawnYaw = 0f,
            version = current.version + 1
        )
        repo.saveCustomWorld(updated, state.currentMapName)
        _uiState.update {
            it.copy(
                customWorld = updated,
                canUndo = undoHistory.isNotEmpty(),
                canRedo = redoHistory.isNotEmpty()
            )
        }
    }

    fun deleteSelectedGlb() {
        val state = _uiState.value
        val selId = state.selectedGlbPlacementId ?: return
        val remaining = state.customWorld.customModels.filterNot { it.id == selId }
        if (remaining.size == state.customWorld.customModels.size) return
        pushUndo(state.customWorld)
        val updated = state.customWorld.copy(customModels = remaining, version = state.customWorld.version + 1)
        repo.saveCustomWorld(updated, state.currentMapName)
        _uiState.update {
            it.copy(
                customWorld = updated,
                selectedGlbPlacementId = null,
                canUndo = undoHistory.isNotEmpty(),
                canRedo = redoHistory.isNotEmpty()
            )
        }
    }

    // ---- File Save / Load / Export / Test District ----

    fun openWorldFileSheet() {
        _uiState.update {
            it.copy(
                isWorldFileSheetOpen = true,
                fileStatusMessage = null,
                savedWorlds = repo.listSavedWorldFiles()
            )
        }
    }

    fun closeWorldFileSheet() {
        _uiState.update { it.copy(isWorldFileSheetOpen = false, fileStatusMessage = null) }
    }

    fun setCurrentMapName(name: String) {
        _uiState.update { it.copy(currentMapName = name) }
    }

    fun saveCurrentWorldToDeviceLibrary(mapName: String) {
        val cleanName = mapName.trim().ifEmpty { "My Map" }
        val state = _uiState.value
        val summary = repo.saveWorldToLocalFile(cleanName, state.customWorld)
        repo.saveCustomWorld(state.customWorld, cleanName)
        _uiState.update {
            it.copy(
                currentMapName = cleanName,
                savedWorlds = repo.listSavedWorldFiles(),
                fileStatusMessage = "Saved \"${summary.mapName}\" (${summary.roadCount} roads, ${summary.buildingCount} bldgs)"
            )
        }
    }

    fun loadWorldFromDeviceLibrary(fileName: String) {
        val loaded = repo.loadWorldFromLocalFile(fileName)
        if (loaded == null) {
            _uiState.update { it.copy(fileStatusMessage = "Could not read saved map file.") }
            return
        }
        val state = _uiState.value
        pushUndo(state.customWorld)
        val newWorld = loaded.world.copy(version = state.customWorld.version + 1)
        nextEntityId = maxOf(nextEntityId, computeNextId(newWorld))
        repo.saveCustomWorld(newWorld, loaded.mapName)
        _uiState.update {
            it.copy(
                customWorld = newWorld,
                currentMapName = loaded.mapName,
                selectedBuildingId = null,
                canUndo = undoHistory.isNotEmpty(),
                canRedo = redoHistory.isNotEmpty(),
                fileStatusMessage = "Loaded \"${loaded.mapName}\" (${newWorld.roads.size} roads, ${newWorld.buildings.size} bldgs)"
            )
        }
    }

    fun deleteWorldFromDeviceLibrary(fileName: String) {
        repo.deleteLocalWorldFile(fileName)
        _uiState.update {
            it.copy(
                savedWorlds = repo.listSavedWorldFiles(),
                fileStatusMessage = "Deleted saved map."
            )
        }
    }

    fun buildExportJson(mapName: String): String {
        val cleanName = mapName.trim().ifEmpty { "My Map" }
        val current = _uiState.value.customWorld
        repo.saveCustomWorld(current, cleanName)
        return repo.exportWorldJson(cleanName, current)
    }

    fun suggestedExportFileName(mapName: String): String {
        val clean = mapName.trim()
            .lowercase()
            .replace(Regex("[^a-z0-9_-]+"), "_")
            .trim('_')
            .ifEmpty { "apex_map" }
            .take(32)
        return "$clean.apexmap.json"
    }

    fun onExportCompleted(mapName: String, success: Boolean, detail: String? = null) {
        val cleanName = mapName.trim().ifEmpty { "My Map" }
        _uiState.update {
            it.copy(
                currentMapName = cleanName,
                fileStatusMessage = if (success) {
                    "Exported \"$cleanName\" file to device."
                } else {
                    detail ?: "Export cancelled or failed."
                }
            )
        }
    }

    fun importWorldFromJsonString(rawJson: String) {
        val parsed = repo.importWorldJson(rawJson)
        parsed.fold(
            onSuccess = { loaded ->
                val state = _uiState.value
                pushUndo(state.customWorld)
                val newWorld = loaded.world.copy(version = state.customWorld.version + 1)
                nextEntityId = maxOf(nextEntityId, computeNextId(newWorld))
                repo.saveCustomWorld(newWorld, loaded.mapName)
                _uiState.update {
                    it.copy(
                        customWorld = newWorld,
                        currentMapName = loaded.mapName,
                        selectedBuildingId = null,
                        canUndo = undoHistory.isNotEmpty(),
                        canRedo = redoHistory.isNotEmpty(),
                        fileStatusMessage = "Imported \"${loaded.mapName}\" (${newWorld.roads.size} roads, ${newWorld.buildings.size} bldgs)"
                    )
                }
            },
            onFailure = { err ->
                _uiState.update {
                    it.copy(fileStatusMessage = "Import failed: ${err.message ?: "Invalid map file"}")
                }
            }
        )
    }

    fun loadSampleTestBuildingsDistrict() {
        val state = _uiState.value
        pushUndo(state.customWorld)
        val template = TestWorldTemplates.createTestDistrict(startId = nextEntityId)
        val newWorld = template.copy(version = state.customWorld.version + 1)
        nextEntityId = maxOf(nextEntityId, computeNextId(newWorld))
        repo.saveCustomWorld(newWorld, "Test Block")
        _uiState.update {
            it.copy(
                customWorld = newWorld,
                currentMapName = "Test Block",
                selectedBuildingId = null,
                isWorldFileSheetOpen = false,
                canUndo = undoHistory.isNotEmpty(),
                canRedo = redoHistory.isNotEmpty()
            )
        }
    }

    private fun pushUndo(snapshot: CustomWorldData) {
        if (undoHistory.size >= 25) undoHistory.removeFirst()
        undoHistory.addLast(snapshot)
        redoHistory.clear()
    }

    private fun computeNextId(data: CustomWorldData): Long {
        val maxR = data.roads.maxOfOrNull { it.id } ?: 0L
        val maxB = data.buildings.maxOfOrNull { it.id } ?: 0L
        val maxM = data.customModels.maxOfOrNull { it.id } ?: 0L
        return maxOf(maxR, maxB, maxM) + 1L
    }

    private fun snapScalar(value: Float, grid: Float): Float = round(value / grid) * grid

    private fun snapVec(v: Vec2, grid: Float): Vec2 = Vec2(snapScalar(v.x, grid), snapScalar(v.z, grid))
}
