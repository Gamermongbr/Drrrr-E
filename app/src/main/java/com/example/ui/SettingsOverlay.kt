package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import com.example.ui.theme.AppIcons
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.physics.AtmospherePreset
import com.example.physics.ControlScheme
import com.example.physics.ControlSize
import com.example.physics.FpsLimit
import com.example.physics.GraphicsSettings
import com.example.physics.ResolutionScale
import com.example.physics.ShadowQuality
import com.example.physics.TuningParams
import com.example.physics.WeatherDisaster
import com.example.ui.theme.ApexCyan
import com.example.ui.theme.ApexOrange
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElevatedCard
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TelemetrySurface
import com.example.ui.theme.ThrottleEmerald
import kotlin.math.roundToInt

private enum class SettingsTab(val label: String, val icon: ImageVector) {
    DISPLAY("DISPLAY", AppIcons.Monitor),
    GRAPHICS("GRAPHICS", AppIcons.AutoAwesome),
    CONTROLS("CONTROLS", AppIcons.SportsEsports),
    DEVELOPER("DEVELOPER", AppIcons.DeveloperMode)
}

@Composable
fun SettingsOverlay(
    state: RacingUiState,
    onClose: () -> Unit,
    onUpdateSettings: ((GraphicsSettings) -> GraphicsSettings) -> Unit,
    onSelectAtmosphere: (AtmospherePreset) -> Unit,
    onSelectWeather: (WeatherDisaster) -> Unit,
    onSelectControlScheme: (ControlScheme) -> Unit,
    onUpdateTuning: ((TuningParams) -> TuningParams) -> Unit,
    onToggleAudio: (Boolean) -> Unit,
    onOpenEnhancedGraphics: () -> Unit,
    onResetAllSettings: () -> Unit
) {
    BackHandler(onBack = onClose)
    var activeTab by remember { mutableStateOf(SettingsTab.DISPLAY) }
    val s = state.settings

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.66f))
            .clickable(onClick = onClose),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 18.dp, vertical = 12.dp)
                .widthIn(max = 760.dp)
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.92f)
                .clickable(enabled = false, onClick = {}),
            shape = RoundedCornerShape(24.dp),
            color = TelemetrySurface.copy(alpha = 0.97f),
            tonalElevation = 10.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(ApexOrange)
                        )
                        Column {
                            Text(
                                text = "GAME SETTINGS",
                                style = MaterialTheme.typography.titleMedium,
                                color = CrispWhite
                            )
                            Text(
                                text = "Display, Rendering, Controls & Developer Atmosphere",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlate
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TextButton(
                            onClick = onResetAllSettings,
                            modifier = Modifier.testTag("reset_all_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = ApexCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Defaults", color = ApexCyan, style = MaterialTheme.typography.labelLarge)
                        }
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("close_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close settings",
                                tint = CrispWhite
                            )
                        }
                    }
                }

                HorizontalDivider(color = BorderSubtle.copy(alpha = 0.7f))

                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    // Left Category Rail
                    Column(
                        modifier = Modifier
                            .width(166.dp)
                            .fillMaxHeight()
                            .background(ObsidianBg.copy(alpha = 0.55f))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SettingsTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            val accent = if (tab == SettingsTab.DEVELOPER) SignalAmber else ApexOrange
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) accent.copy(alpha = 0.22f) else Color.Transparent)
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) accent else Color.Transparent,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable { activeTab = tab }
                                    .padding(horizontal = 12.dp)
                                    .testTag("settings_tab_${tab.name.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = null,
                                    tint = if (selected) accent else MutedSlate,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) CrispWhite else MutedSlate
                                )
                            }
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        // Live FPS badge inside settings
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ElevatedCard.copy(alpha = 0.7f))
                                .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text("LIVE PERFORMANCE", style = MaterialTheme.typography.labelSmall, color = MutedSlate)
                            Text(
                                text = "${state.telemetry.fps} FPS (${String.format("%.1f", state.telemetry.frameTimeMs)} ms)",
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = if (state.telemetry.fps >= 45) ThrottleEmerald else SignalAmber
                            )
                        }
                    }

                    // Right Scrollable Panel
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        when (activeTab) {
                            SettingsTab.DISPLAY -> DisplayTabContent(
                                settings = s,
                                onUpdateSettings = onUpdateSettings
                            )
                            SettingsTab.GRAPHICS -> GraphicsTabContent(
                                settings = s,
                                onSelectWeather = onSelectWeather,
                                onUpdateSettings = onUpdateSettings,
                                onOpenEnhancedGraphics = onOpenEnhancedGraphics
                            )
                            SettingsTab.CONTROLS -> ControlsTabContent(
                                state = state,
                                onUpdateSettings = onUpdateSettings,
                                onSelectControlScheme = onSelectControlScheme,
                                onUpdateTuning = onUpdateTuning,
                                onToggleAudio = onToggleAudio
                            )
                            SettingsTab.DEVELOPER -> DeveloperTabContent(
                                settings = s,
                                onSelectAtmosphere = onSelectAtmosphere,
                                onSelectWeather = onSelectWeather,
                                onUpdateSettings = onUpdateSettings
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DisplayTabContent(
    settings: GraphicsSettings,
    onUpdateSettings: ((GraphicsSettings) -> GraphicsSettings) -> Unit
) {
    SettingsSectionHeader("FRAME RATE & RESOLUTION")

    OptionGroupLabel("Target Frame Rate (FPS Cap)")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FpsLimit.entries.forEach { limit ->
            SettingsChip(
                label = limit.label,
                selected = settings.fpsLimit == limit,
                accentColor = ThrottleEmerald,
                modifier = Modifier
                    .weight(1f)
                    .testTag("fps_limit_${limit.name.lowercase()}"),
                onClick = { onUpdateSettings { it.copy(fpsLimit = limit) } }
            )
        }
    }

    OptionGroupLabel("Render Resolution Scale")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ResolutionScale.entries.forEach { res ->
            SettingsChip(
                label = res.label,
                selected = settings.resolutionScale == res,
                accentColor = ApexCyan,
                modifier = Modifier
                    .weight(1f)
                    .testTag("res_scale_${res.name.lowercase()}"),
                onClick = { onUpdateSettings { it.copy(resolutionScale = res) } }
            )
        }
    }
    Text(
        text = "Balanced (80%) lowers GPU pixel load and reduces device heating while keeping sharp car reflections.",
        style = MaterialTheme.typography.bodySmall,
        color = MutedSlate
    )

    SettingsSectionHeader("CAMERA & HUD")
    SettingsToggleRow(
        title = "Show FPS Counter",
        subtitle = "Display real-time frame rate badge on HUD",
        checked = settings.showFps,
        tag = "toggle_show_fps",
        onCheckedChange = { v -> onUpdateSettings { it.copy(showFps = v) } }
    )
    SettingsToggleRow(
        title = "Compact HUD",
        subtitle = "Small low-profile cockpit layout (default)",
        checked = settings.compactHud,
        tag = "toggle_compact_hud",
        onCheckedChange = { v -> onUpdateSettings { it.copy(compactHud = v) } }
    )
}

