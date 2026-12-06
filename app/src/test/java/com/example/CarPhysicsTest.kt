package com.example

import com.example.audio.VxvsSoundBank
import com.example.physics.AtmospherePreset
import com.example.physics.BuildingShape
import com.example.physics.CameraController
import com.example.physics.CameraMode
import com.example.physics.CarPhysicsEngine
import com.example.physics.CarPreset
import com.example.physics.CharacterAnimState
import com.example.physics.CharacterInputs
import com.example.physics.CharacterPhysicsEngine
import com.example.physics.ControlInputs
import com.example.physics.ControlSize
import com.example.physics.CustomBuilding
import com.example.physics.CustomWorldCodec
import com.example.physics.CustomWorldData
import com.example.physics.DriveMode
import com.example.physics.EnhancedGraphicsPreset
import com.example.physics.GraphicsSettings
import com.example.physics.IntersectionType
import com.example.physics.PlayerMode
import org.junit.Assert.assertNotEquals
import com.example.physics.ResolutionScale
import com.example.physics.RoadNetworkGenerator
import com.example.physics.RoadPolyline
import com.example.physics.RoadType
import com.example.physics.SnapKind
import com.example.physics.TerrainBrushMode
import com.example.physics.TerrainField
import com.example.physics.TestBuildingPresets
import com.example.physics.TestWorldTemplates
import com.example.physics.TuningParams
import com.example.physics.Vec2
import com.example.physics.WeaponType
import com.example.physics.WeatherDisaster
import com.example.physics.WorldMode
import com.example.render.WorldMeshBuilder
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

class CarPhysicsTest {

    @Test
    fun carAcceleratesForwardAndUpshifts() {
        val engine = CarPhysicsEngine()
        val tuning = TuningParams()
        val gas = ControlInputs(throttle = 1f)

        for (i in 0 until 240) {
            engine.step(1f / 60f, gas, DriveMode.TRACK, tuning)
        }

        assertTrue("Car should move forward along -Z (z < -10)", engine.z < -10f)
        assertTrue("Car longitudinal speed should be > 25 m/s", engine.vLong > 25f)
        assertTrue("Transmission should upshift past 1st gear", engine.gearIndex > 2)
    }

    @Test
    fun carSteersLeftAndRightWithExpectedYawSign() {
        val engineLeft = CarPhysicsEngine()
        val tuning = TuningParams()
        for (i in 0 until 120) {
            engineLeft.step(1f / 60f, ControlInputs(steer = -1f, throttle = 0.8f), DriveMode.TRACK, tuning)
        }
        assertTrue("Steering left (-1) should produce positive yaw (CCW) and negative X", engineLeft.yaw > 0.2f && engineLeft.x < -1f)

        val engineRight = CarPhysicsEngine()
        for (i in 0 until 120) {
            engineRight.step(1f / 60f, ControlInputs(steer = 1f, throttle = 0.8f), DriveMode.TRACK, tuning)
        }
        assertTrue("Steering right (+1) should produce negative yaw (CW) and positive X", engineRight.yaw < -0.2f && engineRight.x > 1f)
    }

    @Test
    fun carBrakesAndEngagesReverse() {
        val engine = CarPhysicsEngine()
        val tuning = TuningParams()

        for (i in 0 until 60) {
            engine.step(1f / 60f, ControlInputs(throttle = 1f), DriveMode.TRACK, tuning)
        }
        assertTrue(engine.vLong > 5f)

        for (i in 0 until 240) {
            engine.step(1f / 60f, ControlInputs(brake = 1f), DriveMode.TRACK, tuning)
        }
        assertEquals("Gear should shift into Reverse (0)", 0, engine.gearIndex)
        assertTrue("Car should move backward (vLong < -2 m/s)", engine.vLong < -2f)
    }

    @Test
    fun handbrakeTriggersRearSlipAndSkidMarks() {
        val engine = CarPhysicsEngine()
        val tuning = TuningParams()

        for (i in 0 until 120) {
            engine.step(1f / 60f, ControlInputs(throttle = 1f), DriveMode.DRIFT, tuning)
        }
        for (i in 0 until 45) {
            engine.step(1f / 60f, ControlInputs(steer = 1f, throttle = 0.7f, handbrake = true), DriveMode.DRIFT, tuning)
        }

        assertTrue("Rear slip intensity should rise during handbrake drift", engine.rearSlipIntensity > 0.2f)
        assertTrue("Drift angle should be non-trivial", abs(engine.driftAngleDeg) > 5f)
        assertTrue("At least one skid mark should be active", engine.skidMarks.any { it.active })
    }

    @Test
    fun straightDriveHitsRampAndLaunchesAirborne() {
        val engine = CarPhysicsEngine()
        val tuning = TuningParams()
        var maxY = 0f
        var sawAirborne = false
        for (i in 0 until 320) {
            engine.step(1f / 60f, ControlInputs(throttle = 1f), DriveMode.TRACK, tuning)
            if (engine.y > maxY) maxY = engine.y
            if (engine.isAirborne) sawAirborne = true
        }
        assertTrue("Car should climb ramp above 1.2m (maxY=$maxY)", maxY > 1.2f)
        assertTrue("Car should launch airborne off the ramp", sawAirborne)
    }

    @Test
    fun driftSlideSustainsWithoutBackwardsSpinout() {
        val engine = CarPhysicsEngine()
        val tuning = TuningParams()

        // Accelerate up to ~25 m/s
        for (i in 0 until 120) {
            engine.step(1f / 60f, ControlInputs(throttle = 1f), DriveMode.DRIFT, tuning)
        }
        // Initiate right drift with handbrake + steering
        for (i in 0 until 35) {
            engine.step(1f / 60f, ControlInputs(steer = 1f, throttle = 0.8f, handbrake = true), DriveMode.DRIFT, tuning)
        }
        // Release handbrake and counter-steer into the slide with throttle
        for (i in 0 until 75) {
            engine.step(1f / 60f, ControlInputs(steer = -0.6f, throttle = 0.9f, handbrake = false), DriveMode.DRIFT, tuning)
        }

        assertTrue("Car should maintain forward momentum during drift (vLong=${engine.vLong})", engine.vLong > 10f)
        assertTrue("Drift angle should remain controllable (< 65 deg, actual=${engine.driftAngleDeg})", abs(engine.driftAngleDeg) < 65f)
    }

    @Test
    fun resetRestoresOriginAndZeroVelocity() {
        val engine = CarPhysicsEngine()
        val tuning = TuningParams()
        for (i in 0 until 60) {
            engine.step(1f / 60f, ControlInputs(steer = 0.5f, throttle = 1f), DriveMode.PRO, tuning)
        }
        engine.resetCar()
        assertEquals(0f, engine.x, 0.001f)
        assertEquals(0f, engine.y, 0.001f)
        assertEquals(0f, engine.z, 0.001f)
        assertEquals(0f, engine.vLong, 0.001f)
        assertEquals(0f, engine.yaw, 0.001f)
    }

    @Test
    fun trevorSpawnsBesideCarWalksRunsStopsAndReentersOnlyWhenNear() {
        val car = CarPhysicsEngine()
        val trevor = CharacterPhysicsEngine()
        trevor.spawnOutsideCar(car)

        assertTrue("Trevor should spawn near the car door", trevor.isNearCar(car))
        assertEquals(CharacterAnimState.IDLE, trevor.animState)

        // Walk forward along -Z
        for (i in 0 until 30) {
            trevor.step(1f / 60f, CharacterInputs(moveForward = 1f), car)
        }
        assertEquals(CharacterAnimState.WALK, trevor.animState)
        assertTrue("Trevor should walk forward (z < -0.5)", trevor.z < -0.5f)

        // Sprint forward -> RUN state & out of car range
        for (i in 0 until 90) {
            trevor.step(1f / 60f, CharacterInputs(moveForward = 1f, sprint = true), car)
        }
        assertEquals(CharacterAnimState.RUN, trevor.animState)
        assertTrue("Trevor should run faster than walk speed", trevor.speed > 4.5f)
        assertFalse("Trevor should no longer be near the car after sprinting away", trevor.isNearCar(car))

        // Release controls while unarmed -> must NOT play rifle STOP_WALK, settles cleanly into IDLE
        for (i in 0 until 45) {
            trevor.step(1f / 60f, CharacterInputs(), car)
            assertNotEquals(CharacterAnimState.STOP_WALK, trevor.animState)
        }
        for (i in 0 until 95) {
            trevor.step(1f / 60f, CharacterInputs(), car)
        }
        assertEquals(CharacterAnimState.IDLE, trevor.animState)
    }

