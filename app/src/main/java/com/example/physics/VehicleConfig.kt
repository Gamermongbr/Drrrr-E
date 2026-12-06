package com.example.physics

enum class DriveMode(val label: String, val subtitle: String) {
    TRACK("TRACK", "High grip & razor-sharp turn-in"),
    DRIFT("DRIFT", "Balanced slide angle & counter-steer bite"),
    PRO("PRO", "Raw physics & unassisted slip")
}

enum class ControlScheme(val label: String) {
    BUTTONS("TAP ARROWS"),
    TILT("TILT STEER")
}

enum class CameraMode(val label: String) {
    FREE_ORBIT("FREE ORBIT")
}

enum class WorldMode(val label: String) {
    PROVING_GROUND("TEST TRACK"),
    CUSTOM_WORLD("MY WORLD")
}

enum class BuilderTool(val label: String) {
    DRAW_ROAD("ROADS"),
    SCULPT_TERRAIN("TERRAIN"),
    PLACE_BUILDING("BUILDINGS"),
    SET_SPAWN("SPAWN"),
    UPGRADE_ROAD("UPGRADE"),
    BULLDOZE("BULLDOZE"),
    PAN_MAP("CAMERA")
}

enum class TerrainBrushMode(val label: String) {
    RAISE("Raise"),
    LOWER("Lower"),
    FLATTEN("Flatten"),
    SMOOTH("Smooth")
}

enum class RoadDrawMode(val label: String) {
    STRAIGHT("Straight"),
    CURVE("Curve"),
    FREEFORM("Freeform")
}

enum class RoadType(
    val label: String,
    val shortLabel: String,
    val widthMeters: Float,
    val laneCount: Int
) {
    NORMAL("Normal Road", "NORMAL", 8.5f, 2),
    PITCH("Pitch Road", "PITCH", 9.0f, 2),
    MUD("Mud Road", "MUD", 7.4f, 1),
    HIGHWAY("Highway", "HWY", 14.0f, 4),
    NATIONAL_WAY("National Way", "NAT WAY", 17.5f, 4)
}

data class BuilderSnapConfig(
    val snapToRoads: Boolean = true,
    val snapAngle: Boolean = true,
    val snapToGrid: Boolean = false,
    val snapBuildingToRoad: Boolean = true
)