@Composable
private fun GraphicsTabContent(
    settings: GraphicsSettings,
    onSelectWeather: (WeatherDisaster) -> Unit,
    onUpdateSettings: ((GraphicsSettings) -> GraphicsSettings) -> Unit,
    onOpenEnhancedGraphics: () -> Unit
) {
    // Non-default Enhanced Graphics Studio launcher button
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        ApexOrange.copy(alpha = if (settings.enhancedGraphicsEnabled) 0.28f else 0.14f),
                        ApexCyan.copy(alpha = if (settings.enhancedGraphicsEnabled) 0.22f else 0.10f)
                    )
                )
            )
            .border(
                width = 1.5.dp,
                color = if (settings.enhancedGraphicsEnabled) ApexOrange else ApexCyan.copy(alpha = 0.65f),
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onOpenEnhancedGraphics)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("open_enhanced_graphics_button"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ApexOrange.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.AutoAwesome,
                    contentDescription = null,
                    tint = ApexOrange,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column {
                Text(
                    text = "ENHANCED GRAPHICS",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = CrispWhite
                )
                Text(
                    text = if (settings.enhancedGraphicsEnabled) {
                        "Active: ${settings.enhancedPreset.label} • PBR Clearcoat, God-Rays & Wet Roads"
                    } else {
                        "Open AAA Shaders: GTA VI Realism, PBR IBL, God-Rays, Wet Roads & Blur"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlate
                )
            }
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(if (settings.enhancedGraphicsEnabled) ThrottleEmerald.copy(alpha = 0.25f) else ElevatedCard)
                .border(
                    1.dp,
                    if (settings.enhancedGraphicsEnabled) ThrottleEmerald else BorderSubtle,
                    RoundedCornerShape(10.dp)
                )
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = if (settings.enhancedGraphicsEnabled) "CUSTOMIZE" else "OPEN",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (settings.enhancedGraphicsEnabled) ThrottleEmerald else ApexCyan
            )
        }
    }

    SettingsSectionHeader("WEATHER & DISASTER CONDITIONS")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        WeatherDisaster.entries.forEach { w ->
            val accent = when (w) {
                WeatherDisaster.CLEAR -> MutedSlate
                WeatherDisaster.RAIN -> ApexCyan
                WeatherDisaster.THUNDERSTORM -> SignalAmber
            }
            SettingsChip(
                label = w.shortLabel,
                selected = settings.weather == w,
                accentColor = accent,
                modifier = Modifier
                    .weight(1f)
                    .testTag("weather_option_${w.name.lowercase()}"),
                onClick = { onSelectWeather(w) }
            )
        }
    }
    Text(
        text = settings.weather.subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MutedSlate
    )

    SettingsSectionHeader("SHADOWS")
    SettingsToggleRow(
        title = "Real-Time Shadows",
        subtitle = "Directional sunlight shadow map across car, ramps & barriers",
        checked = settings.shadowsEnabled,
        tag = "toggle_shadows",
        onCheckedChange = { v -> onUpdateSettings { it.copy(shadowsEnabled = v) } }
    )

    if (settings.shadowsEnabled) {
        OptionGroupLabel("Shadow Map Resolution")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ShadowQuality.entries.forEach { q ->
                SettingsChip(
                    label = q.label,
                    selected = settings.shadowQuality == q,
                    accentColor = ApexOrange,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("shadow_quality_${q.name.lowercase()}"),
                    onClick = { onUpdateSettings { it.copy(shadowQuality = q) } }
                )
            }
        }
    }

    SettingsSectionHeader("LIGHTING & POST-PROCESSING")
    SettingsToggleRow(
        title = "Dynamic Lighting",
        subtitle = "Dual Ferrari headlight beams, brake tail glow & patrol strobe",
        checked = settings.dynamicLightingEnabled,
        tag = "toggle_dynamic_lighting",
        onCheckedChange = { v -> onUpdateSettings { it.copy(dynamicLightingEnabled = v) } }
    )
    SettingsToggleRow(
        title = "Bloom Glow",
        subtitle = "Soft radiant halo on sun disc, headlights & taillights",
        checked = settings.bloomEnabled,
        tag = "toggle_bloom",
        onCheckedChange = { v -> onUpdateSettings { it.copy(bloomEnabled = v) } }
    )
    if (settings.bloomEnabled) {
        SettingsSliderRow(
            label = "Bloom Intensity",
            valueText = "${(settings.bloomIntensity * 100f).roundToInt()}%",
            value = settings.bloomIntensity,
            range = 0.15f..1.20f,
            onValueChange = { v -> onUpdateSettings { it.copy(bloomIntensity = v) } }
        )
    }

    SettingsToggleRow(
        title = "Speed Motion Blur",
        subtitle = "Radial high-speed & drift-sweep blur on tarmac and horizon",
        checked = settings.motionBlurEnabled,
        tag = "toggle_motion_blur",
        onCheckedChange = { v -> onUpdateSettings { it.copy(motionBlurEnabled = v) } }
    )
    if (settings.motionBlurEnabled) {
        SettingsSliderRow(
            label = "Motion Blur Strength",
            valueText = "${(settings.motionBlurIntensity * 100f).roundToInt()}%",
            value = settings.motionBlurIntensity,
            range = 0.15f..1.20f,
            onValueChange = { v -> onUpdateSettings { it.copy(motionBlurIntensity = v) } }
        )
    }

    SettingsToggleRow(
        title = "Tire Smoke & Skid Marks",
        subtitle = "Render asphalt rubber marks and drift smoke particles",
        checked = settings.effectsEnabled,
        tag = "toggle_effects",
        onCheckedChange = { v -> onUpdateSettings { it.copy(effectsEnabled = v) } }
    )
}

