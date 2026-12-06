package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.physics.AtmospherePreset
import com.example.physics.CameraMode
import com.example.physics.CarLivery
import com.example.physics.CarPreset
import com.example.physics.ControlScheme
import com.example.physics.ControlSize
import com.example.physics.CustomWorldCodec
import com.example.physics.CustomWorldData
import com.example.physics.CustomWorldFile
import com.example.physics.DriveMode
import com.example.physics.EnhancedGraphicsPreset
import com.example.physics.FpsLimit
import com.example.physics.GraphicsSettings
import com.example.physics.ResolutionScale
import com.example.physics.SavedWorldSummary
import com.example.physics.ShadowQuality
import com.example.physics.TuningParams
import com.example.physics.WeatherDisaster
import com.example.physics.WorldMode
import java.io.File

class SettingsRepository(context: Context) {

    private val appContext: Context = context.applicationContext

    private val prefs: SharedPreferences =
        appContext.getSharedPreferences("apex_drive_prefs", Context.MODE_PRIVATE)

    private val savedWorldsDir: File
        get() = File(appContext.filesDir, "saved_worlds").apply {
            if (!exists()) mkdirs()
        }

    fun loadGraphicsSettings(): GraphicsSettings {
        // Ensure existing installs pick up the new small compact HUD default once
        if (!prefs.getBoolean("hud_compact_v2_applied", false)) {
            prefs.edit()
                .putBoolean("compact_hud", true)
                .putString("control_size", ControlSize.COMPACT.name)
                .putBoolean("hud_compact_v2_applied", true)
                .apply()
        }

        // One-time default timeline & non-default AAA graphics migration:
        // Iconic DUSK becomes default, and enhanced shaders remain off unless enabled in Settings.
        if (!prefs.getBoolean("dusk_aaa_defaults_v1_applied", false)) {
            val editor = prefs.edit().putBoolean("dusk_aaa_defaults_v1_applied", true)
            val savedAtmo = prefs.getString("atmosphere", null)
            if (savedAtmo == null || savedAtmo == AtmospherePreset.SUNSET.name) {
                editor.putString("atmosphere", AtmospherePreset.DUSK.name)
                    .putFloat("sun_elev", AtmospherePreset.DUSK.defaultElevationDeg)
                    .putFloat("sun_azim", AtmospherePreset.DUSK.defaultAzimuthDeg)
            }
            if (!prefs.getBoolean("enhanced_gfx_enabled", false)) {
                editor.putBoolean("bloom_enabled", false)
                    .putBoolean("motion_blur_enabled", false)
            }
            editor.apply()
        }

        if (!prefs.getBoolean("thermal_balanced_v1_applied", false)) {
            prefs.edit()
                .putString("res_scale", ResolutionScale.BALANCED.name)
                .putBoolean("thermal_balanced_v1_applied", true)
                .apply()
        }

        val atmosphere = parseEnum(prefs.getString("atmosphere", null), AtmospherePreset.DUSK)
        return GraphicsSettings(
            fpsLimit = parseEnum(prefs.getString("fps_limit", null), FpsLimit.FPS_60),
            resolutionScale = parseEnum(prefs.getString("res_scale", null), ResolutionScale.BALANCED),
            showFps = prefs.getBoolean("show_fps", true),
            compactHud = prefs.getBoolean("compact_hud", true),
            shadowsEnabled = prefs.getBoolean("shadows_enabled", true),
            shadowQuality = parseEnum(prefs.getString("shadow_quality", null), ShadowQuality.CRISP),
            dynamicLightingEnabled = prefs.getBoolean("dynamic_lighting", true),
            bloomEnabled = prefs.getBoolean("bloom_enabled", false),
            bloomIntensity = prefs.getFloat("bloom_intensity", 0.65f),
            motionBlurEnabled = prefs.getBoolean("motion_blur_enabled", false),
            motionBlurIntensity = prefs.getFloat("motion_blur_intensity", 0.70f),
            effectsEnabled = prefs.getBoolean("effects_enabled", true),
            enhancedGraphicsEnabled = prefs.getBoolean("enhanced_gfx_enabled", false),
            enhancedPreset = parseEnum(prefs.getString("enhanced_gfx_preset", null), EnhancedGraphicsPreset.STANDARD),
            contrast = prefs.getFloat("enhanced_contrast", 1.0f),
            saturation = prefs.getFloat("enhanced_saturation", 1.0f),
            exposure = prefs.getFloat("enhanced_exposure", 1.0f),
            roadReflectionsEnabled = prefs.getBoolean("enhanced_road_refl_enabled", false),
            roadReflectionStrength = prefs.getFloat("enhanced_road_refl_strength", 0.65f),
            vignetteIntensity = prefs.getFloat("enhanced_vignette", 0.0f),
            realisticLightingEnabled = prefs.getBoolean("enhanced_realistic_pbr", false),
            volumetricAtmosphereEnabled = prefs.getBoolean("enhanced_volumetric_atmo", false),
            surfaceDetailEnabled = prefs.getBoolean("enhanced_surface_detail", false),
            sunShaftsStrength = prefs.getFloat("enhanced_sun_shafts", 0.0f),
            sharpness = prefs.getFloat("enhanced_sharpness", 0.0f),
            chromaticAberration = prefs.getFloat("enhanced_chromatic", 0.0f),
            controlSize = parseEnum(prefs.getString("control_size", null), ControlSize.COMPACT),
            invertCameraY = prefs.getBoolean("invert_cam_y", false),
            hapticsEnabled = prefs.getBoolean("haptics_enabled", true),
            atmosphere = atmosphere,
            sunElevationDeg = prefs.getFloat("sun_elev", atmosphere.defaultElevationDeg),
            sunAzimuthDeg = prefs.getFloat("sun_azim", atmosphere.defaultAzimuthDeg),
            fogDensity = prefs.getFloat("fog_density", 1.0f),
            weather = parseEnum(prefs.getString("weather_disaster", null), WeatherDisaster.CLEAR),
            showDebugStats = prefs.getBoolean("show_debug", false)
        )
    }