enum class CarPreset(
    val displayName: String,
    val shortName: String,
    val tagline: String,
    val assetPath: String,
    val assetDir: String,
    val powerScale: Float = 1.0f,
    val gripScale: Float = 1.0f,
    val accentR: Float = 0.96f,
    val accentG: Float = 0.35f,
    val accentB: Float = 0.14f,
    val engineAudioAsset: String = "sounds/engines/v12_lamborghini.vxvs",
    val audioRpmScale: Float = 1.0f,
    val hasTurboAudio: Boolean = false
) {
    FERRARI_F50(
        displayName = "Ferrari F50 Patrol",
        shortName = "F50",
        tagline = "Naturally aspirated V12 patrol supercar",
        assetPath = "ferrari/ferrari_f50.bin",
        assetDir = "ferrari",
        powerScale = 1.0f,
        gripScale = 1.0f,
        accentR = 0.92f,
        accentG = 0.16f,
        accentB = 0.16f,
        engineAudioAsset = "sounds/engines/v12_lamborghini.vxvs",
        audioRpmScale = 1.0f,
        hasTurboAudio = false
    ),
    LAMBORGHINI_COUNTACH(
        displayName = "Lamborghini Countach LPI",
        shortName = "COUNTACH",
        tagline = "2021 V12 hybrid flagship wedge",
        assetPath = "cars/countach/model.bin",
        assetDir = "cars/countach",
        powerScale = 1.12f,
        gripScale = 1.04f,
        accentR = 0.96f,
        accentG = 0.78f,
        accentB = 0.22f,
        engineAudioAsset = "sounds/engines/v12_lamborghini.vxvs",
        audioRpmScale = 1.0f,
        hasTurboAudio = false
    ),
    BUGATTI_EB110(
        displayName = "Bugatti EB110 Super Sport",
        shortName = "EB110 SS",
        tagline = "1992 quad-turbo V12 AWD icon",
        assetPath = "cars/eb110/model.bin",
        assetDir = "cars/eb110",
        powerScale = 1.08f,
        gripScale = 1.06f,
        accentR = 0.12f,
        accentG = 0.56f,
        accentB = 0.98f,
        engineAudioAsset = "sounds/engines/w12_bentley.vxvs",
        audioRpmScale = 0.84f,
        hasTurboAudio = true
    ),
    PORSCHE_930_TURBO(
        displayName = "Porsche 911 (930) Turbo",
        shortName = "930 TURBO",
        tagline = "1975 widebody air-cooled boxer",
        assetPath = "cars/porsche_930/model.bin",
        assetDir = "cars/porsche_930",
        powerScale = 0.94f,
        gripScale = 0.96f,
        accentR = 0.94f,
        accentG = 0.32f,
        accentB = 0.18f,
        engineAudioAsset = "sounds/engines/h6_porsche.vxvs",
        audioRpmScale = 0.84f,
        hasTurboAudio = true
    ),
    PORSCHE_CARRERA_4S(
        displayName = "Porsche 911 Carrera 4S",
        shortName = "CARRERA 4S",
        tagline = "All-wheel flat-six canyon carver",
        assetPath = "cars/porsche_4s/model.bin",
        assetDir = "cars/porsche_4s",
        powerScale = 1.02f,
        gripScale = 1.08f,
        accentR = 0.72f,
        accentG = 0.78f,
        accentB = 0.86f,
        engineAudioAsset = "sounds/engines/h6_porsche.vxvs",
        audioRpmScale = 0.86f,
        hasTurboAudio = false
    ),
    FERRARI_550_BARCHETTA(
        displayName = "Ferrari 550 Barchetta",
        shortName = "550 GT",
        tagline = "2000 front-V12 open roadster",
        assetPath = "cars/ferrari_550/model.bin",
        assetDir = "cars/ferrari_550",
        powerScale = 1.03f,
        gripScale = 1.01f,
        accentR = 0.34f,
        accentG = 0.72f,
        accentB = 0.96f,
        engineAudioAsset = "sounds/engines/v8_supercar.vxvs",
        audioRpmScale = 1.0f,
        hasTurboAudio = false
    ),
    JIOTTO_CASPITA(
        displayName = "Jiotto Caspita F1",
        shortName = "CASPITA",
        tagline = "1989 F1-engined Group C road car",
        assetPath = "cars/caspita/model.bin",
        assetDir = "cars/caspita",
        powerScale = 1.10f,
        gripScale = 1.05f,
        accentR = 0.92f,
        accentG = 0.94f,
        accentB = 0.96f,
        engineAudioAsset = "sounds/engines/audi_r8_v10.vxvs",
        audioRpmScale = 1.08f,
        hasTurboAudio = false
    )
}

enum class CarLivery(
    val label: String,
    val primaryR: Float,
    val primaryG: Float,
    val primaryB: Float,
    val accentR: Float,
    val accentG: Float,
    val accentB: Float
) {
    PATROL_SPEC("Patrol Spec", 1.0f, 1.0f, 1.0f, 0.92f, 0.94f, 0.98f),
    SCUDERIA_RED("Rosso Corsa", 0.96f, 0.16f, 0.16f, 0.95f, 0.95f, 0.98f),
    MODENA_YELLOW("Modena Yellow", 1.0f, 0.82f, 0.16f, 0.14f, 0.16f, 0.20f),
    NERO_STEALTH("Nero Carbon", 0.28f, 0.30f, 0.36f, 0.96f, 0.35f, 0.12f)
}

enum class FpsLimit(val label: String, val targetFps: Int) {
    FPS_30("30", 30),
    FPS_45("45", 45),
    FPS_60("60", 60),
    UNLIMITED("MAX", 0)
}

