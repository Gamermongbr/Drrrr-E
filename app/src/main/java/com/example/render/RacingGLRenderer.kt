package com.example.render

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.physics.AtmospherePreset
import com.example.physics.BuildingPalette
import com.example.physics.BuildingShape
import com.example.physics.CameraController
import com.example.physics.CameraMode
import com.example.physics.CarLivery
import com.example.physics.CarPhysicsEngine
import com.example.physics.CarPreset
import com.example.physics.CharacterAnimState
import com.example.physics.CharacterInputs
import com.example.physics.CharacterPhysicsEngine
import com.example.physics.ControlInputs
import com.example.physics.CustomBuilding
import com.example.physics.CustomWorldData
import com.example.physics.DriveMode
import com.example.physics.GraphicsSettings
import com.example.physics.PlayerMode
import com.example.physics.PropType
import com.example.physics.RoadPolyline
import com.example.physics.RoadSurfaceSampler
import com.example.physics.RoadType
import com.example.physics.SnapKind
import com.example.physics.TelemetryState
import com.example.physics.TerrainBrushMode
import com.example.physics.TerrainField
import com.example.physics.TuningParams
import com.example.physics.Vec2
import com.example.physics.WeaponType
import com.example.physics.WorldMode
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class BuilderPreviewData(
    val strokePoints: List<Vec2> = emptyList(),
    val strokeWidth: Float = 8.5f,
    val isBridgeDraft: Boolean = false,
    val snapPoint: Vec2? = null,
    val snapKind: SnapKind = SnapKind.NONE,
    val magneticAnchor: Vec2? = null,
    val curveStart: Vec2? = null,
    val curveControl: Vec2? = null,
    val highlightedRoad: RoadPolyline? = null,
    val highlightIsDelete: Boolean = false,
    val terrainBrushCenter: Vec2? = null,
    val terrainBrushRadius: Float = 24f,
    val terrainBrushMode: TerrainBrushMode? = null
)

private data class StaticMeshVbo(
    val vboId: Int,
    val vertexCount: Int
)

private data class WeaponGpuVbos(
    val metal: StaticMeshVbo,
    val polymer: StaticMeshVbo,
    val accent: StaticMeshVbo,
    val muzzleOffsetZ: Float
)

