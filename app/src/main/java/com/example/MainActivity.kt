package com.example

import android.opengl.GLSurfaceView
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.EngineAudioSynthesizer
import com.example.input.TiltSteeringController
import com.example.physics.ControlScheme
import com.example.render.BuilderPreviewData
import com.example.render.RacingGLRenderer
import com.example.ui.EnhancedGraphicsOverlay
import com.example.ui.RacingHudOverlay
import com.example.ui.RacingViewModel
import com.example.ui.SettingsOverlay
import com.example.ui.TuningOverlay
import com.example.ui.WorldBuilderOverlay
import com.example.ui.WorldFileSheet
import com.example.ui.theme.ApexDriveTheme

class MainActivity : ComponentActivity() {

    private val viewModel: RacingViewModel by viewModels()
    private lateinit var renderer: RacingGLRenderer
    private val audioSynth = EngineAudioSynthesizer()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // True full-screen landscape racing immersion (hide both status and nav bars)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        renderer = RacingGLRenderer(
            context = applicationContext,
            onTelemetryUpdate = { telemetry ->
                runOnUiThread { viewModel.updateTelemetry(telemetry) }
            },
            onAudioUpdate = { rpm, throttle, slip ->
                audioSynth.updateParams(rpm, throttle, slip)
            }
        )
        renderer.glbModelProvider = { modelId -> viewModel.loadParsedGlbModel(modelId) }

        setContent {
            ApexDriveTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val context = LocalContext.current
                val lifecycleOwner = LocalLifecycleOwner.current
                var pendingExportName by remember { mutableStateOf("My Map") }

                val exportWorldLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/json")
                ) { uri ->
                    if (uri == null) {
                        viewModel.onExportCompleted(pendingExportName, success = false, detail = "Export cancelled.")
                        return@rememberLauncherForActivityResult
                    }
                    try {
                        val json = viewModel.buildExportJson(pendingExportName)
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                            out.flush()
                        } ?: throw IllegalStateException("Could not open destination file")
                        viewModel.onExportCompleted(pendingExportName, success = true)
                    } catch (e: Exception) {
                        viewModel.onExportCompleted(
                            pendingExportName,
                            success = false,
                            detail = "Export failed: ${e.message ?: "Write error"}"
                        )
                    }
                }

                val importWorldLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri == null) return@rememberLauncherForActivityResult
                    try {
                        val text = context.contentResolver.openInputStream(uri)?.use { input ->
                            input.readBytes().toString(Charsets.UTF_8)
                        } ?: throw IllegalStateException("Could not open selected file")
                        viewModel.importWorldFromJsonString(text)
                    } catch (e: Exception) {
                        viewModel.importWorldFromJsonString("")
                    }
                }

                val importGlbPackageLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri == null) return@rememberLauncherForActivityResult
                    try {
                        var displayName = uri.lastPathSegment ?: "model.glb"
                        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0 && cursor.moveToFirst()) {
                                displayName = cursor.getString(idx) ?: displayName
                            }
                        }
                        viewModel.importGlbPackageStream(
                            openStream = { context.contentResolver.openInputStream(uri) },
                            fileNameHint = displayName,
                            dropX = uiState.telemetry.camFocusX,
                            dropZ = uiState.telemetry.camFocusZ
                        )
                    } catch (e: Exception) {
                        viewModel.reportGlbImportError(e.message ?: "Could not open file.")
                    }
                }

                val tiltController = remember(context) {
                    TiltSteeringController(context) { steer ->
                        viewModel.tiltSteer = steer
                        renderer.inputsRef.set(viewModel.buildControlInputs())
                    }
                }

                val glView = remember(context) {
                    GLSurfaceView(context).apply {
                        setEGLContextClientVersion(2)
                        preserveEGLContextOnPause = true
                        setRenderer(renderer)
                        renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                    }
                }

                LaunchedEffect(
                    uiState.driveMode,
                    uiState.cameraMode,
                    uiState.livery,
                    uiState.tuning,
                    uiState.settings,
                    uiState.isMuted,
                    uiState.worldMode,
                    uiState.customWorld,
                    uiState.isWorldBuilderOpen,
                    uiState.selectedBuildingId,
                    uiState.selectedGlbPlacementId
                ) {
                    renderer.driveModeRef.set(uiState.driveMode)
                    renderer.cameraModeRef.set(uiState.cameraMode)
                    renderer.liveryRef.set(uiState.livery)
                    renderer.tuningRef.set(uiState.tuning)
                    renderer.settingsRef.set(uiState.settings)
                    renderer.worldModeRef.set(uiState.worldMode)
                    renderer.customWorldRef.set(uiState.customWorld)
                    renderer.selectedBuildingRef.set(
                        if (uiState.isWorldBuilderOpen) {
                            uiState.customWorld.buildings.firstOrNull { it.id == uiState.selectedBuildingId }
                        } else {
                            null
                        }
                    )
                    renderer.selectedGlbPlacementRef.set(
                        if (uiState.isWorldBuilderOpen) {
                            uiState.customWorld.customModels.firstOrNull { it.id == uiState.selectedGlbPlacementId }
                        } else {
                            null
                        }
                    )
                    if (!uiState.isWorldBuilderOpen) {
                        renderer.builderPreviewRef.set(BuilderPreviewData())
                    }
                    renderer.isWorldBuilderActive = uiState.isWorldBuilderOpen
                    tiltController.setSensitivity(uiState.tuning.tiltSensitivity)
                    audioSynth.isMuted = uiState.isMuted || uiState.isWorldBuilderOpen
                }

                LaunchedEffect(uiState.playerMode, uiState.isWorldBuilderOpen, uiState.equippedWeapon) {
                    viewModel.clearAllInputs()
                    renderer.inputsRef.set(viewModel.buildControlInputs())
                    renderer.characterInputsRef.set(viewModel.buildCharacterInputs())
                }

                DisposableEffect(uiState.controlScheme) {
                    if (uiState.controlScheme == ControlScheme.TILT) {
                        tiltController.start()
                    } else {
                        tiltController.stop()
                    }
                    onDispose { tiltController.stop() }
                }

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_RESUME -> {
                                glView.onResume()
                                audioSynth.start()
                                if (uiState.controlScheme == ControlScheme.TILT) {
                                    tiltController.start()
                                }
                            }
                            Lifecycle.Event.ON_PAUSE -> {
                                glView.onPause()
                                audioSynth.stop()
                                tiltController.stop()
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                        audioSynth.stop()
                        tiltController.stop()
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    AndroidView(
                        factory = { glView },
                        modifier = Modifier.fillMaxSize()
                    )

                    if (uiState.isWorldBuilderOpen) {
                        WorldBuilderOverlay(
                            state = uiState,
                            onSelectTool = { viewModel.setBuilderTool(it) },
                            onSelectRoadDrawMode = { viewModel.setRoadDrawMode(it) },
                            onSelectRoadType = { viewModel.setRoadType(it) },
                            onToggleSnapRoads = { viewModel.toggleSnapRoads() },
                            onToggleSnapAngle = { viewModel.toggleSnapAngle() },
                            onToggleSnapToGrid = { viewModel.toggleSnapToGrid() },
                            onToggleSnapBuildingToRoad = { viewModel.toggleSnapBuildingToRoad() },
                            onCycleStepSize = { viewModel.cycleStepSize() },
                            onScreenToGround = { sx, sy, w, h -> renderer.screenToGroundXZ(sx, sy, w, h) },
                            onBuilderPreviewChanged = { preview -> renderer.builderPreviewRef.set(preview) },
                            onCommitRoadPoints = { points, roadType, preSmoothed ->
                                viewModel.commitRoadPoints(points, roadType, preSmoothed)
                            },
                            onUpgradeRoadAt = { wx, wz -> viewModel.upgradeRoadAt(wx, wz) },
                            onBulldozeAt = { wx, wz -> viewModel.bulldozeAt(wx, wz) },
                            onTapBuildingMap = { wx, wz -> viewModel.tapMapInBuildingMode(wx, wz) },
                            onPlaceBuildingAtCenter = {
                                viewModel.placeBuildingAt(uiState.telemetry.camFocusX, uiState.telemetry.camFocusZ)
                            },
                            onDuplicateSelectedBuilding = { viewModel.duplicateSelectedBuilding() },
                            onMoveSelectedBuildingTo = { wx, wz -> viewModel.moveSelectedBuildingTo(wx, wz) },
                            onStepSelectedBuildingRelative = { fwd, right ->
                                viewModel.stepSelectedBuildingRelative(fwd, right, uiState.telemetry.camYaw)
                            },
                            onApplyBuildingPreset = { viewModel.applyBuildingPreset(it) },
                            onUpdateBuildingCustomizer = { viewModel.updateBuildingCustomizer(it) },
                            onDeleteSelectedBuilding = { viewModel.deleteSelectedBuilding() },
                            onPickGlbPackageFile = {
                                importGlbPackageLauncher.launch(
                                    arrayOf(
                                        "model/gltf-binary",
                                        "application/zip",
                                        "application/x-zip-compressed",
                                        "application/octet-stream",
                                        "*/*"
                                    )
                                )
                            },
                            onImportGlbUrl = { url ->
                                viewModel.importGlbFromUrl(
                                    rawUrl = url,
                                    dropX = uiState.telemetry.camFocusX,
                                    dropZ = uiState.telemetry.camFocusZ
                                )
                            },
                            onTapGlbMap = { wx, wz -> viewModel.tapMapInGlbMode(wx, wz) },
                            onPlaceActiveGlbAtCenter = {
                                viewModel.placeActiveGlbAt(uiState.telemetry.camFocusX, uiState.telemetry.camFocusZ)
                            },
                            onSelectGlbLibraryModel = { viewModel.selectGlbLibraryModel(it) },
                            onDeleteGlbLibraryModel = { modelId ->
                                renderer.releaseCachedGlbModel(modelId)
                                viewModel.deleteGlbFromLibrary(modelId)
                            },
                            onDuplicateSelectedGlb = { viewModel.duplicateSelectedGlb() },
                            onMoveSelectedGlbTo = { wx, wz -> viewModel.moveSelectedGlbTo(wx, wz) },
                            onStepSelectedGlbRelative = { fwd, right ->
                                viewModel.stepSelectedGlbRelative(fwd, right, uiState.telemetry.camYaw)
                            },
                            onUpdateSelectedGlb = { viewModel.updateSelectedGlb(it) },
                            onDeleteSelectedGlb = { viewModel.deleteSelectedGlb() },
                            onSetCarSpawnAt = { wx, wz ->
                                viewModel.setCarSpawnAt(wx, wz)
                                renderer.requestSnapToCustomSpawn()
                            },
                            onUpdateCarSpawnYaw = { yaw ->
                                viewModel.updateCarSpawnYaw(yaw)
                                renderer.requestSnapToCustomSpawn()
                            },
                            onResetCarSpawn = {
                                viewModel.resetCarSpawn()
                                renderer.requestSnapToCustomSpawn()
                            },
                            onUndo = { viewModel.undoCustomWorld() },
                            onRedo = { viewModel.redoCustomWorld() },
                            onClearAll = { viewModel.clearCustomWorld() },
                            onOpenFiles = { viewModel.openWorldFileSheet() },
                            onDriveHere = {
                                renderer.builderPreviewRef.set(BuilderPreviewData())
                                viewModel.closeWorldBuilderAndDriveCustomWorld()
                                renderer.requestReset()
                            },
                            onBackToTestTrack = {
                                renderer.builderPreviewRef.set(BuilderPreviewData())
                                viewModel.switchToTestTrack()
                                renderer.requestReset()
                            },
                            onBuilderOrbitDrag = { dx, dy -> renderer.addBuilderOrbitDrag(dx, dy) },
                            onBuilderPanDrag = { dx, dy -> renderer.addBuilderPanDrag(dx, dy) },
                            onBuilderZoom = { scale -> renderer.addBuilderZoom(scale) },
                            onStep3dView = { fwd, right -> renderer.stepBuilderRelative(fwd, right) },
                            onResetBuilderView = { renderer.resetBuilderView() }
                        )
                    } else {
                        RacingHudOverlay(
                            state = uiState,
                            onCycleControls = { viewModel.cycleControlScheme() },
                            onCycleDriveMode = { viewModel.cycleDriveMode() },
                            onToggleMute = { viewModel.toggleMute() },
                            onResetCar = {
                                viewModel.clearAllInputs()
                                renderer.inputsRef.set(viewModel.buildControlInputs())
                                renderer.characterInputsRef.set(viewModel.buildCharacterInputs())
                                renderer.requestReset()
                            },
                            onOpenTuning = { viewModel.setTuningOpen(true) },
                            onOpenSettings = { viewModel.setSettingsOpen(true) },
                            onOpenWorldBuilder = {
                                viewModel.openWorldBuilder()
                                renderer.resetBuilderView()
                            },
                            onToggleWorldMode = {
                                viewModel.toggleWorldModeInPlay()
                                renderer.requestReset()
                            },
                            onCalibrateTilt = { tiltController.calibrateCenter() },
                            onToggleEnterExitCar = {
                                viewModel.clearAllInputs()
                                renderer.inputsRef.set(viewModel.buildControlInputs())
                                renderer.characterInputsRef.set(viewModel.buildCharacterInputs())
                                renderer.requestEnterOrExitCar()
                            },
                            onSummonCar = {
                                renderer.requestSummonCar(viewModel.uiState.value.tuning.carPreset)
                            },
                            onLeftSteerChanged = { pressed ->
                                viewModel.leftPressed = pressed
                                renderer.inputsRef.set(viewModel.buildControlInputs())
                            },
                            onRightSteerChanged = { pressed ->
                                viewModel.rightPressed = pressed
                                renderer.inputsRef.set(viewModel.buildControlInputs())
                            },
                            onThrottleChanged = { value ->
                                viewModel.touchThrottle = value
                                renderer.inputsRef.set(viewModel.buildControlInputs())
                            },
                            onBrakeChanged = { value ->
                                viewModel.touchBrake = value
                                renderer.inputsRef.set(viewModel.buildControlInputs())
                            },
                            onHandbrakeChanged = { pressed ->
                                viewModel.touchHandbrake = pressed
                                renderer.inputsRef.set(viewModel.buildControlInputs())
                            },
                            onCharJoystickChanged = { jx, jy ->
                                viewModel.charJoyX = jx
                                viewModel.charJoyY = jy
                                renderer.characterInputsRef.set(viewModel.buildCharacterInputs())
                            },
                            onCharRunChanged = { pressed ->
                                viewModel.charRunPressed = pressed
                                renderer.characterInputsRef.set(viewModel.buildCharacterInputs())
                            },
                            onCharFireChanged = { held ->
                                viewModel.charFireHeld = held
                                renderer.characterInputsRef.set(viewModel.buildCharacterInputs())
                            },
                            onCharJump = {
                                renderer.requestJump()
                            },
                            onCharReload = {
                                renderer.requestReload()
                            },
                            onOpenWeaponWheel = {
                                viewModel.openWeaponWheel()
                                renderer.characterInputsRef.set(viewModel.buildCharacterInputs())
                            },
                            onSelectWeapon = { weapon ->
                                viewModel.selectWeapon(weapon)
                                renderer.characterInputsRef.set(viewModel.buildCharacterInputs())
                            },
                            onCloseWeaponWheel = {
                                viewModel.closeWeaponWheel()
                            },
                            onFreeCameraDrag = { dx, dy ->
                                renderer.addFreeCameraDrag(dx, dy)
                            },
                            onFreeCameraZoom = { scale ->
                                renderer.addFreeCameraZoom(scale)
                            },
                            onResetFreeCamera = {
                                renderer.resetFreeCamera()
                            }
                        )
                    }

                    AnimatedVisibility(
                        visible = uiState.isTuningOpen && !uiState.isWorldBuilderOpen,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        TuningOverlay(
                            state = uiState,
                            onClose = { viewModel.setTuningOpen(false) },
                            onSelectCarPreset = { preset ->
                                viewModel.selectCarPreset(preset)
                            },
                            onSummonCar = { preset ->
                                viewModel.selectCarPreset(preset)
                                renderer.requestSummonCar(preset)
                                viewModel.setTuningOpen(false)
                            },
                            onSelectDriveMode = { viewModel.setDriveMode(it) },
                            onSelectControlScheme = { viewModel.setControlScheme(it) },
                            onSelectLivery = { viewModel.setLivery(it) },
                            onUpdateTuning = { viewModel.updateTuning(it) },
                            onResetDefaults = { viewModel.resetTuningDefaults() }
                        )
                    }

                    AnimatedVisibility(
                        visible = uiState.isSettingsOpen && !uiState.isWorldBuilderOpen,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        SettingsOverlay(
                            state = uiState,
                            onClose = { viewModel.setSettingsOpen(false) },
                            onUpdateSettings = { viewModel.updateSettings(it) },
                            onSelectAtmosphere = { viewModel.selectAtmosphere(it) },
                            onSelectControlScheme = { viewModel.setControlScheme(it) },
                            onUpdateTuning = { viewModel.updateTuning(it) },
                            onToggleAudio = { enabled -> viewModel.setMuted(!enabled) },
                            onOpenEnhancedGraphics = { viewModel.setEnhancedGraphicsOpen(true) },
                            onResetAllSettings = { viewModel.resetSettingsDefaults() }
                        )
                    }

                    AnimatedVisibility(
                        visible = uiState.isEnhancedGraphicsOpen && !uiState.isWorldBuilderOpen,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        EnhancedGraphicsOverlay(
                            settings = uiState.settings,
                            onClose = { viewModel.setEnhancedGraphicsOpen(false) },
                            onSelectPreset = { viewModel.applyEnhancedGraphicsPreset(it) },
                            onSelectAtmosphere = { viewModel.selectAtmosphere(it) },
                            onUpdateSettings = { viewModel.updateSettings(it) }
                        )
                    }

                    AnimatedVisibility(
                        visible = uiState.isWorldBuilderOpen && uiState.isWorldFileSheetOpen,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        WorldFileSheet(
                            state = uiState,
                            onDismiss = { viewModel.closeWorldFileSheet() },
                            onMapNameChanged = { viewModel.setCurrentMapName(it) },
                            onSaveToAppLibrary = { name -> viewModel.saveCurrentWorldToDeviceLibrary(name) },
                            onExportDeviceFile = { name ->
                                pendingExportName = name.ifBlank { "My Map" }
                                exportWorldLauncher.launch(viewModel.suggestedExportFileName(pendingExportName))
                            },
                            onImportDeviceFile = {
                                importWorldLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            onLoadSavedWorld = { fileName ->
                                viewModel.loadWorldFromDeviceLibrary(fileName)
                                renderer.resetBuilderView()
                            },
                            onDeleteSavedWorld = { fileName -> viewModel.deleteWorldFromDeviceLibrary(fileName) },
                            onLoadSampleTestBlock = {
                                viewModel.loadSampleTestBuildingsDistrict()
                                renderer.resetBuilderView()
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (::renderer.isInitialized) {
            when (keyCode) {
                KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_DPAD_UP -> {
                    viewModel.keyThrottle = 1f
                    renderer.inputsRef.set(viewModel.buildControlInputs())
                    renderer.characterInputsRef.set(viewModel.buildCharacterInputs())
                    return true
                }
                KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_DPAD_DOWN -> {
                    viewModel.keyBrake = 1f
                    renderer.inputsRef.set(viewModel.buildControlInputs())
                    renderer.characterInputsRef.set(viewModel.buildCharacterInputs())
                    return true
                }
                KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DPAD_LEFT -> {
                    viewModel.keySteer = -1f
                    renderer.inputsRef.set(viewModel.buildControlInputs())
                    renderer.characterInputsRef.set(viewModel.buildCharacterInputs())
                    return true
                }
                KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    viewModel.keySteer = 1f
                    renderer.inputsRef.set(viewModel.buildControlInputs())
                    renderer.characterInputsRef.set(viewModel.buildCharacterInputs())
                    return true
                }
                KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> {
                    viewModel.keyCharSprint = true
                    renderer.characterInputsRef.set(viewModel.buildCharacterInputs())
                    return true
                }
                KeyEvent.KEYCODE_SPACE -> {
                    if (viewModel.uiState.value.playerMode == com.example.physics.PlayerMode.ON_FOOT) {
                        renderer.requestJump()
                    } else {
                        viewModel.keyHandbrake = true
                        renderer.inputsRef.set(viewModel.buildControlInputs())
                    }
                    return true
                }
                KeyEvent.KEYCODE_E -> {
                    if (viewModel.uiState.value.playerMode == com.example.physics.PlayerMode.ON_FOOT) {
                        renderer.requestReload()
                        return true
                    }
                }
                KeyEvent.KEYCODE_F -> {
                    viewModel.clearAllInputs()
                    renderer.inputsRef.set(viewModel.buildControlInputs())
                    renderer.characterInputsRef.set(viewModel.buildCharacterInputs())
                    renderer.requestEnterOrExitCar()
                    return true
                }
                KeyEvent.KEYCODE_C -> {
                    renderer.resetFreeCamera()
                    return true
                }
                KeyEvent.KEYCODE_R -> {
                    renderer.requestReset()
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (::renderer.isInitialized) {
            when (keyCode) {
                KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_DPAD_UP -> {
                    viewModel.keyThrottle = 0f
                    renderer.inputsRef.set(viewModel.buildControlInputs())
                    renderer.characterInputsRef.set(viewModel.buildCharacterInputs())
                    return true
                }
                KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_DPAD_DOWN -> {
                    viewModel.keyBrake = 0f
                    renderer.inputsRef.set(viewModel.buildControlInputs())
                    renderer.characterInputsRef.set(viewModel.buildCharacterInputs())
                    return true
                }
                KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DPAD_LEFT -> {
                    if (viewModel.keySteer < 0f) viewModel.keySteer = 0f
                    renderer.inputsRef.set(viewModel.buildControlInputs())
                    renderer.characterInputsRef.set(viewModel.buildCharacterInputs())
                    return true
                }
                KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (viewModel.keySteer > 0f) viewModel.keySteer = 0f
                    renderer.inputsRef.set(viewModel.buildControlInputs())
                    renderer.characterInputsRef.set(viewModel.buildCharacterInputs())
                    return true
                }
                KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> {
                    viewModel.keyCharSprint = false
                    renderer.characterInputsRef.set(viewModel.buildCharacterInputs())
                    return true
                }
                KeyEvent.KEYCODE_SPACE -> {
                    viewModel.keyHandbrake = false
                    renderer.inputsRef.set(viewModel.buildControlInputs())
                    return true
                }
            }
        }
        return super.onKeyUp(keyCode, event)
    }
}