enum class ShadowQuality(val label: String, val mapSize: Int) {
    SOFT("SOFT (512)", 512),
    CRISP("CRISP (1024)", 1024)
}

enum class ResolutionScale(val label: String, val scale: Float) {
    PERFORMANCE("65%", 0.65f),
    BALANCED("80%", 0.80f),
    NATIVE("100%", 1.0f)
}

enum class ControlSize(val label: String, val scale: Float) {
    COMPACT("SMALL", 0.86f),
    STANDARD("NORMAL", 1.0f),
    LARGE("LARGE", 1.14f)
}

enum class WeatherDisaster(
    val label: String,
    val shortLabel: String,
    val subtitle: String,
    val rainIntensity: Float,
    val roadWetness: Float,
    val stormOvercast: Float,
    val tireGripScale: Float,
    val lightningEnabled: Boolean
) {
    CLEAR(
        label = "CLEAR",
        shortLabel = "CLEAR",
        subtitle = "Dry high-grip asphalt with crisp atmospheric sky & sharp shadows",
        rainIntensity = 0.0f,
        roadWetness = 0.0f,
        stormOvercast = 0.0f,
        tireGripScale = 1.0f,
        lightningEnabled = false
    ),
    RAIN(
        label = "MONSOON RAIN",
        shortLabel = "RAIN",
        subtitle = "Realistic downpour, puddle ripples, Forza wet car lacquer & reduced tire grip",
        rainIntensity = 0.72f,
        roadWetness = 0.86f,
        stormOvercast = 0.52f,
        tireGripScale = 0.80f,
        lightningEnabled = false
    ),
    THUNDERSTORM(
        label = "DISASTER STORM",
        shortLabel = "STORM",
        subtitle = "Torrential rain, deep flooded reflections, lightning flashes & slick hydroplane grip",
        rainIntensity = 1.0f,
        roadWetness = 1.0f,
        stormOvercast = 0.84f,
        tireGripScale = 0.68f,
        lightningEnabled = true
    )
}