class RacingGLRenderer(
    private val context: Context,
    private val onTelemetryUpdate: (TelemetryState) -> Unit,
    private val onAudioUpdate: (
        rpm: Float,
        throttle: Float,
        slip: Float,
        speedKmh: Float,
        isBraking: Boolean,
        isAirborne: Boolean,
        gearIndex: Int,
        roadWetness: Float,
        collisionImpact: Float,
        landingImpact: Float,
        propHit: Boolean
    ) -> Unit
) : GLSurfaceView.Renderer {

    private val physics = CarPhysicsEngine()
    private val characterPhysics = CharacterPhysicsEngine()
    private val cameraController = CameraController()

    val inputsRef = AtomicReference(ControlInputs())
    val characterInputsRef = AtomicReference(CharacterInputs())
    val driveModeRef = AtomicReference(DriveMode.TRACK)
    val cameraModeRef = AtomicReference(CameraMode.FREE_ORBIT)
    val liveryRef = AtomicReference(CarLivery.PATROL_SPEC)
    val tuningRef = AtomicReference(TuningParams())
    val settingsRef = AtomicReference(GraphicsSettings())
    val worldModeRef = AtomicReference(WorldMode.PROVING_GROUND)
    val customWorldRef = AtomicReference(CustomWorldData())
    val builderPreviewRef = AtomicReference(BuilderPreviewData())
    val selectedBuildingRef = AtomicReference<CustomBuilding?>(null)

    @Volatile
    var isWorldBuilderActive: Boolean = false

    @Volatile
    private var currentPlayerMode = PlayerMode.DRIVING

    @Volatile
    private var pendingReset = false

    @Volatile
    private var pendingSnapSpawnOnly = false

    @Volatile
    private var pendingToggleCar = false

    @Volatile
    private var pendingSummonCar: CarPreset? = null

    @Volatile
    private var pendingJump = false

    @Volatile
    private var pendingReload = false

    @Volatile
    var invertCameraY = false

    // Thread-safe GTA Free-View & 3D World Builder camera input accumulators
    private val camLock = Any()
    private var accumDragX = 0f
    private var accumDragY = 0f
    private var accumZoomFactor = 1f
    private var pendingCamSnap = false

    private var accumBuilderOrbitX = 0f
    private var accumBuilderOrbitY = 0f
    private var accumBuilderPanX = 0f
    private var accumBuilderPanY = 0f
    private var accumBuilderStepFwd = 0f
    private var accumBuilderStepRight = 0f
    private var accumBuilderZoom = 1f
    private var pendingBuilderReset = false
    private var pendingBuilderFocus: Pair<Float, Float>? = null

    // Snapshot of builder camera pose for thread-safe UI raycasting
    private var snapCamX = -16f
    private var snapCamY = 28f
    private var snapCamZ = 16f
    private var snapLookX = 0f
    private var snapLookY = 0.8f
    private var snapLookZ = -18f
    private var snapFov = 56f

    fun requestReset() {
        pendingReset = true
    }

    fun requestSnapToCustomSpawn() {
        pendingSnapSpawnOnly = true
    }

    fun requestEnterOrExitCar() {
        pendingToggleCar = true
    }

    fun requestSummonCar(preset: CarPreset) {
        pendingSummonCar = preset
    }

    fun requestJump() {
        pendingJump = true
    }

    fun requestReload() {
        pendingReload = true
    }

    fun triggerCarDoorRejectedGesture() {
        if (currentPlayerMode == PlayerMode.ON_FOOT && !characterPhysics.isNearCar(physics)) {
            characterPhysics.triggerRejectedActionGesture()
        }
    }

    fun addFreeCameraDrag(dxPx: Float, dyPx: Float) {
        synchronized(camLock) {
            accumDragX += dxPx
            accumDragY += if (invertCameraY) -dyPx else dyPx
        }
    }

    fun addFreeCameraZoom(scaleFactor: Float) {
        synchronized(camLock) {
            accumZoomFactor = (accumZoomFactor * scaleFactor).coerceIn(0.4f, 2.5f)
        }
    }

    fun resetFreeCamera() {
        synchronized(camLock) {
            pendingCamSnap = true
        }
    }

    fun addBuilderOrbitDrag(dxPx: Float, dyPx: Float) {
        synchronized(camLock) {
            accumBuilderOrbitX += dxPx
            accumBuilderOrbitY += if (invertCameraY) -dyPx else dyPx
        }
    }

    fun addBuilderPanDrag(dxPx: Float, dyPx: Float) {
        synchronized(camLock) {
            accumBuilderPanX += dxPx
            accumBuilderPanY += dyPx
        }
    }

    fun stepBuilderRelative(forwardMeters: Float, rightMeters: Float) {
        synchronized(camLock) {
            accumBuilderStepFwd += forwardMeters
            accumBuilderStepRight += rightMeters
        }
    }

    fun addBuilderZoom(scaleFactor: Float) {
        synchronized(camLock) {
            accumBuilderZoom = (accumBuilderZoom * scaleFactor).coerceIn(0.4f, 2.5f)
        }
    }

    fun focusBuilderAt(worldX: Float, worldZ: Float) {
        synchronized(camLock) {
            pendingBuilderFocus = Pair(worldX, worldZ)
        }
    }

    fun resetBuilderView() {
        synchronized(camLock) {
            pendingBuilderReset = true
        }
    }

    fun screenToGroundXZ(screenX: Float, screenY: Float, viewW: Float, viewH: Float): Vec2 {
        val cx: Float; val cy: Float; val cz: Float
        val lx: Float; val ly: Float; val lz: Float
        val fovDeg: Float
        synchronized(camLock) {
            cx = snapCamX; cy = snapCamY; cz = snapCamZ
            lx = snapLookX; ly = snapLookY; lz = snapLookZ
            fovDeg = snapFov
        }
        val w = viewW.coerceAtLeast(1f)
        val h = viewH.coerceAtLeast(1f)
        val aspect = w / h

        val fxRaw = lx - cx; val fyRaw = ly - cy; val fzRaw = lz - cz
        val fLen = sqrt(fxRaw * fxRaw + fyRaw * fyRaw + fzRaw * fzRaw).coerceAtLeast(0.0001f)
        val fx = fxRaw / fLen; val fy = fyRaw / fLen; val fz = fzRaw / fLen

        val rxRaw = -fz; val rzRaw = fx
        val rLen = sqrt(rxRaw * rxRaw + rzRaw * rzRaw).coerceAtLeast(0.0001f)
        val rx = rxRaw / rLen; val ry = 0f; val rz = rzRaw / rLen

        val ux = ry * fz - rz * fy
        val uy = rz * fx - rx * fz
        val uz = rx * fy - ry * fx

        val tanHalfFovY = kotlin.math.tan(Math.toRadians(fovDeg.toDouble() * 0.5)).toFloat()
        val tanHalfFovX = tanHalfFovY * aspect

        val ndcX = (2f * screenX / w) - 1f
        val ndcY = 1f - (2f * screenY / h)

        val dx = fx + rx * (ndcX * tanHalfFovX) + ux * (ndcY * tanHalfFovY)
        val dy = fy + ry * (ndcX * tanHalfFovX) + uy * (ndcY * tanHalfFovY)
        val dz = fz + rz * (ndcX * tanHalfFovX) + uz * (ndcY * tanHalfFovY)
        val dLen = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.0001f)
        val dirX = dx / dLen
        val dirY = min(-0.045f, dy / dLen)
        val dirZ = dz / dLen

        return if (worldModeRef.get() == WorldMode.CUSTOM_WORLD) {
            customWorldRef.get().terrain.rayIntersectXZ(cx, cy, cz, dirX, dirY, dirZ)
        } else {
            val t = (-cy / dirY).coerceIn(1f, 3500f)
            Vec2((cx + dirX * t).coerceIn(-5000f, 5000f), (cz + dirZ * t).coerceIn(-5000f, 5000f))
        }
    }

    // Shaders & cached GL locations
    private lateinit var shadowShader: ShaderProgram
    private var shadowULightMvp = -1; private var shadowAPos = -1

    private lateinit var planeShader: ShaderProgram
    private var planeUMvp = -1; private var planeUModel = -1; private var planeULightVp = -1
    private var planeUCamPos = -1; private var planeUFog = -1; private var planeUGroundTint = -1
    private var planeUSunDir = -1; private var planeUSunColor = -1; private var planeUSunIntensity = -1
    private var planeUFogDensity = -1; private var planeUShadowMode = -1; private var planeUShadowTexel = -1
    private var planeUShadowMap = -1; private var planeUDynLight = -1; private var planeUCarPos = -1
    private var planeUCarFwd = -1; private var planeUCarRight = -1; private var planeUBrakeGlow = -1
    private var planeUCarRearZ = -1; private var planeUCarTailX = -1
    private var planeUPatrolColor = -1; private var planeUWorldStyle = -1; private var planeUZenith = -1
    private var planeURoadReflection = -1; private var planeUSurfaceDetail = -1
    private var planeUVolumetricAtmo = -1; private var planeURealisticPbr = -1
    private var planeURainIntensity = -1; private var planeUTime = -1
    private var planeUConditionMode = -1; private var planeULightningBoost = -1
    private var planeUTerrainClip = -1
    private var planeAPos = -1

    private lateinit var terrainShader: ShaderProgram
    private var terUMvp = -1; private var terUModel = -1; private var terULightVp = -1
    private var terUCamPos = -1; private var terUFog = -1; private var terUGroundTint = -1
    private var terUSunDir = -1; private var terUSunColor = -1; private var terUSunIntensity = -1
    private var terUFogDensity = -1; private var terUShadowMode = -1; private var terUShadowTexel = -1
    private var terUShadowMap = -1; private var terUDynLight = -1; private var terUCarPos = -1
    private var terUCarFwd = -1; private var terUCarRight = -1; private var terUBrakeGlow = -1
    private var terUCarRearZ = -1; private var terUCarTailX = -1
    private var terUPatrolColor = -1; private var terUWorldStyle = -1; private var terUZenith = -1
    private var terURoadReflection = -1; private var terUSurfaceDetail = -1
    private var terUVolumetricAtmo = -1; private var terURealisticPbr = -1
    private var terURainIntensity = -1; private var terUTime = -1
    private var terUConditionMode = -1; private var terULightningBoost = -1
    private var terAPos = -1; private var terANormal = -1; private var terAUV = -1

    private lateinit var carShader: ShaderProgram
    private var carUMvp = -1; private var carUModel = -1; private var carULightVp = -1
    private var carUCamPos = -1; private var carUSunDir = -1; private var carUSunColor = -1
    private var carUSunIntensity = -1; private var carUAmbSky = -1; private var carUAmbGnd = -1
    private var carUFogColor = -1; private var carUFogDensity = -1
    private var carUBaseColor = -1; private var carUEmissive = -1
    private var carUShininess = -1; private var carUSpec = -1
    private var carUShadowMode = -1; private var carUShadowTexel = -1; private var carUShadowMap = -1
    private var carUDynLight = -1; private var carUCarPos = -1; private var carUCarFwd = -1
    private var carUZenith = -1; private var carURealisticPbr = -1; private var carUVolumetricAtmo = -1
    private var carURainIntensity = -1; private var carULightningBoost = -1
    private var carAPos = -1; private var carANormal = -1

    private lateinit var f50Shader: ShaderProgram
    private var f50UMvp = -1; private var f50UModel = -1; private var f50ULightVp = -1
    private var f50UCamPos = -1; private var f50USunDir = -1; private var f50USunColor = -1
    private var f50USunIntensity = -1; private var f50UAmbSky = -1; private var f50UAmbGnd = -1
    private var f50UFogColor = -1; private var f50UFogDensity = -1
    private var f50UBaseColor = -1; private var f50UEmissive = -1
    private var f50UShininess = -1; private var f50USpec = -1; private var f50UUseTex = -1
    private var f50UUvScale = -1; private var f50UTex = -1; private var f50UShadowMode = -1
    private var f50UShadowTexel = -1; private var f50UShadowMap = -1
    private var f50UDynLight = -1; private var f50UPatrolColor = -1
    private var f50UIsRoadSurface = -1; private var f50URoadReflection = -1; private var f50UZenith = -1
    private var f50UCarPos = -1; private var f50UCarFwd = -1; private var f50UCarRight = -1; private var f50UBrakeGlow = -1
    private var f50UCarRearZ = -1; private var f50UCarTailX = -1; private var f50UBrakeMinZ = -1; private var f50UBrakeEmissive = -1
    private var f50URealisticPbr = -1; private var f50UVolumetricAtmo = -1; private var f50USurfaceDetail = -1
    private var f50UIsCarBody = -1; private var f50URainIntensity = -1; private var f50UTime = -1
    private var f50UConditionMode = -1; private var f50ULightningBoost = -1
    private var f50UIsBuilding = -1; private var f50UBuildingNightGlow = -1; private var f50UBuildingSeed = -1
    private var f50APos = -1; private var f50ANormal = -1; private var f50AUV = -1

    private lateinit var skyShader: ShaderProgram
    private var skyUMvp = -1; private var skyUSunDir = -1; private var skyUHorizon = -1
    private var skyUMid = -1; private var skyUZenith = -1; private var skyUSunColor = -1
    private var skyUCloudColor = -1; private var skyUSunIntensity = -1; private var skyUCloudDensity = -1
    private var skyUTime = -1; private var skyUOvercast = -1; private var skyULightningBoost = -1; private var skyAPos = -1

    private lateinit var fxShader: ShaderProgram
    private var fxUMvp = -1; private var fxAPos = -1; private var fxAColor = -1

    private lateinit var rainShader: ShaderProgram
    private var rainUMvp = -1; private var rainAPos = -1; private var rainAColor = -1

    private lateinit var smokeShader: ShaderProgram
    private var smokeUMvp = -1; private var smokeUSunColor = -1; private var smokeUAmbSky = -1; private var smokeUFogColor = -1
    private var smokeAPos = -1; private var smokeAColor = -1; private var smokeAShape = -1

    private lateinit var bloomExtractShader: ShaderProgram
    private var beUSceneTex = -1; private var beUTexelSize = -1; private var beAPos = -1; private var beAUV = -1

    private lateinit var bloomBlurShader: ShaderProgram
    private var bbUTex = -1; private var bbUOffset = -1; private var bbAPos = -1; private var bbAUV = -1

    private lateinit var postCompositeShader: ShaderProgram
    private var pcUSceneTex = -1; private var pcUBloomTex = -1; private var pcUBloomEnabled = -1
    private var pcUBloomStrength = -1; private var pcUMotionBlurStrength = -1; private var pcUBlurSweep = -1
    private var pcUContrast = -1; private var pcUSaturation = -1; private var pcUExposure = -1; private var pcUVignette = -1
    private var pcUTexelSize = -1; private var pcUSunScreenPos = -1; private var pcUSunColor = -1
    private var pcUSunShafts = -1; private var pcUSharpness = -1; private var pcUChromatic = -1; private var pcUFilmic = -1
    private var pcAPos = -1; private var pcAUV = -1

    private lateinit var skinnedShader: ShaderProgram
    private var skUMvp = -1; private var skUModel = -1; private var skULightVp = -1
    private var skUBones = -1; private var skUCamPos = -1; private var skUSunDir = -1
    private var skUSunColor = -1; private var skUSunIntensity = -1; private var skUAmbSky = -1
    private var skUAmbGnd = -1; private var skUFogColor = -1; private var skUFogDensity = -1
    private var skUTex = -1; private var skUShadowMode = -1; private var skUShadowTexel = -1
    private var skUShadowMap = -1; private var skUDynLight = -1; private var skUCarPos = -1
    private var skUCarFwd = -1; private var skUPatrolColor = -1; private var skUZenith = -1
    private var skURealisticPbr = -1; private var skUVolumetricAtmo = -1
    private var skAPos = -1; private var skANormal = -1; private var skAUV = -1
    private var skAJoints = -1; private var skAWeights = -1

    private lateinit var skinnedShadowShader: ShaderProgram
    private var sksULightMvp = -1; private var sksUBones = -1
    private var sksAPos = -1; private var sksAJoints = -1; private var sksAWeights = -1

    // Trevor rigged character model & animator
    private lateinit var trevorModel: TrevorModel
    private lateinit var trevorAnimator: TrevorAnimator

    // Active supercar GPU model & grouped batches
    private lateinit var ferrariModel: FerrariF50Model
    private var loadedCarPreset: CarPreset = CarPreset.FERRARI_F50
    private lateinit var bodyOpaqueBatches: List<FerrariGpuBatch>
    private lateinit var bodyGlassBatches: List<FerrariGpuBatch>
    private lateinit var flWheelBatches: List<FerrariGpuBatch>
    private lateinit var frWheelBatches: List<FerrariGpuBatch>
    private lateinit var rlWheelBatches: List<FerrariGpuBatch>
    private lateinit var rrWheelBatches: List<FerrariGpuBatch>
    private lateinit var flCaliperBatches: List<FerrariGpuBatch>
    private lateinit var frCaliperBatches: List<FerrariGpuBatch>
    private var carTailRunVbo: StaticMeshVbo? = null
    private var carTailBrakeVbo: StaticMeshVbo? = null

    // Static obstacle GPU VBOs
    private lateinit var coneBaseVbo: StaticMeshVbo
    private lateinit var coneBodyVbo: StaticMeshVbo
    private lateinit var coneCollarVbo: StaticMeshVbo
    private lateinit var barrelVbo: StaticMeshVbo
    private lateinit var barrelStripeVbo: StaticMeshVbo
    private lateinit var rampVbo: StaticMeshVbo
    private lateinit var barrierVbo: StaticMeshVbo
    private val buildingShapeVbos = HashMap<BuildingShape, StaticMeshVbo>()
    private val weaponMeshes = HashMap<WeaponType, WeaponGpuVbos>()

    // Pre-allocated matrices for handheld weapon attachment
    private val trevorWorldMatrix = FloatArray(16)
    private val weaponLocalMatrix = FloatArray(16)

    // Custom World procedural textures & batched road/intersection VBOs
    private lateinit var worldTextures: WorldTextures
    private val customRoadVbos = HashMap<RoadType, Int>()
    private val customRoadVertCounts = HashMap<RoadType, Int>()
    private var customPlazaVboId = 0
    private var customPlazaVertCount = 0
    private var customMudPlazaVboId = 0
    private var customMudPlazaVertCount = 0
    private var customArmVboId = 0
    private var customArmVertCount = 0
    private var customBridgeVboId = 0
    private var customBridgeVertCount = 0
    private var customTerrainVboId = 0
    private var customTerrainIboId = 0
    private var customTerrainIndexCount = 0
    private var uploadedWorldVersion = -1
    private var sortedBuildingsWorldVersion = -1
    private var cachedSortedBuildings: List<CustomBuilding> = emptyList()

    // Static environment & post quad GPU VBOs
    private var planeVboId = 0
    private var skyVboId = 0
    private var shadowAoVboId = 0
    private var shadowAoVertexCount = 0
    private var quadVboId = 0
    private var skidVboId = 0
    private var smokeVboId = 0
    private var rainVboId = 0

    private lateinit var skidBuffer: FloatBuffer
    private lateinit var smokeBuffer: FloatBuffer
    private lateinit var rainBuffer: FloatBuffer
    private val maxSkidVerts = 320 * 6
    private val maxSmokeVerts = 240 * 6
    private val rainDropCount = 260
    private val maxRainVerts = (rainDropCount + 60) * 6

    // Offscreen FBOs (Shadow Map, Scene Render Target, Quarter-Res Bloom Ping-Pong)
    private var surfaceWidth = 0
    private var surfaceHeight = 0

    private var shadowFbo = 0
    private var shadowTex = 0
    private var shadowDepthRb = 0
    private var activeShadowSize = 0
    private var shadowFboReady = false

    private var sceneFbo = 0
    private var sceneTex = 0
    private var sceneDepthRb = 0
    private var sceneW = 0
    private var sceneH = 0
    private var activeResScale = -1f

    private var bloomFboA = 0
    private var bloomTexA = 0
    private var bloomFboB = 0
    private var bloomTexB = 0
    private var bloomW = 0
    private var bloomH = 0
    private var postFboReady = false

    // Pre-allocated matrices
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private val lightProjMatrix = FloatArray(16)
    private val lightViewMatrix = FloatArray(16)
    private val lightVpMatrix = FloatArray(16)
    private val lightMvpMatrix = FloatArray(16)

    // Camera state delegated to CameraController
    private val camX: Float get() = cameraController.camX
    private val camY: Float get() = cameraController.camY
    private val camZ: Float get() = cameraController.camZ
    private var aspectRatio = 16f / 9f

    // Timing & FPS
    private var lastTimeNs = 0L
    private var elapsedSec = 0f
    private var telemetryTimer = 0f
    private var fpsAccumTime = 0f
    private var fpsFrameCount = 0
    private var currentFps = 60
    private var avgFrameMs = 16.6f
    private var prevCamYaw = 0f
    private var prevCamPitchDeg = 16f
    private var hasPrevCamPose = false
    private var smoothBlurSweepX = 0f
    private var smoothBlurSweepY = 0f

    // Per-frame lighting, weather & atmosphere vectors
    private var effectiveSunIntensity = 1.35f
    private var lightningNextTimer = 2.4f
    private var lightningBoost = 0f
    private val sunDir = floatArrayOf(0.55f, 0.28f, -0.78f)
    private val horizonColor = floatArrayOf(0.98f, 0.50f, 0.22f)
    private val midColor = floatArrayOf(0.58f, 0.30f, 0.36f)
    private val zenithColor = floatArrayOf(0.12f, 0.19f, 0.42f)
    private val sunColor = floatArrayOf(1.0f, 0.68f, 0.32f)
    private val cloudColor = floatArrayOf(1.0f, 0.62f, 0.38f)
    private val groundTint = floatArrayOf(0.26f, 0.23f, 0.24f)
    private val ambSky = floatArrayOf(0.58f, 0.46f, 0.52f)
    private val ambGnd = floatArrayOf(0.26f, 0.20f, 0.18f)
    private val patrolColor = floatArrayOf(0f, 0f, 0f)
    private val carFwdVec = floatArrayOf(0f, 0f, -1f)
    private val carRightVec = floatArrayOf(1f, 0f, 0f)
    private val sunWorldVec = FloatArray(4)
    private val sunClipVec = FloatArray(4)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(horizonColor[0], horizonColor[1], horizonColor[2], 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)

        initShaders()

        trevorModel = TrevorAssetLoader.loadToGpu(context)
        trevorAnimator = TrevorAnimator(trevorModel)
        trevorAnimator.reset()

        carTailRunVbo = null
        carTailBrakeVbo = null
        loadCarModel(tuningRef.get().carPreset)

        coneBaseVbo = uploadStaticMesh(ObstacleMeshFactory.buildConeBaseMesh())
        coneBodyVbo = uploadStaticMesh(ObstacleMeshFactory.buildConeBodyMesh())
        coneCollarVbo = uploadStaticMesh(ObstacleMeshFactory.buildConeCollarMesh())
        barrelVbo = uploadStaticMesh(ObstacleMeshFactory.buildBarrelMesh())
        barrelStripeVbo = uploadStaticMesh(ObstacleMeshFactory.buildBarrelStripeMesh())
        rampVbo = uploadStaticMesh(ObstacleMeshFactory.buildUnitRampMesh())
        barrierVbo = uploadStaticMesh(ObstacleMeshFactory.buildUnitBarrierMesh())
        buildingShapeVbos.clear()
        for ((shape, verts) in WorldMeshBuilder.buildBuildingShapeMeshes()) {
            buildingShapeVbos[shape] = uploadTexturedStaticMesh(verts)
        }
        weaponMeshes.clear()
        weaponMeshes[WeaponType.PISTOL] = uploadWeaponGroup(WeaponMeshFactory.buildPistol())
        weaponMeshes[WeaponType.ASSAULT_RIFLE] = uploadWeaponGroup(WeaponMeshFactory.buildAssaultRifle())
        weaponMeshes[WeaponType.SHOTGUN] = uploadWeaponGroup(WeaponMeshFactory.buildShotgun())
        weaponMeshes[WeaponType.GRENADE] = uploadWeaponGroup(WeaponMeshFactory.buildGrenade())
        worldTextures = WorldTextureFactory.createAll()
        customRoadVbos.clear(); customRoadVertCounts.clear()
        customPlazaVboId = 0; customPlazaVertCount = 0
        customMudPlazaVboId = 0; customMudPlazaVertCount = 0
        customArmVboId = 0; customArmVertCount = 0
        customBridgeVboId = 0; customBridgeVertCount = 0
        customTerrainVboId = 0; customTerrainIboId = 0; customTerrainIndexCount = 0
        uploadedWorldVersion = -1

        planeVboId = uploadFloatArrayVbo(buildPlaneVerts())
        skyVboId = uploadFloatArrayVbo(buildSkyBoxVerts())
        quadVboId = uploadFloatArrayVbo(buildFullscreenQuadVerts())
        val shadowData = buildSoftShadowVerts()
        shadowAoVertexCount = shadowData.size / 7
        shadowAoVboId = uploadFloatArrayVbo(shadowData)

        skidBuffer = ByteBuffer.allocateDirect(maxSkidVerts * 7 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        smokeBuffer = ByteBuffer.allocateDirect(maxSmokeVerts * 11 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        rainBuffer = ByteBuffer.allocateDirect(maxRainVerts * 7 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        skidVboId = createDynamicVbo(maxSkidVerts * 7 * 4)
        smokeVboId = createDynamicVbo(maxSmokeVerts * 11 * 4)
        rainVboId = createDynamicVbo(maxRainVerts * 7 * 4)

        // Reset FBO handles on EGL context recreation
        shadowFbo = 0; shadowTex = 0; shadowDepthRb = 0; activeShadowSize = 0; shadowFboReady = false
        sceneFbo = 0; sceneTex = 0; sceneDepthRb = 0; activeResScale = -1f
        bloomFboA = 0; bloomTexA = 0; bloomFboB = 0; bloomTexB = 0; postFboReady = false

        lastTimeNs = System.nanoTime()
    }

    private fun initShaders() {
        shadowShader = ShaderProgram(Shaders.SHADOW_DEPTH_VERTEX, Shaders.SHADOW_DEPTH_FRAGMENT)
        shadowULightMvp = shadowShader.uniform("uLightMVP")
        shadowAPos = shadowShader.attr("aPos")

        planeShader = ShaderProgram(Shaders.PLANE_VERTEX, Shaders.PLANE_FRAGMENT)
        planeUMvp = planeShader.uniform("uMVP")
        planeUModel = planeShader.uniform("uModel")
        planeULightVp = planeShader.uniform("uLightVP")
        planeUCamPos = planeShader.uniform("uCamPos")
        planeUFog = planeShader.uniform("uFogColor")
        planeUGroundTint = planeShader.uniform("uGroundTint")
        planeUSunDir = planeShader.uniform("uSunDir")
        planeUSunColor = planeShader.uniform("uSunColor")
        planeUSunIntensity = planeShader.uniform("uSunIntensity")
        planeUFogDensity = planeShader.uniform("uFogDensity")
        planeUShadowMode = planeShader.uniform("uShadowMode")
        planeUShadowTexel = planeShader.uniform("uShadowTexel")
        planeUShadowMap = planeShader.uniform("uShadowMap")
        planeUDynLight = planeShader.uniform("uDynLightEnabled")
        planeUCarPos = planeShader.uniform("uCarPos")
        planeUCarFwd = planeShader.uniform("uCarFwd")
        planeUCarRight = planeShader.uniform("uCarRight")
        planeUCarRearZ = planeShader.uniform("uCarRearZ")
        planeUCarTailX = planeShader.uniform("uCarTailX")
        planeUBrakeGlow = planeShader.uniform("uBrakeGlow")
        planeUPatrolColor = planeShader.uniform("uPatrolColor")
        planeUWorldStyle = planeShader.uniform("uWorldStyle")
        planeUZenith = planeShader.uniform("uZenithColor")
        planeURoadReflection = planeShader.uniform("uRoadReflection")
        planeUSurfaceDetail = planeShader.uniform("uSurfaceDetail")
        planeUVolumetricAtmo = planeShader.uniform("uVolumetricAtmo")
        planeURealisticPbr = planeShader.uniform("uRealisticPbr")
        planeURainIntensity = planeShader.uniform("uRainIntensity")
        planeUTime = planeShader.uniform("uTime")
        planeUConditionMode = planeShader.uniform("uConditionMode")
        planeULightningBoost = planeShader.uniform("uLightningBoost")
        planeUTerrainClip = planeShader.uniform("uTerrainClip")
        planeAPos = planeShader.attr("aPos")

        terrainShader = ShaderProgram(Shaders.TERRAIN_VERTEX, Shaders.TERRAIN_FRAGMENT)
        terUMvp = terrainShader.uniform("uMVP")
        terUModel = terrainShader.uniform("uModel")
        terULightVp = terrainShader.uniform("uLightVP")
        terUCamPos = terrainShader.uniform("uCamPos")
        terUFog = terrainShader.uniform("uFogColor")
        terUGroundTint = terrainShader.uniform("uGroundTint")
        terUSunDir = terrainShader.uniform("uSunDir")
        terUSunColor = terrainShader.uniform("uSunColor")
        terUSunIntensity = terrainShader.uniform("uSunIntensity")
        terUFogDensity = terrainShader.uniform("uFogDensity")
        terUShadowMode = terrainShader.uniform("uShadowMode")
        terUShadowTexel = terrainShader.uniform("uShadowTexel")
        terUShadowMap = terrainShader.uniform("uShadowMap")
        terUDynLight = terrainShader.uniform("uDynLightEnabled")
        terUCarPos = terrainShader.uniform("uCarPos")
        terUCarFwd = terrainShader.uniform("uCarFwd")
        terUCarRight = terrainShader.uniform("uCarRight")
        terUCarRearZ = terrainShader.uniform("uCarRearZ")
        terUCarTailX = terrainShader.uniform("uCarTailX")
        terUBrakeGlow = terrainShader.uniform("uBrakeGlow")
        terUPatrolColor = terrainShader.uniform("uPatrolColor")
        terUWorldStyle = terrainShader.uniform("uWorldStyle")
        terUZenith = terrainShader.uniform("uZenithColor")
        terURoadReflection = terrainShader.uniform("uRoadReflection")
        terUSurfaceDetail = terrainShader.uniform("uSurfaceDetail")
        terUVolumetricAtmo = terrainShader.uniform("uVolumetricAtmo")
        terURealisticPbr = terrainShader.uniform("uRealisticPbr")
        terURainIntensity = terrainShader.uniform("uRainIntensity")
        terUTime = terrainShader.uniform("uTime")
        terUConditionMode = terrainShader.uniform("uConditionMode")
        terULightningBoost = terrainShader.uniform("uLightningBoost")
        terAPos = terrainShader.attr("aPos")
        terANormal = terrainShader.attr("aNormal")
        terAUV = terrainShader.attr("aUV")

        carShader = ShaderProgram(Shaders.CAR_VERTEX, Shaders.CAR_FRAGMENT)
        carUMvp = carShader.uniform("uMVP")
        carUModel = carShader.uniform("uModel")
        carULightVp = carShader.uniform("uLightVP")
        carUCamPos = carShader.uniform("uCamPos")
        carUSunDir = carShader.uniform("uSunDir")
        carUSunColor = carShader.uniform("uSunColor")
        carUSunIntensity = carShader.uniform("uSunIntensity")
        carUAmbSky = carShader.uniform("uAmbientSky")
        carUAmbGnd = carShader.uniform("uAmbientGround")
        carUFogColor = carShader.uniform("uFogColor")
        carUFogDensity = carShader.uniform("uFogDensity")
        carUBaseColor = carShader.uniform("uBaseColor")
        carUEmissive = carShader.uniform("uEmissive")
        carUShininess = carShader.uniform("uShininess")
        carUSpec = carShader.uniform("uSpecStrength")
        carUShadowMode = carShader.uniform("uShadowMode")
        carUShadowTexel = carShader.uniform("uShadowTexel")
        carUShadowMap = carShader.uniform("uShadowMap")
        carUDynLight = carShader.uniform("uDynLightEnabled")
        carUCarPos = carShader.uniform("uCarPos")
        carUCarFwd = carShader.uniform("uCarFwd")
        carUZenith = carShader.uniform("uZenithColor")
        carURealisticPbr = carShader.uniform("uRealisticPbr")
        carUVolumetricAtmo = carShader.uniform("uVolumetricAtmo")
        carURainIntensity = carShader.uniform("uRainIntensity")
        carULightningBoost = carShader.uniform("uLightningBoost")
        carAPos = carShader.attr("aPos")
        carANormal = carShader.attr("aNormal")

        f50Shader = ShaderProgram(Shaders.F50_VERTEX, Shaders.F50_FRAGMENT)
        f50UMvp = f50Shader.uniform("uMVP")
        f50UModel = f50Shader.uniform("uModel")
        f50ULightVp = f50Shader.uniform("uLightVP")
        f50UCamPos = f50Shader.uniform("uCamPos")
        f50USunDir = f50Shader.uniform("uSunDir")
        f50USunColor = f50Shader.uniform("uSunColor")
        f50USunIntensity = f50Shader.uniform("uSunIntensity")
        f50UAmbSky = f50Shader.uniform("uAmbientSky")
        f50UAmbGnd = f50Shader.uniform("uAmbientGround")
        f50UFogColor = f50Shader.uniform("uFogColor")
        f50UFogDensity = f50Shader.uniform("uFogDensity")
        f50UBaseColor = f50Shader.uniform("uBaseColor")
        f50UEmissive = f50Shader.uniform("uEmissive")
        f50UShininess = f50Shader.uniform("uShininess")
        f50USpec = f50Shader.uniform("uSpecStrength")
        f50UUseTex = f50Shader.uniform("uUseTex")
        f50UUvScale = f50Shader.uniform("uUvScale")
        f50UTex = f50Shader.uniform("uTex")
        f50UShadowMode = f50Shader.uniform("uShadowMode")
        f50UShadowTexel = f50Shader.uniform("uShadowTexel")
        f50UShadowMap = f50Shader.uniform("uShadowMap")
        f50UDynLight = f50Shader.uniform("uDynLightEnabled")
        f50UPatrolColor = f50Shader.uniform("uPatrolColor")
        f50UIsRoadSurface = f50Shader.uniform("uIsRoadSurface")
        f50URoadReflection = f50Shader.uniform("uRoadReflection")
        f50UZenith = f50Shader.uniform("uZenithColor")
        f50UCarPos = f50Shader.uniform("uCarPos")
        f50UCarFwd = f50Shader.uniform("uCarFwd")
        f50UCarRight = f50Shader.uniform("uCarRight")
        f50UCarRearZ = f50Shader.uniform("uCarRearZ")
        f50UCarTailX = f50Shader.uniform("uCarTailX")
        f50UBrakeGlow = f50Shader.uniform("uBrakeGlow")
        f50UBrakeMinZ = f50Shader.uniform("uBrakeMinZ")
        f50UBrakeEmissive = f50Shader.uniform("uBrakeEmissive")
        f50URealisticPbr = f50Shader.uniform("uRealisticPbr")
        f50UVolumetricAtmo = f50Shader.uniform("uVolumetricAtmo")
        f50USurfaceDetail = f50Shader.uniform("uSurfaceDetail")
        f50UIsCarBody = f50Shader.uniform("uIsCarBody")
        f50URainIntensity = f50Shader.uniform("uRainIntensity")
        f50UTime = f50Shader.uniform("uTime")
        f50UConditionMode = f50Shader.uniform("uConditionMode")
        f50ULightningBoost = f50Shader.uniform("uLightningBoost")
        f50UIsBuilding = f50Shader.uniform("uIsBuilding")
        f50UBuildingNightGlow = f50Shader.uniform("uBuildingNightGlow")
        f50UBuildingSeed = f50Shader.uniform("uBuildingSeed")
        f50APos = f50Shader.attr("aPos")
        f50ANormal = f50Shader.attr("aNormal")
        f50AUV = f50Shader.attr("aUV")

        skyShader = ShaderProgram(Shaders.SKY_VERTEX, Shaders.SKY_FRAGMENT)
        skyUMvp = skyShader.uniform("uMVP")
        skyUSunDir = skyShader.uniform("uSunDir")
        skyUHorizon = skyShader.uniform("uHorizonColor")
        skyUMid = skyShader.uniform("uMidColor")
        skyUZenith = skyShader.uniform("uZenithColor")
        skyUSunColor = skyShader.uniform("uSunColor")
        skyUCloudColor = skyShader.uniform("uCloudColor")
        skyUSunIntensity = skyShader.uniform("uSunIntensity")
        skyUCloudDensity = skyShader.uniform("uCloudDensity")
        skyUTime = skyShader.uniform("uTime")
        skyUOvercast = skyShader.uniform("uOvercast")
        skyULightningBoost = skyShader.uniform("uLightningBoost")
        skyAPos = skyShader.attr("aPos")

        fxShader = ShaderProgram(Shaders.FX_VERTEX, Shaders.FX_FRAGMENT)
        fxUMvp = fxShader.uniform("uMVP")
        fxAPos = fxShader.attr("aPos")
        fxAColor = fxShader.attr("aColor")

        rainShader = ShaderProgram(Shaders.RAIN_VERTEX, Shaders.RAIN_FRAGMENT)
        rainUMvp = rainShader.uniform("uMVP")
        rainAPos = rainShader.attr("aPos")
        rainAColor = rainShader.attr("aColor")

        smokeShader = ShaderProgram(Shaders.SMOKE_VERTEX, Shaders.SMOKE_FRAGMENT)
        smokeUMvp = smokeShader.uniform("uMVP")
        smokeUSunColor = smokeShader.uniform("uSunColor")
        smokeUAmbSky = smokeShader.uniform("uAmbientSky")
        smokeUFogColor = smokeShader.uniform("uFogColor")
        smokeAPos = smokeShader.attr("aPos")
        smokeAColor = smokeShader.attr("aColor")
        smokeAShape = smokeShader.attr("aShape")

        bloomExtractShader = ShaderProgram(Shaders.POST_VERTEX, Shaders.BLOOM_EXTRACT_FRAGMENT)
        beUSceneTex = bloomExtractShader.uniform("uSceneTex")
        beUTexelSize = bloomExtractShader.uniform("uTexelSize")
        beAPos = bloomExtractShader.attr("aPos")
        beAUV = bloomExtractShader.attr("aUV")

        bloomBlurShader = ShaderProgram(Shaders.POST_VERTEX, Shaders.BLOOM_BLUR_FRAGMENT)
        bbUTex = bloomBlurShader.uniform("uTex")
        bbUOffset = bloomBlurShader.uniform("uOffset")
        bbAPos = bloomBlurShader.attr("aPos")
        bbAUV = bloomBlurShader.attr("aUV")

        postCompositeShader = ShaderProgram(Shaders.POST_VERTEX, Shaders.POST_COMPOSITE_FRAGMENT)
        pcUSceneTex = postCompositeShader.uniform("uSceneTex")
        pcUBloomTex = postCompositeShader.uniform("uBloomTex")
        pcUBloomEnabled = postCompositeShader.uniform("uBloomEnabled")
        pcUBloomStrength = postCompositeShader.uniform("uBloomStrength")
        pcUMotionBlurStrength = postCompositeShader.uniform("uMotionBlurStrength")
        pcUBlurSweep = postCompositeShader.uniform("uBlurSweep")
        pcUContrast = postCompositeShader.uniform("uContrast")
        pcUSaturation = postCompositeShader.uniform("uSaturation")
        pcUExposure = postCompositeShader.uniform("uExposure")
        pcUVignette = postCompositeShader.uniform("uVignette")
        pcUTexelSize = postCompositeShader.uniform("uTexelSize")
        pcUSunScreenPos = postCompositeShader.uniform("uSunScreenPos")
        pcUSunColor = postCompositeShader.uniform("uSunColor")
        pcUSunShafts = postCompositeShader.uniform("uSunShafts")
        pcUSharpness = postCompositeShader.uniform("uSharpness")
        pcUChromatic = postCompositeShader.uniform("uChromatic")
        pcUFilmic = postCompositeShader.uniform("uFilmic")
        pcAPos = postCompositeShader.attr("aPos")
        pcAUV = postCompositeShader.attr("aUV")

        skinnedShader = ShaderProgram(Shaders.SKINNED_VERTEX, Shaders.SKINNED_FRAGMENT)
        skUMvp = skinnedShader.uniform("uMVP")
        skUModel = skinnedShader.uniform("uModel")
        skULightVp = skinnedShader.uniform("uLightVP")
        skUBones = skinnedShader.uniform("uBones")
        skUCamPos = skinnedShader.uniform("uCamPos")
        skUSunDir = skinnedShader.uniform("uSunDir")
        skUSunColor = skinnedShader.uniform("uSunColor")
        skUSunIntensity = skinnedShader.uniform("uSunIntensity")
        skUAmbSky = skinnedShader.uniform("uAmbientSky")
        skUAmbGnd = skinnedShader.uniform("uAmbientGround")
        skUFogColor = skinnedShader.uniform("uFogColor")
        skUFogDensity = skinnedShader.uniform("uFogDensity")
        skUTex = skinnedShader.uniform("uTex")
        skUShadowMode = skinnedShader.uniform("uShadowMode")
        skUShadowTexel = skinnedShader.uniform("uShadowTexel")
        skUShadowMap = skinnedShader.uniform("uShadowMap")
        skUDynLight = skinnedShader.uniform("uDynLightEnabled")
        skUCarPos = skinnedShader.uniform("uCarPos")
        skUCarFwd = skinnedShader.uniform("uCarFwd")
        skUPatrolColor = skinnedShader.uniform("uPatrolColor")
        skUZenith = skinnedShader.uniform("uZenithColor")
        skURealisticPbr = skinnedShader.uniform("uRealisticPbr")
        skUVolumetricAtmo = skinnedShader.uniform("uVolumetricAtmo")
        skAPos = skinnedShader.attr("aPos")
        skANormal = skinnedShader.attr("aNormal")
        skAUV = skinnedShader.attr("aUV")
        skAJoints = skinnedShader.attr("aJoints")
        skAWeights = skinnedShader.attr("aWeights")

        skinnedShadowShader = ShaderProgram(Shaders.SKINNED_SHADOW_VERTEX, Shaders.SHADOW_DEPTH_FRAGMENT)
        sksULightMvp = skinnedShadowShader.uniform("uLightMVP")
        sksUBones = skinnedShadowShader.uniform("uBones")
        sksAPos = skinnedShadowShader.attr("aPos")
        sksAJoints = skinnedShadowShader.attr("aJoints")
        sksAWeights = skinnedShadowShader.attr("aWeights")
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceWidth = width.coerceAtLeast(1)
        surfaceHeight = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
        aspectRatio = surfaceWidth.toFloat() / surfaceHeight.toFloat()
        Matrix.perspectiveM(projMatrix, 0, cameraController.fov, aspectRatio, 0.25f, 8000f)

        // Force post-FBO recreation on resize
        activeResScale = -1f
    }

    override fun onDrawFrame(gl: GL10?) {
        val frameStartNs = System.nanoTime()
        val dt = ((frameStartNs - lastTimeNs) / 1_000_000_000.0f).coerceIn(0.001f, 0.05f)
        lastTimeNs = frameStartNs
        elapsedSec += dt

        fpsAccumTime += dt
        fpsFrameCount++
        if (fpsAccumTime >= 0.45f) {
            currentFps = (fpsFrameCount / fpsAccumTime).toInt().coerceIn(1, 144)
            avgFrameMs = (fpsAccumTime / fpsFrameCount) * 1000f
            fpsAccumTime = 0f
            fpsFrameCount = 0
        }

        val worldMode = worldModeRef.get()
        val customWorld = customWorldRef.get()
        val builderActive = isWorldBuilderActive
        physics.setWorldState(worldMode, customWorld)
        if (worldMode == WorldMode.CUSTOM_WORLD && customWorld.version != uploadedWorldVersion) {
            rebuildCustomWorldVbos(customWorld)
            uploadedWorldVersion = customWorld.version
            if (builderActive) {
                pendingSnapSpawnOnly = true
            }
        }

        if (pendingReset) {
            pendingReset = false
            pendingSnapSpawnOnly = false
            val sx = if (worldMode == WorldMode.CUSTOM_WORLD) customWorld.carSpawnX else 0f
            val sz = if (worldMode == WorldMode.CUSTOM_WORLD) customWorld.carSpawnZ else 0f
            val syaw = if (worldMode == WorldMode.CUSTOM_WORLD) customWorld.carSpawnYaw else 0f
            physics.resetCar(sx, sz, syaw)
            characterPhysics.resetWeapons()
            currentPlayerMode = PlayerMode.DRIVING
            trevorAnimator.reset()
            cameraController.resetForDriving(syaw)
        } else if (pendingSnapSpawnOnly) {
            pendingSnapSpawnOnly = false
            val sx = if (worldMode == WorldMode.CUSTOM_WORLD) customWorld.carSpawnX else 0f
            val sz = if (worldMode == WorldMode.CUSTOM_WORLD) customWorld.carSpawnZ else 0f
            val syaw = if (worldMode == WorldMode.CUSTOM_WORLD) customWorld.carSpawnYaw else 0f
            physics.resetCar(sx, sz, syaw)
        }

        if (pendingToggleCar) {
            pendingToggleCar = false
            if (currentPlayerMode == PlayerMode.DRIVING) {
                characterPhysics.spawnOutsideCar(physics)
                trevorAnimator.reset()
                currentPlayerMode = PlayerMode.ON_FOOT
                cameraController.resetForOnFoot(characterPhysics.yaw)
            } else if (characterPhysics.isNearCar(physics)) {
                currentPlayerMode = PlayerMode.DRIVING
                cameraController.resetForDriving(physics.yaw)
            } else {
                characterPhysics.triggerRejectedActionGesture()
            }
            telemetryTimer = 1f // push updated PlayerMode immediately
        }

        val inputs = inputsRef.get()
        var charInputs = characterInputsRef.get()
        if (pendingJump) {
            pendingJump = false
            charInputs = charInputs.copy(jumpTrigger = true)
        }
        if (pendingReload) {
            pendingReload = false
            charInputs = charInputs.copy(reloadTrigger = true)
        }
        val driveMode = driveModeRef.get()
        val cameraMode = cameraModeRef.get()
        val livery = liveryRef.get()
        val tuning = tuningRef.get()
        val settings = settingsRef.get()

        val summonReq = pendingSummonCar
        if (summonReq != null) {
            pendingSummonCar = null
        }
        val desiredCar = summonReq ?: tuning.carPreset
        if (desiredCar != loadedCarPreset) {
            loadCarModel(desiredCar)
        }
        applyWheelGeometry(tuning)

        if (summonReq != null) {
            if (!builderActive && currentPlayerMode == PlayerMode.ON_FOOT) {
                val cy = characterPhysics.yaw
                val fwdX = -sin(cy)
                val fwdZ = -cos(cy)
                val rightX = cos(cy)
                val rightZ = -sin(cy)
                var sx = characterPhysics.x + fwdX * 2.95f + rightX * 1.15f
                var sz = characterPhysics.z + fwdZ * 2.95f + rightZ * 1.15f
                if (isPointBlockedForCar(sx, sz)) {
                    val altX = characterPhysics.x + fwdX * 3.15f
                    val altZ = characterPhysics.z + fwdZ * 3.15f
                    if (!isPointBlockedForCar(altX, altZ)) {
                        sx = altX
                        sz = altZ
                    }
                }
                physics.summonCarTo(sx, sz, cy - (PI.toFloat() * 0.5f))
            } else {
                physics.summonCarTo(physics.x, physics.z, physics.yaw)
            }
            telemetryTimer = 1f
        }

        invertCameraY = settings.invertCameraY
        val weather = settings.weather
        physics.setWeatherState(weather)
        if (weather.lightningEnabled && !builderActive) {
            lightningNextTimer -= dt
            if (lightningNextTimer <= 0f) {
                lightningBoost = 1.0f
                val pseudo = (sin(elapsedSec * 17.3f) * 0.5f + 0.5f) * 3.8f + 1.8f
                lightningNextTimer = pseudo
            }
            lightningBoost = (lightningBoost - dt * 3.1f).coerceAtLeast(0f)
        } else {
            lightningBoost = 0f
            lightningNextTimer = 2.2f
        }

        if (builderActive) {
            onAudioUpdate(950f, 0f, 0f, 0f, false, false, 2, weather.roadWetness, 0f, 0f, false)
        } else if (currentPlayerMode == PlayerMode.DRIVING) {
            physics.step(dt, inputs, driveMode, tuning)
            val spdKmh = sqrt(physics.vLong * physics.vLong + physics.vLat * physics.vLat) * 3.6f
            onAudioUpdate(
                physics.rpm,
                inputs.throttle,
                physics.rearSlipIntensity,
                spdKmh,
                physics.isBrakingLight,
                physics.isAirborne,
                physics.gearIndex,
                weather.roadWetness,
                physics.consumePendingCollisionImpact(),
                physics.consumePendingLandingImpact(),
                physics.consumePendingPropHit()
            )
        } else {
            // Parked Ferrari coasts gently to rest; Trevor moves & fights freely on foot
            val parkBrake = if (abs(physics.vLong) > 0.2f) 0.55f else 0f
            physics.step(dt, ControlInputs(brake = parkBrake), driveMode, tuning)
            characterPhysics.step(dt, charInputs.copy(cameraYaw = cameraController.activeViewYaw), physics)
            val animRate = when (characterPhysics.animState) {
                CharacterAnimState.WALK,
                CharacterAnimState.RIFLE_WALK_FWD,
                CharacterAnimState.RIFLE_WALK_BWD,
                CharacterAnimState.RIFLE_WALK_LEFT,
                CharacterAnimState.RIFLE_WALK_RIGHT -> (characterPhysics.speed / 2.2f).coerceIn(0.75f, 1.35f)
                CharacterAnimState.RUN,
                CharacterAnimState.RIFLE_RUN_FWD,
                CharacterAnimState.RIFLE_SPRINT_FWD -> (characterPhysics.speed / 5.2f).coerceIn(0.8f, 1.35f)
                else -> 1f
            }
            trevorAnimator.evaluate(
                dt = dt,
                desiredState = characterPhysics.animState,
                upperBodyState = characterPhysics.upperBodyAnimState,
                speedScale = animRate,
                equippedWeapon = characterPhysics.equippedWeapon
            )
            onAudioUpdate(950f, 0f, 0f, 0f, false, false, 2, weather.roadWetness, 0f, 0f, false)
        }

        updateCamera(dt, cameraMode, builderActive)
        updateMotionBlurKinematics(dt, builderActive)
        updateAtmosphereUniforms(settings)

        telemetryTimer += dt
        if (telemetryTimer >= 0.05f) {
            telemetryTimer = 0f
            val speedKmh = if (currentPlayerMode == PlayerMode.DRIVING) {
                (sqrt(physics.vLong * physics.vLong + physics.vLat * physics.vLat) * 3.6f).toInt()
            } else {
                (characterPhysics.speed * 3.6f).toInt()
            }
            val gearStr = when (physics.gearIndex) {
                0 -> "R"
                1 -> "N"
                else -> (physics.gearIndex - 1).toString()
            }
            val activeAnimLabel = characterPhysics.upperBodyAnimState?.label ?: characterPhysics.animState.label
            onTelemetryUpdate(
                TelemetryState(
                    speedKmh = speedKmh,
                    rpm = physics.rpm.toInt(),
                    maxRpm = 8500,
                    gearLabel = gearStr,
                    gLat = physics.gLat,
                    gLong = physics.gLong,
                    driftAngleDeg = abs(physics.driftAngleDeg).toInt(),
                    isDrifting = physics.rearSlipIntensity > 0.24f,
                    isAirborne = physics.isAirborne,
                    topSpeedKmh = physics.topSpeedKmh.toInt(),
                    conesHit = physics.conesHit,
                    distanceMeters = physics.distanceMeters,
                    steerNormalized = inputs.steer,
                    throttleActive = inputs.throttle,
                    brakeActive = inputs.brake,
                    handbrakeActive = inputs.handbrake,
                    fps = currentFps,
                    frameTimeMs = avgFrameMs,
                    playerMode = currentPlayerMode,
                    isNearCar = characterPhysics.isNearCar(physics),
                    characterAnimLabel = activeAnimLabel,
                    equippedWeapon = characterPhysics.equippedWeapon,
                    ammoInMag = characterPhysics.currentMagAmmo(),
                    ammoReserve = characterPhysics.currentReserveAmmo(),
                    isReloading = characterPhysics.isReloading,
                    carX = physics.x,
                    carZ = physics.z,
                    carYaw = physics.yaw,
                    camFocusX = if (builderActive) cameraController.builderPivotX else physics.x,
                    camFocusZ = if (builderActive) cameraController.builderPivotZ else physics.z,
                    camYaw = if (builderActive) cameraController.builderYaw else cameraController.activeViewYaw
                )
            )
        }

        ensureFbos(settings)

        // 1. Directional Shadow Map Pass (if enabled in Settings)
        val shadowModeFloat: Float
        if (settings.shadowsEnabled && shadowFboReady) {
            renderShadowMapPass(settings, worldMode, customWorld, builderActive)
            shadowModeFloat = if (settings.shadowQuality.mapSize >= 1024) 2f else 1f
        } else {
            shadowModeFloat = 0f
        }

        // Bind Shadow Map to Texture Unit 1 for scene shaders
        if (shadowModeFloat > 0.5f) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shadowTex)
        }

        val usePostPipeline = needsPostPipeline(settings) && postFboReady

        // 2. Render Main 3D Scene (either to SceneFBO for Post-FX or directly to Screen)
        if (usePostPipeline) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, sceneFbo)
            GLES20.glViewport(0, 0, sceneW, sceneH)
        } else {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
        }

        GLES20.glClearColor(horizonColor[0], horizonColor[1], horizonColor[2], 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        renderSkyDome(settings)
        val worldStyle = when {
            worldMode == WorldMode.PROVING_GROUND -> 0f
            builderActive -> 2f
            else -> 1f
        }
        renderPlane(settings, shadowModeFloat, worldStyle)

        if (worldMode == WorldMode.CUSTOM_WORLD) {
            if (customTerrainIndexCount > 0 && customTerrainVboId != 0 && customTerrainIboId != 0) {
                renderCustomTerrain(settings, shadowModeFloat, worldStyle)
            }
            renderCustomWorldRoads(settings, shadowModeFloat)
        }

        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)

        if (settings.shadowsEnabled) {
            renderSoftContactShadow()
        }
        if (settings.effectsEnabled) {
            renderSkidMarks()
        }

        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)

        if (worldMode == WorldMode.CUSTOM_WORLD) {
            renderCustomBuildings(customWorld, settings, shadowModeFloat)
        } else {
            renderObstacles(settings, shadowModeFloat)
        }
        renderFerrariF50(livery, settings, shadowModeFloat)
        if (!builderActive && currentPlayerMode == PlayerMode.ON_FOOT) {
            renderTrevor(settings, shadowModeFloat)
            renderTrevorWeapon(settings, shadowModeFloat)
        }
        if (!builderActive) {
            renderFlyingGrenades(settings, shadowModeFloat)
        }

        if (builderActive) {
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            GLES20.glDepthMask(false)
            renderBuilderPreviewOverlay()
            GLES20.glDepthMask(true)
            GLES20.glDisable(GLES20.GL_BLEND)
        } else if (settings.effectsEnabled || settings.weather.rainIntensity > 0.01f) {
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            GLES20.glDepthMask(false)
            if (settings.effectsEnabled) {
                renderSmokeParticles()
            }
            if (settings.weather.rainIntensity > 0.01f) {
                renderRainAndSplashes(settings)
            }
            GLES20.glDepthMask(true)
            GLES20.glDisable(GLES20.GL_BLEND)
        }

        // 3. Post-Processing Pass (Bloom + Motion Blur + Enhanced Grading)
        if (usePostPipeline) {
            renderPostProcessing(settings)
        }

        // 4. Configurable Frame Rate Cap (30 / 45 / 60 / Unlimited)
        val cap = settings.fpsLimit.targetFps
        if (cap > 0) {
            val targetNs = 1_000_000_000L / cap
            val remainNs = targetNs - (System.nanoTime() - frameStartNs)
            if (remainNs > 1_200_000L) {
                try {
                    Thread.sleep(remainNs / 1_000_000L, (remainNs % 1_000_000L).toInt())
                } catch (_: InterruptedException) {
                }
            }
        }
    }

    private fun conditionModeFloat(atmo: AtmospherePreset): Float = when (atmo) {
        AtmospherePreset.DUSK -> 0f
        AtmospherePreset.SUNSET -> 1f
        AtmospherePreset.SUNRISE -> 2f
        AtmospherePreset.DAYLIGHT -> 3f
        AtmospherePreset.NIGHT -> 4f
    }

    private fun updateAtmosphereUniforms(settings: GraphicsSettings) {
        val atmo = settings.atmosphere
        val elevDeg = settings.sunElevationDeg.coerceIn(3f, 85f)
        val azimDeg = settings.sunAzimuthDeg
        val elevRad = Math.toRadians(elevDeg.toDouble()).toFloat()
        val azimRad = Math.toRadians(azimDeg.toDouble()).toFloat()

        sunDir[0] = cos(elevRad) * sin(azimRad)
        sunDir[1] = sin(elevRad)
        sunDir[2] = cos(elevRad) * cos(azimRad)

        horizonColor[0] = atmo.horizonR; horizonColor[1] = atmo.horizonG; horizonColor[2] = atmo.horizonB
        midColor[0] = atmo.midR; midColor[1] = atmo.midG; midColor[2] = atmo.midB
        zenithColor[0] = atmo.zenithR; zenithColor[1] = atmo.zenithG; zenithColor[2] = atmo.zenithB
        sunColor[0] = atmo.sunR; sunColor[1] = atmo.sunG; sunColor[2] = atmo.sunB
        cloudColor[0] = atmo.cloudR; cloudColor[1] = atmo.cloudG; cloudColor[2] = atmo.cloudB
        groundTint[0] = atmo.groundTintR; groundTint[1] = atmo.groundTintG; groundTint[2] = atmo.groundTintB
        ambSky[0] = atmo.ambientSkyR; ambSky[1] = atmo.ambientSkyG; ambSky[2] = atmo.ambientSkyB
        ambGnd[0] = atmo.ambientGndR; ambGnd[1] = atmo.ambientGndG; ambGnd[2] = atmo.ambientGndB

        val overcast = settings.weather.stormOvercast.coerceIn(0f, 1f)
        effectiveSunIntensity = atmo.sunIntensity * (1f - overcast * 0.54f)
        if (overcast > 0.01f) {
            val isNightAtmo = atmo == AtmospherePreset.NIGHT
            val nightScale = if (isNightAtmo) 0.16f else 1.0f
            val horR = 0.27f * nightScale; val horG = 0.32f * nightScale; val horB = 0.40f * nightScale
            val midR = 0.21f * nightScale; val midG = 0.25f * nightScale; val midB = 0.33f * nightScale
            horizonColor[0] += (horR - horizonColor[0]) * (overcast * 0.72f)
            horizonColor[1] += (horG - horizonColor[1]) * (overcast * 0.72f)
            horizonColor[2] += (horB - horizonColor[2]) * (overcast * 0.68f)

            midColor[0] += (midR - midColor[0]) * (overcast * 0.74f)
            midColor[1] += (midG - midColor[1]) * (overcast * 0.74f)
            midColor[2] += (midB - midColor[2]) * (overcast * 0.70f)

            zenithColor[0] += (0.095f * nightScale - zenithColor[0]) * (overcast * 0.74f)
            zenithColor[1] += (0.125f * nightScale - zenithColor[1]) * (overcast * 0.74f)
            zenithColor[2] += (0.195f * nightScale - zenithColor[2]) * (overcast * 0.72f)

            cloudColor[0] += (0.34f * nightScale - cloudColor[0]) * (overcast * 0.78f)
            cloudColor[1] += (0.38f * nightScale - cloudColor[1]) * (overcast * 0.78f)
            cloudColor[2] += (0.46f * nightScale - cloudColor[2]) * (overcast * 0.76f)

            sunColor[0] += (0.76f - sunColor[0]) * (overcast * 0.66f)
            sunColor[1] += (0.82f - sunColor[1]) * (overcast * 0.66f)
            sunColor[2] += (0.94f - sunColor[2]) * (overcast * 0.62f)

            ambSky[0] += (0.31f * nightScale - ambSky[0]) * (overcast * 0.55f) + lightningBoost * 0.22f
            ambSky[1] += (0.36f * nightScale - ambSky[1]) * (overcast * 0.55f) + lightningBoost * 0.26f
            ambSky[2] += (0.46f * nightScale - ambSky[2]) * (overcast * 0.50f) + lightningBoost * 0.34f

            ambGnd[0] = ambGnd[0] * (1f - overcast * 0.25f) + lightningBoost * 0.08f
            ambGnd[1] = ambGnd[1] * (1f - overcast * 0.25f) + lightningBoost * 0.10f
            ambGnd[2] = ambGnd[2] * (1f - overcast * 0.20f) + lightningBoost * 0.14f
        }

        carFwdVec[0] = -sin(physics.yaw); carFwdVec[1] = 0f; carFwdVec[2] = -cos(physics.yaw)
        carRightVec[0] = cos(physics.yaw); carRightVec[1] = 0f; carRightVec[2] = -sin(physics.yaw)

        if (loadedCarPreset == CarPreset.FERRARI_F50 && liveryRef.get() == CarLivery.PATROL_SPEC) {
            val pulse = sin(elapsedSec * 9.5f)
            if (pulse > 0f) {
                patrolColor[0] = 1.0f * pulse; patrolColor[1] = 0.14f * pulse; patrolColor[2] = 0.18f * pulse
            } else {
                val n = -pulse
                patrolColor[0] = 0.14f * n; patrolColor[1] = 0.36f * n; patrolColor[2] = 1.0f * n
            }
        } else {
            patrolColor[0] = 0f; patrolColor[1] = 0f; patrolColor[2] = 0f
        }
    }

    private fun loadCarModel(preset: CarPreset) {
        if (::ferrariModel.isInitialized) {
            ferrariModel.release()
        }
        val oldTailRun = carTailRunVbo?.vboId ?: 0
        val oldTailBrake = carTailBrakeVbo?.vboId ?: 0
        if (oldTailRun != 0 || oldTailBrake != 0) {
            val drop = intArrayOf(oldTailRun, oldTailBrake).filter { it != 0 }.toIntArray()
            if (drop.isNotEmpty()) GLES20.glDeleteBuffers(drop.size, drop, 0)
        }
        ferrariModel = FerrariAssetLoader.loadToGpu(context, preset)
        val tailMeshes = CarTaillightFactory.buildForPreset(preset)
        carTailRunVbo = if (tailMeshes.runningLights.vertexCount > 0) uploadStaticMesh(tailMeshes.runningLights) else null
        carTailBrakeVbo = if (tailMeshes.brakeLights.vertexCount > 0) uploadStaticMesh(tailMeshes.brakeLights) else null
        loadedCarPreset = preset
        bodyOpaqueBatches = ferrariModel.batches.filter { it.groupId == FerrariF50Model.GROUP_BODY && !it.isGlass }
        bodyGlassBatches = ferrariModel.batches.filter { it.groupId == FerrariF50Model.GROUP_BODY && it.isGlass }
        flWheelBatches = ferrariModel.batches.filter { it.groupId == FerrariF50Model.GROUP_FL_WHEEL }
        frWheelBatches = ferrariModel.batches.filter { it.groupId == FerrariF50Model.GROUP_FR_WHEEL }
        rlWheelBatches = ferrariModel.batches.filter { it.groupId == FerrariF50Model.GROUP_RL_WHEEL }
        rrWheelBatches = ferrariModel.batches.filter { it.groupId == FerrariF50Model.GROUP_RR_WHEEL }
        flCaliperBatches = ferrariModel.batches.filter { it.groupId == FerrariF50Model.GROUP_FL_CALIPER }
        frCaliperBatches = ferrariModel.batches.filter { it.groupId == FerrariF50Model.GROUP_FR_CALIPER }
    }

    private fun applyWheelGeometry(tuning: TuningParams) {
        val wScale = tuning.wheelScale.coerceIn(0.80f, 1.28f)
        val trackOff = tuning.wheelTrackOffset.coerceIn(-0.14f, 0.20f)
        val longOff = tuning.wheelLongOffset.coerceIn(-0.14f, 0.14f)
        val avgRadius = 0.5f * (ferrariModel.frontRadius + ferrariModel.rearRadius)
        physics.applyGeometry(
            frontZ = ferrariModel.frontHubZ - longOff,
            rearZ = ferrariModel.rearHubZ + longOff,
            trackHalf = ferrariModel.rearHubX + trackOff,
            radius = avgRadius * wScale
        )
    }

    private fun isPointBlockedForCar(wx: Float, wz: Float): Boolean {
        val carPad = 1.25f
        for (b in physics.activeBarriers) {
            val dx = wx - b.x
            val dz = wz - b.z
            val cosB = cos(b.yawRad)
            val sinB = sin(b.yawRad)
            val lx = dx * cosB - dz * sinB
            val lz = dx * sinB + dz * cosB
            if (abs(lx) < b.halfW + carPad && abs(lz) < b.halfL + carPad) return true
        }
        return false
    }

    private fun needsPostPipeline(settings: GraphicsSettings): Boolean {
        if (settings.bloomEnabled || settings.motionBlurEnabled) return true
        if (!settings.enhancedGraphicsEnabled) return false
        return settings.realisticLightingEnabled ||
            settings.volumetricAtmosphereEnabled ||
            settings.sunShaftsStrength > 0.01f ||
            settings.sharpness > 0.01f ||
            settings.chromaticAberration > 0.01f ||
            abs(settings.contrast - 1.0f) > 0.01f ||
            abs(settings.saturation - 1.0f) > 0.01f ||
            abs(settings.exposure - 1.0f) > 0.01f ||
            settings.vignetteIntensity > 0.005f
    }

    private fun effectiveRoadReflection(settings: GraphicsSettings): Float {
        val userRefl = if (settings.enhancedGraphicsEnabled && settings.roadReflectionsEnabled) {
            settings.roadReflectionStrength.coerceIn(0f, 1f)
        } else 0f
        return max(userRefl, settings.weather.roadWetness * 0.94f).coerceIn(0f, 1f)
    }

    private fun updateMotionBlurKinematics(dt: Float, builderActive: Boolean) {
        val curYaw = if (builderActive) cameraController.builderYaw else cameraController.orbitWorldYaw
        val curPitch = if (builderActive) cameraController.builderPitchDeg else cameraController.freePitchDeg
        if (!hasPrevCamPose) {
            prevCamYaw = curYaw
            prevCamPitchDeg = curPitch
            hasPrevCamPose = true
            smoothBlurSweepX = 0f
            smoothBlurSweepY = 0f
            return
        }
        var dYaw = (curYaw - prevCamYaw) % (2f * PI.toFloat())
        if (dYaw > PI.toFloat()) dYaw -= 2f * PI.toFloat()
        if (dYaw < -PI.toFloat()) dYaw += 2f * PI.toFloat()
        val dPitchRad = Math.toRadians((curPitch - prevCamPitchDeg).toDouble()).toFloat()
        prevCamYaw = curYaw
        prevCamPitchDeg = curPitch

        val yawRate = dYaw / dt
        val pitchRate = dPitchRad / dt
        val carOmega = if (!builderActive && currentPlayerMode == PlayerMode.DRIVING) {
            physics.omega * 0.42f
        } else 0f

        val targetX = ((yawRate * 0.22f + carOmega * 0.25f) * 0.042f).coerceIn(-0.048f, 0.048f)
        val targetY = ((pitchRate * 0.20f) * 0.032f).coerceIn(-0.036f, 0.036f)
        val alpha = min(1f, dt * 14f)
        smoothBlurSweepX += (targetX - smoothBlurSweepX) * alpha
        smoothBlurSweepY += (targetY - smoothBlurSweepY) * alpha
    }

    private fun ensureFbos(settings: GraphicsSettings) {
        if (surfaceWidth <= 0 || surfaceHeight <= 0) return

        // Shadow Map FBO
        val reqShadowSize = settings.shadowQuality.mapSize
        if (settings.shadowsEnabled && (!shadowFboReady || activeShadowSize != reqShadowSize)) {
            destroyShadowFbo()
            createShadowFbo(reqShadowSize)
        }

        // Scene & Bloom FBOs
        val reqScale = settings.resolutionScale.scale
        val needPost = needsPostPipeline(settings)
        if (needPost && (!postFboReady || activeResScale != reqScale)) {
            destroyPostFbos()
            createPostFbos(reqScale)
        }
    }

    private fun createShadowFbo(size: Int) {
        val fbos = IntArray(1)
        val texs = IntArray(1)
        val rbs = IntArray(1)

        GLES20.glGenFramebuffers(1, fbos, 0)
        GLES20.glGenTextures(1, texs, 0)
        GLES20.glGenRenderbuffers(1, rbs, 0)

        shadowFbo = fbos[0]
        shadowTex = texs[0]
        shadowDepthRb = rbs[0]

        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shadowTex)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA,
            size, size, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
        )
        // CRITICAL: GL_NEAREST preserves packed 16-bit RG depth boundaries
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, shadowDepthRb)
        GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, size, size)

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, shadowFbo)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, shadowTex, 0)
        GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, shadowDepthRb)

        shadowFboReady = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE
        activeShadowSize = size
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    private fun destroyShadowFbo() {
        if (shadowFbo != 0) GLES20.glDeleteFramebuffers(1, intArrayOf(shadowFbo), 0)
        if (shadowTex != 0) GLES20.glDeleteTextures(1, intArrayOf(shadowTex), 0)
        if (shadowDepthRb != 0) GLES20.glDeleteRenderbuffers(1, intArrayOf(shadowDepthRb), 0)
        shadowFbo = 0; shadowTex = 0; shadowDepthRb = 0; shadowFboReady = false
    }

    private fun createPostFbos(scale: Float) {
        sceneW = (surfaceWidth * scale).toInt().coerceAtLeast(320)
        sceneH = (surfaceHeight * scale).toInt().coerceAtLeast(180)
        bloomW = (sceneW / 4).coerceAtLeast(80)
        bloomH = (sceneH / 4).coerceAtLeast(45)

        val fbos = IntArray(3)
        val texs = IntArray(3)
        val rbs = IntArray(1)
        GLES20.glGenFramebuffers(3, fbos, 0)
        GLES20.glGenTextures(3, texs, 0)
        GLES20.glGenRenderbuffers(1, rbs, 0)

        sceneFbo = fbos[0]; bloomFboA = fbos[1]; bloomFboB = fbos[2]
        sceneTex = texs[0]; bloomTexA = texs[1]; bloomTexB = texs[2]
        sceneDepthRb = rbs[0]

        // Scene Color + Depth
        setupColorTex(sceneTex, sceneW, sceneH)
        GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, sceneDepthRb)
        GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, sceneW, sceneH)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, sceneFbo)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, sceneTex, 0)
        GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, sceneDepthRb)
        val ok0 = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE

        // Bloom Ping-Pong A & B
        setupColorTex(bloomTexA, bloomW, bloomH)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, bloomFboA)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, bloomTexA, 0)
        val ok1 = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE

        setupColorTex(bloomTexB, bloomW, bloomH)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, bloomFboB)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, bloomTexB, 0)
        val ok2 = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE

        postFboReady = ok0 && ok1 && ok2
        activeResScale = scale
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    private fun setupColorTex(texId: Int, w: Int, h: Int) {
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA,
            w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
        )
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    }

    private fun destroyPostFbos() {
        val fbos = intArrayOf(sceneFbo, bloomFboA, bloomFboB).filter { it != 0 }.toIntArray()
        if (fbos.isNotEmpty()) GLES20.glDeleteFramebuffers(fbos.size, fbos, 0)
        val texs = intArrayOf(sceneTex, bloomTexA, bloomTexB).filter { it != 0 }.toIntArray()
        if (texs.isNotEmpty()) GLES20.glDeleteTextures(texs.size, texs, 0)
        if (sceneDepthRb != 0) GLES20.glDeleteRenderbuffers(1, intArrayOf(sceneDepthRb), 0)
        sceneFbo = 0; bloomFboA = 0; bloomFboB = 0
        sceneTex = 0; bloomTexA = 0; bloomTexB = 0
        sceneDepthRb = 0; postFboReady = false
    }

    private fun renderShadowMapPass(
        settings: GraphicsSettings,
        worldMode: WorldMode,
        customWorld: CustomWorldData,
        builderActive: Boolean
    ) {
        // Keep shadow casting elevation >= 15 deg so sunrise & sunset shadows stretch accurately without clipping
        val shadowElevRad = Math.toRadians(max(settings.sunElevationDeg, 15f).coerceAtMost(84f).toDouble()).toFloat()
        val azimRad = Math.toRadians(settings.sunAzimuthDeg.toDouble()).toFloat()
        val sDirX = cos(shadowElevRad) * sin(azimRad)
        val sDirY = sin(shadowElevRad)
        val sDirZ = cos(shadowElevRad) * cos(azimRad)

        val focusX = when {
            builderActive -> cameraController.builderPivotX
            currentPlayerMode == PlayerMode.ON_FOOT -> characterPhysics.x
            else -> physics.x
        }
        val focusZ = when {
            builderActive -> cameraController.builderPivotZ
            currentPlayerMode == PlayerMode.ON_FOOT -> characterPhysics.z
            else -> physics.z
        }
        val focusY = when {
            builderActive -> cameraController.builderPivotY
            worldMode == WorldMode.CUSTOM_WORLD -> customWorld.terrain.sampleHeight(focusX, focusZ)
            else -> 0f
        }
        val snapX = floor(focusX * 2f) * 0.5f
        val snapZ = floor(focusZ * 2f) * 0.5f

        val frustumHalf = if (builderActive) 64f else 36f
        Matrix.orthoM(lightProjMatrix, 0, -frustumHalf, frustumHalf, -frustumHalf, frustumHalf, 2f, 185f)
        Matrix.setLookAtM(
            lightViewMatrix, 0,
            snapX + sDirX * 68f, focusY + sDirY * 68f, snapZ + sDirZ * 68f,
            snapX, focusY, snapZ,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(lightVpMatrix, 0, lightProjMatrix, 0, lightViewMatrix, 0)

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, shadowFbo)
        GLES20.glViewport(0, 0, activeShadowSize, activeShadowSize)
        GLES20.glClearColor(1f, 1f, 1f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        shadowShader.use()
        GLES20.glEnableVertexAttribArray(shadowAPos)

        val yawDeg = Math.toDegrees(physics.yaw.toDouble()).toFloat()
        val pitchDeg = Math.toDegrees(physics.pitchRad.toDouble()).toFloat()
        val rollDeg = Math.toDegrees(physics.rollRad.toDouble()).toFloat()
        val steerDeg = Math.toDegrees(physics.steerAngleRad.toDouble()).toFloat()
        val spinDeg = -Math.toDegrees(physics.wheelSpinRad.toDouble()).toFloat()

        val tuning = tuningRef.get()
        val wScale = tuning.wheelScale.coerceIn(0.80f, 1.28f)
        val trackOff = tuning.wheelTrackOffset.coerceIn(-0.14f, 0.20f)
        val rideOff = tuning.wheelRideHeight.coerceIn(-0.07f, 0.16f)
        val longOff = tuning.wheelLongOffset.coerceIn(-0.14f, 0.14f)
        val effFrontHubY = ferrariModel.frontHubY + (wScale - 1f) * ferrariModel.frontRadius
        val effRearHubY = ferrariModel.rearHubY + (wScale - 1f) * ferrariModel.rearRadius
        val chassisLiftY = rideOff + (wScale - 1f) * 0.5f * (ferrariModel.frontRadius + ferrariModel.rearRadius)
        val effFrontHubX = (ferrariModel.frontHubX + trackOff).coerceAtLeast(0.45f)
        val effRearHubX = (ferrariModel.rearHubX + trackOff).coerceAtLeast(0.45f)
        val effFrontHubZ = ferrariModel.frontHubZ - longOff
        val effRearHubZ = ferrariModel.rearHubZ + longOff

        // Car Body Shadow
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, physics.x, physics.y + chassisLiftY, physics.z)
        Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, rollDeg, 0f, 0f, 1f)
        drawF50BatchesShadow(bodyOpaqueBatches)

        // Four Wheels Shadow
        drawWheelShadow(-effFrontHubX, effFrontHubY, effFrontHubZ, wScale, yawDeg, pitchDeg, rollDeg, steerDeg, spinDeg, flWheelBatches)
        drawWheelShadow(effFrontHubX, effFrontHubY, effFrontHubZ, wScale, yawDeg, pitchDeg, rollDeg, steerDeg, spinDeg, frWheelBatches)
        drawWheelShadow(-effRearHubX, effRearHubY, effRearHubZ, wScale, yawDeg, pitchDeg, rollDeg, 0f, spinDeg, rlWheelBatches)
        drawWheelShadow(effRearHubX, effRearHubY, effRearHubZ, wScale, yawDeg, pitchDeg, rollDeg, 0f, spinDeg, rrWheelBatches)

        val shadowCullSq = if (builderActive) 95f * 95f else 48f * 48f
        if (worldMode == WorldMode.CUSTOM_WORLD) {
            if (customBridgeVertCount > 0 && customBridgeVboId != 0) {
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.multiplyMM(lightMvpMatrix, 0, lightVpMatrix, 0, modelMatrix, 0)
                GLES20.glUniformMatrix4fv(shadowULightMvp, 1, false, lightMvpMatrix, 0)
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, customBridgeVboId)
                GLES20.glVertexAttribPointer(shadowAPos, 3, GLES20.GL_FLOAT, false, 32, 0)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, customBridgeVertCount)
            }
            for (b in customWorld.buildings) {
                val dx = b.x - snapX; val dz = b.z - snapZ
                val maxHalf = max(b.width, b.length) * 0.5f + (if (builderActive) 95f else 48f)
                if (dx * dx + dz * dz > maxHalf * maxHalf) continue
                val shapeVbo = buildingShapeVbos[b.shape] ?: buildingShapeVbos[BuildingShape.MODERN_FLAT] ?: continue
                val by = customWorld.terrain.sampleHeight(b.x, b.z)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, b.x, by, b.z)
                Matrix.rotateM(modelMatrix, 0, Math.toDegrees(b.yawRad.toDouble()).toFloat(), 0f, 1f, 0f)
                Matrix.scaleM(modelMatrix, 0, b.width * 0.5f, b.height, b.length * 0.5f)
                Matrix.multiplyMM(lightMvpMatrix, 0, lightVpMatrix, 0, modelMatrix, 0)
                GLES20.glUniformMatrix4fv(shadowULightMvp, 1, false, lightMvpMatrix, 0)
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, shapeVbo.vboId)
                GLES20.glVertexAttribPointer(shadowAPos, 3, GLES20.GL_FLOAT, false, 32, 0)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, shapeVbo.vertexCount)
            }
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        } else {
            for (ramp in physics.world.ramps) {
                val dx = ramp.x - snapX; val dz = ramp.z - snapZ
                if (dx * dx + dz * dz > shadowCullSq) continue
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, ramp.x, 0f, ramp.z)
                Matrix.rotateM(modelMatrix, 0, Math.toDegrees(ramp.yawRad.toDouble()).toFloat(), 0f, 1f, 0f)
                Matrix.scaleM(modelMatrix, 0, ramp.halfW, ramp.height, ramp.length)
                drawStaticVboShadow(rampVbo)
            }

            val barriers = physics.world.barriers
            for (idx in barriers.indices) {
                val b = barriers[idx]
                val dx = b.x - snapX; val dz = b.z - snapZ
                if (dx * dx + dz * dz > shadowCullSq) continue
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, b.x, 0f, b.z)
                Matrix.rotateM(modelMatrix, 0, Math.toDegrees(b.yawRad.toDouble()).toFloat(), 0f, 1f, 0f)
                Matrix.scaleM(modelMatrix, 0, b.halfW, b.height, b.halfL)
                drawStaticVboShadow(barrierVbo)
            }

            for (p in physics.world.props) {
                val dx = p.x - snapX; val dz = p.z - snapZ
                if (dx * dx + dz * dz > shadowCullSq) continue
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, p.x, p.y, p.z)
                if (p.tiltAngle > 0.1f) {
                    Matrix.translateM(modelMatrix, 0, 0f, p.radius * 0.7f, 0f)
                    Matrix.rotateM(modelMatrix, 0, p.tiltAngle, p.tiltAxisX, 0f, p.tiltAxisZ)
                    Matrix.rotateM(modelMatrix, 0, p.spinYaw, 0f, 1f, 0f)
                }
                if (p.type == PropType.CONE) {
                    drawStaticVboShadow(coneBodyVbo)
                } else {
                    drawStaticVboShadow(barrelVbo)
                }
            }
        }

        GLES20.glDisableVertexAttribArray(shadowAPos)

        if (!builderActive && currentPlayerMode == PlayerMode.ON_FOOT) {
            drawTrevorShadow()
        }

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    private fun drawTrevorShadow() {
        skinnedShadowShader.use()
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, characterPhysics.x, characterPhysics.y, characterPhysics.z)
        val yawDeg = Math.toDegrees(characterPhysics.yaw.toDouble()).toFloat()
        Matrix.rotateM(modelMatrix, 0, yawDeg + 180f, 0f, 1f, 0f)
        Matrix.multiplyMM(lightMvpMatrix, 0, lightVpMatrix, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(sksULightMvp, 1, false, lightMvpMatrix, 0)
        GLES20.glUniformMatrix4fv(sksUBones, trevorModel.numBones, false, trevorAnimator.skinMatrices, 0)

        GLES20.glEnableVertexAttribArray(sksAPos)
        GLES20.glEnableVertexAttribArray(sksAJoints)
        GLES20.glEnableVertexAttribArray(sksAWeights)

        for (batch in trevorModel.batches) {
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, batch.vboId)
            GLES20.glVertexAttribPointer(sksAPos, 3, GLES20.GL_FLOAT, false, 64, 0)
            GLES20.glVertexAttribPointer(sksAJoints, 4, GLES20.GL_FLOAT, false, 64, 32)
            GLES20.glVertexAttribPointer(sksAWeights, 4, GLES20.GL_FLOAT, false, 64, 48)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, batch.iboId)
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, batch.indexCount, GLES20.GL_UNSIGNED_SHORT, 0)
        }

        GLES20.glDisableVertexAttribArray(sksAPos)
        GLES20.glDisableVertexAttribArray(sksAJoints)
        GLES20.glDisableVertexAttribArray(sksAWeights)
    }

    private fun drawF50BatchesShadow(batches: List<FerrariGpuBatch>) {
        Matrix.multiplyMM(lightMvpMatrix, 0, lightVpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(shadowULightMvp, 1, false, lightMvpMatrix, 0)
        for (batch in batches) {
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, batch.vboId)
            GLES20.glVertexAttribPointer(shadowAPos, 3, GLES20.GL_FLOAT, false, 32, 0)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, batch.iboId)
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, batch.indexCount, GLES20.GL_UNSIGNED_SHORT, 0)
        }
    }

    private fun drawWheelShadow(
        hubX: Float, hubY: Float, hubZ: Float,
        wheelScale: Float,
        yawDeg: Float, pitchDeg: Float, rollDeg: Float,
        steerDeg: Float, spinDeg: Float,
        batches: List<FerrariGpuBatch>
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, physics.x, physics.y, physics.z)
        Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, pitchDeg * 0.55f, 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, rollDeg * 0.55f, 0f, 0f, 1f)
        Matrix.translateM(modelMatrix, 0, hubX, hubY, hubZ)
        if (steerDeg != 0f) Matrix.rotateM(modelMatrix, 0, steerDeg, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, spinDeg, 1f, 0f, 0f)
        if (wheelScale != 1f) Matrix.scaleM(modelMatrix, 0, wheelScale, wheelScale, wheelScale)
        drawF50BatchesShadow(batches)
    }

    private fun drawStaticVboShadow(mesh: StaticMeshVbo) {
        Matrix.multiplyMM(lightMvpMatrix, 0, lightVpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(shadowULightMvp, 1, false, lightMvpMatrix, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, mesh.vboId)
        GLES20.glVertexAttribPointer(shadowAPos, 3, GLES20.GL_FLOAT, false, 24, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)
    }

    private fun renderPostProcessing(settings: GraphicsSettings) {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quadVboId)

        val enh = settings.enhancedGraphicsEnabled
        val needSunShaftsTex = enh && settings.sunShaftsStrength > 0.01f

        // 1. Quarter-Res Bloom Extract & Separable Blur (also feeds Screen-Space Sun Shafts)
        if (settings.bloomEnabled || needSunShaftsTex) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, bloomFboA)
            GLES20.glViewport(0, 0, bloomW, bloomH)
            bloomExtractShader.use()
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sceneTex)
            GLES20.glUniform1i(beUSceneTex, 0)
            GLES20.glUniform2f(beUTexelSize, 1f / sceneW, 1f / sceneH)
            GLES20.glEnableVertexAttribArray(beAPos)
            GLES20.glVertexAttribPointer(beAPos, 2, GLES20.GL_FLOAT, false, 16, 0)
            GLES20.glEnableVertexAttribArray(beAUV)
            GLES20.glVertexAttribPointer(beAUV, 2, GLES20.GL_FLOAT, false, 16, 8)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)
            GLES20.glDisableVertexAttribArray(beAPos)
            GLES20.glDisableVertexAttribArray(beAUV)

            // Horizontal Blur A -> B
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, bloomFboB)
            bloomBlurShader.use()
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bloomTexA)
            GLES20.glUniform1i(bbUTex, 0)
            GLES20.glUniform2f(bbUOffset, 1.35f / bloomW, 0f)
            GLES20.glEnableVertexAttribArray(bbAPos)
            GLES20.glVertexAttribPointer(bbAPos, 2, GLES20.GL_FLOAT, false, 16, 0)
            GLES20.glEnableVertexAttribArray(bbAUV)
            GLES20.glVertexAttribPointer(bbAUV, 2, GLES20.GL_FLOAT, false, 16, 8)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)

            // Vertical Blur B -> A
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, bloomFboA)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bloomTexB)
            GLES20.glUniform2f(bbUOffset, 0f, 1.35f / bloomH)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)
            GLES20.glDisableVertexAttribArray(bbAPos)
            GLES20.glDisableVertexAttribArray(bbAUV)
        }

        // 2. Final Screen Composite (Motion Blur + Bloom + God Rays + CAS + ACES Filmic)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
        postCompositeShader.use()

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sceneTex)
        GLES20.glUniform1i(pcUSceneTex, 0)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bloomTexA)
        GLES20.glUniform1i(pcUBloomTex, 2)

        GLES20.glUniform1f(pcUBloomEnabled, if (settings.bloomEnabled) 1f else 0f)
        GLES20.glUniform1f(pcUBloomStrength, settings.bloomIntensity.coerceIn(0f, 1.4f))

        val speed = if (currentPlayerMode == PlayerMode.DRIVING) {
            sqrt(physics.vLong * physics.vLong + physics.vLat * physics.vLat)
        } else {
            characterPhysics.speed * 2.2f
        }
        val linearSpeedNorm = ((speed - 4.5f) / 36f).coerceIn(0f, 1.15f)
        val speedNorm = Math.pow(linearSpeedNorm.toDouble(), 0.84).toFloat()
        val sweepMag = sqrt(smoothBlurSweepX * smoothBlurSweepX + smoothBlurSweepY * smoothBlurSweepY)
        val userBlur = settings.motionBlurIntensity.coerceIn(0f, 1.4f)
        val blurAmt = if (settings.motionBlurEnabled && !isWorldBuilderActive) {
            max(speedNorm, (sweepMag / 0.036f).coerceIn(0f, 0.9f)) * userBlur
        } else 0f

        val sweepScale = if (settings.motionBlurEnabled && !isWorldBuilderActive) userBlur else 0f
        GLES20.glUniform1f(pcUMotionBlurStrength, blurAmt)
        GLES20.glUniform2f(pcUBlurSweep, smoothBlurSweepX * sweepScale, smoothBlurSweepY * sweepScale)

        GLES20.glUniform1f(pcUContrast, if (enh) settings.contrast.coerceIn(0.65f, 1.50f) else 1.0f)
        GLES20.glUniform1f(pcUSaturation, if (enh) settings.saturation.coerceIn(0.45f, 1.55f) else 1.0f)
        GLES20.glUniform1f(pcUExposure, if (enh) settings.exposure.coerceIn(0.70f, 1.45f) else 1.0f)
        GLES20.glUniform1f(pcUVignette, if (enh) settings.vignetteIntensity.coerceIn(0f, 0.75f) else 0f)
        GLES20.glUniform2f(pcUTexelSize, 1f / sceneW, 1f / sceneH)

        sunWorldVec[0] = camX + sunDir[0] * 400f
        sunWorldVec[1] = camY + sunDir[1] * 400f
        sunWorldVec[2] = camZ + sunDir[2] * 400f
        sunWorldVec[3] = 1f
        Matrix.multiplyMV(sunClipVec, 0, vpMatrix, 0, sunWorldVec, 0)
        val clipW = sunClipVec[3]
        val sunScreenU: Float
        val sunScreenV: Float
        val effSunShafts: Float
        if (enh && settings.sunShaftsStrength > 0.01f && clipW > 0.01f) {
            val ndcX = sunClipVec[0] / clipW
            val ndcY = sunClipVec[1] / clipW
            sunScreenU = (ndcX * 0.5f + 0.5f).coerceIn(-0.4f, 1.4f)
            sunScreenV = (ndcY * 0.5f + 0.5f).coerceIn(-0.4f, 1.4f)
            val maxOff = max(abs(ndcX), abs(ndcY))
            val facingFade = (1f - ((maxOff - 0.85f) / 0.75f)).coerceIn(0f, 1f)
            effSunShafts = settings.sunShaftsStrength.coerceIn(0f, 1.2f) * facingFade
        } else {
            sunScreenU = 0.5f
            sunScreenV = 0.5f
            effSunShafts = 0f
        }
        GLES20.glUniform2f(pcUSunScreenPos, sunScreenU, sunScreenV)
        GLES20.glUniform3fv(pcUSunColor, 1, sunColor, 0)
        GLES20.glUniform1f(pcUSunShafts, effSunShafts)
        GLES20.glUniform1f(pcUSharpness, if (enh) settings.sharpness.coerceIn(0f, 1f) else 0f)
        GLES20.glUniform1f(pcUChromatic, if (enh) settings.chromaticAberration.coerceIn(0f, 1f) else 0f)
        GLES20.glUniform1f(pcUFilmic, if (enh) 1f else 0f)

        GLES20.glEnableVertexAttribArray(pcAPos)
        GLES20.glVertexAttribPointer(pcAPos, 2, GLES20.GL_FLOAT, false, 16, 0)
        GLES20.glEnableVertexAttribArray(pcAUV)
        GLES20.glVertexAttribPointer(pcAUV, 2, GLES20.GL_FLOAT, false, 16, 8)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)

        GLES20.glDisableVertexAttribArray(pcAPos)
        GLES20.glDisableVertexAttribArray(pcAUV)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)

        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun updateCamera(dt: Float, mode: CameraMode, builderActive: Boolean) {
        if (builderActive) {
            var orbitX: Float
            var orbitY: Float
            var panX: Float
            var panY: Float
            var stepFwd: Float
            var stepRight: Float
            var zoomFactor: Float
            var resetNow: Boolean
            var focusTarget: Pair<Float, Float>?
            synchronized(camLock) {
                orbitX = accumBuilderOrbitX; accumBuilderOrbitX = 0f
                orbitY = accumBuilderOrbitY; accumBuilderOrbitY = 0f
                panX = accumBuilderPanX; accumBuilderPanX = 0f
                panY = accumBuilderPanY; accumBuilderPanY = 0f
                stepFwd = accumBuilderStepFwd; accumBuilderStepFwd = 0f
                stepRight = accumBuilderStepRight; accumBuilderStepRight = 0f
                zoomFactor = accumBuilderZoom; accumBuilderZoom = 1f
                resetNow = pendingBuilderReset; pendingBuilderReset = false
                focusTarget = pendingBuilderFocus; pendingBuilderFocus = null
            }
            val activeTerrain = if (worldModeRef.get() == WorldMode.CUSTOM_WORLD) customWorldRef.get().terrain else TerrainField.FLAT
            if (focusTarget != null) {
                cameraController.focusBuilderAt(focusTarget!!.first, focusTarget!!.second)
            }
            if (panX != 0f || panY != 0f) {
                cameraController.panBuilderByScreenDelta(panX, panY)
            }
            if (stepFwd != 0f || stepRight != 0f) {
                cameraController.stepBuilderRelative(stepFwd, stepRight, activeTerrain)
            }
            cameraController.stepBuilder(
                rawDt = dt,
                orbitDragX = orbitX,
                orbitDragY = orbitY,
                zoomFactor = zoomFactor,
                snapNow = resetNow,
                terrain = activeTerrain
            )
            synchronized(camLock) {
                snapCamX = cameraController.camX
                snapCamY = cameraController.camY
                snapCamZ = cameraController.camZ
                snapLookX = cameraController.lookX
                snapLookY = cameraController.lookY
                snapLookZ = cameraController.lookZ
                snapFov = cameraController.fov
            }
        } else {
            var dragX: Float
            var dragY: Float
            var zoomFactor: Float
            var snapNow: Boolean
            synchronized(camLock) {
                dragX = accumDragX; accumDragX = 0f
                dragY = accumDragY; accumDragY = 0f
                zoomFactor = accumZoomFactor; accumZoomFactor = 1f
                snapNow = pendingCamSnap; pendingCamSnap = false
            }

            cameraController.step(
                rawDt = dt,
                mode = mode,
                playerMode = currentPlayerMode,
                car = physics,
                character = characterPhysics,
                dragX = dragX,
                dragY = dragY,
                zoomFactor = zoomFactor,
                snapNow = snapNow
            )
        }

        val nearPlane = if (builderActive) 1.0f else 0.45f
        Matrix.perspectiveM(projMatrix, 0, cameraController.fov, aspectRatio, nearPlane, 8000f)
        Matrix.setLookAtM(
            viewMatrix, 0,
            cameraController.camX, cameraController.camY, cameraController.camZ,
            cameraController.lookX, cameraController.lookY, cameraController.lookZ,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
    }

    private fun renderSkyDome(settings: GraphicsSettings) {
        val atmo = settings.atmosphere
        GLES20.glDepthMask(false)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        skyShader.use()

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, camX, camY, camZ)
        Matrix.scaleM(modelMatrix, 0, 420f, 420f, 420f)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(skyUMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniform3fv(skyUSunDir, 1, sunDir, 0)
        GLES20.glUniform3fv(skyUHorizon, 1, horizonColor, 0)
        GLES20.glUniform3fv(skyUMid, 1, midColor, 0)
        GLES20.glUniform3fv(skyUZenith, 1, zenithColor, 0)
        GLES20.glUniform3fv(skyUSunColor, 1, sunColor, 0)
        GLES20.glUniform3fv(skyUCloudColor, 1, cloudColor, 0)
        GLES20.glUniform1f(skyUSunIntensity, effectiveSunIntensity)
        GLES20.glUniform1f(skyUCloudDensity, atmo.cloudDensity)
        GLES20.glUniform1f(skyUTime, elapsedSec)
        GLES20.glUniform1f(skyUOvercast, settings.weather.stormOvercast)
        GLES20.glUniform1f(skyULightningBoost, lightningBoost)

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, skyVboId)
        GLES20.glEnableVertexAttribArray(skyAPos)
        GLES20.glVertexAttribPointer(skyAPos, 3, GLES20.GL_FLOAT, false, 12, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
        GLES20.glDisableVertexAttribArray(skyAPos)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)

        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glDepthMask(true)
    }

    private fun renderPlane(settings: GraphicsSettings, shadowModeFloat: Float, worldStyle: Float) {
        planeShader.use()
        val focusX = when {
            isWorldBuilderActive -> cameraController.builderPivotX
            currentPlayerMode == PlayerMode.ON_FOOT -> characterPhysics.x
            else -> physics.x
        }
        val focusZ = when {
            isWorldBuilderActive -> cameraController.builderPivotZ
            currentPlayerMode == PlayerMode.ON_FOOT -> characterPhysics.z
            else -> physics.z
        }
        val snapX = floor(focusX / 50f) * 50f
        val snapZ = floor(focusZ / 50f) * 50f

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, snapX, 0f, snapZ)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(planeUMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(planeUModel, 1, false, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(planeULightVp, 1, false, lightVpMatrix, 0)
        GLES20.glUniform3f(planeUCamPos, camX, camY, camZ)
        GLES20.glUniform3fv(planeUFog, 1, horizonColor, 0)
        GLES20.glUniform3fv(planeUGroundTint, 1, groundTint, 0)
        GLES20.glUniform3fv(planeUSunDir, 1, sunDir, 0)
        GLES20.glUniform3fv(planeUSunColor, 1, sunColor, 0)
        GLES20.glUniform1f(planeUSunIntensity, effectiveSunIntensity)
        GLES20.glUniform1f(planeUFogDensity, settings.fogDensity)
        GLES20.glUniform1f(planeUShadowMode, shadowModeFloat)
        GLES20.glUniform1f(planeUShadowTexel, if (activeShadowSize > 0) 1f / activeShadowSize else 1f / 1024f)
        GLES20.glUniform1i(planeUShadowMap, 1)
        GLES20.glUniform1f(planeUDynLight, if (settings.dynamicLightingEnabled) 1f else 0f)
        GLES20.glUniform3f(planeUCarPos, physics.x, physics.y, physics.z)
        GLES20.glUniform3fv(planeUCarFwd, 1, carFwdVec, 0)
        GLES20.glUniform3fv(planeUCarRight, 1, carRightVec, 0)
        GLES20.glUniform1f(planeUCarRearZ, if (::ferrariModel.isInitialized) ferrariModel.rearBumperZ else 2.20f)
        GLES20.glUniform1f(planeUCarTailX, if (::ferrariModel.isInitialized) ferrariModel.tailSpanX else 0.62f)
        val brakeGlow = when {
            physics.isBrakingLight -> 1.0f
            physics.isReverseLight -> 0.42f
            else -> 0.22f
        }
        GLES20.glUniform1f(planeUBrakeGlow, brakeGlow)
        GLES20.glUniform3fv(planeUPatrolColor, 1, patrolColor, 0)
        GLES20.glUniform1f(planeUWorldStyle, worldStyle)
        GLES20.glUniform3fv(planeUZenith, 1, zenithColor, 0)
        GLES20.glUniform1f(planeURoadReflection, effectiveRoadReflection(settings))
        val enh = settings.enhancedGraphicsEnabled
        GLES20.glUniform1f(planeUSurfaceDetail, if (enh && settings.surfaceDetailEnabled) 1f else 0f)
        GLES20.glUniform1f(planeUVolumetricAtmo, if (enh && settings.volumetricAtmosphereEnabled) 1f else 0f)
        GLES20.glUniform1f(planeURealisticPbr, if (enh && settings.realisticLightingEnabled) 1f else 0f)
        GLES20.glUniform1f(planeURainIntensity, if (isWorldBuilderActive) 0f else settings.weather.rainIntensity)
        GLES20.glUniform1f(planeUTime, elapsedSec)
        GLES20.glUniform1f(planeUConditionMode, conditionModeFloat(settings.atmosphere))
        GLES20.glUniform1f(planeULightningBoost, lightningBoost)
        val clipTerrain = worldModeRef.get() == WorldMode.CUSTOM_WORLD &&
            !customWorldRef.get().terrain.isFlat &&
            customTerrainIndexCount > 0
        GLES20.glUniform1f(planeUTerrainClip, if (clipTerrain) 1f else 0f)

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, planeVboId)
        GLES20.glEnableVertexAttribArray(planeAPos)
        GLES20.glVertexAttribPointer(planeAPos, 3, GLES20.GL_FLOAT, false, 12, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)
        GLES20.glDisableVertexAttribArray(planeAPos)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun renderCustomTerrain(settings: GraphicsSettings, shadowModeFloat: Float, worldStyle: Float) {
        terrainShader.use()
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(terUMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(terUModel, 1, false, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(terULightVp, 1, false, lightVpMatrix, 0)
        GLES20.glUniform3f(terUCamPos, camX, camY, camZ)
        GLES20.glUniform3fv(terUFog, 1, horizonColor, 0)
        GLES20.glUniform3fv(terUGroundTint, 1, groundTint, 0)
        GLES20.glUniform3fv(terUSunDir, 1, sunDir, 0)
        GLES20.glUniform3fv(terUSunColor, 1, sunColor, 0)
        GLES20.glUniform1f(terUSunIntensity, effectiveSunIntensity)
        GLES20.glUniform1f(terUFogDensity, settings.fogDensity)
        GLES20.glUniform1f(terUShadowMode, shadowModeFloat)
        GLES20.glUniform1f(terUShadowTexel, if (activeShadowSize > 0) 1f / activeShadowSize else 1f / 1024f)
        GLES20.glUniform1i(terUShadowMap, 1)
        GLES20.glUniform1f(terUDynLight, if (settings.dynamicLightingEnabled) 1f else 0f)
        GLES20.glUniform3f(terUCarPos, physics.x, physics.y, physics.z)
        GLES20.glUniform3fv(terUCarFwd, 1, carFwdVec, 0)
        GLES20.glUniform3fv(terUCarRight, 1, carRightVec, 0)
        GLES20.glUniform1f(terUCarRearZ, if (::ferrariModel.isInitialized) ferrariModel.rearBumperZ else 2.20f)
        GLES20.glUniform1f(terUCarTailX, if (::ferrariModel.isInitialized) ferrariModel.tailSpanX else 0.62f)
        val brakeGlow = when {
            physics.isBrakingLight -> 1.0f
            physics.isReverseLight -> 0.42f
            else -> 0.22f
        }
        GLES20.glUniform1f(terUBrakeGlow, brakeGlow)
        GLES20.glUniform3fv(terUPatrolColor, 1, patrolColor, 0)
        GLES20.glUniform1f(terUWorldStyle, worldStyle)
        GLES20.glUniform3fv(terUZenith, 1, zenithColor, 0)
        GLES20.glUniform1f(terURoadReflection, effectiveRoadReflection(settings))
        val enh = settings.enhancedGraphicsEnabled
        GLES20.glUniform1f(terUSurfaceDetail, if (enh && settings.surfaceDetailEnabled) 1f else 0f)
        GLES20.glUniform1f(terUVolumetricAtmo, if (enh && settings.volumetricAtmosphereEnabled) 1f else 0f)
        GLES20.glUniform1f(terURealisticPbr, if (enh && settings.realisticLightingEnabled) 1f else 0f)
        GLES20.glUniform1f(terURainIntensity, if (isWorldBuilderActive) 0f else settings.weather.rainIntensity)
        GLES20.glUniform1f(terUTime, elapsedSec)
        GLES20.glUniform1f(terUConditionMode, conditionModeFloat(settings.atmosphere))
        GLES20.glUniform1f(terULightningBoost, lightningBoost)

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, customTerrainVboId)
        GLES20.glEnableVertexAttribArray(terAPos)
        GLES20.glVertexAttribPointer(terAPos, 3, GLES20.GL_FLOAT, false, 32, 0)
        GLES20.glEnableVertexAttribArray(terANormal)
        GLES20.glVertexAttribPointer(terANormal, 3, GLES20.GL_FLOAT, false, 32, 12)
        GLES20.glEnableVertexAttribArray(terAUV)
        GLES20.glVertexAttribPointer(terAUV, 2, GLES20.GL_FLOAT, false, 32, 24)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, customTerrainIboId)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, customTerrainIndexCount, GLES20.GL_UNSIGNED_SHORT, 0)

        GLES20.glDisableVertexAttribArray(terAPos)
        GLES20.glDisableVertexAttribArray(terANormal)
        GLES20.glDisableVertexAttribArray(terAUV)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    private fun rebuildCustomWorldVbos(data: CustomWorldData) {
        cachedSortedBuildings = data.buildings.sortedBy { it.shape }
        sortedBuildingsWorldVersion = data.version
        val meshes = WorldMeshBuilder.buildWorldMeshes(data)
        for (type in RoadType.entries) {
            val verts = meshes.roadVertsByType[type] ?: FloatArray(0)
            val prevId = customRoadVbos[type] ?: 0
            customRoadVbos[type] = replaceDynamicTexturedVbo(prevId, verts)
            customRoadVertCounts[type] = verts.size / 8
        }
        customPlazaVboId = replaceDynamicTexturedVbo(customPlazaVboId, meshes.junctionPlazaVerts)
        customPlazaVertCount = meshes.junctionPlazaVerts.size / 8
        customMudPlazaVboId = replaceDynamicTexturedVbo(customMudPlazaVboId, meshes.mudJunctionPlazaVerts)
        customMudPlazaVertCount = meshes.mudJunctionPlazaVerts.size / 8
        customArmVboId = replaceDynamicTexturedVbo(customArmVboId, meshes.junctionArmVerts)
        customArmVertCount = meshes.junctionArmVerts.size / 8
        customBridgeVboId = replaceDynamicTexturedVbo(customBridgeVboId, meshes.bridgeStructureVerts)
        customBridgeVertCount = meshes.bridgeStructureVerts.size / 8

        val terVerts = meshes.terrainMesh.vertices
        val terIndices = meshes.terrainMesh.indices
        if (terVerts.isNotEmpty() && terIndices.isNotEmpty()) {
            customTerrainVboId = replaceDynamicTexturedVbo(customTerrainVboId, terVerts)
            customTerrainIboId = replaceDynamicShortIbo(customTerrainIboId, terIndices)
            customTerrainIndexCount = terIndices.size
        } else {
            customTerrainIndexCount = 0
        }
    }

    private fun replaceDynamicShortIbo(existingId: Int, data: ShortArray): Int {
        if (data.isEmpty()) return existingId
        var id = existingId
        if (id == 0) {
            val ids = IntArray(1)
            GLES20.glGenBuffers(1, ids, 0)
            id = ids[0]
        }
        val buf = ByteBuffer.allocateDirect(data.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().apply {
            put(data)
            position(0)
        }
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, id)
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, data.size * 2, buf, GLES20.GL_DYNAMIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        return id
    }

    private fun replaceDynamicTexturedVbo(existingId: Int, data: FloatArray): Int {
        if (data.isEmpty()) return existingId
        var id = existingId
        if (id == 0) {
            val ids = IntArray(1)
            GLES20.glGenBuffers(1, ids, 0)
            id = ids[0]
        }
        val buf = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(data)
            position(0)
        }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, data.size * 4, buf, GLES20.GL_DYNAMIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        return id
    }

    private fun renderCustomWorldRoads(settings: GraphicsSettings, shadowModeFloat: Float) {
        val hasRoads = customRoadVertCounts.values.any { it > 0 }
        if (!hasRoads && customPlazaVertCount == 0 && customMudPlazaVertCount == 0 &&
            customArmVertCount == 0 && customBridgeVertCount == 0
        ) return

        setupF50WorldTexturedUniforms(settings, shadowModeFloat)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(f50UMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(f50UModel, 1, false, modelMatrix, 0)
        GLES20.glUniform4f(f50UBaseColor, 1f, 1f, 1f, 1f)
        GLES20.glUniform3f(f50UEmissive, 0f, 0f, 0f)
        GLES20.glUniform1f(f50UShininess, 18f)
        GLES20.glUniform1f(f50USpec, 0.16f)
        GLES20.glUniform1f(f50UUseTex, 1f)
        GLES20.glUniform2f(f50UUvScale, 1f, 1f)
        GLES20.glUniform1f(f50UIsRoadSurface, 1f)
        GLES20.glUniform1f(f50URoadReflection, effectiveRoadReflection(settings))
        GLES20.glUniform3fv(f50UZenith, 1, zenithColor, 0)
        GLES20.glUniform1f(f50UDynLight, if (settings.dynamicLightingEnabled) 1f else 0f)
        GLES20.glUniform3fv(f50UPatrolColor, 1, patrolColor, 0)
        GLES20.glUniform3f(f50UCarPos, physics.x, physics.y, physics.z)
        GLES20.glUniform3fv(f50UCarFwd, 1, carFwdVec, 0)
        GLES20.glUniform3fv(f50UCarRight, 1, carRightVec, 0)
        val roadBrakeGlow = when {
            physics.isBrakingLight -> 1.0f
            physics.isReverseLight -> 0.42f
            else -> 0.22f
        }
        GLES20.glUniform1f(f50UBrakeGlow, roadBrakeGlow)

        for (type in RoadType.entries) {
            val count = customRoadVertCounts[type] ?: 0
            val vbo = customRoadVbos[type] ?: 0
            if (count > 0 && vbo != 0) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, worldTextures.texForRoadType(type))
                drawTexturedBuffer(vbo, count)
            }
        }
        if (customPlazaVertCount > 0 && customPlazaVboId != 0) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, worldTextures.junctionPlazaTexId)
            drawTexturedBuffer(customPlazaVboId, customPlazaVertCount)
        }
        if (customMudPlazaVertCount > 0 && customMudPlazaVboId != 0) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, worldTextures.mudJunctionPlazaTexId)
            drawTexturedBuffer(customMudPlazaVboId, customMudPlazaVertCount)
        }
        if (customArmVertCount > 0 && customArmVboId != 0) {
            GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL)
            GLES20.glPolygonOffset(-2.0f, -3.0f)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, worldTextures.junctionArmTexId)
            drawTexturedBuffer(customArmVboId, customArmVertCount)
            GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)
        }
        if (customBridgeVertCount > 0 && customBridgeVboId != 0) {
            GLES20.glUniform4f(f50UBaseColor, 0.76f, 0.78f, 0.82f, 1f)
            GLES20.glUniform2f(f50UUvScale, 0.22f, 0.22f)
            GLES20.glUniform1f(f50UIsRoadSurface, 0f)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, worldTextures.buildingTexId)
            drawTexturedBuffer(customBridgeVboId, customBridgeVertCount)
        }

        cleanupF50WorldTexturedState()
    }

    private fun renderBuilderPreviewOverlay() {
        var vertCount = 0
        skidBuffer.position(0)
        val cw = customWorldRef.get()
        val terrain = cw.terrain

        fun pushUpwardPreviewQuad(
            x0: Float, y0: Float, z0: Float,
            x1: Float, y1: Float, z1: Float,
            x2: Float, y2: Float, z2: Float,
            x3: Float, y3: Float, z3: Float,
            r: Float, g: Float, b: Float, a: Float
        ) {
            if (vertCount + 6 > maxSkidVerts) return
            val e1x = x1 - x0; val e1z = z1 - z0
            val e2x = x2 - x0; val e2z = z2 - z0
            val crossY = e1z * e2x - e1x * e2z
            if (crossY >= 0f) {
                pushFxVert(skidBuffer, x0, y0, z0, r, g, b, a)
                pushFxVert(skidBuffer, x1, y1, z1, r, g, b, a)
                pushFxVert(skidBuffer, x2, y2, z2, r, g, b, a)
                pushFxVert(skidBuffer, x0, y0, z0, r, g, b, a)
                pushFxVert(skidBuffer, x2, y2, z2, r, g, b, a)
                pushFxVert(skidBuffer, x3, y3, z3, r, g, b, a)
            } else {
                pushFxVert(skidBuffer, x0, y0, z0, r, g, b, a)
                pushFxVert(skidBuffer, x2, y2, z2, r, g, b, a)
                pushFxVert(skidBuffer, x1, y1, z1, r, g, b, a)
                pushFxVert(skidBuffer, x0, y0, z0, r, g, b, a)
                pushFxVert(skidBuffer, x3, y3, z3, r, g, b, a)
                pushFxVert(skidBuffer, x2, y2, z2, r, g, b, a)
            }
            vertCount += 6
        }

        fun pushRibbon(
            pts: List<Vec2>,
            width: Float,
            yOffset: Float,
            r: Float, g: Float, b: Float, a: Float,
            isBridge: Boolean = false
        ) {
            if (pts.size < 2) return
            val sampled = RoadSurfaceSampler.subdivideForTerrain(pts, stepMeters = 6f)
            if (sampled.size < 2) return
            val cumDist = RoadSurfaceSampler.computeCumulativeDistances(sampled)
            val totalLen = cumDist.last().coerceAtLeast(1f)
            val startGY = terrain.sampleHeight(sampled.first().x, sampled.first().z)
            val endGY = terrain.sampleHeight(sampled.last().x, sampled.last().z)
            val bridgeClear = min(6.5f, max(3.6f, totalLen * 0.22f))
            val halfW = width * 0.5f

            fun heightAtSample(idx: Int): Float {
                val pt = sampled[idx]
                return if (isBridge) {
                    val baseY = startGY + (endGY - startGY) * (cumDist[idx] / totalLen).coerceIn(0f, 1f)
                    val gY = terrain.sampleHeight(pt.x, pt.z)
                    val deckBase = max(baseY, gY)
                    val ramp = RoadSurfaceSampler.bridgeRampFactor(cumDist[idx], totalLen)
                    deckBase + ramp * bridgeClear + yOffset
                } else {
                    terrain.sampleHeight(pt.x, pt.z) + yOffset
                }
            }

            for (i in 0 until sampled.lastIndex) {
                val p0 = sampled[i]
                val p1 = sampled[i + 1]
                val dx = p1.x - p0.x
                val dz = p1.z - p0.z
                val len = sqrt(dx * dx + dz * dz)
                if (len < 0.05f) continue
                val rx = -dz / len
                val rz = dx / len
                val y0 = heightAtSample(i)
                val y1 = heightAtSample(i + 1)
                pushUpwardPreviewQuad(
                    p0.x - rx * halfW, y0, p0.z - rz * halfW,
                    p0.x + rx * halfW, y0, p0.z + rz * halfW,
                    p1.x + rx * halfW, y1, p1.z + rz * halfW,
                    p1.x - rx * halfW, y1, p1.z - rz * halfW,
                    r = r, g = g, b = b, a = a
                )
            }
        }

        fun pushDiscRing(cx: Float, cz: Float, radius: Float, yOffset: Float, r: Float, g: Float, b: Float, a: Float) {
            val sides = 16
            val cy = terrain.sampleHeight(cx, cz) + yOffset
            for (s in 0 until sides) {
                if (vertCount + 3 > maxSkidVerts) return
                val a0 = (s.toFloat() / sides) * (2f * PI.toFloat())
                val a1 = ((s + 1).toFloat() / sides) * (2f * PI.toFloat())
                val x0 = cx + cos(a0) * radius; val z0 = cz + sin(a0) * radius
                val x1 = cx + cos(a1) * radius; val z1 = cz + sin(a1) * radius
                val y0 = terrain.sampleHeight(x0, z0) + yOffset
                val y1 = terrain.sampleHeight(x1, z1) + yOffset
                pushFxVert(skidBuffer, cx, cy, cz, r, g, b, a)
                pushFxVert(skidBuffer, x1, y1, z1, r, g, b, a)
                pushFxVert(skidBuffer, x0, y0, z0, r, g, b, a)
                vertCount += 3
            }
        }

        fun pushBrushOutline(cx: Float, cz: Float, radius: Float, thickness: Float, yOffset: Float, r: Float, g: Float, b: Float, a: Float) {
            val sides = 28
            val innerR = max(0.5f, radius - thickness * 0.5f)
            val outerR = radius + thickness * 0.5f
            for (s in 0 until sides) {
                val a0 = (s.toFloat() / sides) * (2f * PI.toFloat())
                val a1 = ((s + 1).toFloat() / sides) * (2f * PI.toFloat())
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)
                val ix0 = cx + c0 * innerR; val iz0 = cz + s0 * innerR
                val ox0 = cx + c0 * outerR; val oz0 = cz + s0 * outerR
                val ox1 = cx + c1 * outerR; val oz1 = cz + s1 * outerR
                val ix1 = cx + c1 * innerR; val iz1 = cz + s1 * innerR
                pushUpwardPreviewQuad(
                    ix0, terrain.sampleHeight(ix0, iz0) + yOffset, iz0,
                    ox0, terrain.sampleHeight(ox0, oz0) + yOffset, oz0,
                    ox1, terrain.sampleHeight(ox1, oz1) + yOffset, oz1,
                    ix1, terrain.sampleHeight(ix1, iz1) + yOffset, iz1,
                    r = r, g = g, b = b, a = a
                )
            }
        }

        val preview = builderPreviewRef.get()

        // 1. Live / Staged Cities: Skylines road or bridge draft ribbon + start/end node rings
        if (preview.strokePoints.size >= 2) {
            val br = preview.isBridgeDraft
            val rCol = if (br) 0.98f else 0.06f
            val gCol = if (br) 0.68f else 0.78f
            val bCol = if (br) 0.18f else 0.96f
            pushRibbon(preview.strokePoints, preview.strokeWidth, 0.14f, rCol, gCol, bCol, 0.48f, isBridge = br)
            pushRibbon(preview.strokePoints, 0.55f, 0.18f, 0.96f, 0.98f, 1.0f, 0.85f, isBridge = br)
            val sPt = preview.strokePoints.first()
            val ePt = preview.strokePoints.last()
            pushDiscRing(sPt.x, sPt.z, 1.55f, 0.18f, 0.15f, 0.96f, 0.55f, 0.80f)
            pushDiscRing(ePt.x, ePt.z, 1.55f, 0.18f, 0.12f, 0.86f, 1.0f, 0.80f)
        }

        // 2. Curve tangent guide lines (Start -> Control -> End)
        val cStart = preview.curveStart
        val cCtrl = preview.curveControl
        if (cStart != null && cCtrl != null) {
            pushRibbon(listOf(cStart, cCtrl), 0.65f, 0.16f, 1.0f, 0.74f, 0.14f, 0.75f)
            pushDiscRing(cCtrl.x, cCtrl.z, 1.8f, 0.18f, 1.0f, 0.74f, 0.14f, 0.85f)
        }

        // 3. Highlighted existing road (for Upgrade or Bulldoze preview)
        val hiRoad = preview.highlightedRoad
        if (hiRoad != null) {
            if (preview.highlightIsDelete) {
                pushRibbon(hiRoad.points, hiRoad.width + 1.0f, 0.16f, 0.95f, 0.20f, 0.24f, 0.55f, isBridge = hiRoad.isBridge)
            } else {
                pushRibbon(hiRoad.points, hiRoad.width + 1.0f, 0.16f, 0.16f, 0.92f, 0.58f, 0.50f, isBridge = hiRoad.isBridge)
            }
        }

        // 4. Snap target indicator ring (Node = Emerald, Segment = Cyan, Grid = Amber)
        val snapPt = preview.snapPoint
        if (snapPt != null && preview.snapKind != SnapKind.NONE) {
            when (preview.snapKind) {
                SnapKind.NODE -> pushDiscRing(snapPt.x, snapPt.z, 2.2f, 0.18f, 0.15f, 0.96f, 0.55f, 0.78f)
                SnapKind.SEGMENT -> pushDiscRing(snapPt.x, snapPt.z, 1.9f, 0.18f, 0.12f, 0.86f, 1.0f, 0.75f)
                SnapKind.GRID -> pushDiscRing(snapPt.x, snapPt.z, 1.4f, 0.18f, 1.0f, 0.78f, 0.18f, 0.65f)
                SnapKind.NONE -> Unit
            }
        }

        // 4b. Locked magnetic road section branching anchor (concentric emerald + cyan pulse ring)
        val magPt = preview.magneticAnchor
        if (magPt != null) {
            pushDiscRing(magPt.x, magPt.z, 3.2f, 0.18f, 0.08f, 0.95f, 0.62f, 0.42f)
            pushDiscRing(magPt.x, magPt.z, 1.85f, 0.20f, 0.16f, 0.98f, 1.0f, 0.90f)
        }

        // 4c. Live 3D Terrain Sculpt Brush Ring (draped over mountains & valleys)
        val brushCenter = preview.terrainBrushCenter
        val brushMode = preview.terrainBrushMode
        if (brushCenter != null && brushMode != null) {
            val (br, bg, bb) = when (brushMode) {
                TerrainBrushMode.RAISE -> Triple(0.14f, 0.95f, 0.56f)
                TerrainBrushMode.LOWER -> Triple(0.96f, 0.28f, 0.28f)
                TerrainBrushMode.FLATTEN -> Triple(1.0f, 0.76f, 0.18f)
                TerrainBrushMode.SMOOTH -> Triple(0.18f, 0.86f, 1.0f)
            }
            pushBrushOutline(brushCenter.x, brushCenter.z, preview.terrainBrushRadius, 1.15f, 0.20f, br, bg, bb, 0.88f)
            pushBrushOutline(brushCenter.x, brushCenter.z, preview.terrainBrushRadius * 0.45f, 0.60f, 0.20f, br, bg, bb, 0.52f)
            pushDiscRing(brushCenter.x, brushCenter.z, 1.4f, 0.22f, br, bg, bb, 0.85f)
        }

        // 5. Highlight collar around selected 3D building / structure
        val sel = selectedBuildingRef.get()
        if (sel != null) {
            val c = cos(sel.yawRad)
            val s = sin(sel.yawRad)
            val hw = sel.width * 0.5f + 1.05f
            val hl = sel.length * 0.5f + 1.05f
            fun wx(lx: Float, lz: Float) = sel.x + lx * c - lz * s
            fun wz(lx: Float, lz: Float) = sel.z + lx * s + lz * c
            val sy = terrain.sampleHeight(sel.x, sel.z) + 0.14f
            pushUpwardPreviewQuad(
                wx(-hw, -hl), sy, wz(-hw, -hl),
                wx(hw, -hl), sy, wz(hw, -hl),
                wx(hw, hl), sy, wz(hw, hl),
                wx(-hw, hl), sy, wz(-hw, hl),
                r = 1.0f, g = 0.52f, b = 0.14f, a = 0.50f
            )
        }

        // 6. Subtle 3D center pivot crosshair (+) at camera look target
        val px = cameraController.builderPivotX
        val pz = cameraController.builderPivotZ
        val py = terrain.sampleHeight(px, pz) + 0.18f
        val arm = 2.1f
        val thick = 0.20f
        pushUpwardPreviewQuad(
            px - arm, py, pz - thick, px + arm, py, pz - thick,
            px + arm, py, pz + thick, px - arm, py, pz + thick,
            0.2f, 0.95f, 0.58f, 0.68f
        )
        pushUpwardPreviewQuad(
            px - thick, py, pz - arm, px + thick, py, pz - arm,
            px + thick, py, pz + arm, px - thick, py, pz + arm,
            0.2f, 0.95f, 0.58f, 0.68f
        )

        // 7. Custom Car Spawn Point pad & directional arrow
        val spX = cw.carSpawnX
        val spZ = cw.carSpawnZ
        val spY = physics.sampleSurfaceHeight(spX, spZ, maxStepUpY = null) + 0.12f
        val fwdX = -sin(cw.carSpawnYaw)
        val fwdZ = -cos(cw.carSpawnYaw)
        val tipX = spX + fwdX * 4.4f
        val tipZ = spZ + fwdZ * 4.4f
        pushDiscRing(spX, spZ, 2.75f, 0.14f, 0.14f, 0.96f, 0.55f, 0.45f)
        val tipY = physics.sampleSurfaceHeight(tipX, tipZ, maxStepUpY = null) + 0.12f
        val rx = -fwdZ * 0.36f
        val rz = fwdX * 0.36f
        pushUpwardPreviewQuad(
            spX - rx, spY, spZ - rz,
            spX + rx, spY, spZ + rz,
            tipX + rx, tipY, tipZ + rz,
            tipX - rx, tipY, tipZ - rz,
            0.16f, 0.98f, 0.60f, 0.92f
        )

        if (vertCount == 0) return

        skidBuffer.position(0)
        fxShader.use()
        GLES20.glUniformMatrix4fv(fxUMvp, 1, false, vpMatrix, 0)

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, skidVboId)
        GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, 0, vertCount * 28, skidBuffer)

        GLES20.glEnableVertexAttribArray(fxAPos)
        GLES20.glVertexAttribPointer(fxAPos, 3, GLES20.GL_FLOAT, false, 28, 0)
        GLES20.glEnableVertexAttribArray(fxAColor)
        GLES20.glVertexAttribPointer(fxAColor, 4, GLES20.GL_FLOAT, false, 28, 12)

        GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL)
        GLES20.glPolygonOffset(-3.0f, -4.0f)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertCount)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)

        GLES20.glDisableVertexAttribArray(fxAPos)
        GLES20.glDisableVertexAttribArray(fxAColor)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun renderCustomBuildings(
        customWorld: CustomWorldData,
        settings: GraphicsSettings,
        shadowModeFloat: Float
    ) {
        if (customWorld.buildings.isEmpty()) return

        setupF50WorldTexturedUniforms(settings, shadowModeFloat)
        GLES20.glUniform1f(f50UUseTex, 1f)
        GLES20.glUniform1f(f50UShininess, 28f)
        GLES20.glUniform1f(f50USpec, 0.30f)
        GLES20.glUniform3f(f50UEmissive, 0f, 0f, 0f)
        GLES20.glUniform1f(f50UIsBuilding, 1f)
        val nightGlow = if (settings.atmosphere == AtmospherePreset.NIGHT) 1f else 0f
        GLES20.glUniform1f(f50UBuildingNightGlow, nightGlow)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, worldTextures.buildingTexId)

        if (sortedBuildingsWorldVersion != customWorld.version) {
            cachedSortedBuildings = customWorld.buildings.sortedBy { it.shape }
            sortedBuildingsWorldVersion = customWorld.version
        }

        var lastShape: BuildingShape? = null
        val cullDistSq = 1400f * 1400f
        for (b in cachedSortedBuildings) {
            val dx = b.x - camX; val dz = b.z - camZ
            if (dx * dx + dz * dz > cullDistSq) continue
            val shapeVbo = buildingShapeVbos[b.shape] ?: buildingShapeVbos[BuildingShape.MODERN_FLAT] ?: continue
            if (b.shape != lastShape) {
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, shapeVbo.vboId)
                GLES20.glVertexAttribPointer(f50APos, 3, GLES20.GL_FLOAT, false, 32, 0)
                GLES20.glVertexAttribPointer(f50ANormal, 3, GLES20.GL_FLOAT, false, 32, 12)
                GLES20.glVertexAttribPointer(f50AUV, 2, GLES20.GL_FLOAT, false, 32, 24)
                lastShape = b.shape
            }
            val style = BuildingPalette.get(b.colorIndex)
            GLES20.glUniform4f(f50UBaseColor, style.r, style.g, style.b, 1f)
            val uTiles = max(1f, (max(b.width, b.length) / 5.0f))
            val vTiles = max(1f, (b.height / 3.8f))
            GLES20.glUniform2f(f50UUvScale, uTiles, vTiles)
            val styleTier = when (b.shape) {
                BuildingShape.CYBER_HELIX, BuildingShape.GRAVITY_SPIRE, BuildingShape.HOLO_PORTAL -> 2.0f
                BuildingShape.MODERN_GARAGE, BuildingShape.MODERN_VILLA, BuildingShape.MODERN_FLAT,
                BuildingShape.WTC_TWIN_TOWERS, BuildingShape.DIAGRID_TOWER, BuildingShape.GLASS_SKY_BRIDGE,
                BuildingShape.FUEL_CANOPY, BuildingShape.HIGHWAY_GANTRY -> 1.0f
                BuildingShape.HOUSE_GABLE, BuildingShape.GRANDSTAND, BuildingShape.BARRIER_WALL -> 0.0f
            }
            GLES20.glUniform3f(f50UBuildingSeed, ((b.id % 997L).toFloat() + 1f), b.height, styleTier)

            val by = customWorld.terrain.sampleHeight(b.x, b.z)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, b.x, by, b.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(b.yawRad.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, b.width * 0.5f, b.height, b.length * 0.5f)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
            GLES20.glUniformMatrix4fv(f50UMvp, 1, false, mvpMatrix, 0)
            GLES20.glUniformMatrix4fv(f50UModel, 1, false, modelMatrix, 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, shapeVbo.vertexCount)
        }

        GLES20.glUniform1f(f50UIsBuilding, 0f)
        GLES20.glUniform1f(f50UBuildingNightGlow, 0f)
        cleanupF50WorldTexturedState()
    }

    private fun setupF50WorldTexturedUniforms(settings: GraphicsSettings, shadowModeFloat: Float) {
        f50Shader.use()
        GLES20.glUniformMatrix4fv(f50ULightVp, 1, false, lightVpMatrix, 0)
        GLES20.glUniform3f(f50UCamPos, camX, camY, camZ)
        GLES20.glUniform3fv(f50USunDir, 1, sunDir, 0)
        GLES20.glUniform3fv(f50USunColor, 1, sunColor, 0)
        GLES20.glUniform1f(f50USunIntensity, effectiveSunIntensity)
        GLES20.glUniform3fv(f50UAmbSky, 1, ambSky, 0)
        GLES20.glUniform3fv(f50UAmbGnd, 1, ambGnd, 0)
        GLES20.glUniform3fv(f50UFogColor, 1, horizonColor, 0)
        GLES20.glUniform1f(f50UFogDensity, settings.fogDensity)
        GLES20.glUniform1f(f50UShadowMode, shadowModeFloat)
        GLES20.glUniform1f(f50UShadowTexel, if (activeShadowSize > 0) 1f / activeShadowSize else 1f / 1024f)
        GLES20.glUniform1i(f50UShadowMap, 1)
        GLES20.glUniform1f(f50UDynLight, 0f)
        GLES20.glUniform3f(f50UPatrolColor, 0f, 0f, 0f)
        GLES20.glUniform1f(f50UIsRoadSurface, 0f)
        GLES20.glUniform1f(f50URoadReflection, 0f)
        GLES20.glUniform3fv(f50UZenith, 1, zenithColor, 0)
        GLES20.glUniform3f(f50UCarPos, physics.x, physics.y, physics.z)
        GLES20.glUniform3fv(f50UCarFwd, 1, carFwdVec, 0)
        GLES20.glUniform3fv(f50UCarRight, 1, carRightVec, 0)
        GLES20.glUniform1f(f50UCarRearZ, if (::ferrariModel.isInitialized) ferrariModel.rearBumperZ else 2.20f)
        GLES20.glUniform1f(f50UCarTailX, if (::ferrariModel.isInitialized) ferrariModel.tailSpanX else 0.62f)
        GLES20.glUniform1f(f50UBrakeGlow, 0f)
        GLES20.glUniform1f(f50UBrakeMinZ, 999f)
        GLES20.glUniform3f(f50UBrakeEmissive, 0f, 0f, 0f)
        val enhF50 = settings.enhancedGraphicsEnabled
        GLES20.glUniform1f(f50URealisticPbr, if (enhF50 && settings.realisticLightingEnabled) 1f else 0f)
        GLES20.glUniform1f(f50UVolumetricAtmo, if (enhF50 && settings.volumetricAtmosphereEnabled) 1f else 0f)
        GLES20.glUniform1f(f50USurfaceDetail, if (enhF50 && settings.surfaceDetailEnabled) 1f else 0f)
        GLES20.glUniform1f(f50UIsCarBody, 0f)
        GLES20.glUniform1f(f50URainIntensity, if (isWorldBuilderActive) 0f else settings.weather.rainIntensity)
        GLES20.glUniform1f(f50UTime, elapsedSec)
        GLES20.glUniform1f(f50UConditionMode, conditionModeFloat(settings.atmosphere))
        GLES20.glUniform1f(f50ULightningBoost, lightningBoost)
        GLES20.glUniform1f(f50UIsBuilding, 0f)
        GLES20.glUniform1f(f50UBuildingNightGlow, 0f)
        GLES20.glUniform3f(f50UBuildingSeed, 0f, 0f, 0f)
        GLES20.glUniform1i(f50UTex, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)

        GLES20.glEnableVertexAttribArray(f50APos)
        GLES20.glEnableVertexAttribArray(f50ANormal)
        GLES20.glEnableVertexAttribArray(f50AUV)
    }

    private fun drawTexturedBuffer(vboId: Int, vertCount: Int) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
        GLES20.glVertexAttribPointer(f50APos, 3, GLES20.GL_FLOAT, false, 32, 0)
        GLES20.glVertexAttribPointer(f50ANormal, 3, GLES20.GL_FLOAT, false, 32, 12)
        GLES20.glVertexAttribPointer(f50AUV, 2, GLES20.GL_FLOAT, false, 32, 24)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertCount)
    }

    private fun cleanupF50WorldTexturedState() {
        GLES20.glDisableVertexAttribArray(f50APos)
        GLES20.glDisableVertexAttribArray(f50ANormal)
        GLES20.glDisableVertexAttribArray(f50AUV)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
    }

    private fun renderObstacles(settings: GraphicsSettings, shadowModeFloat: Float) {
        carShader.use()
        GLES20.glUniformMatrix4fv(carULightVp, 1, false, lightVpMatrix, 0)
        GLES20.glUniform3f(carUCamPos, camX, camY, camZ)
        GLES20.glUniform3fv(carUSunDir, 1, sunDir, 0)
        GLES20.glUniform3fv(carUSunColor, 1, sunColor, 0)
        GLES20.glUniform1f(carUSunIntensity, effectiveSunIntensity)
        GLES20.glUniform3fv(carUAmbSky, 1, ambSky, 0)
        GLES20.glUniform3fv(carUAmbGnd, 1, ambGnd, 0)
        GLES20.glUniform3fv(carUFogColor, 1, horizonColor, 0)
        GLES20.glUniform1f(carUFogDensity, settings.fogDensity)
        GLES20.glUniform1f(carUShadowMode, shadowModeFloat)
        GLES20.glUniform1f(carUShadowTexel, if (activeShadowSize > 0) 1f / activeShadowSize else 1f / 1024f)
        GLES20.glUniform1i(carUShadowMap, 1)
        GLES20.glUniform1f(carUDynLight, if (settings.dynamicLightingEnabled) 1f else 0f)
        GLES20.glUniform3f(carUCarPos, physics.x, physics.y, physics.z)
        GLES20.glUniform3fv(carUCarFwd, 1, carFwdVec, 0)
        val enhCar = settings.enhancedGraphicsEnabled
        GLES20.glUniform3fv(carUZenith, 1, zenithColor, 0)
        GLES20.glUniform1f(carURealisticPbr, if (enhCar && settings.realisticLightingEnabled) 1f else 0f)
        GLES20.glUniform1f(carUVolumetricAtmo, if (enhCar && settings.volumetricAtmosphereEnabled) 1f else 0f)
        GLES20.glUniform1f(carURainIntensity, if (isWorldBuilderActive) 0f else settings.weather.rainIntensity)
        GLES20.glUniform1f(carULightningBoost, lightningBoost)

        GLES20.glEnableVertexAttribArray(carAPos)
        GLES20.glEnableVertexAttribArray(carANormal)

        val cullDistSq = 280f * 280f

        for (ramp in physics.world.ramps) {
            val dx = ramp.x - camX; val dz = ramp.z - camZ
            if (dx * dx + dz * dz > cullDistSq) continue
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, ramp.x, 0f, ramp.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(ramp.yawRad.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, ramp.halfW, ramp.height, ramp.length)
            drawStaticVbo(rampVbo, 0.96f, 0.68f, 0.10f, 0.06f, 0.03f, 0f, 24f, 0.35f)
        }

        val barriers = physics.world.barriers
        for (idx in barriers.indices) {
            val b = barriers[idx]
            val dx = b.x - camX; val dz = b.z - camZ
            if (dx * dx + dz * dz > cullDistSq) continue
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, b.x, 0f, b.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(b.yawRad.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, b.halfW, b.height, b.halfL)
            if (idx % 2 == 0) {
                drawStaticVbo(barrierVbo, 0.88f, 0.18f, 0.22f, 0.02f, 0f, 0f, 18f, 0.25f)
            } else {
                drawStaticVbo(barrierVbo, 0.86f, 0.88f, 0.92f, 0f, 0f, 0f, 18f, 0.22f)
            }
        }

        for (p in physics.world.props) {
            val dx = p.x - camX; val dz = p.z - camZ
            if (dx * dx + dz * dz > cullDistSq) continue
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, p.x, p.y, p.z)
            if (p.tiltAngle > 0.1f) {
                Matrix.translateM(modelMatrix, 0, 0f, p.radius * 0.7f, 0f)
                Matrix.rotateM(modelMatrix, 0, p.tiltAngle, p.tiltAxisX, 0f, p.tiltAxisZ)
                Matrix.rotateM(modelMatrix, 0, p.spinYaw, 0f, 1f, 0f)
            }

            if (p.type == PropType.CONE) {
                drawStaticVbo(coneBaseVbo, 0.10f, 0.11f, 0.13f, 0f, 0f, 0f, 12f, 0.15f)
                drawStaticVbo(coneBodyVbo, 1.0f, 0.38f, 0.06f, 0.08f, 0.02f, 0f, 28f, 0.35f)
                drawStaticVbo(coneCollarVbo, 0.96f, 0.97f, 1.0f, 0.12f, 0.12f, 0.14f, 40f, 0.45f)
            } else {
                drawStaticVbo(barrelVbo, 0.08f, 0.62f, 0.85f, 0f, 0.03f, 0.06f, 34f, 0.45f)
                drawStaticVbo(barrelStripeVbo, 0.96f, 0.96f, 0.98f, 0.06f, 0.06f, 0.08f, 36f, 0.4f)
            }
        }

        GLES20.glDisableVertexAttribArray(carAPos)
        GLES20.glDisableVertexAttribArray(carANormal)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun drawStaticVbo(
        mesh: StaticMeshVbo,
        r: Float, g: Float, b: Float,
        er: Float, eg: Float, eb: Float,
        shininess: Float,
        specStrength: Float
    ) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(carUMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(carUModel, 1, false, modelMatrix, 0)
        GLES20.glUniform3f(carUBaseColor, r, g, b)
        GLES20.glUniform3f(carUEmissive, er, eg, eb)
        GLES20.glUniform1f(carUShininess, shininess)
        GLES20.glUniform1f(carUSpec, specStrength)

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, mesh.vboId)
        GLES20.glVertexAttribPointer(carAPos, 3, GLES20.GL_FLOAT, false, 24, 0)
        GLES20.glVertexAttribPointer(carANormal, 3, GLES20.GL_FLOAT, false, 24, 12)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)
    }

    private fun renderSoftContactShadow() {
        fxShader.use()
        val clearance = (physics.y - physics.groundHeightUnderCar).coerceAtLeast(0f)
        val heightScale = (1f - clearance * 0.16f).coerceIn(0.42f, 1f)
        val pitchDeg = Math.toDegrees(physics.pitchRad.toDouble()).toFloat()
        val rollDeg = Math.toDegrees(physics.rollRad.toDouble()).toFloat()
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, physics.x, physics.groundHeightUnderCar + 0.025f, physics.z)
        Matrix.rotateM(modelMatrix, 0, Math.toDegrees(physics.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, pitchDeg * 0.75f, 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, rollDeg * 0.75f, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, heightScale, 1f, heightScale)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(fxUMvp, 1, false, mvpMatrix, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, shadowAoVboId)
        GLES20.glEnableVertexAttribArray(fxAPos)
        GLES20.glVertexAttribPointer(fxAPos, 3, GLES20.GL_FLOAT, false, 28, 0)
        GLES20.glEnableVertexAttribArray(fxAColor)
        GLES20.glVertexAttribPointer(fxAColor, 4, GLES20.GL_FLOAT, false, 28, 12)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, shadowAoVertexCount)

        if (currentPlayerMode == PlayerMode.ON_FOOT) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, characterPhysics.x, characterPhysics.y + 0.015f, characterPhysics.z)
            Matrix.scaleM(modelMatrix, 0, 0.42f, 1f, 0.20f)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
            GLES20.glUniformMatrix4fv(fxUMvp, 1, false, mvpMatrix, 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, shadowAoVertexCount)
        }

        GLES20.glDisableVertexAttribArray(fxAPos)
        GLES20.glDisableVertexAttribArray(fxAColor)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun renderTrevor(settings: GraphicsSettings, shadowModeFloat: Float) {
        skinnedShader.use()
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, characterPhysics.x, characterPhysics.y, characterPhysics.z)
        val yawDeg = Math.toDegrees(characterPhysics.yaw.toDouble()).toFloat()
        Matrix.rotateM(modelMatrix, 0, yawDeg + 180f, 0f, 1f, 0f)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(skUMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(skUModel, 1, false, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(skULightVp, 1, false, lightVpMatrix, 0)
        GLES20.glUniformMatrix4fv(skUBones, trevorModel.numBones, false, trevorAnimator.skinMatrices, 0)
        GLES20.glUniform3f(skUCamPos, camX, camY, camZ)
        GLES20.glUniform3fv(skUSunDir, 1, sunDir, 0)
        GLES20.glUniform3fv(skUSunColor, 1, sunColor, 0)
        GLES20.glUniform1f(skUSunIntensity, effectiveSunIntensity)
        GLES20.glUniform3fv(skUAmbSky, 1, ambSky, 0)
        GLES20.glUniform3fv(skUAmbGnd, 1, ambGnd, 0)
        GLES20.glUniform3fv(skUFogColor, 1, horizonColor, 0)
        GLES20.glUniform1f(skUFogDensity, settings.fogDensity)
        GLES20.glUniform1f(skUShadowMode, shadowModeFloat)
        GLES20.glUniform1f(skUShadowTexel, if (activeShadowSize > 0) 1f / activeShadowSize else 1f / 1024f)
        GLES20.glUniform1i(skUShadowMap, 1)
        GLES20.glUniform1f(skUDynLight, if (settings.dynamicLightingEnabled) 1f else 0f)
        GLES20.glUniform3f(skUCarPos, physics.x, physics.y, physics.z)
        GLES20.glUniform3fv(skUCarFwd, 1, carFwdVec, 0)
        GLES20.glUniform3fv(skUPatrolColor, 1, patrolColor, 0)
        val enhSk = settings.enhancedGraphicsEnabled
        GLES20.glUniform3fv(skUZenith, 1, zenithColor, 0)
        GLES20.glUniform1f(skURealisticPbr, if (enhSk && settings.realisticLightingEnabled) 1f else 0f)
        GLES20.glUniform1f(skUVolumetricAtmo, if (enhSk && settings.volumetricAtmosphereEnabled) 1f else 0f)
        GLES20.glUniform1i(skUTex, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)

        GLES20.glEnableVertexAttribArray(skAPos)
        GLES20.glEnableVertexAttribArray(skANormal)
        GLES20.glEnableVertexAttribArray(skAUV)
        GLES20.glEnableVertexAttribArray(skAJoints)
        GLES20.glEnableVertexAttribArray(skAWeights)

        var lastTexId = -1
        for (batch in trevorModel.batches) {
            if (batch.texId != lastTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, batch.texId)
                lastTexId = batch.texId
            }
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, batch.vboId)
            GLES20.glVertexAttribPointer(skAPos, 3, GLES20.GL_FLOAT, false, 64, 0)
            GLES20.glVertexAttribPointer(skANormal, 3, GLES20.GL_FLOAT, false, 64, 12)
            GLES20.glVertexAttribPointer(skAUV, 2, GLES20.GL_FLOAT, false, 64, 24)
            GLES20.glVertexAttribPointer(skAJoints, 4, GLES20.GL_FLOAT, false, 64, 32)
            GLES20.glVertexAttribPointer(skAWeights, 4, GLES20.GL_FLOAT, false, 64, 48)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, batch.iboId)
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, batch.indexCount, GLES20.GL_UNSIGNED_SHORT, 0)
        }

        GLES20.glDisableVertexAttribArray(skAPos)
        GLES20.glDisableVertexAttribArray(skANormal)
        GLES20.glDisableVertexAttribArray(skAUV)
        GLES20.glDisableVertexAttribArray(skAJoints)
        GLES20.glDisableVertexAttribArray(skAWeights)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
    }

    private fun renderTrevorWeapon(settings: GraphicsSettings, shadowModeFloat: Float) {
        val weapon = characterPhysics.equippedWeapon
        if (weapon == WeaponType.UNARMED) return
        val meshGroup = weaponMeshes[weapon] ?: return
        if (weapon == WeaponType.GRENADE && characterPhysics.currentMagAmmo(WeaponType.GRENADE) <= 0) return

        // Trevor world transform matching renderTrevor()
        Matrix.setIdentityM(trevorWorldMatrix, 0)
        Matrix.translateM(trevorWorldMatrix, 0, characterPhysics.x, characterPhysics.y, characterPhysics.z)
        val yawDeg = Math.toDegrees(characterPhysics.yaw.toDouble()).toFloat()
        Matrix.rotateM(trevorWorldMatrix, 0, yawDeg + 180f, 0f, 1f, 0f)

        val rh = trevorAnimator.rightHandModelMat
        val lhMat = trevorAnimator.leftHandModelMat
        val rhX = rh[12]; val rhY = rh[13]; val rhZ = rh[14]

        // Mixamo RightHand local axes: +X = up along thumb/knuckles, +Y = forward down fingers, +Z = into palm
        var ux = rh[0]; var uy = rh[1]; var uz = rh[2]
        val uLen = sqrt(ux * ux + uy * uy + uz * uz).coerceAtLeast(1e-5f)
        ux /= uLen; uy /= uLen; uz /= uLen

        var fx = rh[4]; var fy = rh[5]; var fz = rh[6]
        val fLen = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-5f)
        fx /= fLen; fy /= fLen; fz /= fLen

        var pzx = rh[8]; var pzy = rh[9]; var pzz = rh[10]
        val pzLen = sqrt(pzx * pzx + pzy * pzy + pzz * pzz).coerceAtLeast(1e-5f)
        pzx /= pzLen; pzy /= pzLen; pzz /= pzLen

        val palmFwd = when (weapon) {
            WeaponType.GRENADE -> 0.072f
            WeaponType.PISTOL -> 0.078f
            else -> 0.082f
        }
        val palmUp = if (weapon == WeaponType.GRENADE) 0.008f else 0.014f
        val palmIn = if (weapon == WeaponType.GRENADE) 0.024f else 0.022f

        val gx = rhX + fx * palmFwd + ux * palmUp + pzx * palmIn
        val gy = rhY + fy * palmFwd + uy * palmUp + pzy * palmIn
        val gz = rhZ + fz * palmFwd + uz * palmUp + pzz * palmIn

        // Left palm center (along LeftHand +Y fingers +Z palm inward)
        val lhPalmX = lhMat[12] + lhMat[4] * 0.075f + lhMat[8] * 0.020f
        val lhPalmY = lhMat[13] + lhMat[5] * 0.075f + lhMat[9] * 0.020f
        val lhPalmZ = lhMat[14] + lhMat[6] * 0.075f + lhMat[10] * 0.020f

        val isReloadingOrToss = characterPhysics.upperBodyAnimState == CharacterAnimState.RIFLE_RELOAD ||
            characterPhysics.upperBodyAnimState == CharacterAnimState.TOSS_GRENADE
        if (!isReloadingOrToss && weapon.isTwoHanded) {
            val dx = lhPalmX - gx
            val dy = lhPalmY - gy
            val dz = lhPalmZ - gz
            val d = sqrt(dx * dx + dy * dy + dz * dz)
            if (d in 0.14f..0.48f) {
                val tx = dx / d; val ty = dy / d; val tz = dz / d
                fx = fx * 0.10f + tx * 0.90f
                fy = fy * 0.10f + ty * 0.90f
                fz = fz * 0.10f + tz * 0.90f
                val fl = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-5f)
                fx /= fl; fy /= fl; fz /= fl
            }
        } else if (!isReloadingOrToss && weapon == WeaponType.PISTOL) {
            // Level slight upward wrist cant on Mixamo Rifle hands so pistol points dead-level along sightline
            fy *= 0.35f
            val fl = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-5f)
            fx /= fl; fy /= fl; fz /= fl
        }

        // Orthonormal basis: X = normalize(up x fwd), Y = normalize(fwd x X), Z = fwd
        var rx = uy * fz - uz * fy
        var ry = uz * fx - ux * fz
        var rz = ux * fy - uy * fx
        val rLen = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(1e-5f)
        rx /= rLen; ry /= rLen; rz /= rLen

        val trueUx = fy * rz - fz * ry
        val trueUy = fz * rx - fx * rz
        val trueUz = fx * ry - fy * rx

        weaponLocalMatrix[0] = rx; weaponLocalMatrix[1] = ry; weaponLocalMatrix[2] = rz; weaponLocalMatrix[3] = 0f
        weaponLocalMatrix[4] = trueUx; weaponLocalMatrix[5] = trueUy; weaponLocalMatrix[6] = trueUz; weaponLocalMatrix[7] = 0f
        weaponLocalMatrix[8] = fx; weaponLocalMatrix[9] = fy; weaponLocalMatrix[10] = fz; weaponLocalMatrix[11] = 0f
        weaponLocalMatrix[12] = gx; weaponLocalMatrix[13] = gy; weaponLocalMatrix[14] = gz; weaponLocalMatrix[15] = 1f

        Matrix.multiplyMM(modelMatrix, 0, trevorWorldMatrix, 0, weaponLocalMatrix, 0)

        // Update world muzzle position directly from actual 3D gun barrel tip
        if (!isReloadingOrToss) {
            val moz = meshGroup.muzzleOffsetZ
            val my = 0.056f
            characterPhysics.muzzleWorldX = modelMatrix[4] * my + modelMatrix[8] * moz + modelMatrix[12]
            characterPhysics.muzzleWorldY = modelMatrix[5] * my + modelMatrix[9] * moz + modelMatrix[13]
            characterPhysics.muzzleWorldZ = modelMatrix[6] * my + modelMatrix[10] * moz + modelMatrix[14]
        }

        setupCarShaderForWeapons(settings, shadowModeFloat)
        drawWeaponMeshGroup(weapon, meshGroup)
        cleanupCarShaderForWeapons()
    }

    private fun renderFlyingGrenades(settings: GraphicsSettings, shadowModeFloat: Float) {
        val grenadeGroup = weaponMeshes[WeaponType.GRENADE] ?: return
        var anyActive = false
        for (g in characterPhysics.activeGrenades) {
            if (g.active) { anyActive = true; break }
        }
        if (!anyActive) return

        setupCarShaderForWeapons(settings, shadowModeFloat)
        for (g in characterPhysics.activeGrenades) {
            if (!g.active) continue
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, g.x, g.y, g.z)
            Matrix.rotateM(modelMatrix, 0, elapsedSec * 420f, 1f, 0.7f, 0.3f)
            Matrix.scaleM(modelMatrix, 0, 1.35f, 1.35f, 1.35f)
            drawWeaponMeshGroup(WeaponType.GRENADE, grenadeGroup)
        }
        cleanupCarShaderForWeapons()
    }

    private fun setupCarShaderForWeapons(settings: GraphicsSettings, shadowModeFloat: Float) {
        carShader.use()
        GLES20.glUniformMatrix4fv(carULightVp, 1, false, lightVpMatrix, 0)
        GLES20.glUniform3f(carUCamPos, camX, camY, camZ)
        GLES20.glUniform3fv(carUSunDir, 1, sunDir, 0)
        GLES20.glUniform3fv(carUSunColor, 1, sunColor, 0)
        GLES20.glUniform1f(carUSunIntensity, effectiveSunIntensity)
        GLES20.glUniform3fv(carUAmbSky, 1, ambSky, 0)
        GLES20.glUniform3fv(carUAmbGnd, 1, ambGnd, 0)
        GLES20.glUniform3fv(carUFogColor, 1, horizonColor, 0)
        GLES20.glUniform1f(carUFogDensity, settings.fogDensity)
        GLES20.glUniform1f(carUShadowMode, shadowModeFloat)
        GLES20.glUniform1f(carUShadowTexel, if (activeShadowSize > 0) 1f / activeShadowSize else 1f / 1024f)
        GLES20.glUniform1i(carUShadowMap, 1)
        GLES20.glUniform1f(carUDynLight, if (settings.dynamicLightingEnabled) 1f else 0f)
        GLES20.glUniform3f(carUCarPos, physics.x, physics.y, physics.z)
        GLES20.glUniform3fv(carUCarFwd, 1, carFwdVec, 0)
        val enhWpn = settings.enhancedGraphicsEnabled
        GLES20.glUniform3fv(carUZenith, 1, zenithColor, 0)
        GLES20.glUniform1f(carURealisticPbr, if (enhWpn && settings.realisticLightingEnabled) 1f else 0f)
        GLES20.glUniform1f(carUVolumetricAtmo, if (enhWpn && settings.volumetricAtmosphereEnabled) 1f else 0f)
        GLES20.glUniform1f(carURainIntensity, if (isWorldBuilderActive) 0f else settings.weather.rainIntensity)
        GLES20.glUniform1f(carULightningBoost, lightningBoost)
        GLES20.glEnableVertexAttribArray(carAPos)
        GLES20.glEnableVertexAttribArray(carANormal)
    }

    private fun drawWeaponMeshGroup(weapon: WeaponType, group: WeaponGpuVbos) {
        if (weapon == WeaponType.GRENADE) {
            drawStaticVbo(group.metal, 0.28f, 0.38f, 0.22f, 0f, 0f, 0f, 24f, 0.35f)
            drawStaticVbo(group.polymer, 0.52f, 0.56f, 0.60f, 0f, 0f, 0f, 56f, 0.65f)
            drawStaticVbo(group.accent, 0.88f, 0.72f, 0.22f, 0.05f, 0.04f, 0f, 70f, 0.8f)
        } else {
            drawStaticVbo(group.metal, 0.22f, 0.25f, 0.30f, 0f, 0f, 0f, 68f, 0.85f)
            drawStaticVbo(group.polymer, 0.11f, 0.12f, 0.14f, 0f, 0f, 0f, 16f, 0.22f)
            drawStaticVbo(group.accent, 0.85f, 0.45f, 0.14f, 0.12f, 0.05f, 0f, 52f, 0.75f)
        }
    }

    private fun cleanupCarShaderForWeapons() {
        GLES20.glDisableVertexAttribArray(carAPos)
        GLES20.glDisableVertexAttribArray(carANormal)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun uploadWeaponGroup(group: WeaponMeshGroup): WeaponGpuVbos {
        return WeaponGpuVbos(
            metal = uploadStaticMesh(group.primaryMetal),
            polymer = uploadStaticMesh(group.darkPolymer),
            accent = uploadStaticMesh(group.accent),
            muzzleOffsetZ = group.muzzleOffsetZ
        )
    }

    private fun renderSkidMarks() {
        var vertCount = 0
        skidBuffer.position(0)
        val halfW = 0.15f
        for (s in physics.skidMarks) {
            if (!s.active || vertCount + 6 > maxSkidVerts) continue
            val fade = (1f - s.age / 8.5f).coerceIn(0f, 1f)
            val a = s.alpha * fade * 0.65f
            if (a < 0.02f) continue

            val ox = s.nx * halfW
            val oz = s.nz * halfW

            val ax = s.x1 - ox; val az = s.z1 - oz
            val bx = s.x1 + ox; val bz = s.z1 + oz
            val cx = s.x2 + ox; val cz = s.z2 + oz
            val dx = s.x2 - ox; val dz = s.z2 - oz

            val sy = s.y
            pushFxVert(skidBuffer, ax, sy, az, 0.04f, 0.04f, 0.05f, a)
            pushFxVert(skidBuffer, bx, sy, bz, 0.04f, 0.04f, 0.05f, a)
            pushFxVert(skidBuffer, cx, sy, cz, 0.04f, 0.04f, 0.05f, a)

            pushFxVert(skidBuffer, ax, sy, az, 0.04f, 0.04f, 0.05f, a)
            pushFxVert(skidBuffer, cx, sy, cz, 0.04f, 0.04f, 0.05f, a)
            pushFxVert(skidBuffer, dx, sy, dz, 0.04f, 0.04f, 0.05f, a)

            vertCount += 6
        }
        if (vertCount == 0) return

        skidBuffer.position(0)
        fxShader.use()
        GLES20.glUniformMatrix4fv(fxUMvp, 1, false, vpMatrix, 0)

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, skidVboId)
        GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, 0, vertCount * 28, skidBuffer)

        GLES20.glEnableVertexAttribArray(fxAPos)
        GLES20.glVertexAttribPointer(fxAPos, 3, GLES20.GL_FLOAT, false, 28, 0)
        GLES20.glEnableVertexAttribArray(fxAColor)
        GLES20.glVertexAttribPointer(fxAColor, 4, GLES20.GL_FLOAT, false, 28, 12)

        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertCount)
        GLES20.glEnable(GLES20.GL_CULL_FACE)

        GLES20.glDisableVertexAttribArray(fxAPos)
        GLES20.glDisableVertexAttribArray(fxAColor)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun pushSmokeVert(
        buf: FloatBuffer,
        x: Float, y: Float, z: Float,
        r: Float, g: Float, b: Float, a: Float,
        u: Float, v: Float, seed: Float, age: Float
    ) {
        buf.put(x); buf.put(y); buf.put(z)
        buf.put(r); buf.put(g); buf.put(b); buf.put(a)
        buf.put(u); buf.put(v); buf.put(seed); buf.put(age)
    }

    private fun renderSmokeParticles() {
        val rightX = viewMatrix[0]; val rightY = viewMatrix[4]; val rightZ = viewMatrix[8]
        val upX = viewMatrix[1]; val upY = viewMatrix[5]; val upZ = viewMatrix[9]

        var smokeVertCount = 0
        smokeBuffer.position(0)
        val particles = physics.smokeParticles
        for (idx in particles.indices) {
            val p = particles[idx]
            if (!p.active || smokeVertCount + 6 > maxSmokeVerts) continue
            val t = (p.age / p.maxAge).coerceIn(0f, 1f)
            val fadeIn = (t / 0.14f).coerceIn(0f, 1f)
            val fadeOut = (1f - t) * (1f - t)
            val a = p.alpha * fadeIn * fadeOut
            if (a < 0.012f) continue

            val seed = ((idx * 0.618034f) % 1f)
            val angle = seed * (2f * PI.toFloat()) + t * 0.75f
            val ca = cos(angle); val sa = sin(angle)

            val hs = p.size * 0.62f
            val rxBase = rightX * hs; val ryBase = rightY * hs; val rzBase = rightZ * hs
            val uxBase = upX * hs; val uyBase = upY * hs; val uzBase = upZ * hs

            val rx = rxBase * ca + uxBase * sa; val ry = ryBase * ca + uyBase * sa; val rz = rzBase * ca + uzBase * sa
            val ux = uxBase * ca - rxBase * sa; val uy = uyBase * ca - ryBase * sa; val uz = uzBase * ca - rzBase * sa

            val cr: Float
            val cg: Float
            val cb: Float
            if (p.isWaterSpray) {
                val mist = 0.78f + 0.14f * (1f - t)
                cr = mist * 0.90f
                cg = mist * 0.96f
                cb = min(1.0f, mist * 1.05f)
            } else if (p.isDirtDust) {
                val dust = 0.72f + 0.14f * (1f - t)
                cr = dust * 0.80f
                cg = dust * 0.64f
                cb = dust * 0.45f
            } else {
                val tint = 0.86f + 0.07f * (1f - t)
                cr = tint; cg = tint + 0.01f; cb = tint + 0.025f
            }

            val x0 = p.x - rx - ux; val y0 = p.y - ry - uy; val z0 = p.z - rz - uz
            val x1 = p.x + rx - ux; val y1 = p.y + ry - uy; val z1 = p.z + rz - uz
            val x2 = p.x + rx + ux; val y2 = p.y + ry + uy; val z2 = p.z + rz + uz
            val x3 = p.x - rx + ux; val y3 = p.y - ry + uy; val z3 = p.z - rz + uz

            pushSmokeVert(smokeBuffer, x0, y0, z0, cr, cg, cb, a, -1f, -1f, seed, t)
            pushSmokeVert(smokeBuffer, x1, y1, z1, cr, cg, cb, a,  1f, -1f, seed, t)
            pushSmokeVert(smokeBuffer, x2, y2, z2, cr, cg, cb, a,  1f,  1f, seed, t)

            pushSmokeVert(smokeBuffer, x0, y0, z0, cr, cg, cb, a, -1f, -1f, seed, t)
            pushSmokeVert(smokeBuffer, x2, y2, z2, cr, cg, cb, a,  1f,  1f, seed, t)
            pushSmokeVert(smokeBuffer, x3, y3, z3, cr, cg, cb, a, -1f,  1f, seed, t)
            smokeVertCount += 6
        }

        // Muzzle flash soft radial core glow (seed < 0)
        if (currentPlayerMode == PlayerMode.ON_FOOT && characterPhysics.muzzleFlashTimer > 0f && smokeVertCount + 6 <= maxSmokeVerts) {
            val mf = (characterPhysics.muzzleFlashTimer / 0.085f).coerceIn(0f, 1f)
            val hs = 0.28f * (0.65f + 0.55f * mf)
            val mx = characterPhysics.muzzleWorldX; val my = characterPhysics.muzzleWorldY; val mz = characterPhysics.muzzleWorldZ
            val rx = rightX * hs; val ry = rightY * hs; val rz = rightZ * hs
            val ux = upX * hs; val uy = upY * hs; val uz = upZ * hs
            pushSmokeVert(smokeBuffer, mx - rx - ux, my - ry - uy, mz - rz - uz, 1.0f, 0.84f, 0.36f, mf * 0.95f, -1f, -1f, -1f, mf)
            pushSmokeVert(smokeBuffer, mx + rx - ux, my + ry - uy, mz + rz - uz, 1.0f, 0.84f, 0.36f, mf * 0.95f,  1f, -1f, -1f, mf)
            pushSmokeVert(smokeBuffer, mx + rx + ux, my + ry + uy, mz + rz + uz, 1.0f, 0.95f, 0.72f, mf * 0.95f,  1f,  1f, -1f, mf)
            pushSmokeVert(smokeBuffer, mx - rx - ux, my - ry - uy, mz - rz - uz, 1.0f, 0.84f, 0.36f, mf * 0.95f, -1f, -1f, -1f, mf)
            pushSmokeVert(smokeBuffer, mx + rx + ux, my + ry + uy, mz + rz + uz, 1.0f, 0.95f, 0.72f, mf * 0.95f,  1f,  1f, -1f, mf)
            pushSmokeVert(smokeBuffer, mx - rx + ux, my - ry + uy, mz - rz + uz, 1.0f, 0.84f, 0.36f, mf * 0.95f, -1f,  1f, -1f, mf)
            smokeVertCount += 6
        }

        // Frag grenade blast flashes (soft radial glow, no square edges)
        for (bf in characterPhysics.blastFlashes) {
            if (!bf.active || smokeVertCount + 6 > maxSmokeVerts) continue
            val prog = (bf.age / bf.maxAge).coerceIn(0f, 1f)
            val hs = bf.radius * (0.42f + 0.68f * prog)
            val alpha = (1f - prog) * (1f - prog) * 0.95f
            val rx = rightX * hs; val ry = rightY * hs; val rz = rightZ * hs
            val ux = upX * hs; val uy = upY * hs; val uz = upZ * hs
            pushSmokeVert(smokeBuffer, bf.x - rx - ux, bf.y - ry - uy, bf.z - rz - uz, 1.0f, 0.56f, 0.14f, alpha, -1f, -1f, -1f, prog)
            pushSmokeVert(smokeBuffer, bf.x + rx - ux, bf.y + ry - uy, bf.z + rz - uz, 1.0f, 0.56f, 0.14f, alpha,  1f, -1f, -1f, prog)
            pushSmokeVert(smokeBuffer, bf.x + rx + ux, bf.y + ry + uy, bf.z + rz + uz, 1.0f, 0.92f, 0.48f, alpha,  1f,  1f, -1f, prog)
            pushSmokeVert(smokeBuffer, bf.x - rx - ux, bf.y - ry - uy, bf.z - rz - uz, 1.0f, 0.56f, 0.14f, alpha, -1f, -1f, -1f, prog)
            pushSmokeVert(smokeBuffer, bf.x + rx + ux, bf.y + ry + uy, bf.z + rz + uz, 1.0f, 0.92f, 0.48f, alpha,  1f,  1f, -1f, prog)
            pushSmokeVert(smokeBuffer, bf.x - rx + ux, bf.y - ry + uy, bf.z - rz + uz, 1.0f, 0.56f, 0.14f, alpha, -1f,  1f, -1f, prog)
            smokeVertCount += 6
        }

        if (smokeVertCount > 0) {
            smokeBuffer.position(0)
            smokeShader.use()
            GLES20.glUniformMatrix4fv(smokeUMvp, 1, false, vpMatrix, 0)
            GLES20.glUniform3fv(smokeUSunColor, 1, sunColor, 0)
            GLES20.glUniform3fv(smokeUAmbSky, 1, ambSky, 0)
            GLES20.glUniform3fv(smokeUFogColor, 1, horizonColor, 0)

            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, smokeVboId)
            GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, 0, smokeVertCount * 44, smokeBuffer)

            GLES20.glEnableVertexAttribArray(smokeAPos)
            GLES20.glVertexAttribPointer(smokeAPos, 3, GLES20.GL_FLOAT, false, 44, 0)
            GLES20.glEnableVertexAttribArray(smokeAColor)
            GLES20.glVertexAttribPointer(smokeAColor, 4, GLES20.GL_FLOAT, false, 44, 12)
            GLES20.glEnableVertexAttribArray(smokeAShape)
            GLES20.glVertexAttribPointer(smokeAShape, 4, GLES20.GL_FLOAT, false, 44, 28)

            GLES20.glDisable(GLES20.GL_CULL_FACE)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, smokeVertCount)
            GLES20.glEnable(GLES20.GL_CULL_FACE)

            GLES20.glDisableVertexAttribArray(smokeAPos)
            GLES20.glDisableVertexAttribArray(smokeAColor)
            GLES20.glDisableVertexAttribArray(smokeAShape)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        }

        // Bullet tracers from Trevor's gunshots (drawn via fxShader using skidBuffer/skidVboId after skidMarks)
        var tracerVertCount = 0
        skidBuffer.position(0)
        for (tr in characterPhysics.bulletTracers) {
            if (!tr.active || tracerVertCount + 6 > maxSkidVerts) continue
            val tFade = (1f - tr.age / tr.maxAge).coerceIn(0f, 1f)
            val hw = 0.028f * tFade
            val ux = upX * hw; val uy = upY * hw; val uz = upZ * hw
            pushFxVert(skidBuffer, tr.x1 - ux, tr.y1 - uy, tr.z1 - uz, 1.0f, 0.92f, 0.52f, tFade * 0.92f)
            pushFxVert(skidBuffer, tr.x1 + ux, tr.y1 + uy, tr.z1 + uz, 1.0f, 0.92f, 0.52f, tFade * 0.92f)
            pushFxVert(skidBuffer, tr.x2 + ux, tr.y2 + uy, tr.z2 + uz, 1.0f, 0.65f, 0.18f, tFade * 0.72f)

            pushFxVert(skidBuffer, tr.x1 - ux, tr.y1 - uy, tr.z1 - uz, 1.0f, 0.92f, 0.52f, tFade * 0.92f)
            pushFxVert(skidBuffer, tr.x2 + ux, tr.y2 + uy, tr.z2 + uz, 1.0f, 0.65f, 0.18f, tFade * 0.72f)
            pushFxVert(skidBuffer, tr.x2 - ux, tr.y2 - uy, tr.z2 - uz, 1.0f, 0.65f, 0.18f, tFade * 0.72f)
            tracerVertCount += 6
        }

        if (tracerVertCount > 0) {
            skidBuffer.position(0)
            fxShader.use()
            GLES20.glUniformMatrix4fv(fxUMvp, 1, false, vpMatrix, 0)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, skidVboId)
            GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, 0, tracerVertCount * 28, skidBuffer)

            GLES20.glEnableVertexAttribArray(fxAPos)
            GLES20.glVertexAttribPointer(fxAPos, 3, GLES20.GL_FLOAT, false, 28, 0)
            GLES20.glEnableVertexAttribArray(fxAColor)
            GLES20.glVertexAttribPointer(fxAColor, 4, GLES20.GL_FLOAT, false, 28, 12)

            GLES20.glDisable(GLES20.GL_CULL_FACE)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, tracerVertCount)
            GLES20.glEnable(GLES20.GL_CULL_FACE)

            GLES20.glDisableVertexAttribArray(fxAPos)
            GLES20.glDisableVertexAttribArray(fxAColor)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        }
    }

    private fun renderRainAndSplashes(settings: GraphicsSettings) {
        val intensity = settings.weather.rainIntensity.coerceIn(0f, 1f)
        if (intensity < 0.01f) return

        val focusX = if (currentPlayerMode == PlayerMode.ON_FOOT) characterPhysics.x else physics.x
        val focusZ = if (currentPlayerMode == PlayerMode.ON_FOOT) characterPhysics.z else physics.z
        val groundY = if (currentPlayerMode == PlayerMode.ON_FOOT) characterPhysics.y else physics.groundHeightUnderCar

        val rightX = viewMatrix[0]
        val rightY = viewMatrix[4]
        val rightZ = viewMatrix[8]

        val count = (rainDropCount * intensity).toInt().coerceIn(0, rainDropCount)
        val fallSpeed = 19.5f + 8.5f * intensity
        val windX = 1.6f * intensity + 0.5f
        val windZ = -0.8f * intensity
        val streakLen = 0.62f + 0.56f * intensity
        val halfW = 0.015f
        val rx = rightX * halfW
        val ry = rightY * halfW
        val rz = rightZ * halfW

        val flashMul = 1f + lightningBoost * 0.45f
        val baseR = (0.76f * flashMul).coerceAtMost(1f)
        val baseG = (0.85f * flashMul).coerceAtMost(1f)
        val baseB = (0.98f * flashMul).coerceAtMost(1f)
        val topA = 0.10f * intensity
        val botA = 0.44f * intensity

        var vertCount = 0
        rainBuffer.position(0)
        for (i in 0 until count) {
            if (vertCount + 6 > maxRainVerts) break
            // Deterministic spatial hash around car/player
            val hx = ((i * 73856093 xor 19349663) and 0xFFFF) / 65535f - 0.5f
            val hz = ((i * 83492791 xor 297121507) and 0xFFFF) / 65535f - 0.5f
            val hOff = ((i * 2654435761L) and 0xFFFF) / 65535f

            val span = 34f
            val fallPhase = ((elapsedSec * (fallSpeed / 14f) + hOff) % 1f + 1f) % 1f
            val py = groundY + (1f - fallPhase) * 14.0f
            val px = focusX + hx * span + windX * fallPhase * 1.4f
            val pz = focusZ + hz * span + windZ * fallPhase * 1.4f

            val tx = px - windX * 0.042f
            val ty = py + streakLen
            val tz = pz - windZ * 0.042f

            pushFxVert(rainBuffer, px - rx, py - ry, pz - rz, baseR, baseG, baseB, botA)
            pushFxVert(rainBuffer, px + rx, py + ry, pz + rz, baseR, baseG, baseB, botA)
            pushFxVert(rainBuffer, tx + rx, ty + ry, tz + rz, baseR, baseG, baseB, topA)

            pushFxVert(rainBuffer, px - rx, py - ry, pz - rz, baseR, baseG, baseB, botA)
            pushFxVert(rainBuffer, tx + rx, ty + ry, tz + rz, baseR, baseG, baseB, topA)
            pushFxVert(rainBuffer, tx - rx, ty - ry, tz - rz, baseR, baseG, baseB, topA)
            vertCount += 6
        }

        // Subtle splash droplets near road level around car
        val splashCount = (44 * intensity).toInt()
        for (s in 0 until splashCount) {
            if (vertCount + 6 > maxRainVerts) break
            val cycle = ((elapsedSec * 2.8f + s * 0.37f) % 1f)
            val rad = 18f
            val sx0 = ((s * 49979687 xor 15485863) and 0xFFFF) / 65535f - 0.5f
            val sz0 = ((s * 67867967 xor 32452843) and 0xFFFF) / 65535f - 0.5f
            val px = focusX + sx0 * rad
            val pz = focusZ + sz0 * rad
            val py = groundY + 0.03f + sin(cycle * PI.toFloat()) * 0.18f
            val sr = 0.032f * (0.5f + cycle * 0.8f)
            val sa = (1f - cycle) * 0.36f * intensity
            pushFxVert(rainBuffer, px - rightX * sr, py, pz - rightZ * sr, baseR, baseG, baseB, sa)
            pushFxVert(rainBuffer, px + rightX * sr, py, pz + rightZ * sr, baseR, baseG, baseB, sa)
            pushFxVert(rainBuffer, px + rightX * sr, py + sr * 1.4f, pz + rightZ * sr, baseR, baseG, baseB, sa * 0.4f)
            pushFxVert(rainBuffer, px - rightX * sr, py, pz - rightZ * sr, baseR, baseG, baseB, sa)
            pushFxVert(rainBuffer, px + rightX * sr, py + sr * 1.4f, pz + rightZ * sr, baseR, baseG, baseB, sa * 0.4f)
            pushFxVert(rainBuffer, px - rightX * sr, py + sr * 1.4f, pz - rightZ * sr, baseR, baseG, baseB, sa * 0.4f)
            vertCount += 6
        }

        if (vertCount == 0) return

        rainBuffer.position(0)
        rainShader.use()
        GLES20.glUniformMatrix4fv(rainUMvp, 1, false, vpMatrix, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, rainVboId)
        GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, 0, vertCount * 28, rainBuffer)

        GLES20.glEnableVertexAttribArray(rainAPos)
        GLES20.glVertexAttribPointer(rainAPos, 3, GLES20.GL_FLOAT, false, 28, 0)
        GLES20.glEnableVertexAttribArray(rainAColor)
        GLES20.glVertexAttribPointer(rainAColor, 4, GLES20.GL_FLOAT, false, 28, 12)

        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertCount)
        GLES20.glEnable(GLES20.GL_CULL_FACE)

        GLES20.glDisableVertexAttribArray(rainAPos)
        GLES20.glDisableVertexAttribArray(rainAColor)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun renderFerrariF50(
        livery: CarLivery,
        settings: GraphicsSettings,
        shadowModeFloat: Float
    ) {
        f50Shader.use()
        GLES20.glUniformMatrix4fv(f50ULightVp, 1, false, lightVpMatrix, 0)
        GLES20.glUniform3f(f50UCamPos, camX, camY, camZ)
        GLES20.glUniform3fv(f50USunDir, 1, sunDir, 0)
        GLES20.glUniform3fv(f50USunColor, 1, sunColor, 0)
        GLES20.glUniform1f(f50USunIntensity, effectiveSunIntensity)
        GLES20.glUniform3fv(f50UAmbSky, 1, ambSky, 0)
        GLES20.glUniform3fv(f50UAmbGnd, 1, ambGnd, 0)
        GLES20.glUniform3fv(f50UFogColor, 1, horizonColor, 0)
        GLES20.glUniform1f(f50UFogDensity, settings.fogDensity)
        GLES20.glUniform1f(f50UShadowMode, shadowModeFloat)
        GLES20.glUniform1f(f50UShadowTexel, if (activeShadowSize > 0) 1f / activeShadowSize else 1f / 1024f)
        GLES20.glUniform1i(f50UShadowMap, 1)
        GLES20.glUniform1f(f50UDynLight, if (settings.dynamicLightingEnabled) 1f else 0f)
        GLES20.glUniform3fv(f50UPatrolColor, 1, patrolColor, 0)
        GLES20.glUniform1f(f50UIsRoadSurface, 0f)
        GLES20.glUniform1f(f50URoadReflection, 0f)
        GLES20.glUniform3fv(f50UZenith, 1, zenithColor, 0)
        GLES20.glUniform3f(f50UCarPos, physics.x, physics.y, physics.z)
        GLES20.glUniform3fv(f50UCarFwd, 1, carFwdVec, 0)
        GLES20.glUniform3fv(f50UCarRight, 1, carRightVec, 0)
        GLES20.glUniform1f(f50UCarRearZ, ferrariModel.rearBumperZ)
        GLES20.glUniform1f(f50UCarTailX, ferrariModel.tailSpanX)
        GLES20.glUniform1f(f50UBrakeGlow, 0f)
        GLES20.glUniform1f(f50UBrakeMinZ, 999f)
        GLES20.glUniform3f(f50UBrakeEmissive, 0f, 0f, 0f)
        val enhCarF50 = settings.enhancedGraphicsEnabled
        GLES20.glUniform1f(f50URealisticPbr, if (enhCarF50 && settings.realisticLightingEnabled) 1f else 0f)
        GLES20.glUniform1f(f50UVolumetricAtmo, if (enhCarF50 && settings.volumetricAtmosphereEnabled) 1f else 0f)
        GLES20.glUniform1f(f50USurfaceDetail, if (enhCarF50 && settings.surfaceDetailEnabled) 1f else 0f)
        GLES20.glUniform1f(f50UIsCarBody, 1f)
        GLES20.glUniform1f(f50URainIntensity, if (isWorldBuilderActive) 0f else settings.weather.rainIntensity)
        GLES20.glUniform1f(f50UTime, elapsedSec)
        GLES20.glUniform1f(f50UConditionMode, conditionModeFloat(settings.atmosphere))
        GLES20.glUniform1f(f50ULightningBoost, lightningBoost)
        GLES20.glUniform1f(f50UIsBuilding, 0f)
        GLES20.glUniform1f(f50UBuildingNightGlow, 0f)
        GLES20.glUniform3f(f50UBuildingSeed, 0f, 0f, 0f)
        GLES20.glUniform2f(f50UUvScale, 1f, 1f)
        GLES20.glUniform1i(f50UTex, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)

        GLES20.glEnableVertexAttribArray(f50APos)
        GLES20.glEnableVertexAttribArray(f50ANormal)
        GLES20.glEnableVertexAttribArray(f50AUV)

        val yawDeg = Math.toDegrees(physics.yaw.toDouble()).toFloat()
        val pitchDeg = Math.toDegrees(physics.pitchRad.toDouble()).toFloat()
        val rollDeg = Math.toDegrees(physics.rollRad.toDouble()).toFloat()
        val steerDeg = Math.toDegrees(physics.steerAngleRad.toDouble()).toFloat()
        val spinDeg = -Math.toDegrees(physics.wheelSpinRad.toDouble()).toFloat()

        val tuning = tuningRef.get()
        val wScale = tuning.wheelScale.coerceIn(0.80f, 1.28f)
        val trackOff = tuning.wheelTrackOffset.coerceIn(-0.14f, 0.20f)
        val rideOff = tuning.wheelRideHeight.coerceIn(-0.07f, 0.16f)
        val longOff = tuning.wheelLongOffset.coerceIn(-0.14f, 0.14f)
        val effFrontHubY = ferrariModel.frontHubY + (wScale - 1f) * ferrariModel.frontRadius
        val effRearHubY = ferrariModel.rearHubY + (wScale - 1f) * ferrariModel.rearRadius
        val chassisLiftY = rideOff + (wScale - 1f) * 0.5f * (ferrariModel.frontRadius + ferrariModel.rearRadius)
        val effFrontHubX = (ferrariModel.frontHubX + trackOff).coerceAtLeast(0.45f)
        val effRearHubX = (ferrariModel.rearHubX + trackOff).coerceAtLeast(0.45f)
        val effFrontHubZ = ferrariModel.frontHubZ - longOff
        val effRearHubZ = ferrariModel.rearHubZ + longOff

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, physics.x, physics.y + chassisLiftY, physics.z)
        Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, rollDeg, 0f, 0f, 1f)
        drawF50BatchList(bodyOpaqueBatches, livery, settings)

        renderF50WheelAssembly(-effFrontHubX, effFrontHubY, effFrontHubZ, wScale, yawDeg, pitchDeg, rollDeg, steerDeg, spinDeg, flWheelBatches, flCaliperBatches, livery, settings)
        renderF50WheelAssembly(effFrontHubX, effFrontHubY, effFrontHubZ, wScale, yawDeg, pitchDeg, rollDeg, steerDeg, spinDeg, frWheelBatches, frCaliperBatches, livery, settings)
        renderF50WheelAssembly(-effRearHubX, effRearHubY, effRearHubZ, wScale, yawDeg, pitchDeg, rollDeg, 0f, spinDeg, rlWheelBatches, null, livery, settings)
        renderF50WheelAssembly(effRearHubX, effRearHubY, effRearHubZ, wScale, yawDeg, pitchDeg, rollDeg, 0f, spinDeg, rrWheelBatches, null, livery, settings)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, physics.x, physics.y + chassisLiftY, physics.z)
        Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, rollDeg, 0f, 0f, 1f)

        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)
        GLES20.glDisable(GLES20.GL_CULL_FACE)

        drawF50BatchList(bodyGlassBatches, livery, settings)

        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)

        GLES20.glDisableVertexAttribArray(f50APos)
        GLES20.glDisableVertexAttribArray(f50ANormal)
        GLES20.glDisableVertexAttribArray(f50AUV)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)

        // Draw calibrated 3D red tail / stop / brake light lens clusters fitted to each car's rear profile
        val runVbo = carTailRunVbo
        val brkVbo = carTailBrakeVbo
        if (runVbo != null || brkVbo != null) {
            setupCarShaderForWeapons(settings, shadowModeFloat)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, physics.x, physics.y + chassisLiftY, physics.z)
            Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
            Matrix.rotateM(modelMatrix, 0, rollDeg, 0f, 0f, 1f)

            val dynBoost = if (settings.dynamicLightingEnabled) 1.0f else 0.55f
            val braking = physics.isBrakingLight
            GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL)
            GLES20.glPolygonOffset(-2.0f, -2.5f)
            if (runVbo != null) {
                if (braking) {
                    drawStaticVbo(runVbo, 1.0f, 0.08f, 0.05f, 1.48f * dynBoost, 0.10f * dynBoost, 0.05f * dynBoost, 96f, 0.90f)
                } else {
                    drawStaticVbo(runVbo, 0.88f, 0.05f, 0.05f, 0.52f * dynBoost, 0.025f * dynBoost, 0.02f * dynBoost, 72f, 0.75f)
                }
            }
            if (brkVbo != null) {
                if (braking) {
                    drawStaticVbo(brkVbo, 1.0f, 0.10f, 0.06f, 1.85f * dynBoost, 0.13f * dynBoost, 0.06f * dynBoost, 110f, 0.95f)
                } else {
                    drawStaticVbo(brkVbo, 0.58f, 0.03f, 0.03f, 0.16f * dynBoost, 0.006f, 0.006f, 64f, 0.68f)
                }
            }
            GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)
            cleanupCarShaderForWeapons()
        }
    }

    private fun renderF50WheelAssembly(
        hubX: Float, hubY: Float, hubZ: Float,
        wheelScale: Float,
        yawDeg: Float, pitchDeg: Float, rollDeg: Float,
        steerDeg: Float, spinDeg: Float,
        wheelBatches: List<FerrariGpuBatch>,
        caliperBatches: List<FerrariGpuBatch>?,
        livery: CarLivery,
        settings: GraphicsSettings
    ) {
        if (caliperBatches != null && caliperBatches.isNotEmpty()) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, physics.x, physics.y, physics.z)
            Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, pitchDeg * 0.55f, 1f, 0f, 0f)
            Matrix.rotateM(modelMatrix, 0, rollDeg * 0.55f, 0f, 0f, 1f)
            Matrix.translateM(modelMatrix, 0, hubX, hubY, hubZ)
            if (steerDeg != 0f) Matrix.rotateM(modelMatrix, 0, steerDeg, 0f, 1f, 0f)
            if (wheelScale != 1f) Matrix.scaleM(modelMatrix, 0, wheelScale, wheelScale, wheelScale)
            drawF50BatchList(caliperBatches, livery, settings)
        }

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, physics.x, physics.y, physics.z)
        Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, pitchDeg * 0.55f, 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, rollDeg * 0.55f, 0f, 0f, 1f)
        Matrix.translateM(modelMatrix, 0, hubX, hubY, hubZ)
        if (steerDeg != 0f) Matrix.rotateM(modelMatrix, 0, steerDeg, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, spinDeg, 1f, 0f, 0f)
        if (wheelScale != 1f) Matrix.scaleM(modelMatrix, 0, wheelScale, wheelScale, wheelScale)
        drawF50BatchList(wheelBatches, livery, settings)
    }

    private fun drawF50BatchList(
        batches: List<FerrariGpuBatch>,
        livery: CarLivery,
        settings: GraphicsSettings
    ) {
        if (batches.isEmpty()) return
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(f50UMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(f50UModel, 1, false, modelMatrix, 0)

        val dynBoost = if (settings.dynamicLightingEnabled) 1.0f else 0.55f
        val braking = physics.isBrakingLight
        val isF50 = loadedCarPreset == CarPreset.FERRARI_F50
        var lastTexId = -1
        var lastUseTex = -1f
        for (batch in batches) {
            var r = batch.r; var g = batch.g; var b = batch.b; var a = batch.a
            var er = batch.er; var eg = batch.eg; var eb = batch.eb
            var brakeMinZ = 999f
            var ber = 0f; var beg = 0f; var beb = 0f

            if (isF50 && batch.texName == "livery.jpg" && livery != CarLivery.PATROL_SPEC) {
                r *= livery.primaryR
                g *= livery.primaryG
                b *= livery.primaryB
            }

            if (batch.isGlass) {
                if (r > 0.5f && g < 0.25f && b < 0.25f) {
                    if (braking) {
                        er = 1.45f * dynBoost; eg = 0.11f * dynBoost; eb = 0.06f * dynBoost
                    } else {
                        er = 0.42f * dynBoost; eg = 0.02f; eb = 0.02f
                    }
                    a = a.coerceIn(0.65f, 0.92f)
                } else if (loadedCarPreset == CarPreset.BUGATTI_EB110 && batch.texName.contains("brakelight", ignoreCase = true)) {
                    brakeMinZ = 2.02f
                    if (braking) {
                        ber = 1.55f * dynBoost; beg = 0.09f * dynBoost; beb = 0.05f * dynBoost
                    } else {
                        ber = 0.48f * dynBoost; beg = 0.025f; beb = 0.02f
                    }
                    a = a.coerceIn(0.68f, 0.94f)
                } else {
                    a = a.coerceIn(0.28f, 0.62f)
                }
            } else if (isF50 && livery == CarLivery.PATROL_SPEC && (batch.texName == "copL.jpg" || batch.texName == "copL_em.jpg")) {
                val pulse = sin(elapsedSec * 9.5f)
                if (pulse > 0f) {
                    er += 0.72f * pulse * dynBoost
                    eb += 0.14f * pulse * dynBoost
                } else {
                    eb += 0.85f * (-pulse) * dynBoost
                    er += 0.12f * (-pulse) * dynBoost
                }
            } else if (batch.texName == "Light_Cluester.jpg" || batch.texName == "Light_Cluester_em.jpg") {
                er += 0.36f * dynBoost; eg += 0.38f * dynBoost; eb += 0.44f * dynBoost
                brakeMinZ = 1.88f
                if (braking) {
                    ber = 1.15f * dynBoost; beg = 0.06f * dynBoost; beb = 0.04f * dynBoost
                } else {
                    ber = 0.30f * dynBoost; beg = 0.015f; beb = 0.01f
                }
            } else {
                when (loadedCarPreset) {
                    CarPreset.LAMBORGHINI_COUNTACH -> {
                        if (batch.er > 0.5f && r > 0.75f && g < 0.25f && b < 0.25f) {
                            brakeMinZ = 2.15f
                            if (braking) {
                                er = 1.75f * dynBoost; eg = 0.11f * dynBoost; eb = 0.05f * dynBoost
                            } else {
                                er = 0.48f * dynBoost; eg = 0.03f; eb = 0.02f
                            }
                        }
                    }
                    CarPreset.BUGATTI_EB110 -> {
                        if (batch.texName.contains("Blight", ignoreCase = true) || batch.texName.contains("brakelight", ignoreCase = true)) {
                            brakeMinZ = 2.02f
                            if (braking) {
                                ber = 1.55f * dynBoost; beg = 0.09f * dynBoost; beb = 0.05f * dynBoost
                            } else {
                                ber = 0.48f * dynBoost; beg = 0.025f; beb = 0.02f
                            }
                        }
                    }
                    CarPreset.FERRARI_550_BARCHETTA -> {
                        if (batch.texName.contains("brakelght", ignoreCase = true)) {
                            brakeMinZ = 2.08f
                            if (braking) {
                                ber = 1.55f * dynBoost; beg = 0.09f * dynBoost; beb = 0.05f * dynBoost
                            } else {
                                ber = 0.46f * dynBoost; beg = 0.025f; beb = 0.02f
                            }
                        }
                    }
                    CarPreset.PORSCHE_930_TURBO -> {
                        if (batch.texName.contains("930_lights", ignoreCase = true)) {
                            brakeMinZ = 1.72f
                            if (braking) {
                                ber = 1.45f * dynBoost; beg = 0.08f * dynBoost; beb = 0.04f * dynBoost
                            } else {
                                ber = 0.44f * dynBoost; beg = 0.02f; beb = 0.015f
                            }
                        }
                    }
                    CarPreset.PORSCHE_CARRERA_4S -> {
                        if (batch.texName.contains("tex_shiny", ignoreCase = true)) {
                            brakeMinZ = 2.10f
                            if (braking) {
                                ber = 1.45f * dynBoost; beg = 0.08f * dynBoost; beb = 0.04f * dynBoost
                            } else {
                                ber = 0.44f * dynBoost; beg = 0.02f; beb = 0.015f
                            }
                        }
                    }
                    CarPreset.JIOTTO_CASPITA -> {
                        if (batch.texName.contains("JiottoCHRM", ignoreCase = true)) {
                            brakeMinZ = 2.08f
                            if (braking) {
                                ber = 1.35f * dynBoost; beg = 0.07f * dynBoost; beb = 0.04f * dynBoost
                            } else {
                                ber = 0.40f * dynBoost; beg = 0.02f; beb = 0.015f
                            }
                        }
                    }
                    CarPreset.FERRARI_F50 -> Unit
                }
            }

            GLES20.glUniform4f(f50UBaseColor, r, g, b, a)
            GLES20.glUniform3f(f50UEmissive, er, eg, eb)
            GLES20.glUniform1f(f50UBrakeMinZ, brakeMinZ)
            GLES20.glUniform3f(f50UBrakeEmissive, ber, beg, beb)
            GLES20.glUniform1f(f50UShininess, batch.shininess)
            GLES20.glUniform1f(f50USpec, batch.specStrength)

            val wantTex = if (batch.texId != 0) 1f else 0f
            if (wantTex != lastUseTex) {
                GLES20.glUniform1f(f50UUseTex, wantTex)
                lastUseTex = wantTex
            }
            if (batch.texId != 0 && batch.texId != lastTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, batch.texId)
                lastTexId = batch.texId
            }

            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, batch.vboId)
            GLES20.glVertexAttribPointer(f50APos, 3, GLES20.GL_FLOAT, false, 32, 0)
            GLES20.glVertexAttribPointer(f50ANormal, 3, GLES20.GL_FLOAT, false, 32, 12)
            GLES20.glVertexAttribPointer(f50AUV, 2, GLES20.GL_FLOAT, false, 32, 24)

            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, batch.iboId)
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, batch.indexCount, GLES20.GL_UNSIGNED_SHORT, 0)
        }
    }

    private fun uploadStaticMesh(mesh: MeshBuffers): StaticMeshVbo {
        val ids = IntArray(1)
        GLES20.glGenBuffers(1, ids, 0)
        val vbo = ids[0]
        mesh.buffer.position(0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, mesh.vertexCount * 24, mesh.buffer, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        return StaticMeshVbo(vbo, mesh.vertexCount)
    }

    private fun uploadTexturedStaticMesh(data: FloatArray): StaticMeshVbo {
        val vbo = uploadFloatArrayVbo(data)
        return StaticMeshVbo(vbo, data.size / 8)
    }

    private fun uploadFloatArrayVbo(data: FloatArray): Int {
        val buf = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(data)
            position(0)
        }
        val ids = IntArray(1)
        GLES20.glGenBuffers(1, ids, 0)
        val vbo = ids[0]
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, data.size * 4, buf, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        return vbo
    }

    private fun createDynamicVbo(byteSize: Int): Int {
        val ids = IntArray(1)
        GLES20.glGenBuffers(1, ids, 0)
        val vbo = ids[0]
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, byteSize, null, GLES20.GL_DYNAMIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        return vbo
    }

    private fun pushFxVert(buf: FloatBuffer, x: Float, y: Float, z: Float, r: Float, g: Float, b: Float, a: Float) {
        buf.put(x); buf.put(y); buf.put(z)
        buf.put(r); buf.put(g); buf.put(b); buf.put(a)
    }

    private fun buildPlaneVerts(): FloatArray {
        val s = 2800f
        return floatArrayOf(
            -s, 0f, -s,
            -s, 0f, s,
            s, 0f, s,
            -s, 0f, -s,
            s, 0f, s,
            s, 0f, -s
        )
    }

    private fun buildSkyBoxVerts(): FloatArray {
        return floatArrayOf(
            -1f, -1f, -1f, -1f, 1f, -1f, 1f, 1f, -1f,
            -1f, -1f, -1f, 1f, 1f, -1f, 1f, -1f, -1f,
            -1f, -1f, 1f, 1f, 1f, 1f, -1f, 1f, 1f,
            -1f, -1f, 1f, 1f, -1f, 1f, 1f, 1f, 1f,
            -1f, -1f, 1f, -1f, 1f, 1f, -1f, 1f, -1f,
            -1f, -1f, 1f, -1f, 1f, -1f, -1f, -1f, -1f,
            1f, -1f, -1f, 1f, 1f, -1f, 1f, 1f, 1f,
            1f, -1f, -1f, 1f, 1f, 1f, 1f, -1f, 1f,
            -1f, 1f, -1f, -1f, 1f, 1f, 1f, 1f, 1f,
            -1f, 1f, -1f, 1f, 1f, 1f, 1f, 1f, -1f,
            -1f, -1f, 1f, -1f, -1f, -1f, 1f, -1f, -1f,
            -1f, -1f, 1f, 1f, -1f, -1f, 1f, -1f, 1f
        )
    }

    private fun buildFullscreenQuadVerts(): FloatArray {
        return floatArrayOf(
            -1f, -1f, 0f, 0f,
             1f, -1f, 1f, 0f,
             1f,  1f, 1f, 1f,
            -1f, -1f, 0f, 0f,
             1f,  1f, 1f, 1f,
            -1f,  1f, 0f, 1f
        )
    }

    private fun buildSoftShadowVerts(): FloatArray {
        val segs = 20
        val rx = 1.02f
        val rz = 2.22f
        val midScale = 0.56f
        val centerA = 0.24f
        val midA = 0.06f
        val out = ArrayList<Float>(segs * 9 * 7)

        fun addV(x: Float, z: Float, a: Float) {
            out.add(x); out.add(0f); out.add(z)
            out.add(0.01f); out.add(0.015f); out.add(0.025f); out.add(a)
        }

        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segs) * 2f * PI.toFloat()
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)

            val mx0 = c0 * rx * midScale; val mz0 = s0 * rz * midScale
            val mx1 = c1 * rx * midScale; val mz1 = s1 * rz * midScale
            val ox0 = c0 * rx; val oz0 = s0 * rz
            val ox1 = c1 * rx; val oz1 = s1 * rz

            addV(0f, 0f, centerA)
            addV(mx0, mz0, midA)
            addV(mx1, mz1, midA)

            addV(mx0, mz0, midA)
            addV(ox0, oz0, 0f)
            addV(ox1, oz1, 0f)

            addV(mx0, mz0, midA)
            addV(ox1, oz1, 0f)
            addV(mx1, mz1, midA)
        }
        return out.toFloatArray()
    }
}
