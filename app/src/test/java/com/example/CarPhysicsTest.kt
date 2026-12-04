package com.example

import com.example.physics.AtmospherePreset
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
import com.example.physics.CustomGlbPlacement
import com.example.physics.CustomWorldCodec
import com.example.physics.CustomWorldData
import com.example.physics.DriveMode
import com.example.physics.EnhancedGraphicsPreset
import com.example.physics.GlbModelParser
import com.example.physics.GraphicsSettings
import com.example.physics.IntersectionType
import com.example.physics.ParsedGlbBatch
import com.example.physics.ParsedGlbModel
import com.example.physics.PlayerMode
import org.junit.Assert.assertNotEquals
import com.example.physics.RoadNetworkGenerator
import com.example.physics.RoadPolyline
import com.example.physics.RoadType
import com.example.physics.SnapKind
import com.example.physics.TestBuildingPresets
import com.example.physics.TestWorldTemplates
import com.example.physics.TuningParams
import com.example.physics.Vec2
import com.example.physics.WeaponType
import com.example.physics.WorldMode
import com.example.render.WorldMeshBuilder
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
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

        // Connected 2-arm corner continuation must NOT create a 3-way/4-way stop junction
        val leg1 = RoadPolyline(id = 3L, points = listOf(Vec2(-30f, 0f), Vec2(0f, 0f)))
        val leg2 = RoadPolyline(id = 4L, points = listOf(Vec2(0f, 0f), Vec2(0f, -30f)))
        val cornerIntersections = RoadNetworkGenerator.detectIntersections(listOf(leg1, leg2))
        assertTrue("2-arm endpoint continuation should not create a stop junction", cornerIntersections.isEmpty())
    }

    @Test
    fun citiesSkylinesCurvesSnapsRoadsideBuildingsHitTestAndMeshTrimming() {
        val mainAve = RoadPolyline(
            id = 1L,
            points = listOf(Vec2(-60f, 0f), Vec2(60f, 0f)),
            width = RoadType.FOUR_LANE.widthMeters,
            roadType = RoadType.FOUR_LANE
        )
        val crossSt = RoadPolyline(
            id = 2L,
            points = listOf(Vec2(0f, -50f), Vec2(0f, 50f)),
            width = RoadType.TWO_LANE.widthMeters,
            roadType = RoadType.TWO_LANE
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
        val expectedOffset = RoadType.FOUR_LANE.widthMeters * 0.5f + 1.35f + 5f
        assertEquals(expectedOffset, abs(roadside.z), 0.1f)

        // 5. Road hit test + RoadType serialization round-trip
        val hit = RoadNetworkGenerator.hitTestRoad(Vec2(25f, 3f), listOf(mainAve, crossSt))
        assertEquals(1L, hit?.id)
        val intersections = RoadNetworkGenerator.detectIntersections(listOf(mainAve, crossSt))
        assertEquals(1, intersections.size)

        val world = CustomWorldData(roads = listOf(mainAve, crossSt), intersections = intersections)
        val encoded = CustomWorldCodec.encodeWorldFile("CitiesTest", world)
        val decoded = CustomWorldCodec.decodeWorldFile(encoded).getOrThrow()
        assertEquals(RoadType.FOUR_LANE, decoded.world.roads[0].roadType)
        assertEquals(RoadType.TWO_LANE, decoded.world.roads[1].roadType)

        // 6. Mesh builder trims crossing roads cleanly & separates VBO batches by RoadType
        val meshes = WorldMeshBuilder.buildWorldMeshes(world)
        assertTrue("4-lane mesh should have vertices", (meshes.roadVertsByType[RoadType.FOUR_LANE]?.size ?: 0) > 0)
        assertTrue("2-lane mesh should have vertices", (meshes.roadVertsByType[RoadType.TWO_LANE]?.size ?: 0) > 0)
        assertTrue("Junction plaza mesh should have vertices", meshes.junctionPlazaVerts.isNotEmpty())
        assertTrue("Junction crosswalk arms mesh should have vertices", meshes.junctionArmVerts.isNotEmpty())

        // 7. Car rides on 0.14m raised road deck when driving over custom road
        val car = CarPhysicsEngine()
        car.setWorldState(WorldMode.CUSTOM_WORLD, world)
        car.resetCar(spawnX = 20f, spawnZ = 0f, spawnYaw = 0f)
        assertEquals(0.14f, car.groundHeightUnderCar, 0.005f)
        assertEquals(0.14f, car.y, 0.005f)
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
    fun glbParserHandlesStandaloneGlbAndZipWithExternalPngTexturesAndCollision() {
        val fakePng = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        )

        // Build BIN chunk: 3 positions (4x3 float), 3 uvs (3x2 float), 3 indices (3 ushort = 6 bytes + 2 pad)
        val binBuf = ByteBuffer.allocate(36 + 24 + 8 + fakePng.size).order(ByteOrder.LITTLE_ENDIAN)
        // Triangle spanning X:[2,6], Y:[5,9], Z:[0,0] with node translation [0, 0, 10]
        val pos = floatArrayOf(2f, 5f, 0f, 6f, 5f, 0f, 4f, 9f, 0f)
        pos.forEach { binBuf.putFloat(it) }
        val uvs = floatArrayOf(0f, 0f, 1f, 0f, 0.5f, 1f)
        uvs.forEach { binBuf.putFloat(it) }
        val idx = shortArrayOf(0, 1, 2)
        idx.forEach { binBuf.putShort(it) }
        binBuf.putShort(0) // align 4 bytes
        val pngOffset = binBuf.position()
        binBuf.put(fakePng)
        val binBytes = binBuf.array()

        // 1. Standalone GLB with embedded image bufferView
        val embeddedJson = """
            {
              "asset": {"version": "2.0"},
              "scene": 0,
              "scenes": [{"nodes": [0]}],
              "nodes": [{"mesh": 0, "translation": [0.0, 0.0, 10.0]}],
              "buffers": [{"byteLength": ${binBytes.size}}],
              "bufferViews": [
                {"buffer": 0, "byteOffset": 0, "byteLength": 36},
                {"buffer": 0, "byteOffset": 36, "byteLength": 24},
                {"buffer": 0, "byteOffset": 60, "byteLength": 6},
                {"buffer": 0, "byteOffset": $pngOffset, "byteLength": ${fakePng.size}}
              ],
              "accessors": [
                {"bufferView": 0, "componentType": 5126, "count": 3, "type": "VEC3"},
                {"bufferView": 1, "componentType": 5126, "count": 3, "type": "VEC2"},
                {"bufferView": 2, "componentType": 5123, "count": 3, "type": "SCALAR"}
              ],
              "images": [{"bufferView": 3, "mimeType": "image/png"}],
              "textures": [{"source": 0}],
              "materials": [{
                "name": "Facade",
                "pbrMetallicRoughness": {
                  "baseColorFactor": [1.0, 0.9, 0.8, 1.0],
                  "baseColorTexture": {"index": 0}
                }
              }],
              "meshes": [{
                "primitives": [{"attributes": {"POSITION": 0, "TEXCOORD_0": 1}, "indices": 2, "material": 0}]
              }]
            }
        """.trimIndent()

        val standaloneGlb = buildGlbBytes(embeddedJson, binBytes)
        val parsedGlb = GlbModelParser.parsePackage(standaloneGlb, "tower_test.glb").getOrThrow()
        assertEquals("tower_test", parsedGlb.name)
        assertEquals(1, parsedGlb.totalTriangles)
        assertEquals(1, parsedGlb.textures.size)
        assertEquals(4.0f, parsedGlb.baseWidth, 0.05f)
        assertEquals(4.0f, parsedGlb.baseHeight, 0.05f)
        assertEquals(0, parsedGlb.batches[0].textureIndex)

        // Verify vertices grounded to minY == 0
        var minY = Float.POSITIVE_INFINITY
        for (v in 0 until parsedGlb.batches[0].vertexCount) {
            val y = parsedGlb.batches[0].vertices[v * 8 + 1]
            if (y < minY) minY = y
        }
        assertEquals("GLB base must be grounded at y=0", 0f, minY, 0.001f)

        // 2. ZIP archive containing GLB + external PNG in nested folder
        val externalJson = embeddedJson.replace(
            "\"images\": [{\"bufferView\": 3, \"mimeType\": \"image/png\"}]",
            "\"images\": [{\"uri\": \"textures/albedo_wall.png\"}]"
        )
        val glbForZip = buildGlbBytes(externalJson, binBytes)
        val zipOut = ByteArrayOutputStream()
        ZipOutputStream(zipOut).use { zos ->
            zos.putNextEntry(ZipEntry("custom_asset/building.glb"))
            zos.write(glbForZip)
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("custom_asset/textures/albedo_wall.png"))
            zos.write(fakePng)
            zos.closeEntry()
        }
        val parsedZip = GlbModelParser.parsePackage(zipOut.toByteArray(), "arch_pack.zip").getOrThrow()
        assertEquals("building", parsedZip.name)
        assertEquals(1, parsedZip.textures.size)
        assertEquals(fakePng.toList(), parsedZip.textures[0].bytes.toList())
        assertEquals(0, parsedZip.batches[0].textureIndex)

        // 3. CustomWorldCodec round-trip & vehicle collision with CustomGlbPlacement
        val placement = CustomGlbPlacement(
            id = 55L,
            modelId = "glb_123_tower",
            label = parsedZip.name,
            x = 0f,
            z = -12f,
            scale = 2.0f,
            yawRad = 0f,
            baseWidth = parsedZip.baseWidth,
            baseLength = 4.0f,
            baseHeight = parsedZip.baseHeight
        )
        val worldData = CustomWorldData(customModels = listOf(placement))
        val encoded = CustomWorldCodec.encodeWorldFile("GLB City", worldData)
        val decoded = CustomWorldCodec.decodeWorldFile(encoded).getOrThrow()
        assertEquals(1, decoded.world.customModels.size)
        assertEquals("glb_123_tower", decoded.world.customModels[0].modelId)
        assertEquals(2.0f, decoded.world.customModels[0].scale, 0.001f)
        assertNotNull(RoadNetworkGenerator.hitTestGlbPlacement(Vec2(0f, -12f), decoded.world.customModels))

        val car = CarPhysicsEngine()
        car.setWorldState(WorldMode.CUSTOM_WORLD, decoded.world)
        for (i in 0 until 150) {
            car.step(1f / 60f, ControlInputs(throttle = 1f), DriveMode.TRACK, TuningParams())
        }
        assertTrue("Car must collide with placed GLB model (z=${car.z})", car.z > -9.5f)
    }

    @Test
    fun fullMapGlbFilePreservesMeterScaleChunksAndAllowsFreeDriving() {
        val fakePng = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        )

        // Build a large-scale (250m x 250m) >65,000-vertex mesh to verify:
        // 1) FileChannel disk parsing & texture spill to extractDir
        // 2) 1:1 real-world meter scale preservation (no miniaturization)
        // 3) Remapped indexed chunking for >65k vertex primitives
        val vertCount = 66000
        val posBytes = vertCount * 12
        val uvBytes = vertCount * 8
        val indexCount = 6 // 2 big ground triangles covering [-125, 125] x [-125, 125]
        val idxBytes = indexCount * 4 // UNSIGNED_INT (5125)
        val totalBin = posBytes + uvBytes + idxBytes + fakePng.size
        val binBuf = ByteBuffer.allocate(totalBin).order(ByteOrder.LITTLE_ENDIAN)

        for (i in 0 until vertCount) {
            val x = when (i) {
                0, 2 -> -125f
                1, 3 -> 125f
                else -> (i % 100).toFloat()
            }
            val z = when (i) {
                0, 1 -> -125f
                2, 3 -> 125f
                else -> -10f
            }
            binBuf.putFloat(x)
            binBuf.putFloat(0f)
            binBuf.putFloat(z)
        }
        for (i in 0 until vertCount) {
            binBuf.putFloat(0f)
            binBuf.putFloat(0f)
        }
        val idxOffset = posBytes + uvBytes
        binBuf.putInt(0); binBuf.putInt(1); binBuf.putInt(2)
        binBuf.putInt(1); binBuf.putInt(3); binBuf.putInt(2)
        val pngOffset = idxOffset + idxBytes
        binBuf.put(fakePng)
        val binBytes = binBuf.array()

        val json = """
            {
              "asset": {"version": "2.0"},
              "scene": 0,
              "scenes": [{"nodes": [0]}],
              "nodes": [{"mesh": 0}],
              "buffers": [{"byteLength": ${binBytes.size}}],
              "bufferViews": [
                {"buffer": 0, "byteOffset": 0, "byteLength": $posBytes},
                {"buffer": 0, "byteOffset": $posBytes, "byteLength": $uvBytes},
                {"buffer": 0, "byteOffset": $idxOffset, "byteLength": $idxBytes},
                {"buffer": 0, "byteOffset": $pngOffset, "byteLength": ${fakePng.size}}
              ],
              "accessors": [
                {"bufferView": 0, "componentType": 5126, "count": $vertCount, "type": "VEC3"},
                {"bufferView": 1, "componentType": 5126, "count": $vertCount, "type": "VEC2"},
                {"bufferView": 2, "componentType": 5125, "count": $indexCount, "type": "SCALAR"}
              ],
              "images": [{"bufferView": 3, "mimeType": "image/png"}],
              "textures": [{"source": 0}],
              "materials": [{
                "name": "CityGround",
                "pbrMetallicRoughness": {
                  "baseColorFactor": [1.0, 1.0, 1.0, 1.0],
                  "baseColorTexture": {"index": 0}
                }
              }],
              "meshes": [{
                "primitives": [{"attributes": {"POSITION": 0, "TEXCOORD_0": 1}, "indices": 2, "material": 0}]
              }]
            }
        """.trimIndent()

        val tmpRoot = java.nio.file.Files.createTempDirectory("full_map_glb_test").toFile()
        try {
            val glbFile = File(tmpRoot, "city_map.glb")
            glbFile.writeBytes(buildGlbBytes(json, binBytes))
            val extractDir = File(tmpRoot, "extract_glb")

            val parsed = GlbModelParser.parsePackageFile(glbFile, extractDir, "city_map.glb").getOrThrow()
            assertEquals(1.0f, parsed.autoScaleApplied, 0.001f)
            assertEquals(250f, parsed.baseWidth, 0.5f)
            assertEquals(250f, parsed.baseLength, 0.5f)
            assertTrue("Expected at least 1 batch", parsed.batches.isNotEmpty())
            assertTrue("Expected remapped indexed batch", parsed.batches.first().indices != null)
            assertEquals(1, parsed.textures.size)
            assertNotNull("Embedded texture should spill to extractDir", parsed.textures[0].file)
            assertTrue(parsed.textures[0].file!!.exists())

            // Also verify disk-backed ZIP extraction
            val zipFile = File(tmpRoot, "city_map.zip")
            java.util.zip.ZipOutputStream(zipFile.outputStream()).use { zos ->
                zos.putNextEntry(java.util.zip.ZipEntry("world/city_map.glb"))
                zos.write(glbFile.readBytes())
                zos.closeEntry()
            }
            val zipExtractDir = File(tmpRoot, "extract_zip")
            val parsedFromZip = GlbModelParser.parsePackageFile(zipFile, zipExtractDir, "city_map.zip").getOrThrow()
            assertEquals(250f, parsedFromZip.baseWidth, 0.5f)

            // Driveable full-map placement (solidCollision = false) must encode col=false and emit 0 barriers
            val mapPlacement = CustomGlbPlacement(
                id = 99L,
                modelId = "glb_full_city",
                label = parsed.name,
                x = 0f,
                z = 0f,
                scale = 1.0f,
                yawRad = 0f,
                baseWidth = parsed.baseWidth,
                baseLength = parsed.baseLength,
                baseHeight = parsed.baseHeight,
                solidCollision = false
            )
            val worldData = CustomWorldData(customModels = listOf(mapPlacement))
            assertTrue("Driveable map placement must emit no blocking barriers", worldData.toBarriers().isEmpty())

            val encoded = CustomWorldCodec.encodeWorldFile("Full City", worldData)
            val decoded = CustomWorldCodec.decodeWorldFile(encoded).getOrThrow()
            assertFalse(decoded.world.customModels[0].solidCollision)

            val car = CarPhysicsEngine()
            car.setWorldState(WorldMode.CUSTOM_WORLD, decoded.world)
            for (i in 0 until 180) {
                car.step(1f / 60f, ControlInputs(throttle = 1f), DriveMode.TRACK, TuningParams())
            }
            assertTrue("Car must drive freely across full-map GLB (z=${car.z})", car.z < -20f)
        } finally {
            tmpRoot.deleteRecursively()
        }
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
    fun `glb ground offset, custom spawn, large scale, and elevated GLB surface driving`() {
        // 1. CustomWorldCodec round-trip with custom spawn, offsetY, huge building, and 50x GLB scale
        val bigWorld = CustomWorldData(
            buildings = listOf(
                CustomBuilding(id = 1L, x = 1800f, z = -2200f, width = 140f, length = 140f, height = 220f)
            ),
            customModels = listOf(
                CustomGlbPlacement(
                    id = 42L,
                    modelId = "mega_city",
                    label = "Mega City",
                    x = 120f,
                    z = -240f,
                    scale = 50f,
                    yawRad = 0.5f,
                    baseWidth = 40f,
                    baseLength = 40f,
                    baseHeight = 12f,
                    solidCollision = false,
                    offsetY = -14.5f,
                    suggestedOffsetY = -14.5f
                )
            ),
            carSpawnX = 420f,
            carSpawnZ = -680f,
            carSpawnYaw = 1.25f
        )
        val encoded = CustomWorldCodec.encodeWorldFile("Mega Map", bigWorld)
        val decoded = CustomWorldCodec.decodeWorldFile(encoded).getOrThrow().world
        assertEquals(420f, decoded.carSpawnX, 0.01f)
        assertEquals(-680f, decoded.carSpawnZ, 0.01f)
        assertEquals(1.25f, decoded.carSpawnYaw, 0.001f)
        assertEquals(140f, decoded.buildings[0].width, 0.01f)
        assertEquals(220f, decoded.buildings[0].height, 0.01f)
        assertEquals(50f, decoded.customModels[0].scale, 0.01f)
        assertEquals(-14.5f, decoded.customModels[0].offsetY, 0.01f)
        assertEquals(-14.5f, decoded.customModels[0].suggestedOffsetY, 0.01f)

        // 2. Driveable GLB surface collider at elevated deck (+4.0m) + custom spawn placement
        val deckVerts = floatArrayOf(
            -50f, 0f, -50f, 0f, 1f, 0f, 0f, 0f,
             50f, 0f, -50f, 0f, 1f, 0f, 1f, 0f,
             50f, 0f,  50f, 0f, 1f, 0f, 1f, 1f,
            -50f, 0f,  50f, 0f, 1f, 0f, 0f, 1f
        )
        val deckIndices = shortArrayOf(0, 2, 1, 0, 3, 2)
        val parsedDeck = ParsedGlbModel(
            name = "Elevated Deck",
            baseWidth = 100f,
            baseLength = 100f,
            baseHeight = 1f,
            autoScaleApplied = 1f,
            totalVertices = 4,
            totalTriangles = 2,
            textures = emptyList(),
            batches = listOf(ParsedGlbBatch(name = "deck", vertices = deckVerts, indices = deckIndices, isDoubleSided = true)),
            suggestedOffsetY = 0f
        )
        val elevatedPlacement = CustomGlbPlacement(
            id = 77L,
            modelId = "deck_model",
            label = "Elevated Deck",
            x = 0f,
            z = 0f,
            scale = 1f,
            yawRad = 0f,
            baseWidth = 100f,
            baseLength = 100f,
            baseHeight = 1f,
            solidCollision = false,
            offsetY = 4.0f
        )
        val car = CarPhysicsEngine()
        car.registerGlbCollider("deck_model", parsedDeck)
        val deckWorld = CustomWorldData(
            customModels = listOf(elevatedPlacement),
            carSpawnX = 12f,
            carSpawnZ = 18f,
            carSpawnYaw = 0f
        )
        car.setWorldState(WorldMode.CUSTOM_WORLD, deckWorld)
        car.resetCar(deckWorld.carSpawnX, deckWorld.carSpawnZ, deckWorld.carSpawnYaw)
        assertEquals(12f, car.x, 0.01f)
        assertEquals(18f, car.z, 0.01f)
        assertTrue("Car must spawn on top of 4m GLB deck (y=${car.y})", car.y >= 3.9f)

        for (i in 0 until 90) {
            car.step(1f / 60f, ControlInputs(throttle = 0.8f), DriveMode.TRACK, TuningParams())
        }
        assertTrue("Car must remain on 4m GLB deck while driving (y=${car.y})", car.y >= 3.9f)
        assertTrue("Car must move forward across GLB deck (z=${car.z})", car.z < 14f)
    }

    private fun buildGlbBytes(json: String, bin: ByteArray): ByteArray {
        val rawJson = json.toByteArray(Charsets.UTF_8)
        val jsonPad = (4 - (rawJson.size % 4)) % 4
        val paddedJsonLen = rawJson.size + jsonPad
        val binPad = (4 - (bin.size % 4)) % 4
        val paddedBinLen = bin.size + binPad

        val totalLen = 12 + 8 + paddedJsonLen + 8 + paddedBinLen
        val out = ByteBuffer.allocate(totalLen).order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(0x46546C67) // "glTF"
        out.putInt(2)
        out.putInt(totalLen)
        out.putInt(paddedJsonLen)
        out.putInt(0x4E4F534A) // "JSON"
        out.put(rawJson)
        repeat(jsonPad) { out.put(0x20.toByte()) }
        out.putInt(paddedBinLen)
        out.putInt(0x004E4942) // "BIN\0"
        out.put(bin)
        repeat(binPad) { out.put(0.toByte()) }
        return out.array()
    }
}