    fun saveGraphicsSettings(s: GraphicsSettings) {
        prefs.edit()
            .putString("fps_limit", s.fpsLimit.name)
            .putString("res_scale", s.resolutionScale.name)
            .putBoolean("show_fps", s.showFps)
            .putBoolean("compact_hud", s.compactHud)
            .putBoolean("hud_compact_v2_applied", true)
            .putBoolean("dusk_aaa_defaults_v1_applied", true)
            .putBoolean("thermal_balanced_v1_applied", true)
            .putBoolean("shadows_enabled", s.shadowsEnabled)
            .putString("shadow_quality", s.shadowQuality.name)
            .putBoolean("dynamic_lighting", s.dynamicLightingEnabled)
            .putBoolean("bloom_enabled", s.bloomEnabled)
            .putFloat("bloom_intensity", s.bloomIntensity)
            .putBoolean("motion_blur_enabled", s.motionBlurEnabled)
            .putFloat("motion_blur_intensity", s.motionBlurIntensity)
            .putBoolean("effects_enabled", s.effectsEnabled)
            .putBoolean("enhanced_gfx_enabled", s.enhancedGraphicsEnabled)
            .putString("enhanced_gfx_preset", s.enhancedPreset.name)
            .putFloat("enhanced_contrast", s.contrast)
            .putFloat("enhanced_saturation", s.saturation)
            .putFloat("enhanced_exposure", s.exposure)
            .putBoolean("enhanced_road_refl_enabled", s.roadReflectionsEnabled)
            .putFloat("enhanced_road_refl_strength", s.roadReflectionStrength)
            .putFloat("enhanced_vignette", s.vignetteIntensity)
            .putBoolean("enhanced_realistic_pbr", s.realisticLightingEnabled)
            .putBoolean("enhanced_volumetric_atmo", s.volumetricAtmosphereEnabled)
            .putBoolean("enhanced_surface_detail", s.surfaceDetailEnabled)
            .putFloat("enhanced_sun_shafts", s.sunShaftsStrength)
            .putFloat("enhanced_sharpness", s.sharpness)
            .putFloat("enhanced_chromatic", s.chromaticAberration)
            .putString("control_size", s.controlSize.name)
            .putBoolean("invert_cam_y", s.invertCameraY)
            .putBoolean("haptics_enabled", s.hapticsEnabled)
            .putString("atmosphere", s.atmosphere.name)
            .putFloat("sun_elev", s.sunElevationDeg)
            .putFloat("sun_azim", s.sunAzimuthDeg)
            .putFloat("fog_density", s.fogDensity)
            .putString("weather_disaster", s.weather.name)
            .putBoolean("show_debug", s.showDebugStats)
            .apply()
    }

    fun loadDriveMode(): DriveMode = parseEnum(prefs.getString("drive_mode", null), DriveMode.TRACK)
    fun saveDriveMode(m: DriveMode) = prefs.edit().putString("drive_mode", m.name).apply()

    fun loadControlScheme(): ControlScheme = parseEnum(prefs.getString("control_scheme", null), ControlScheme.BUTTONS)
    fun saveControlScheme(c: ControlScheme) = prefs.edit().putString("control_scheme", c.name).apply()

    fun loadCameraMode(): CameraMode = CameraMode.FREE_ORBIT
    fun saveCameraMode(c: CameraMode) = prefs.edit().putString("camera_mode", c.name).apply()

    fun loadWorldMode(): WorldMode = parseEnum(prefs.getString("world_mode", null), WorldMode.PROVING_GROUND)
    fun saveWorldMode(mode: WorldMode) = prefs.edit().putString("world_mode", mode.name).apply()

    fun loadLivery(): CarLivery = parseEnum(prefs.getString("livery", null), CarLivery.PATROL_SPEC)
    fun saveLivery(l: CarLivery) = prefs.edit().putString("livery", l.name).apply()

    fun loadMuted(): Boolean = prefs.getBoolean("is_muted", false)
    fun saveMuted(muted: Boolean) = prefs.edit().putBoolean("is_muted", muted).apply()