enum class AtmospherePreset(
    val label: String,
    val subtitle: String,
    val defaultElevationDeg: Float,
    val defaultAzimuthDeg: Float,
    val zenithR: Float, val zenithG: Float, val zenithB: Float,
    val midR: Float, val midG: Float, val midB: Float,
    val horizonR: Float, val horizonG: Float, val horizonB: Float,
    val sunR: Float, val sunG: Float, val sunB: Float,
    val cloudR: Float, val cloudG: Float, val cloudB: Float,
    val groundTintR: Float, val groundTintG: Float, val groundTintB: Float,
    val ambientSkyR: Float, val ambientSkyG: Float, val ambientSkyB: Float,
    val ambientGndR: Float, val ambientGndG: Float, val ambientGndB: Float,
    val sunIntensity: Float,
    val cloudDensity: Float
) {
    DUSK(
        label = "DUSK",
        subtitle = "Iconic electric magenta twilight where headlights & lights pop",
        defaultElevationDeg = 8f,
        defaultAzimuthDeg = 240f,
        zenithR = 0.08f, zenithG = 0.10f, zenithB = 0.26f,
        midR = 0.32f, midG = 0.18f, midB = 0.44f,
        horizonR = 0.76f, horizonG = 0.32f, horizonB = 0.48f,
        sunR = 1.0f, sunG = 0.46f, sunB = 0.38f,
        cloudR = 0.88f, cloudG = 0.44f, cloudB = 0.58f,
        groundTintR = 0.16f, groundTintG = 0.16f, groundTintB = 0.21f,
        ambientSkyR = 0.40f, ambientSkyG = 0.32f, ambientSkyB = 0.52f,
        ambientGndR = 0.16f, ambientGndG = 0.14f, ambientGndB = 0.19f,
        sunIntensity = 0.85f,
        cloudDensity = 0.58f
    ),
    SUNSET(
        label = "SUNSET",
        subtitle = "Leonida golden hour: sapphire zenith, rose haze & blazing solar key",
        defaultElevationDeg = 11f,
        defaultAzimuthDeg = 222f,
        zenithR = 0.06f, zenithG = 0.15f, zenithB = 0.45f,
        midR = 0.76f, midG = 0.27f, midB = 0.41f,
        horizonR = 1.00f, horizonG = 0.54f, horizonB = 0.18f,
        sunR = 1.00f, sunG = 0.72f, sunB = 0.34f,
        cloudR = 1.00f, cloudG = 0.64f, cloudB = 0.42f,
        groundTintR = 0.21f, groundTintG = 0.18f, groundTintB = 0.20f,
        ambientSkyR = 0.42f, ambientSkyG = 0.50f, ambientSkyB = 0.76f,
        ambientGndR = 0.28f, ambientGndG = 0.19f, ambientGndB = 0.14f,
        sunIntensity = 1.48f,
        cloudDensity = 0.64f
    ),
    SUNRISE(
        label = "SUNRISE",
        subtitle = "Bright luminous dawn: radiant golden horizon, rose clouds & crisp morning sky",
        defaultElevationDeg = 18f,
        defaultAzimuthDeg = 64f,
        zenithR = 0.11f, zenithG = 0.42f, zenithB = 0.88f,
        midR = 0.94f, midG = 0.58f, midB = 0.52f,
        horizonR = 1.00f, horizonG = 0.85f, horizonB = 0.56f,
        sunR = 1.00f, sunG = 0.94f, sunB = 0.76f,
        cloudR = 1.00f, cloudG = 0.88f, cloudB = 0.74f,
        groundTintR = 0.24f, groundTintG = 0.25f, groundTintB = 0.29f,
        ambientSkyR = 0.50f, ambientSkyG = 0.68f, ambientSkyB = 0.92f,
        ambientGndR = 0.30f, ambientGndG = 0.24f, ambientGndB = 0.20f,
        sunIntensity = 1.72f,
        cloudDensity = 0.50f
    ),
    DAYLIGHT(
        label = "DAYLIGHT",
        subtitle = "High-dynamic-range Miami midday with crisp shadows & deep azure sky",
        defaultElevationDeg = 46f,
        defaultAzimuthDeg = 152f,
        zenithR = 0.06f, zenithG = 0.30f, zenithB = 0.80f,
        midR = 0.24f, midG = 0.56f, midB = 0.92f,
        horizonR = 0.64f, horizonG = 0.82f, horizonB = 0.96f,
        sunR = 1.00f, sunG = 0.96f, sunB = 0.88f,
        cloudR = 1.00f, cloudG = 0.99f, cloudB = 0.97f,
        groundTintR = 0.18f, groundTintG = 0.20f, groundTintB = 0.24f,
        ambientSkyR = 0.38f, ambientSkyG = 0.52f, ambientSkyB = 0.76f,
        ambientGndR = 0.16f, ambientGndG = 0.18f, ambientGndB = 0.22f,
        sunIntensity = 1.56f,
        cloudDensity = 0.48f
    ),
    NIGHT(
        label = "NIGHT",
        subtitle = "Deep midnight sky with compact silver moon & glowing city lights",
        defaultElevationDeg = 34f,
        defaultAzimuthDeg = 200f,
        zenithR = 0.004f, zenithG = 0.008f, zenithB = 0.026f,
        midR = 0.011f, midG = 0.020f, midB = 0.052f,
        horizonR = 0.022f, horizonG = 0.038f, horizonB = 0.082f,
        sunR = 0.72f, sunG = 0.80f, sunB = 0.96f,
        cloudR = 0.055f, cloudG = 0.082f, cloudB = 0.140f,
        groundTintR = 0.038f, groundTintG = 0.046f, groundTintB = 0.066f,
        ambientSkyR = 0.034f, ambientSkyG = 0.050f, ambientSkyB = 0.095f,
        ambientGndR = 0.012f, ambientGndG = 0.015f, ambientGndB = 0.024f,
        sunIntensity = 0.16f,
        cloudDensity = 0.34f
    )
}