    @Test
    fun trevorJoystickWalksRunsTurnsSmoothlyWithout180SnapAndStopWalks() {
        assertTrue(
            "TURN_180 state must be completely removed",
            CharacterAnimState.entries.none { it.name == "TURN_180" }
        )

        val car = CarPhysicsEngine()
        val trevor = CharacterPhysicsEngine()
        trevor.spawnOutsideCar(car)

        // Moderate upward joystick push -> WALK
        for (i in 0 until 30) {
            trevor.step(1f / 60f, CharacterInputs(joyX = 0f, joyY = -0.45f, cameraYaw = 0f), car)
        }
        assertEquals(CharacterAnimState.WALK, trevor.animState)
        assertTrue("Trevor should walk forward (-Z)", trevor.z < -0.3f)

        // Full upward joystick push -> RUN
        for (i in 0 until 45) {
            trevor.step(1f / 60f, CharacterInputs(joyX = 0f, joyY = -0.95f, cameraYaw = 0f), car)
        }
        assertEquals(CharacterAnimState.RUN, trevor.animState)

        // Push joystick backward (+Y on screen -> +Z in world) -> steers smoothly in locomotion without locking into any 180 snap
        trevor.step(1f / 60f, CharacterInputs(joyX = 0.08f, joyY = 0.90f, cameraYaw = 0f), car)
        assertTrue(
            "Joystick reversal should steer smoothly in locomotion",
            trevor.animState == CharacterAnimState.RUN || trevor.animState == CharacterAnimState.WALK
        )

        for (i in 0 until 60) {
            trevor.step(1f / 60f, CharacterInputs(joyX = 0.08f, joyY = 0.90f, cameraYaw = 0f), car)
        }
        assertTrue("Trevor should smoothly steer toward +Z (abs(yaw)=${abs(trevor.yaw)})", abs(trevor.yaw) > 2.5f)
        assertTrue(
            "Trevor stays in normal locomotion during directional steering",
            trevor.animState == CharacterAnimState.RUN || trevor.animState == CharacterAnimState.WALK
        )

        // Release joystick while unarmed -> settles directly to IDLE (never STOP_WALK)
        trevor.step(1f / 60f, CharacterInputs(), car)
        assertNotEquals(CharacterAnimState.STOP_WALK, trevor.animState)
        for (i in 0 until 100) {
            trevor.step(1f / 60f, CharacterInputs(), car)
        }
        assertEquals(CharacterAnimState.IDLE, trevor.animState)

        // Armed with Assault Rifle -> walking then stopping plays STOP_WALK -> RIFLE_IDLE
        for (i in 0 until 35) {
            trevor.step(1f / 60f, CharacterInputs(moveForward = 1f, equippedWeapon = WeaponType.ASSAULT_RIFLE), car)
        }
        assertEquals(CharacterAnimState.RIFLE_WALK_FWD, trevor.animState)
        for (i in 0 until 45) {
            trevor.step(1f / 60f, CharacterInputs(equippedWeapon = WeaponType.ASSAULT_RIFLE), car)
        }
        assertTrue(
            trevor.animState == CharacterAnimState.STOP_WALK || trevor.animState == CharacterAnimState.RIFLE_IDLE
        )
        for (i in 0 until 60) {
            trevor.step(1f / 60f, CharacterInputs(equippedWeapon = WeaponType.ASSAULT_RIFLE), car)
        }
        assertEquals(CharacterAnimState.RIFLE_IDLE, trevor.animState)
    }

    @Test
    fun allCarPresetsExistWithValidCar2OrF50bHeadersAndSummonWorks() {
        val assetRoots = listOf(File("app/src/main/assets"), File("src/main/assets"))
        val assetsDir = assetRoots.firstOrNull { it.exists() && it.isDirectory }
        assertNotNull("Could not locate app/src/main/assets directory", assetsDir)

        assertTrue("Expected 7 supercar presets", CarPreset.entries.size >= 7)

        for (preset in CarPreset.entries) {
            val modelFile = File(assetsDir!!, preset.assetPath)
            assertTrue("Missing car asset for ${preset.name}: ${modelFile.path}", modelFile.exists())
            DataInputStream(FileInputStream(modelFile)).use { rawIn ->
                val headerBytes = ByteArray(4)
                rawIn.readFully(headerBytes)
                val magic = String(headerBytes, Charsets.US_ASCII)
                assertTrue(
                    "Unexpected car magic '$magic' for ${preset.name}",
                    magic == "F50B" || magic == "CAR2" || magic == "CAR3"
                )
                if (magic == "CAR2" || magic == "CAR3") {
                    val rest = ByteArray(9 * 4)
                    rawIn.readFully(rest)
                    val bb = ByteBuffer.wrap(rest).order(ByteOrder.LITTLE_ENDIAN)
                    val frontHubX = bb.float
                    val frontHubY = bb.float
                    val frontHubZ = bb.float
                    val frontRadius = bb.float
                    val rearHubX = bb.float
                    val rearHubY = bb.float
                    val rearHubZ = bb.float
                    val rearRadius = bb.float
                    val numBatches = bb.int
                    assertTrue("${preset.name} numBatches invalid ($numBatches)", numBatches > 0)
                    assertTrue("${preset.name} frontRadius invalid ($frontRadius)", frontRadius in 0.20f..0.55f)
                    assertTrue("${preset.name} rearRadius invalid ($rearRadius)", rearRadius in 0.20f..0.55f)
                    assertTrue("${preset.name} frontHubY invalid ($frontHubY)", frontHubY in 0.15f..0.60f)
                    assertTrue("${preset.name} rearHubY invalid ($rearHubY)", rearHubY in 0.15f..0.60f)
                    assertTrue("${preset.name} frontHubX invalid ($frontHubX)", frontHubX in 0.45f..1.35f)
                    assertTrue("${preset.name} rearHubX invalid ($rearHubX)", rearHubX in 0.45f..1.35f)
                    assertTrue("${preset.name} wheelbase invalid ($frontHubZ vs $rearHubZ)", abs(rearHubZ - frontHubZ) > 1.5f)
                }
            }
        }

        val tuning = TuningParams()
        assertEquals(0f, tuning.wheelTrackOffset, 0.0001f)
        assertEquals(0f, tuning.wheelRideHeight, 0.0001f)
        assertEquals(1f, tuning.wheelScale, 0.0001f)
        assertEquals(0f, tuning.wheelLongOffset, 0.0001f)

        val engine = CarPhysicsEngine()
        engine.applyGeometry(1.32f, 1.34f, 0.84f, 0.34f)
        for (i in 0 until 60) {
            engine.step(1f / 60f, ControlInputs(throttle = 1f), DriveMode.TRACK, tuning)
        }
        assertTrue(engine.vLong > 5f)
        engine.summonCarTo(18f, -24f, 1.57f)
        assertEquals(18f, engine.x, 0.001f)
        assertEquals(-24f, engine.z, 0.001f)
        assertEquals(1.57f, engine.yaw, 0.001f)
        assertEquals(0f, engine.vLong, 0.001f)
        assertEquals(0f, engine.vLat, 0.001f)
    }

    @Test
    fun porsche930FacesForwardAndAllCarPresetsHaveCalibratedRearLights() {
        val assetRoots = listOf(File("app/src/main/assets"), File("src/main/assets"))
        val assetsDir = assetRoots.firstOrNull { it.exists() && it.isDirectory }
        assertNotNull("Could not locate app/src/main/assets directory", assetsDir)

        // 1. Porsche 930 must have front axle at -Z and rear axle at +Z (not inverted)
        val p930File = File(assetsDir!!, CarPreset.PORSCHE_930_TURBO.assetPath)
        assertTrue(p930File.exists())
        DataInputStream(FileInputStream(p930File)).use { rawIn ->
            val magic = ByteArray(4).also { rawIn.readFully(it) }.let { String(it, Charsets.US_ASCII) }
            assertEquals("CAR3", magic)
            val rest = ByteArray(9 * 4)
            rawIn.readFully(rest)
            val bb = ByteBuffer.wrap(rest).order(ByteOrder.LITTLE_ENDIAN)
            bb.float // frontHubX
            bb.float // frontHubY
            val frontHubZ = bb.float
            bb.float // frontRadius
            bb.float // rearHubX
            bb.float // rearHubY
            val rearHubZ = bb.float
            assertTrue("Porsche 930 frontHubZ must be negative (-Z forward), got $frontHubZ", frontHubZ < -0.9f)
            assertTrue("Porsche 930 rearHubZ must be positive (+Z rear), got $rearHubZ", rearHubZ > 0.9f)
        }

        // 2. All 5 newly added cars must emit calibrated +Z rear tail & brake light triangles
        val newPresets = listOf(
            CarPreset.BUGATTI_EB110,
            CarPreset.PORSCHE_930_TURBO,
            CarPreset.PORSCHE_CARRERA_4S,
            CarPreset.FERRARI_550_BARCHETTA,
            CarPreset.JIOTTO_CASPITA
        )
        for (preset in newPresets) {
            val tail = com.example.render.CarTaillightFactory.buildForPreset(preset)
            assertTrue("${preset.name} must build running tail lights", tail.runningLights.vertexCount >= 6)
            assertTrue("${preset.name} must build brake lights", tail.brakeLights.vertexCount >= 6)
            assertEquals(0, tail.runningLights.vertexCount % 3)
            assertEquals(0, tail.brakeLights.vertexCount % 3)

            // Verify every vertex sits at the rear (+Z > 1.5m) with rear-facing normal (+Z > 0.5)
            for (bufMesh in listOf(tail.runningLights, tail.brakeLights)) {
                bufMesh.buffer.position(0)
                for (v in 0 until bufMesh.vertexCount) {
                    bufMesh.buffer.get() // x
                    bufMesh.buffer.get() // y
                    val z = bufMesh.buffer.get()
                    bufMesh.buffer.get() // nx
                    bufMesh.buffer.get() // ny
                    val nz = bufMesh.buffer.get()
                    assertTrue("${preset.name} taillight vertex Z must be at rear ($z)", z > 1.5f)
                    assertTrue("${preset.name} taillight normal must face rear ($nz)", nz > 0.5f)
                }
            }
        }
    }