    fun loadCurrentMapName(): String = prefs.getString("custom_world_name", null)?.takeIf { it.isNotBlank() } ?: "My Map"
    fun saveCurrentMapName(name: String) = prefs.edit().putString("custom_world_name", name.ifBlank { "My Map" }).apply()

    fun loadTuning(): TuningParams = TuningParams(
        powerMultiplier = prefs.getFloat("tune_power", 1.08f),
        gripMultiplier = prefs.getFloat("tune_grip", 1.05f),
        steeringSensitivity = prefs.getFloat("tune_steer", 1.05f),
        tiltSensitivity = prefs.getFloat("tune_tilt", 1.20f),
        suspensionStiffness = prefs.getFloat("tune_susp", 1.0f),
        carPreset = parseEnum(prefs.getString("car_preset", null), CarPreset.FERRARI_F50),
        wheelTrackOffset = prefs.getFloat("wheel_track_off", 0.0f),
        wheelRideHeight = prefs.getFloat("wheel_ride_height", 0.0f),
        wheelScale = prefs.getFloat("wheel_scale", 1.0f),
        wheelLongOffset = prefs.getFloat("wheel_long_off", 0.0f)
    )

    fun saveTuning(t: TuningParams) {
        prefs.edit()
            .putFloat("tune_power", t.powerMultiplier)
            .putFloat("tune_grip", t.gripMultiplier)
            .putFloat("tune_steer", t.steeringSensitivity)
            .putFloat("tune_tilt", t.tiltSensitivity)
            .putFloat("tune_susp", t.suspensionStiffness)
            .putString("car_preset", t.carPreset.name)
            .putFloat("wheel_track_off", t.wheelTrackOffset)
            .putFloat("wheel_ride_height", t.wheelRideHeight)
            .putFloat("wheel_scale", t.wheelScale)
            .putFloat("wheel_long_off", t.wheelLongOffset)
            .apply()
    }

    fun loadCustomWorld(): CustomWorldData {
        val raw = prefs.getString("custom_world_json", null) ?: return CustomWorldData()
        return CustomWorldCodec.decodeWorldFile(raw).getOrNull()?.world ?: CustomWorldData()
    }

    fun saveCustomWorld(data: CustomWorldData, mapName: String = loadCurrentMapName()) {
        val json = CustomWorldCodec.encodeWorldFile(mapName, data)
        prefs.edit()
            .putString("custom_world_json", json)
            .putString("custom_world_name", mapName.ifBlank { "My Map" })
            .apply()
    }

    fun exportWorldJson(mapName: String, data: CustomWorldData): String {
        return CustomWorldCodec.encodeWorldFile(mapName, data)
    }

    fun importWorldJson(rawJson: String): Result<CustomWorldFile> {
        return CustomWorldCodec.decodeWorldFile(rawJson)
    }

    fun saveWorldToLocalFile(mapName: String, data: CustomWorldData): SavedWorldSummary {
        val cleanName = mapName.trim().ifEmpty { "My Map" }
        val safeBase = cleanName
            .lowercase()
            .replace(Regex("[^a-z0-9_-]+"), "_")
            .trim('_')
            .ifEmpty { "custom_map" }
            .take(36)
        val fileName = "$safeBase.apexmap.json"
        val now = System.currentTimeMillis()
        val json = CustomWorldCodec.encodeWorldFile(cleanName, data, savedAtMs = now)
        File(savedWorldsDir, fileName).writeText(json, Charsets.UTF_8)
        saveCurrentMapName(cleanName)
        return SavedWorldSummary(
            fileName = fileName,
            mapName = cleanName,
            roadCount = data.roads.size,
            buildingCount = data.buildings.size,
            savedAtMs = now
        )
    }

    fun listSavedWorldFiles(): List<SavedWorldSummary> {
        val files = savedWorldsDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?: return emptyList()
        return files.mapNotNull { file ->
            val parsed = CustomWorldCodec.decodeWorldFile(file.readText(Charsets.UTF_8)).getOrNull()
                ?: return@mapNotNull null
            SavedWorldSummary(
                fileName = file.name,
                mapName = parsed.mapName,
                roadCount = parsed.world.roads.size,
                buildingCount = parsed.world.buildings.size,
                savedAtMs = parsed.savedAtMs
            )
        }.sortedByDescending { it.savedAtMs }
    }

    fun loadWorldFromLocalFile(fileName: String): CustomWorldFile? {
        val target = File(savedWorldsDir, File(fileName).name)
        if (!target.exists()) return null
        return CustomWorldCodec.decodeWorldFile(target.readText(Charsets.UTF_8)).getOrNull()
    }

    fun deleteLocalWorldFile(fileName: String): Boolean {
        val target = File(savedWorldsDir, File(fileName).name)
        return target.exists() && target.delete()
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?, fallback: T): T {
        if (raw == null) return fallback
        return try {
            enumValueOf<T>(raw)
        } catch (_: IllegalArgumentException) {
            fallback
        }
    }
}