enum class EnhancedGraphicsPreset(
    val label: String,
    val subtitle: String,
    val contrast: Float,
    val saturation: Float,
    val exposure: Float,
    val bloomEnabled: Boolean,
    val bloomIntensity: Float,
    val motionBlurEnabled: Boolean,
    val motionBlurIntensity: Float,
    val roadReflectionsEnabled: Boolean,
    val roadReflectionStrength: Float,
    val vignetteIntensity: Float,
    val dynamicLightingEnabled: Boolean,
    val realisticLightingEnabled: Boolean,
    val volumetricAtmosphereEnabled: Boolean,
    val surfaceDetailEnabled: Boolean,
    val sunShaftsStrength: Float,
    val sharpness: Float,
    val chromaticAberration: Float
) {
    STANDARD(
        label = "STANDARD",
        subtitle = "Fast default mode without post-FX or AAA shader overrides",
        contrast = 1.0f,
        saturation = 1.0f,
        exposure = 1.0f,
        bloomEnabled = false,
        bloomIntensity = 0.0f,
        motionBlurEnabled = false,
        motionBlurIntensity = 0.0f,
        roadReflectionsEnabled = false,
        roadReflectionStrength = 0.0f,
        vignetteIntensity = 0.0f,
        dynamicLightingEnabled = true,
        realisticLightingEnabled = false,
        volumetricAtmosphereEnabled = false,
        surfaceDetailEnabled = false,
        sunShaftsStrength = 0.0f,
        sharpness = 0.0f,
        chromaticAberration = 0.0f
    ),
    GTA_VI_REALISM(
        label = "GTA VI REALISM",
        subtitle = "PBR car clearcoat, IBL sky reflections, god-rays, aerial haze & wet asphalt",
        contrast = 1.16f,
        saturation = 1.15f,
        exposure = 1.06f,
        bloomEnabled = true,
        bloomIntensity = 0.68f,
        motionBlurEnabled = true,
        motionBlurIntensity = 0.72f,
        roadReflectionsEnabled = true,
        roadReflectionStrength = 0.56f,
        vignetteIntensity = 0.22f,
        dynamicLightingEnabled = true,
        realisticLightingEnabled = true,
        volumetricAtmosphereEnabled = true,
        surfaceDetailEnabled = true,
        sunShaftsStrength = 0.65f,
        sharpness = 0.52f,
        chromaticAberration = 0.24f
    ),
    CINEMATIC(
        label = "CINEMATIC",
        subtitle = "Filmic ACES punch, warm sun shafts, clearcoat sheen & smooth speed blur",
        contrast = 1.18f,
        saturation = 1.14f,
        exposure = 1.04f,
        bloomEnabled = true,
        bloomIntensity = 0.72f,
        motionBlurEnabled = true,
        motionBlurIntensity = 0.80f,
        roadReflectionsEnabled = true,
        roadReflectionStrength = 0.58f,
        vignetteIntensity = 0.28f,
        dynamicLightingEnabled = true,
        realisticLightingEnabled = true,
        volumetricAtmosphereEnabled = true,
        surfaceDetailEnabled = true,
        sunShaftsStrength = 0.72f,
        sharpness = 0.42f,
        chromaticAberration = 0.20f
    ),
    WET_ASPHALT(
        label = "WET ASPHALT",
        subtitle = "Rain-soaked streets reflecting sky, sun shafts & neon headlights",
        contrast = 1.24f,
        saturation = 1.12f,
        exposure = 0.98f,
        bloomEnabled = true,
        bloomIntensity = 0.88f,
        motionBlurEnabled = true,
        motionBlurIntensity = 0.78f,
        roadReflectionsEnabled = true,
        roadReflectionStrength = 0.96f,
        vignetteIntensity = 0.34f,
        dynamicLightingEnabled = true,
        realisticLightingEnabled = true,
        volumetricAtmosphereEnabled = true,
        surfaceDetailEnabled = true,
        sunShaftsStrength = 0.48f,
        sharpness = 0.55f,
        chromaticAberration = 0.28f
    ),
    ULTRA_HDR(
        label = "ULTRA HDR",
        subtitle = "Max AAA realism: radiant flare, strong god-rays, deep reflections & speed blur",
        contrast = 1.28f,
        saturation = 1.30f,
        exposure = 1.10f,
        bloomEnabled = true,
        bloomIntensity = 0.94f,
        motionBlurEnabled = true,
        motionBlurIntensity = 1.00f,
        roadReflectionsEnabled = true,
        roadReflectionStrength = 0.82f,
        vignetteIntensity = 0.18f,
        dynamicLightingEnabled = true,
        realisticLightingEnabled = true,
        volumetricAtmosphereEnabled = true,
        surfaceDetailEnabled = true,
        sunShaftsStrength = 0.86f,
        sharpness = 0.64f,
        chromaticAberration = 0.36f
    ),
    HIGH_CONTRAST(
        label = "EDITORIAL",
        subtitle = "Deep shadow contrast, moody chrome IBL & crisp optical tarmac",
        contrast = 1.34f,
        saturation = 0.78f,
        exposure = 1.02f,
        bloomEnabled = true,
        bloomIntensity = 0.45f,
        motionBlurEnabled = true,
        motionBlurIntensity = 0.72f,
        roadReflectionsEnabled = true,
        roadReflectionStrength = 0.66f,
        vignetteIntensity = 0.42f,
        dynamicLightingEnabled = true,
        realisticLightingEnabled = true,
        volumetricAtmosphereEnabled = true,
        surfaceDetailEnabled = true,
        sunShaftsStrength = 0.35f,
        sharpness = 0.58f,
        chromaticAberration = 0.15f
    )
}