    @Test
    fun freeOrbitFollowsCarAtExactFixedAngleAndPivotDuringMotion() {
        val car = CarPhysicsEngine()
        val trevor = CharacterPhysicsEngine()
        val cam = CameraController()
        val tuning = TuningParams()

        // Enter FREE_ORBIT and drag horizontally to lock a side-rear angle
        cam.step(1f / 60f, CameraMode.FREE_ORBIT, PlayerMode.DRIVING, car, trevor, 260f, 35f, 1f, false)
        val lockedAzimuth = atan2(cam.camX - cam.lookX, cam.camZ - cam.lookZ)
        val lockedDist = sqrt(
            (cam.camX - cam.lookX) * (cam.camX - cam.lookX) +
                (cam.camY - cam.lookY) * (cam.camY - cam.lookY) +
                (cam.camZ - cam.lookZ) * (cam.camZ - cam.lookZ)
        )

        // Drive, turn hard, drift, and brake across 180 frames
        for (i in 0 until 180) {
            val steer = if (i < 90) -0.85f else 0.9f
            val hb = i in 80..115
            car.step(1f / 60f, ControlInputs(steer = steer, throttle = 1f, handbrake = hb), DriveMode.DRIFT, tuning)
            cam.step(1f / 60f, CameraMode.FREE_ORBIT, PlayerMode.DRIVING, car, trevor, 0f, 0f, 1f, false)

            assertEquals("LookAt X must stay locked onto car X", car.x, cam.lookX, 0.0005f)
            assertEquals("LookAt Z must stay locked onto car Z", car.z, cam.lookZ, 0.0005f)

            val azimuth = atan2(cam.camX - cam.lookX, cam.camZ - cam.lookZ)
            var azDiff = abs(azimuth - lockedAzimuth)
            if (azDiff > PI) azDiff = (2f * PI.toFloat()) - azDiff
            assertTrue("FREE_ORBIT azimuth must stay strictly fixed during car motion (diff=$azDiff)", azDiff < 0.0005f)

            val dist = sqrt(
                (cam.camX - cam.lookX) * (cam.camX - cam.lookX) +
                    (cam.camY - cam.lookY) * (cam.camY - cam.lookY) +
                    (cam.camZ - cam.lookZ) * (cam.camZ - cam.lookZ)
            )
            assertEquals("FREE_ORBIT radius must stay fixed without speed pumping", lockedDist, dist, 0.002f)
        }
    }

    @Test
    fun freeOrbitFollowsTrevorOnFootAtFixedAngle() {
        val car = CarPhysicsEngine()
        val trevor = CharacterPhysicsEngine()
        val cam = CameraController()
        trevor.spawnOutsideCar(car)
        cam.resetForOnFoot(trevor.yaw)

        cam.step(1f / 60f, CameraMode.FREE_ORBIT, PlayerMode.ON_FOOT, car, trevor, -180f, 20f, 1f, false)
        val lockedAzimuth = atan2(cam.camX - cam.lookX, cam.camZ - cam.lookZ)

        for (i in 0 until 60) {
            trevor.step(1f / 60f, CharacterInputs(moveForward = 1f, turn = -0.8f, sprint = true), car)
            cam.step(1f / 60f, CameraMode.FREE_ORBIT, PlayerMode.ON_FOOT, car, trevor, 0f, 0f, 1f, false)

            assertEquals(trevor.x, cam.lookX, 0.0005f)
            assertEquals(trevor.z, cam.lookZ, 0.0005f)
            val azimuth = atan2(cam.camX - cam.lookX, cam.camZ - cam.lookZ)
            var azDiff = abs(azimuth - lockedAzimuth)
            if (azDiff > PI) azDiff = (2f * PI.toFloat()) - azDiff
            assertTrue("FREE_ORBIT azimuth must stay fixed while Trevor turns & sprints", azDiff < 0.0005f)
        }
    }

    @Test
    fun onlyFreeOrbitCameraIsAvailableAndCompactHudIsDefault() {
        assertEquals(listOf(CameraMode.FREE_ORBIT), CameraMode.entries)
        val defaults = GraphicsSettings()
        assertTrue("Compact HUD must be enabled by default", defaults.compactHud)
        assertEquals("Control size must default to COMPACT", ControlSize.COMPACT, defaults.controlSize)
    }

    @Test
    fun roadGeneratorSnapsStraightLinesSmoothsCurvesAndDetectsIntersections() {
        // 1. Nearly straight stroke snaps to clean 2-point straight road
        val straightStroke = listOf(
            Vec2(-30f, 0f),
            Vec2(-15f, 0.8f),
            Vec2(0f, -0.6f),
            Vec2(15f, 0.5f),
            Vec2(30f, 0f)
        )
        val straightSmoothed = RoadNetworkGenerator.smoothAndSimplifyStroke(straightStroke)
        assertEquals("Nearly straight stroke should snap to 2 endpoints", 2, straightSmoothed.size)

        // 2. Curved stroke retains smooth multi-segment curve
        val curvedStroke = listOf(
            Vec2(-20f, -20f),
            Vec2(-10f, -18f),
            Vec2(0f, -10f),
            Vec2(8f, 4f),
            Vec2(20f, 18f)
        )
        val curvedSmoothed = RoadNetworkGenerator.smoothAndSimplifyStroke(curvedStroke)
        assertTrue("Curved stroke should preserve smooth polyline points", curvedSmoothed.size >= 4)

        // 3. Crossing roads generate a FOUR_WAY stoppage intersection
        val roadA = RoadPolyline(id = 1L, points = listOf(Vec2(-40f, 0f), Vec2(40f, 0f)))
        val roadB = RoadPolyline(id = 2L, points = listOf(Vec2(0f, -40f), Vec2(0f, 40f)))
        val crossIntersections = RoadNetworkGenerator.detectIntersections(listOf(roadA, roadB))
        assertEquals("Crossing two roads should create 1 intersection", 1, crossIntersections.size)
        assertEquals(IntersectionType.FOUR_WAY, crossIntersections[0].type)
        assertEquals(0f, crossIntersections[0].x, 0.5f)
        assertEquals(0f, crossIntersections[0].z, 0.5f)

        // 4. T-junction generates a THREE_WAY (two-side stoppage) intersection
        val branch = RoadPolyline(id = 3L, points = listOf(Vec2(0.5f, 0.8f), Vec2(0.5f, 35f)))
        val tIntersections = RoadNetworkGenerator.detectIntersections(listOf(roadA, branch))
        assertEquals("T-junction should create 1 intersection", 1, tIntersections.size)
        assertEquals(IntersectionType.THREE_WAY, tIntersections[0].type)
    }

    @Test
    fun customWorldIsolatesTestObstaclesAndCollidesWithCustomBuildings() {
        val car = CarPhysicsEngine()
        val tuning = TuningParams()
        val building = CustomBuilding(
            id = 10L,
            x = 0f,
            z = -14f,
            width = 14f,
            length = 10f,
            height = 12f,
            yawRad = 0f,
            colorIndex = 0
        )
        car.setWorldState(WorldMode.CUSTOM_WORLD, CustomWorldData(buildings = listOf(building)))

        assertTrue("Custom world should have no test ramps", car.activeRamps.isEmpty())
        assertTrue("Custom world should have no test props", car.activeProps.isEmpty())

        for (i in 0 until 150) {
            car.step(1f / 60f, ControlInputs(throttle = 1f), DriveMode.TRACK, tuning)
        }
        assertTrue("Car must be blocked in front of the custom building (z=${car.z})", car.z > -10f)
    }

    @Test
    fun customWorldCodecRoundTripsMapFileWithRoadsIntersectionsAndTestBuildings() {
        val sample = TestWorldTemplates.createTestDistrict(startId = 50L)
        assertTrue("Test district should include multiple test buildings", sample.buildings.size >= 5)
        assertTrue("Test district should auto-detect intersections", sample.intersections.isNotEmpty())
        assertTrue("TestBuildingPresets should provide curated test buildings", TestBuildingPresets.all.size >= 6)

        val encoded = CustomWorldCodec.encodeWorldFile("Downtown Loop", sample, savedAtMs = 1700000000000L)
        val decoded = CustomWorldCodec.decodeWorldFile(encoded).getOrThrow()

        assertEquals("Downtown Loop", decoded.mapName)
        assertEquals(sample.roads.size, decoded.world.roads.size)
        assertEquals(sample.buildings.size, decoded.world.buildings.size)
        assertEquals(sample.intersections.size, decoded.world.intersections.size)
        assertEquals(sample.buildings.first().label, decoded.world.buildings.first().label)
        assertEquals(sample.buildings.first().width, decoded.world.buildings.first().width, 0.01f)

        val badResult = CustomWorldCodec.decodeWorldFile("{\"invalid\": 123}")
        assertTrue("Invalid map file must fail cleanly", badResult.isFailure)
    }

    @Test
    fun builderScreenToGroundRaycastingAndStepRelativeWorkIn3d() {
        val cam = CameraController()
        cam.resetBuilderView(centerX = 10f, centerZ = -20f)
        cam.stepBuilder(0.016f, 0f, 0f, 1f, false)

        // Screen center should raycast directly onto builder pivot on the ground plane
        val centerHit = cam.screenToGroundXZ(screenX = 500f, screenY = 250f, viewW = 1000f, viewH = 500f)
        assertEquals(10f, centerHit.x, 1.5f)
        assertEquals(-20f, centerHit.z, 1.5f)

        // Tapping lower-right of screen should hit a distinct ground point away from center
        val lowerRightHit = cam.screenToGroundXZ(screenX = 820f, screenY = 410f, viewW = 1000f, viewH = 500f)
        val sep = sqrt((lowerRightHit.x - centerHit.x) * (lowerRightHit.x - centerHit.x) +
            (lowerRightHit.z - centerHit.z) * (lowerRightHit.z - centerHit.z))
        assertTrue("Off-center screen tap must project cleanly across the 3D ground (sep=$sep)", sep > 4f)

        // Step forward 10m relative to camera view
        val prevX = cam.builderPivotX
        val prevZ = cam.builderPivotZ
        cam.stepBuilderRelative(forwardMeters = 10f, rightMeters = 0f)
        val moved = sqrt((cam.builderPivotX - prevX) * (cam.builderPivotX - prevX) +
            (cam.builderPivotZ - prevZ) * (cam.builderPivotZ - prevZ))
        assertEquals("stepBuilderRelative must move pivot by exact step distance", 10f, moved, 0.05f)
    }