@Composable
private fun ControlsTabContent(
    state: RacingUiState,
    onUpdateSettings: ((GraphicsSettings) -> GraphicsSettings) -> Unit,
    onSelectControlScheme: (ControlScheme) -> Unit,
    onUpdateTuning: ((TuningParams) -> TuningParams) -> Unit,
    onToggleAudio: (Boolean) -> Unit
) {
    val s = state.settings
    SettingsSectionHeader("STEERING & LAYOUT")
    OptionGroupLabel("Steering Scheme")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ControlScheme.entries.forEach { scheme ->
            SettingsChip(
                label = scheme.label,
                selected = state.controlScheme == scheme,
                accentColor = ApexCyan,
                modifier = Modifier.weight(1f),
                onClick = { onSelectControlScheme(scheme) }
            )
        }
    }

    OptionGroupLabel("On-Screen Button & Pedal Size")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ControlSize.entries.forEach { sz ->
            SettingsChip(
                label = sz.label,
                selected = s.controlSize == sz,
                accentColor = ApexOrange,
                modifier = Modifier
                    .weight(1f)
                    .testTag("control_size_${sz.name.lowercase()}"),
                onClick = { onUpdateSettings { it.copy(controlSize = sz) } }
            )
        }
    }

    SettingsSliderRow(
        label = "Steering Sensitivity",
        valueText = "${(state.tuning.steeringSensitivity * 100f).roundToInt()}%",
        value = state.tuning.steeringSensitivity,
        range = 0.65f..1.45f,
        onValueChange = { v -> onUpdateTuning { it.copy(steeringSensitivity = v) } }
    )
    SettingsSliderRow(
        label = "Tilt Sensitivity",
        valueText = "${(state.tuning.tiltSensitivity * 100f).roundToInt()}%",
        value = state.tuning.tiltSensitivity,
        range = 0.70f..1.80f,
        onValueChange = { v -> onUpdateTuning { it.copy(tiltSensitivity = v) } }
    )

    SettingsSectionHeader("CAMERA & FEEDBACK")
    SettingsToggleRow(
        title = "Invert Free-View Vertical Drag",
        subtitle = "Flip vertical pitch swipe direction for GTA orbit camera",
        checked = s.invertCameraY,
        tag = "toggle_invert_cam_y",
        onCheckedChange = { v -> onUpdateSettings { it.copy(invertCameraY = v) } }
    )
    SettingsToggleRow(
        title = "Haptic Button Feedback",
        subtitle = "Subtle tactile click when tapping pedals and steer arrows",
        checked = s.hapticsEnabled,
        tag = "toggle_haptics",
        onCheckedChange = { v -> onUpdateSettings { it.copy(hapticsEnabled = v) } }
    )
    SettingsToggleRow(
        title = "Engine & Tire Audio",
        subtitle = "Synthesized V12 exhaust and tire screech audio",
        checked = !state.isMuted,
        tag = "toggle_audio",
        onCheckedChange = onToggleAudio
    )
}