data class GraphicsSettings(
    // Display
    val fpsLimit: FpsLimit = FpsLimit.FPS_60,
    val resolutionScale: ResolutionScale = ResolutionScale.BALANCED,
    val showFps: Boolean = true,
    val compactHud: Boolean = true,
    // Graphics
    val shadowsEnabled: Boolean = true,
    val shadowQuality: ShadowQuality = ShadowQuality.CRISP,
    val dynamicLightingEnabled: Boolean = true,
    val bloomEnabled: Boolean = false,
    val bloomIntensity: Float = 0.65f,
    val motionBlurEnabled: Boolean = false,
    val motionBlurIntensity: Float = 0.70f,
    val effectsEnabled: Boolean = true,
    // Enhanced Graphics Studio / AAA Realism (non-default, Settings-only)
    val enhancedGraphicsEnabled: Boolean = false,
    val enhancedPreset: EnhancedGraphicsPreset = EnhancedGraphicsPreset.STANDARD,
    val contrast: Float = 1.0f,
    val saturation: Float = 1.0f,
    val exposure: Float = 1.0f,
    val roadReflectionsEnabled: Boolean = false,
    val roadReflectionStrength: Float = 0.65f,
    val vignetteIntensity: Float = 0.0f,
    val realisticLightingEnabled: Boolean = false,
    val volumetricAtmosphereEnabled: Boolean = false,
    val surfaceDetailEnabled: Boolean = false,
    val sunShaftsStrength: Float = 0.0f,
    val sharpness: Float = 0.0f,
    val chromaticAberration: Float = 0.0f,
    // Controls
    val controlSize: ControlSize = ControlSize.COMPACT,
    val invertCameraY: Boolean = false,
    val hapticsEnabled: Boolean = true,
    // Developer / Atmosphere & Weather Disaster
    val atmosphere: AtmospherePreset = AtmospherePreset.DUSK,
    val sunElevationDeg: Float = AtmospherePreset.DUSK.defaultElevationDeg,
    val sunAzimuthDeg: Float = AtmospherePreset.DUSK.defaultAzimuthDeg,
    val fogDensity: Float = 1.0f,
    val weather: WeatherDisaster = WeatherDisaster.CLEAR,
    val showDebugStats: Boolean = false
) {
    fun withEnhancedPreset(preset: EnhancedGraphicsPreset): GraphicsSettings = copy(
        enhancedGraphicsEnabled = preset != EnhancedGraphicsPreset.STANDARD,
        enhancedPreset = preset,
        contrast = preset.contrast,
        saturation = preset.saturation,
        exposure = preset.exposure,
        bloomEnabled = preset.bloomEnabled,
        bloomIntensity = if (preset == EnhancedGraphicsPreset.STANDARD) 0.65f else preset.bloomIntensity,
        motionBlurEnabled = preset.motionBlurEnabled,
        motionBlurIntensity = if (preset == EnhancedGraphicsPreset.STANDARD) 0.70f else preset.motionBlurIntensity,
        roadReflectionsEnabled = preset.roadReflectionsEnabled,
        roadReflectionStrength = if (preset == EnhancedGraphicsPreset.STANDARD) 0.65f else preset.roadReflectionStrength,
        vignetteIntensity = preset.vignetteIntensity,
        dynamicLightingEnabled = preset.dynamicLightingEnabled,
        realisticLightingEnabled = preset.realisticLightingEnabled,
        volumetricAtmosphereEnabled = preset.volumetricAtmosphereEnabled,
        surfaceDetailEnabled = preset.surfaceDetailEnabled,
        sunShaftsStrength = preset.sunShaftsStrength,
        sharpness = preset.sharpness,
        chromaticAberration = preset.chromaticAberration
    )
}