    @Test
    fun obliqueFourWayJunctionAndTwoArmCornerDetection() {
        // Oblique 4-way intersection preserves all 4 exact arm angles
        val diagA = RoadPolyline(id = 1L, points = listOf(Vec2(-35f, -20f), Vec2(35f, 20f)))
        val diagB = RoadPolyline(id = 2L, points = listOf(Vec2(-25f, 30f), Vec2(25f, -30f)))
        val obliqueIntersections = RoadNetworkGenerator.detectIntersections(listOf(diagA, diagB))
        assertEquals("Oblique crossing must produce 1 intersection", 1, obliqueIntersections.size)
        assertEquals(IntersectionType.FOUR_WAY, obliqueIntersections[0].type)
        assertEquals("4-way crossing must store 4 outward arm angles", 4, obliqueIntersections[0].armAnglesRad.size)

        // Connected 2-arm corner continuation creates a seamless corner join hub WITHOUT crosswalks
        val leg1 = RoadPolyline(id = 3L, points = listOf(Vec2(-30f, 0f), Vec2(0f, 0f)))
        val leg2 = RoadPolyline(id = 4L, points = listOf(Vec2(0f, 0f), Vec2(0f, -30f)))
        val cornerIntersections = RoadNetworkGenerator.detectIntersections(listOf(leg1, leg2))
        assertEquals("2-arm endpoint corner should create 1 seamless corner hub", 1, cornerIntersections.size)
        assertEquals(IntersectionType.TWO_WAY_BEND, cornerIntersections[0].type)
        assertFalse("2-arm corner hub must not emit crosswalks", cornerIntersections[0].hasCrosswalkArms)
    }

    @Test
    fun citiesSkylinesCurvesSnapsRoadsideBuildingsHitTestAndMeshTrimming() {
        val mainAve = RoadPolyline(
            id = 1L,
            points = listOf(Vec2(-60f, 0f), Vec2(60f, 0f)),
            width = RoadType.HIGHWAY.widthMeters,
            roadType = RoadType.HIGHWAY
        )
        val crossSt = RoadPolyline(
            id = 2L,
            points = listOf(Vec2(0f, -50f), Vec2(0f, 50f)),
            width = RoadType.NORMAL.widthMeters,
            roadType = RoadType.NORMAL
        )

        // 1. Snapping: NODE vs SEGMENT vs GRID
        val nodeSnap = RoadNetworkGenerator.findSnapTarget(Vec2(58.5f, 1.5f), listOf(mainAve), snapToRoads = true, snapToGrid = true)
        assertEquals(SnapKind.NODE, nodeSnap.kind)
        assertEquals(60f, nodeSnap.point.x, 0.01f)

        val segSnap = RoadNetworkGenerator.findSnapTarget(Vec2(18f, 2.5f), listOf(mainAve), snapToRoads = true, snapToGrid = true)
        assertEquals(SnapKind.SEGMENT, segSnap.kind)
        assertEquals(0f, segSnap.point.z, 0.01f)

        val gridSnap = RoadNetworkGenerator.findSnapTarget(Vec2(12.2f, 37.8f), listOf(mainAve), snapToRoads = true, snapToGrid = true)
        assertEquals(SnapKind.GRID, gridSnap.kind)
        assertEquals(10f, gridSnap.point.x, 0.01f)
        assertEquals(40f, gridSnap.point.z, 0.01f)

        // 2. 45/90 angle snap
        val snapped90 = RoadNetworkGenerator.applyAngleSnap(Vec2(0f, 0f), Vec2(2.1f, -30f), refAngleRad = 0f)
        assertEquals(0f, snapped90.x, 0.05f)

        // 3. Quadratic Bezier Curve generator
        val bezier = RoadNetworkGenerator.generateBezierCurveRoad(
            start = Vec2(0f, 0f),
            control = Vec2(0f, -35f),
            end = Vec2(35f, -35f)
        )
        assertTrue("Bezier curve should generate smooth arc points", bezier.size >= 8)
        assertEquals(0f, bezier.first().x, 0.01f)
        assertEquals(35f, bezier.last().x, 0.01f)

        // 4. Roadside building alignment snaps parallel behind road curb
        val roadside = RoadNetworkGenerator.computeRoadSideSnap(
            worldPt = Vec2(22f, -12f),
            buildingWidth = 14f,
            buildingLength = 10f,
            roads = listOf(mainAve)
        )
        assertTrue("Building should snap roadside", roadside.snappedToRoad)
        val expectedOffset = RoadType.HIGHWAY.widthMeters * 0.5f + 1.35f + 5f
        assertEquals(expectedOffset, abs(roadside.z), 0.1f)

        // 5. Road hit test + RoadType serialization round-trip
        val hit = RoadNetworkGenerator.hitTestRoad(Vec2(25f, 3f), listOf(mainAve, crossSt))
        assertEquals(1L, hit?.id)
        val intersections = RoadNetworkGenerator.detectIntersections(listOf(mainAve, crossSt))
        assertEquals(1, intersections.size)

        val world = CustomWorldData(roads = listOf(mainAve, crossSt), intersections = intersections)
        val encoded = CustomWorldCodec.encodeWorldFile("CitiesTest", world)
        val decoded = CustomWorldCodec.decodeWorldFile(encoded).getOrThrow()
        assertEquals(RoadType.HIGHWAY, decoded.world.roads[0].roadType)
        assertEquals(RoadType.NORMAL, decoded.world.roads[1].roadType)

        // 6. Mesh builder trims crossing roads cleanly & separates VBO batches by RoadType
        val meshes = WorldMeshBuilder.buildWorldMeshes(world)
        assertTrue("Highway mesh should have vertices", (meshes.roadVertsByType[RoadType.HIGHWAY]?.size ?: 0) > 0)
        assertTrue("Normal road mesh should have vertices", (meshes.roadVertsByType[RoadType.NORMAL]?.size ?: 0) > 0)
        assertTrue("Junction plaza mesh should have vertices", meshes.junctionPlazaVerts.isNotEmpty())
        assertTrue("Junction crosswalk arms mesh should have vertices", meshes.junctionArmVerts.isNotEmpty())

        // 7. Car rides smoothly on flush 0.025m road deck when driving over custom road
        val car = CarPhysicsEngine()
        car.setWorldState(WorldMode.CUSTOM_WORLD, world)
        car.resetCar(spawnX = 20f, spawnZ = 0f, spawnYaw = 0f)
        assertEquals(WorldMeshBuilder.ROAD_DECK_Y, car.groundHeightUnderCar, 0.005f)
        assertEquals(WorldMeshBuilder.ROAD_DECK_Y, car.y, 0.005f)
    }

    @Test
    fun trevorAssetClipsMatchCharacterAnimStatesAndWeaponsWorkCleanly() {
        // 1. Verify all CharacterAnimState.clipName entries exist inside trevor.bin
        val trevorFile = listOf(
            File("src/main/assets/trevor/trevor.bin"),
            File("app/src/main/assets/trevor/trevor.bin")
        ).firstOrNull { it.exists() }
        if (trevorFile != null) {
            fun readIntLE(d: DataInputStream): Int {
                val b0 = d.readUnsignedByte(); val b1 = d.readUnsignedByte()
                val b2 = d.readUnsignedByte(); val b3 = d.readUnsignedByte()
                return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
            }
            fun readShortLE(d: DataInputStream): Int = d.readUnsignedByte() or (d.readUnsignedByte() shl 8)
            val clipNames = HashSet<String>()
            DataInputStream(FileInputStream(trevorFile)).use { dis ->
                val magic = ByteArray(4); dis.readFully(magic)
                assertEquals("TRV1", String(magic))
                val numBones = readIntLE(dis)
                dis.skipBytes(numBones * (4 + 64))
                val numBatches = readIntLE(dis)
                repeat(numBatches) {
                    val tl = readShortLE(dis); dis.skipBytes(tl)
                    val nv = readIntLE(dis); val ni = readIntLE(dis)
                    dis.skipBytes(nv * 64 + ni * 2)
                }
                val numClips = readIntLE(dis)
                repeat(numClips) {
                    val nl = readShortLE(dis)
                    val nb = ByteArray(nl); dis.readFully(nb)
                    clipNames.add(String(nb, Charsets.UTF_8))
                    readIntLE(dis) // duration bits
                    val nf = readIntLE(dis)
                    dis.skipBytes(nf * numBones * 7 * 4)
                }
            }
            for (state in CharacterAnimState.entries) {
                assertTrue(
                    "trevor.bin must contain clip '${state.clipName}' for state $state",
                    clipNames.contains(state.clipName)
                )
            }
        }

        // 2. Equip Assault Rifle -> RIFLE_IDLE, 8-way aim strafing, and bullet firing + reload
        val car = CarPhysicsEngine()
        val trevor = CharacterPhysicsEngine()
        trevor.spawnOutsideCar(car)
        // Organic exit gesture triggers automatically without extra buttons
        assertEquals(CharacterAnimState.GESTURE_ACKNOWLEDGE, trevor.upperBodyAnimState)

        // Idle long enough after exit gesture finishes (1.35s + 4.5s) triggers organic weight-shift gesture
        for (i in 0 until 365) {
            trevor.step(1f / 60f, CharacterInputs(), car)
        }
        assertEquals(CharacterAnimState.GESTURE_WEIGHT_SHIFT, trevor.upperBodyAnimState)

        // Equip Carbine Rifle & fire while strafing left
        trevor.step(1f / 60f, CharacterInputs(equippedWeapon = WeaponType.ASSAULT_RIFLE), car)
        assertEquals(CharacterAnimState.RIFLE_IDLE, trevor.animState)
        assertEquals(30, trevor.currentMagAmmo(WeaponType.ASSAULT_RIFLE))

        for (i in 0 until 25) {
            trevor.step(
                1f / 60f,
                CharacterInputs(
                    joyX = -0.55f,
                    joyY = 0f,
                    cameraYaw = 0f,
                    equippedWeapon = WeaponType.ASSAULT_RIFLE,
                    fireHeld = true
                ),
                car
            )
        }
        assertEquals(CharacterAnimState.RIFLE_WALK_LEFT, trevor.animState)
        assertEquals(CharacterAnimState.RIFLE_FIRE, trevor.upperBodyAnimState)
        assertTrue("Rifle should consume ammo when firing", trevor.currentMagAmmo(WeaponType.ASSAULT_RIFLE) < 30)
        assertTrue("Firing should spawn active bullet tracers", trevor.bulletTracers.any { it.active })

        // Manual reload restores full 30-rd mag
        trevor.step(1f / 60f, CharacterInputs(equippedWeapon = WeaponType.ASSAULT_RIFLE, reloadTrigger = true), car)
        assertTrue(trevor.isReloading)
        assertEquals(CharacterAnimState.RIFLE_RELOAD, trevor.upperBodyAnimState)
        for (i in 0 until 150) {
            trevor.step(1f / 60f, CharacterInputs(equippedWeapon = WeaponType.ASSAULT_RIFLE), car)
        }
        assertFalse(trevor.isReloading)
        assertEquals(30, trevor.currentMagAmmo(WeaponType.ASSAULT_RIFLE))

        // 3. Frag Grenade throw -> airborne -> detonation shockwave
        trevor.step(1f / 60f, CharacterInputs(equippedWeapon = WeaponType.GRENADE), car)
        trevor.step(1f / 60f, CharacterInputs(equippedWeapon = WeaponType.GRENADE, fireHeld = true), car)
        assertEquals(CharacterAnimState.TOSS_GRENADE, trevor.upperBodyAnimState)
        var sawGrenadeInFlight = false
        var sawExplosionFlash = false
        for (i in 0 until 120) {
            trevor.step(1f / 60f, CharacterInputs(equippedWeapon = WeaponType.GRENADE), car)
            if (trevor.activeGrenades.any { it.active }) sawGrenadeInFlight = true
            if (trevor.blastFlashes.any { it.active }) sawExplosionFlash = true
        }
        assertTrue("Grenade should launch along ballistic arc", sawGrenadeInFlight)
        assertTrue("Grenade should detonate with blast flash", sawExplosionFlash)
    }