@Composable
private fun DeveloperTabContent(
    settings: GraphicsSettings,
    onSelectAtmosphere: (AtmospherePreset) -> Unit,
    onSelectWeather: (WeatherDisaster) -> Unit,
    onUpdateSettings: ((GraphicsSettings) -> GraphicsSettings) -> Unit
) {
    SettingsSectionHeader("WEATHER & DISASTER SIMULATION")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        WeatherDisaster.entries.forEach { w ->
            val accent = when (w) {
                WeatherDisaster.CLEAR -> MutedSlate
                WeatherDisaster.RAIN -> ApexCyan
                WeatherDisaster.THUNDERSTORM -> SignalAmber
            }
            SettingsChip(
                label = w.shortLabel,
                selected = settings.weather == w,
                accentColor = accent,
                modifier = Modifier
                    .weight(1f)
                    .testTag("dev_weather_option_${w.name.lowercase()}"),
                onClick = { onSelectWeather(w) }
            )
        }
    }

    SettingsSectionHeader("ATMOSPHERE & SKY PRESETS")
    Text(
        text = "Switch time-of-day sky dome, volumetric clouds, sun disc, and ambient lighting live.",
        style = MaterialTheme.typography.bodySmall,
        color = MutedSlate
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AtmospherePreset.entries.forEach { preset ->
            val selected = settings.atmosphere == preset
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected) SignalAmber.copy(alpha = 0.16f) else ElevatedCard)
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) SignalAmber else BorderSubtle,
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clickable { onSelectAtmosphere(preset) }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("atmosphere_${preset.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(preset.zenithR, preset.zenithG, preset.zenithB),
                                    Color(preset.midR, preset.midG, preset.midB),
                                    Color(preset.horizonR, preset.horizonG, preset.horizonB)
                                )
                            )
                        )
                        .border(1.dp, CrispWhite.copy(alpha = 0.5f), CircleShape)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) CrispWhite else CrispWhite.copy(alpha = 0.88f)
                    )
                    Text(
                        text = preset.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlate
                    )
                }
            }
        }
    }

    SettingsSectionHeader("SOLAR & FOG OVERRIDES")
    SettingsSliderRow(
        label = "Sun Elevation Angle",
        valueText = "${settings.sunElevationDeg.roundToInt()}°",
        value = settings.sunElevationDeg,
        range = 4f..82f,
        onValueChange = { v -> onUpdateSettings { it.copy(sunElevationDeg = v) } }
    )
    SettingsSliderRow(
        label = "Sun Direction (Azimuth)",
        valueText = "${settings.sunAzimuthDeg.roundToInt()}°",
        value = settings.sunAzimuthDeg,
        range = 0f..360f,
        onValueChange = { v -> onUpdateSettings { it.copy(sunAzimuthDeg = v) } }
    )
    SettingsSliderRow(
        label = "Atmospheric Haze / Fog",
        valueText = "${(settings.fogDensity * 100f).roundToInt()}%",
        value = settings.fogDensity,
        range = 0.10f..2.00f,
        onValueChange = { v -> onUpdateSettings { it.copy(fogDensity = v) } }
    )

    SettingsSectionHeader("DEVELOPER DIAGNOSTICS")
    SettingsToggleRow(
        title = "Show Frame Time (ms)",
        subtitle = "Display exact render frame time alongside FPS on HUD",
        checked = settings.showDebugStats,
        tag = "toggle_debug_stats",
        onCheckedChange = { v -> onUpdateSettings { it.copy(showDebugStats = v) } }
    )
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        color = ApexCyan,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun OptionGroupLabel(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium,
        color = CrispWhite
    )
}

@Composable
private fun SettingsChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accentColor.copy(alpha = 0.22f) else ElevatedCard)
            .border(
                width = 1.5.dp,
                color = if (selected) accentColor else BorderSubtle,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (selected) CrispWhite else MutedSlate,
            maxLines = 1
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ElevatedCard.copy(alpha = 0.72f))
            .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(tag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, color = CrispWhite)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MutedSlate)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = CrispWhite,
                checkedTrackColor = ApexOrange,
                uncheckedThumbColor = MutedSlate,
                uncheckedTrackColor = ObsidianBg
            )
        )
    }
}

@Composable
private fun SettingsSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ElevatedCard.copy(alpha = 0.55f))
            .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge, color = CrispWhite)
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                color = ApexOrange
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = ApexOrange,
                activeTrackColor = ApexOrange,
                inactiveTrackColor = BorderSubtle
            )
        )
    }
}