data class TuningParams(
    val carPreset: CarPreset = CarPreset.FERRARI_F50,
    val powerMultiplier: Float = 1.08f,
    val gripMultiplier: Float = 1.05f,
    val steeringSensitivity: Float = 1.05f,
    val tiltSensitivity: Float = 1.20f,
    val suspensionStiffness: Float = 1.0f,
    val wheelTrackOffset: Float = 0.0f,
    val wheelRideHeight: Float = 0.0f,
    val wheelScale: Float = 1.0f,
    val wheelLongOffset: Float = 0.0f
)

enum class PlayerMode(val label: String) {
    DRIVING("IN CAR"),
    ON_FOOT("ON FOOT")
}

enum class WeaponType(
    val label: String,
    val shortLabel: String,
    val category: String,
    val magSize: Int,
    val reserveStart: Int,
    val fireCooldownSec: Float,
    val reloadDurationSec: Float,
    val isAutomatic: Boolean,
    val isTwoHanded: Boolean,
    val pellets: Int,
    val spreadRad: Float,
    val propImpulse: Float
) {
    UNARMED("Fists", "UNARMED", "MELEE", 0, 0, 0.45f, 0f, false, false, 0, 0f, 3.5f),
    PISTOL("9mm Sidearm", "PISTOL", "HANDGUN", 12, 96, 0.24f, 1.55f, false, false, 1, 0.018f, 9.5f),
    ASSAULT_RIFLE("Carbine Rifle", "RIFLE", "ASSAULT", 30, 180, 0.105f, 2.05f, true, true, 1, 0.024f, 11.5f),
    SHOTGUN("Combat Shotgun", "SHOTGUN", "HEAVY", 8, 48, 0.62f, 2.25f, false, true, 7, 0.085f, 15.5f),
    GRENADE("Frag Grenade", "GRENADE", "THROWN", 1, 8, 1.05f, 0.85f, false, false, 1, 0f, 24.0f)
}