    @Test
    fun enhancedGraphicsDefaultsAndPresetsApplyCoordinatedSettings() {
        val defaults = GraphicsSettings()
        assertEquals("Dusk should be the default atmosphere", AtmospherePreset.DUSK, defaults.atmosphere)
        assertFalse("Enhanced graphics must be non-default OFF initially", defaults.enhancedGraphicsEnabled)
        assertEquals(EnhancedGraphicsPreset.STANDARD, defaults.enhancedPreset)
        assertEquals(1.0f, defaults.contrast, 0.001f)
        assertEquals(1.0f, defaults.saturation, 0.001f)
        assertEquals(1.0f, defaults.exposure, 0.001f)
        assertFalse(defaults.bloomEnabled)
        assertFalse(defaults.motionBlurEnabled)
        assertFalse(defaults.roadReflectionsEnabled)
        assertFalse(defaults.realisticLightingEnabled)
        assertFalse(defaults.volumetricAtmosphereEnabled)
        assertFalse(defaults.surfaceDetailEnabled)
        assertEquals(0.0f, defaults.sunShaftsStrength, 0.001f)

        val gta6 = defaults.withEnhancedPreset(EnhancedGraphicsPreset.GTA_VI_REALISM)
        assertTrue(gta6.enhancedGraphicsEnabled)
        assertEquals(EnhancedGraphicsPreset.GTA_VI_REALISM, gta6.enhancedPreset)
        assertTrue("GTA_VI_REALISM should enable PBR clearcoat & IBL", gta6.realisticLightingEnabled)
        assertTrue("GTA_VI_REALISM should enable volumetric aerial atmosphere", gta6.volumetricAtmosphereEnabled)
        assertTrue("GTA_VI_REALISM should enable asphalt surface detail & AO", gta6.surfaceDetailEnabled)
        assertTrue(gta6.roadReflectionsEnabled)
        assertTrue(gta6.bloomEnabled)
        assertTrue(gta6.motionBlurEnabled)
        assertTrue("GTA_VI_REALISM should enable sun shafts", gta6.sunShaftsStrength > 0.5f)
        assertTrue("GTA_VI_REALISM should enable optical sharpening", gta6.sharpness > 0.4f)

        val wet = defaults.withEnhancedPreset(EnhancedGraphicsPreset.WET_ASPHALT)
        assertTrue(wet.enhancedGraphicsEnabled)
        assertEquals(EnhancedGraphicsPreset.WET_ASPHALT, wet.enhancedPreset)
        assertTrue("WET_ASPHALT should boost contrast", wet.contrast > 1.15f)
        assertTrue("WET_ASPHALT should enable road reflections", wet.roadReflectionsEnabled)
        assertTrue("WET_ASPHALT should set high reflection strength", wet.roadReflectionStrength > 0.85f)
        assertTrue(wet.bloomEnabled)
        assertTrue(wet.motionBlurEnabled)

        val reset = gta6.withEnhancedPreset(EnhancedGraphicsPreset.STANDARD)
        assertFalse(reset.enhancedGraphicsEnabled)
        assertFalse(reset.bloomEnabled)
        assertFalse(reset.motionBlurEnabled)
        assertFalse(reset.realisticLightingEnabled)
        assertFalse(reset.volumetricAtmosphereEnabled)
        assertFalse(reset.surfaceDetailEnabled)
        assertEquals(1.0f, reset.contrast, 0.001f)
        assertFalse(reset.roadReflectionsEnabled)
        assertEquals(0.0f, reset.vignetteIntensity, 0.001f)
        assertEquals(0.0f, reset.sunShaftsStrength, 0.001f)
    }

    @Test
    fun `unarmed character never plays rifle STOP_WALK or HIT_REACTION animations`() {
        val car = CarPhysicsEngine()
        val charEngine = CharacterPhysicsEngine()
        charEngine.spawnOutsideCar(car)

        // Walk forward unarmed for 1 second
        for (i in 0 until 60) {
            charEngine.step(
                1f / 60f,
                CharacterInputs(moveForward = 1f, equippedWeapon = WeaponType.UNARMED),
                car
            )
        }
        assertEquals(CharacterAnimState.WALK, charEngine.animState)

        // Stop walking unarmed -> must never trigger STOP_WALK (which holds a rifle)
        for (i in 0 until 40) {
            charEngine.step(
                1f / 60f,
                CharacterInputs(moveForward = 0f, equippedWeapon = WeaponType.UNARMED),
                car
            )
            assertNotEquals(
                "Unarmed stopping must never play rifle STOP_WALK clip",
                CharacterAnimState.STOP_WALK,
                charEngine.animState
            )
        }
        assertEquals(CharacterAnimState.IDLE, charEngine.animState)

        // Unarmed fire/attack must not trigger rifle HIT_REACTION pose
        charEngine.step(
            1f / 60f,
            CharacterInputs(equippedWeapon = WeaponType.UNARMED, fireHeld = true),
            car
        )
        assertNotEquals(
            "Unarmed attack must never play rifle HIT_REACTION clip",
            CharacterAnimState.HIT_REACTION,
            charEngine.upperBodyAnimState
        )
    }

    @Test
    fun customRoadTransitionStaysSmoothWithoutVerticalBounce() {
        val road = RoadPolyline(
            id = 1L,
            points = listOf(Vec2(0f, -20f), Vec2(0f, -140f)),
            width = RoadType.HIGHWAY.widthMeters,
            roadType = RoadType.HIGHWAY
        )
        val world = CustomWorldData(roads = listOf(road))
        val car = CarPhysicsEngine()
        car.setWorldState(WorldMode.CUSTOM_WORLD, world)
        car.resetCar(spawnX = 0f, spawnZ = 0f, spawnYaw = 0f)

        val flatCar = CarPhysicsEngine()
        flatCar.setWorldState(WorldMode.CUSTOM_WORLD, CustomWorldData())
        flatCar.resetCar(spawnX = 0f, spawnZ = 0f, spawnYaw = 0f)

        val tuning = TuningParams()
        val gas = ControlInputs(throttle = 1f)
        var maxAbsVy = 0f
        var maxPitchDelta = 0f
        var enteredRoad = false

        for (i in 0 until 210) {
            car.step(1f / 60f, gas, DriveMode.TRACK, tuning)
            flatCar.step(1f / 60f, gas, DriveMode.TRACK, tuning)
            if (car.z in -130f..-22f) {
                enteredRoad = true
                assertFalse("Car must not go airborne when entering custom road", car.isAirborne)
                assertEquals(WorldMeshBuilder.ROAD_DECK_Y, car.groundHeightUnderCar, 0.005f)
            }
            if (abs(car.vy) > maxAbsVy) maxAbsVy = abs(car.vy)
            val pitchDelta = abs(car.pitchRad - flatCar.pitchRad)
            if (pitchDelta > maxPitchDelta) maxPitchDelta = pitchDelta
        }

        assertTrue("Car should drive well past road entry", enteredRoad && car.z < -45f)
        assertTrue("Vertical velocity must remain jitter-free on road entry (maxAbsVy=$maxAbsVy)", maxAbsVy < 0.05f)
        assertTrue("Road entry must add zero pitch bump vs flat ground (maxPitchDelta=$maxPitchDelta)", maxPitchDelta < 0.002f)
    }