enum class CharacterAnimState(val clipName: String, val label: String) {
    IDLE("IDLE", "IDLE"),
    WALK("WALK", "WALKING"),
    RUN("RUN", "RUNNING"),
    TURN_LEFT("TURN_LEFT", "TURNING"),
    TURN_RIGHT("TURN_RIGHT", "TURNING"),
    STRAFE_LEFT("STRAFE_LEFT", "STRAFING"),
    STRAFE_RIGHT("STRAFE_RIGHT", "STRAFING"),
    JUMP("JUMP", "JUMPING"),
    STOP_WALK("STOP_WALK", "STOPPING"),
    RIFLE_IDLE("RIFLE_IDLE", "AIMING"),
    RIFLE_WALK_FWD("RIFLE_WALK_FWD", "TAC WALK"),
    RIFLE_WALK_BWD("RIFLE_WALK_BWD", "BACKPEDAL"),
    RIFLE_WALK_LEFT("RIFLE_WALK_LEFT", "STRAFE L"),
    RIFLE_WALK_RIGHT("RIFLE_WALK_RIGHT", "STRAFE R"),
    RIFLE_RUN_FWD("RIFLE_RUN_FWD", "COMBAT RUN"),
    RIFLE_SPRINT_FWD("RIFLE_SPRINT_FWD", "SPRINT"),
    RIFLE_FIRE("RIFLE_FIRE", "FIRING"),
    RIFLE_RELOAD("RIFLE_RELOAD", "RELOADING"),
    TOSS_GRENADE("TOSS_GRENADE", "GRENADE"),
    HIT_REACTION("HIT_REACTION", "IMPACT"),
    GESTURE_WEIGHT_SHIFT("GESTURE_WEIGHT_SHIFT", "IDLE SHIFT"),
    GESTURE_LOOK_AWAY("GESTURE_LOOK_AWAY", "LOOKING"),
    GESTURE_BEING_COCKY("GESTURE_BEING_COCKY", "CONFIDENT"),
    GESTURE_ANGRY("GESTURE_ANGRY", "ANNOYED"),
    GESTURE_HAPPY("GESTURE_HAPPY", "NICE SHOT"),
    GESTURE_ACKNOWLEDGE("GESTURE_ACKNOWLEDGE", "READY"),
    GESTURE_SHAKE_NO("GESTURE_SHAKE_NO", "NO WAY")
}

data class CharacterInputs(
    val moveForward: Float = 0f, // -1f (back) .. +1f (forward)
    val turn: Float = 0f,        // -1f (left) .. +1f (right)
    val joyX: Float = 0f,        // -1f (left) .. +1f (right) camera-relative stick
    val joyY: Float = 0f,        // -1f (up/away) .. +1f (down/toward) camera-relative stick
    val cameraYaw: Float = 0f,   // active camera yaw for camera-relative joystick
    val sprint: Boolean = false,
    val equippedWeapon: WeaponType = WeaponType.UNARMED,
    val fireHeld: Boolean = false,
    val reloadTrigger: Boolean = false,
    val jumpTrigger: Boolean = false
)

data class ControlInputs(
    val steer: Float = 0f,        // -1f (left) .. +1f (right)
    val throttle: Float = 0f,     // 0f .. 1f
    val brake: Float = 0f,        // 0f .. 1f
    val handbrake: Boolean = false
)

data class TelemetryState(
    val speedKmh: Int = 0,
    val rpm: Int = 950,
    val maxRpm: Int = 8500,
    val gearLabel: String = "1",
    val gLat: Float = 0f,
    val gLong: Float = 0f,
    val driftAngleDeg: Int = 0,
    val isDrifting: Boolean = false,
    val isAirborne: Boolean = false,
    val topSpeedKmh: Int = 0,
    val conesHit: Int = 0,
    val distanceMeters: Float = 0f,
    val steerNormalized: Float = 0f,
    val throttleActive: Float = 0f,
    val brakeActive: Float = 0f,
    val handbrakeActive: Boolean = false,
    val fps: Int = 60,
    val frameTimeMs: Float = 16.6f,
    val playerMode: PlayerMode = PlayerMode.DRIVING,
    val isNearCar: Boolean = true,
    val characterAnimLabel: String = "IDLE",
    val equippedWeapon: WeaponType = WeaponType.UNARMED,
    val ammoInMag: Int = 0,
    val ammoReserve: Int = 0,
    val isReloading: Boolean = false,
    val carX: Float = 0f,
    val carZ: Float = 0f,
    val carYaw: Float = 0f,
    val camFocusX: Float = 0f,
    val camFocusZ: Float = 0f,
    val camYaw: Float = 0f
)