    @Test
    fun allFiveRoadTypesAndLegacySerializationAndMudNoCurbMesh() {
        assertEquals(5, RoadType.entries.size)
        val mud = RoadPolyline(id = 1L, points = listOf(Vec2(-40f, 0f), Vec2(40f, 0f)), width = RoadType.MUD.widthMeters, roadType = RoadType.MUD)
        val normal = RoadPolyline(id = 2L, points = listOf(Vec2(0f, -35f), Vec2(0f, 35f)), width = RoadType.NORMAL.widthMeters, roadType = RoadType.NORMAL)
        val pitch = RoadPolyline(id = 3L, points = listOf(Vec2(-40f, 25f), Vec2(40f, 25f)), width = RoadType.PITCH.widthMeters, roadType = RoadType.PITCH)
        val hwy = RoadPolyline(id = 4L, points = listOf(Vec2(-40f, -25f), Vec2(40f, -25f)), width = RoadType.HIGHWAY.widthMeters, roadType = RoadType.HIGHWAY)
        val nat = RoadPolyline(id = 5L, points = listOf(Vec2(30f, -45f), Vec2(30f, 45f)), width = RoadType.NATIONAL_WAY.widthMeters, roadType = RoadType.NATIONAL_WAY)

        val mudOnlyWorld = CustomWorldData(
            roads = listOf(
                mud,
                RoadPolyline(id = 6L, points = listOf(Vec2(0f, -30f), Vec2(0f, 30f)), width = RoadType.MUD.widthMeters, roadType = RoadType.MUD)
            ),
            intersections = RoadNetworkGenerator.detectIntersections(
                listOf(
                    mud,
                    RoadPolyline(id = 6L, points = listOf(Vec2(0f, -30f), Vec2(0f, 30f)), width = RoadType.MUD.widthMeters, roadType = RoadType.MUD)
                )
            )
        )
        assertEquals(1, mudOnlyWorld.intersections.size)
        assertTrue("Mud-only intersection must be unpaved", mudOnlyWorld.intersections[0].isUnpaved)
        assertFalse("Mud intersection must have no crosswalks", mudOnlyWorld.intersections[0].hasCrosswalkArms)

        val mudMeshes = WorldMeshBuilder.buildWorldMeshes(mudOnlyWorld)
        assertTrue("Mud hub must emit mudJunctionPlazaVerts", mudMeshes.mudJunctionPlazaVerts.isNotEmpty())
        assertTrue("Mud-only hub must emit no paved junctionPlazaVerts", mudMeshes.junctionPlazaVerts.isEmpty())
        assertTrue("Mud road segment should have deck-only triangles (no raised curbs)", (mudMeshes.roadVertsByType[RoadType.MUD]?.size ?: 0) > 0)

        // Verify all 5 RoadTypes round-trip + legacy migration
        val allTypesWorld = CustomWorldData(roads = listOf(mud, normal, pitch, hwy, nat))
        val encoded = CustomWorldCodec.encodeWorldFile("All5", allTypesWorld)
        val decoded = CustomWorldCodec.decodeWorldFile(encoded).getOrThrow().world
        assertEquals(listOf(RoadType.MUD, RoadType.NORMAL, RoadType.PITCH, RoadType.HIGHWAY, RoadType.NATIONAL_WAY), decoded.roads.map { it.roadType })

        val legacyJson = encoded
            .replace("\"MUD\"", "\"ALLEY\"")
            .replace("\"NORMAL\"", "\"TWO_LANE\"")
            .replace("\"HIGHWAY\"", "\"FOUR_LANE\"")
        val migrated = CustomWorldCodec.decodeWorldFile(legacyJson).getOrThrow().world
        assertEquals(RoadType.MUD, migrated.roads[0].roadType)
        assertEquals(RoadType.NORMAL, migrated.roads[1].roadType)
        assertEquals(RoadType.HIGHWAY, migrated.roads[3].roadType)
    }

    @Test
    fun magneticSectionAnchorAndTwoArmCornerMixedWidthTrimming() {
        val nat = RoadPolyline(
            id = 10L,
            points = listOf(Vec2(-50f, 0f), Vec2(50f, 0f)),
            width = RoadType.NATIONAL_WAY.widthMeters,
            roadType = RoadType.NATIONAL_WAY
        )
        val branch = RoadPolyline(
            id = 11L,
            points = listOf(Vec2(0f, 0f), Vec2(0f, -45f)),
            width = RoadType.NORMAL.widthMeters,
            roadType = RoadType.NORMAL
        )

        // Magnetic anchor snaps cleanly to endpoint node or interior centerline section
        val endAnchor = RoadNetworkGenerator.findMagneticSectionAnchor(Vec2(48f, 3f), listOf(nat))
        assertNotNull(endAnchor)
        assertEquals(SnapKind.NODE, endAnchor!!.kind)
        assertEquals(50f, endAnchor.point.x, 0.01f)
        assertEquals(10L, endAnchor.roadId)

        val midAnchor = RoadNetworkGenerator.findMagneticSectionAnchor(Vec2(-12f, 4f), listOf(nat))
        assertNotNull(midAnchor)
        assertEquals(SnapKind.SEGMENT, midAnchor!!.kind)
        assertEquals(-12f, midAnchor.point.x, 0.01f)
        assertEquals(0f, midAnchor.point.z, 0.01f)

        // T-junction between wide National Way (17.5m) & Normal Road (8.5m) produces directional armTrimDistances
        val inters = RoadNetworkGenerator.detectIntersections(listOf(nat, branch))
        assertEquals(1, inters.size)
        val t = inters[0]
        assertEquals(IntersectionType.THREE_WAY, t.type)
        assertEquals(t.armAnglesRad.size, t.armTrimDistances.size)
        val minTrim = t.armTrimDistances.minOrNull() ?: 0f
        val maxTrim = t.armTrimDistances.maxOrNull() ?: 0f
        assertTrue("Wide crossroad must push perpendicular arm trim further out than main road ($maxTrim vs $minTrim)", maxTrim > minTrim)

        val meshes = WorldMeshBuilder.buildWorldMeshes(CustomWorldData(roads = listOf(nat, branch), intersections = inters))
        assertTrue("Mixed-width T junction must emit smooth paved hub polygon", meshes.junctionPlazaVerts.isNotEmpty())
    }

    @Test
    fun allBuildingShapesProduceValidNormalizedMeshesAndDriveUnderPiers() {
        val meshes = WorldMeshBuilder.buildBuildingShapeMeshes()
        assertEquals(BuildingShape.entries.size, meshes.size)
        assertEquals(14, BuildingShape.entries.size)

        val presetNames = TestBuildingPresets.all.map { it.name }.toSet()
        assertTrue(presetNames.contains("Twin Towers"))
        assertTrue(presetNames.contains("Modern Garage"))
        assertTrue(presetNames.contains("Modern House"))
        assertTrue(presetNames.contains("Modern Flat"))
        assertTrue(presetNames.contains("Gravity Spire"))
        assertTrue(presetNames.contains("Helix Tower"))
        assertFalse("Old Garage preset must be removed", presetNames.contains("Garage"))
        assertFalse("Old Warehouse preset must be removed", presetNames.contains("Warehouse"))

        for (shape in BuildingShape.entries) {
            val verts = meshes[shape]
            assertNotNull("Missing mesh for $shape", verts)
            assertTrue("$shape mesh must have >= 12 triangles", verts!!.size >= 36 * 8)
            assertEquals("$shape floats must divide cleanly by 8 (stride)", 0, verts.size % 8)
            val vertCount = verts.size / 8
            assertEquals("$shape vertex count must divide cleanly by 3 (triangles)", 0, vertCount % 3)

            for (v in 0 until vertCount) {
                val x = verts[v * 8]
                val y = verts[v * 8 + 1]
                val z = verts[v * 8 + 2]
                assertTrue("$shape x out of [-1.01,1.01]: $x", x in -1.01f..1.01f)
                assertTrue("$shape y out of [-0.01,1.01]: $y", y in -0.01f..1.01f)
                assertTrue("$shape z out of [-1.01,1.01]: $z", z in -1.01f..1.01f)
            }
        }

        // Drive-under structures must place 2 side pier barriers & let car drive cleanly straight through center
        for (driveUnderShape in listOf(BuildingShape.HIGHWAY_GANTRY, BuildingShape.FUEL_CANOPY, BuildingShape.HOLO_PORTAL)) {
            val gate = CustomBuilding(
                id = 500L + driveUnderShape.ordinal,
                x = 0f,
                z = -20f,
                width = 18f,
                length = 4.5f,
                height = 9.0f,
                yawRad = 0f,
                label = driveUnderShape.label,
                shape = driveUnderShape
            )
            val barriers = gate.toBarriers()
            assertEquals("$driveUnderShape must emit 2 left/right pier barriers", 2, barriers.size)
            assertTrue("$driveUnderShape left pier should sit near -X edge", barriers[0].x < -6f)
            assertTrue("$driveUnderShape right pier should sit near +X edge", barriers[1].x > 6f)
        }

        val gantry = CustomBuilding(
            id = 500L,
            x = 0f,
            z = -20f,
            width = 18f,
            length = 3.6f,
            height = 8.4f,
            yawRad = 0f,
            label = "Smart Gantry",
            shape = BuildingShape.HIGHWAY_GANTRY
        )
        val car = CarPhysicsEngine()
        car.setWorldState(WorldMode.CUSTOM_WORLD, CustomWorldData(buildings = listOf(gantry)))
        car.resetCar(spawnX = 0f, spawnZ = 0f, spawnYaw = 0f)
        val tuning = TuningParams()
        for (i in 0 until 140) {
            car.step(1f / 60f, ControlInputs(throttle = 1f), DriveMode.TRACK, tuning)
        }
        assertTrue("Car must drive straight underneath Smart Gantry without stopping (z=${car.z})", car.z < -30f)
    }

    @Test
    fun weatherDisasterReducesCorneringGripAndSpawnsWaterSprayMist() {
        val tuning = TuningParams()
        val dryCar = CarPhysicsEngine()
        dryCar.setWeatherState(WeatherDisaster.CLEAR)
        dryCar.resetCar(spawnX = 0f, spawnZ = 0f, spawnYaw = 0f)

        val stormCar = CarPhysicsEngine()
        stormCar.setWeatherState(WeatherDisaster.THUNDERSTORM)
        stormCar.resetCar(spawnX = 0f, spawnZ = 0f, spawnYaw = 0f)

        val launch = ControlInputs(throttle = 1f)
        for (i in 0 until 150) {
            dryCar.step(1f / 60f, launch, DriveMode.TRACK, tuning)
            stormCar.step(1f / 60f, launch, DriveMode.TRACK, tuning)
        }

        // Storm car should emit water spray mist at high speed even during straight acceleration
        val stormSprayCount = stormCar.smokeParticles.count { it.active && it.isWaterSpray }
        val drySprayCount = dryCar.smokeParticles.count { it.active && it.isWaterSpray }
        assertTrue("Thunderstorm at speed must spawn water spray particles (got $stormSprayCount)", stormSprayCount > 0)
        assertEquals("Clear dry weather must emit zero water spray", 0, drySprayCount)

        // Corner at speed: thunderstorm's reduced wet grip + hydroplaning lowers peak cornering G significantly vs dry asphalt
        var maxDryLatG = 0f
        var maxStormLatG = 0f
        val corner = ControlInputs(throttle = 0.85f, steer = 1f)
        for (i in 0 until 90) {
            dryCar.step(1f / 60f, corner, DriveMode.TRACK, tuning)
            stormCar.step(1f / 60f, corner, DriveMode.TRACK, tuning)
            maxDryLatG = kotlin.math.max(maxDryLatG, abs(dryCar.gLat))
            maxStormLatG = kotlin.math.max(maxStormLatG, abs(stormCar.gLat))
        }
        assertTrue(
            "Wet/storm road must reduce peak lateral cornering grip G vs dry tarmac (stormG=$maxStormLatG vs dryG=$maxDryLatG)",
            maxStormLatG < maxDryLatG * 0.85f
        )
    }

    @Test
    fun sunriseIsBrightAndDefaultSettingsUseThermalBalancedPreset() {
        val sunrise = AtmospherePreset.SUNRISE
        assertTrue("Sunrise should be bright golden morning (sunIntensity=${sunrise.sunIntensity})", sunrise.sunIntensity >= 1.65f)
        assertTrue("Sunrise default elevation should cast clear sunlight (deg=${sunrise.defaultElevationDeg})", sunrise.defaultElevationDeg >= 16f)

        val defaults = GraphicsSettings()
        assertEquals(WeatherDisaster.CLEAR, defaults.weather)
        assertEquals(ResolutionScale.BALANCED, defaults.resolutionScale)
        assertEquals(AtmospherePreset.DUSK, defaults.atmosphere)
        assertEquals(EnhancedGraphicsPreset.STANDARD, defaults.enhancedPreset)
        assertFalse(defaults.enhancedGraphicsEnabled)
        assertTrue(defaults.compactHud)
    }

    @Test
    fun customRoadAabbPruningReturnsExactRoadHeightInsideAndZeroOutside() {
        val curvedRoad = RoadPolyline(
            id = 77L,
            points = listOf(Vec2(100f, -40f), Vec2(108f, -80f), Vec2(120f, -120f)),
            width = RoadType.HIGHWAY.widthMeters,
            roadType = RoadType.HIGHWAY
        )
        val car = CarPhysicsEngine()
        car.setWorldState(WorldMode.CUSTOM_WORLD, CustomWorldData(roads = listOf(curvedRoad)))

        // Spawn far outside the road's AABB -> ground height is exact 0f
        car.resetCar(spawnX = 0f, spawnZ = 0f, spawnYaw = 0f)
        assertEquals(0f, car.groundHeightUnderCar, 0.0001f)

        // Spawn right on top of the road spline inside its AABB -> ground height equals ROAD_DECK_Y
        car.resetCar(spawnX = 108f, spawnZ = -80f, spawnYaw = 0f)
        assertEquals(WorldMeshBuilder.ROAD_DECK_Y, car.groundHeightUnderCar, 0.002f)
    }

    @Test
    fun soundPackEngineVxvsBanksAndSfxAndCollisionTriggersWork() {
        val assetRoots = listOf(
            File("app/src/main/assets"),
            File("src/main/assets")
        ).firstOrNull { it.exists() } ?: error("Could not locate assets folder")

        // Every CarPreset must resolve to a valid VXVS engine soundbank with OggS segments and ON/OFF bands
        for (preset in CarPreset.entries) {
            val file = File(assetRoots, preset.engineAudioAsset)
            assertTrue("Missing engine audio asset for ${preset.name}: ${file.path}", file.exists())
            val bank = VxvsSoundBank.parse(file.readBytes())
            assertNotNull("Failed to parse VXVS soundbank for ${preset.name}", bank)
            assertTrue("${preset.name} must have onLoadBands", bank!!.onLoadBands.isNotEmpty())
            assertTrue("${preset.name} must have offLoadBands", bank.offLoadBands.isNotEmpty())
            for ((segId, seg) in bank.segments) {
                assertTrue("Segment $segId missing OggS magic in ${preset.engineAudioAsset}",
                    seg.oggBytes.size > 32 &&
                        seg.oggBytes[0] == 'O'.code.toByte() &&
                        seg.oggBytes[1] == 'g'.code.toByte() &&
                        seg.oggBytes[2] == 'g'.code.toByte() &&
                        seg.oggBytes[3] == 'S'.code.toByte()
                )
            }
            // Verify continuous RPM band coverage across RPM sweep
            for (rpm in 900..8500 step 400) {
                val scaled = (rpm * preset.audioRpmScale).coerceIn(bank.minRpm, bank.maxRpm)
                val maxOnW = bank.onLoadBands.maxOf { b -> b.weightAt(scaled) }
                val inBounds = maxOnW > 0f || scaled <= bank.onLoadBands.first().fadeInFullRpm || scaled >= bank.onLoadBands.last().fadeOutStartRpm
                assertTrue("Gap in on-load crossfade at RPM=$scaled for ${preset.name}", inBounds)
            }
        }

        // Verify extracted & converted SFX Ogg Vorbis files exist and carry OggS magic
        val expectedSfx = listOf(
            "sounds/sfx/sfx_tire_burnout.ogg",
            "sounds/sfx/sfx_tire_brake_concrete_01.ogg",
            "sounds/sfx/sfx_tire_roll_asphalt.ogg",
            "sounds/sfx/sfx_turbo_hiss.ogg",
            "sounds/sfx/sfx_cop_siren_loop.ogg",
            "sounds/sfx/sfx_big_impact_1.ogg",
            "sounds/sfx/sfx_med_impact_1.ogg",
            "sounds/sfx/sfx_light_impact_1.ogg",
            "sounds/sfx/sfx_car_land_2.ogg",
            "sounds/sfx/sfx_hit_barrel_1.ogg",
            "sounds/sfx/sfx_race_start_single.ogg"
        )
        for (rel in expectedSfx) {
            val f = File(assetRoots, rel)
            assertTrue("Missing SFX asset $rel", f.exists())
            val hdr = f.readBytes()
            assertTrue("$rel invalid OggS header", hdr.size > 32 && hdr[0] == 'O'.code.toByte() && hdr[1] == 'g'.code.toByte())
        }

        // Verify barrier collision emits & clears pendingCollisionImpact
        val wall = CustomBuilding(id = 99L, x = 0f, z = -12f, width = 8f, length = 3f, height = 4f, label = "Wall")
        val car = CarPhysicsEngine()
        car.setWorldState(WorldMode.CUSTOM_WORLD, CustomWorldData(buildings = listOf(wall)))
        car.resetCar(spawnX = 0f, spawnZ = 0f, spawnYaw = 0f)
        val tuning = TuningParams()
        var sawImpact = 0f
        for (i in 0 until 90) {
            car.step(1f / 60f, ControlInputs(throttle = 1f), DriveMode.TRACK, tuning)
            val imp = car.consumePendingCollisionImpact()
            if (imp > sawImpact) sawImpact = imp
        }
        assertTrue("Wall impact must trigger collision sound event (sawImpact=$sawImpact)", sawImpact > 0.15f)
        assertEquals("Consuming impact must reset pending collision to 0", 0f, car.consumePendingCollisionImpact(), 0.0001f)
    }

    @Test
    fun terrainSculptingPresetsNormalsRaycastAndJsonRoundTrip() {
        var terrain = TerrainField.FLAT
        assertTrue(terrain.isFlat)
        assertEquals(0f, terrain.sampleHeight(0f, 0f), 0.0001f)

        // Raise a mountain peak at (30, -40)
        repeat(4) {
            terrain = terrain.applyBrush(30f, -40f, TerrainBrushMode.RAISE, radius = 36f, strength = 6f)
        }
        val peakY = terrain.sampleHeight(30f, -40f)
        assertTrue("Raised peak must be > 15m (was $peakY)", peakY > 15f)

        // Lower a valley at (-50, 50)
        repeat(3) {
            terrain = terrain.applyBrush(-50f, 50f, TerrainBrushMode.LOWER, radius = 32f, strength = 4f)
        }
        val valleyY = terrain.sampleHeight(-50f, 50f)
        assertTrue("Lowered valley must be < -6m (was $valleyY)", valleyY < -6f)

        // Flatten and smooth preserve valid bounds
        val flattened = terrain.applyBrush(30f, -40f, TerrainBrushMode.FLATTEN, radius = 24f, strength = 5f, flattenTargetY = 8f)
        assertTrue("Flatten should reduce peak toward target 8m", flattened.sampleHeight(30f, -40f) < peakY)
        val smoothed = terrain.applyBrush(30f, -40f, TerrainBrushMode.SMOOTH, radius = 30f, strength = 5f)
        assertTrue(smoothed.sampleHeight(30f, -40f).isFinite())

        // Normal on slope should tilt away from pure (0,1,0)
        val (nx, ny, nz) = terrain.sampleNormal(45f, -40f)
        assertTrue("Slope normal X should point downhill (+X) near east flank: nx=$nx", nx > 0.05f)
        assertTrue("Unit normal length check", abs(nx * nx + ny * ny + nz * nz - 1f) < 0.01f)

        // 3D raycast from above toward the raised peak hits near (30, -40)
        val rayHit = terrain.rayIntersectXZ(30f, 90f, -40f, 0f, -1f, 0f)
        assertEquals(30f, rayHit.x, 1.5f)
        assertEquals(-40f, rayHit.z, 1.5f)

        // Presets produce rich relief and taper to 0 near boundary
        val mountains = TerrainField.FLAT.applyMountainPreset()
        assertTrue("Mountain preset maxHeight > 25m", mountains.maxHeight > 25f)
        assertEquals(0f, mountains.sampleHeight(359.5f, 0f), 0.1f)
        val hills = TerrainField.FLAT.applyRollingHillsPreset()
        assertTrue("Hills preset maxHeight > 8m", hills.maxHeight > 8f)

        // Sparse JSON round-trip preserves terrain + bridge properties
        val bridge = RoadPolyline(
            id = 301L,
            points = listOf(Vec2(-60f, 0f), Vec2(60f, 0f)),
            width = RoadType.HIGHWAY.widthMeters,
            roadType = RoadType.HIGHWAY,
            isBridge = true,
            bridgeHeight = 6.5f
        )
        val world = CustomWorldData(roads = listOf(bridge), terrain = terrain)
        val json = CustomWorldCodec.encodeWorldFile("MountainPass", world)
        val decoded = CustomWorldCodec.decodeWorldFile(json).getOrThrow().world
        assertEquals(1, decoded.roads.size)
        assertTrue("Bridge flag must round-trip in JSON", decoded.roads[0].isBridge)
        assertEquals(6.5f, decoded.roads[0].bridgeHeight, 0.05f)
        assertEquals(peakY, decoded.terrain.sampleHeight(30f, -40f), 0.15f)
        assertEquals(valleyY, decoded.terrain.sampleHeight(-50f, 50f), 0.15f)
    }

    @Test
    fun carClimbsSlopedMountainAndDescendsNegativeElevationValley() {
        var terrain = TerrainField.FLAT
        // Smooth uphill slope ahead (-Z direction from z = -10 to z = -110)
        repeat(4) {
            terrain = terrain.applyBrush(0f, -68f, TerrainBrushMode.RAISE, radius = 64f, strength = 3.5f)
        }
        val hillPeak = terrain.sampleHeight(0f, -68f)
        assertTrue("Hill peak should exceed 10m (was $hillPeak)", hillPeak > 10f)

        val car = CarPhysicsEngine()
        car.setWorldState(WorldMode.CUSTOM_WORLD, CustomWorldData(terrain = terrain))
        car.resetCar(spawnX = 0f, spawnZ = 0f, spawnYaw = 0f)
        val tuning = TuningParams()

        var maxY = 0f
        var maxPitchAbs = 0f
        for (i in 0 until 240) {
            car.step(1f / 60f, ControlInputs(throttle = 1f), DriveMode.TRACK, tuning)
            if (car.y > maxY) maxY = car.y
            if (abs(car.pitchRad) > maxPitchAbs) maxPitchAbs = abs(car.pitchRad)
        }
        assertTrue("Car must climb hill above 5m altitude (maxY=$maxY)", maxY > 5.0f)
        assertTrue("Car suspension must pitch on slope (maxPitch=$maxPitchAbs)", maxPitchAbs > 0.03f)

        // Now test negative-elevation valley: floor must NOT clamp at 0m
        var valley = TerrainField.FLAT
        repeat(3) {
            valley = valley.applyBrush(0f, 0f, TerrainBrushMode.LOWER, radius = 50f, strength = 4f)
        }
        val valleyFloor = valley.sampleHeight(0f, 0f)
        assertTrue("Valley center must be below -4m (was $valleyFloor)", valleyFloor < -4f)

        car.setWorldState(WorldMode.CUSTOM_WORLD, CustomWorldData(terrain = valley))
        car.resetCar(spawnX = 0f, spawnZ = 0f, spawnYaw = 0f)
        for (i in 0 until 30) {
            car.step(1f / 60f, ControlInputs(throttle = 0f), DriveMode.TRACK, tuning)
        }
        assertTrue(
            "Car in valley must settle at negative elevation near $valleyFloor (was ground=${car.groundHeightUnderCar}, y=${car.y})",
            car.groundHeightUnderCar < -4f && car.y < -3.5f
        )
    }

    @Test
    fun overbridgePassesCleanlyOverGroundRoadForBothLevels() {
        val groundRoad = RoadPolyline(
            id = 401L,
            points = listOf(Vec2(0f, -65f), Vec2(0f, 65f)),
            width = RoadType.NORMAL.widthMeters,
            roadType = RoadType.NORMAL,
            isBridge = false
        )
        val overbridge = RoadPolyline(
            id = 402L,
            points = listOf(Vec2(-70f, 0f), Vec2(70f, 0f)),
            width = RoadType.HIGHWAY.widthMeters,
            roadType = RoadType.HIGHWAY,
            isBridge = true,
            bridgeHeight = 6.5f
        )
        val roads = listOf(groundRoad, overbridge)
        val intersections = RoadNetworkGenerator.detectIntersections(roads)
        assertEquals("Ground road & overbridge must NOT merge into a flat intersection", 0, intersections.size)

        val world = CustomWorldData(roads = roads, intersections = intersections)
        val tuning = TuningParams()

        // Car 1: Drives underneath bridge along ground road (-Z from z = +35 to z = -35)
        val underCar = CarPhysicsEngine()
        underCar.setWorldState(WorldMode.CUSTOM_WORLD, world)
        underCar.resetCar(spawnX = 0f, spawnZ = 35f, spawnYaw = 0f)
        var maxUnderY = 0f
        for (i in 0 until 190) {
            underCar.step(1f / 60f, ControlInputs(throttle = 1f), DriveMode.TRACK, tuning)
            if (underCar.y > maxUnderY) maxUnderY = underCar.y
        }
        assertTrue("Ground car must pass underneath bridge (z=${underCar.z})", underCar.z < -15f)
        assertTrue("Ground car must NOT snap up onto 6.5m bridge deck (maxY=$maxUnderY)", maxUnderY < 1.2f)

        // Car 2: Drives onto the overbridge ramp from -X toward +X across the ground road at x=0
        val bridgeCar = CarPhysicsEngine()
        bridgeCar.setWorldState(WorldMode.CUSTOM_WORLD, world)
        bridgeCar.resetCar(spawnX = -64f, spawnZ = 0f, spawnYaw = -PI.toFloat() * 0.5f)
        var maxBridgeY = 0f
        for (i in 0 until 210) {
            bridgeCar.step(1f / 60f, ControlInputs(throttle = 1f), DriveMode.TRACK, tuning)
            if (bridgeCar.y > maxBridgeY) maxBridgeY = bridgeCar.y
        }
        assertTrue("Bridge car must cross over center span toward +X (x=${bridgeCar.x})", bridgeCar.x > 10f)
        assertTrue("Bridge car must climb onto elevated ~6.5m bridge deck (maxY=$maxBridgeY)", maxBridgeY > 5.0f)
    }

    @Test
    fun nightAtmosphereIsMoodyAndLegacyShapesMapCleanly() {
        val night = AtmospherePreset.NIGHT
        assertTrue("Night sunIntensity should be dim (was ${night.sunIntensity})", night.sunIntensity <= 0.20f)
        assertTrue("Night ambient sky must be dark", night.ambientSkyR <= 0.1f && night.ambientSkyG <= 0.1f && night.ambientSkyB <= 0.1f)
        assertTrue("Night ground tint must be dark", night.groundTintR <= 0.08f && night.groundTintG <= 0.08f && night.groundTintB <= 0.08f)

        assertEquals(BuildingShape.MODERN_GARAGE, CustomWorldCodec.parseBuildingShape("BOX"))
        assertEquals(BuildingShape.WTC_TWIN_TOWERS, CustomWorldCodec.parseBuildingShape("TWIN_TOWER"))
        assertEquals(BuildingShape.HOLO_PORTAL, CustomWorldCodec.parseBuildingShape("TOLL_ARCH"))
        assertEquals(BuildingShape.GRAVITY_SPIRE, CustomWorldCodec.parseBuildingShape("CONTROL_TOWER"))
        assertEquals(BuildingShape.MODERN_FLAT, CustomWorldCodec.parseBuildingShape("UNKNOWN_SHAPE"))
    }
}
