package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.physics.AtmospherePreset
import com.example.physics.EnhancedGraphicsPreset
import com.example.physics.GraphicsSettings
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

@Composable
fun EnhancedGraphicsOverlay(
    settings: GraphicsSettings,
    onClose: () -> Unit,
    onSelectPreset: (EnhancedGraphicsPreset) -> Unit,
    onSelectAtmosphere: (AtmospherePreset) -> Unit,
    onSelectWeather: (WeatherDisaster) -> Unit,
    onUpdateSettings: ((GraphicsSettings) -> GraphicsSettings) -> Unit
) {
    BackHandler(onBack = onClose)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable(onClick = onClose),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 18.dp, vertical = 12.dp)
                .widthIn(max = 760.dp)
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
                .clickable(enabled = false, onClick = {}),
            shape = RoundedCornerShape(24.dp),
            color = TelemetrySurface.copy(alpha = 0.98f),
            tonalElevation = 12.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    ApexOrange.copy(alpha = 0.16f),
                                    ApexCyan.copy(alpha = 0.10f),
                                    Color.Transparent
                                )
                            )
                        )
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
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ApexOrange.copy(alpha = 0.22f))
                                .border(1.dp, ApexOrange.copy(alpha = 0.7f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = AppIcons.AutoAwesome,
                                contentDescription = null,
                                tint = ApexOrange,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "ENHANCED GRAPHICS STUDIO",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = CrispWhite
                            )
                            Text(
                                text = "GTA VI AAA Shaders, PBR Clearcoat, God-Rays, Wet Roads & Blur",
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
                            onClick = { onSelectPreset(EnhancedGraphicsPreset.STANDARD) },
                            modifier = Modifier.testTag("enhanced_gfx_reset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = ApexCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Standard", color = ApexCyan, style = MaterialTheme.typography.labelLarge)
                        }
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("close_enhanced_gfx_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close enhanced graphics",
                                tint = CrispWhite
                            )
                        }
                    }
                }

                HorizontalDivider(color = BorderSubtle.copy(alpha = 0.7f))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Master Enable / Live Summary Card
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (settings.enhancedGraphicsEnabled) {
                                    ThrottleEmerald.copy(alpha = 0.14f)
                                } else {
                                    ElevatedCard.copy(alpha = 0.72f)
                                }
                            )
                            .border(
                                width = 1.5.dp,
                                color = if (settings.enhancedGraphicsEnabled) ThrottleEmerald else BorderSubtle,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable {
                                onUpdateSettings { cur ->
                                    val next = !cur.enhancedGraphicsEnabled
                                    if (next && cur.enhancedPreset == EnhancedGraphicsPreset.STANDARD &&
                                        cur.contrast == 1.0f && !cur.roadReflectionsEnabled && !cur.realisticLightingEnabled
                                    ) {
                                        cur.withEnhancedPreset(EnhancedGraphicsPreset.GTA_VI_REALISM)
                                    } else {
                                        cur.copy(enhancedGraphicsEnabled = next)
                                    }
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("toggle_enhanced_gfx_master"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (settings.enhancedGraphicsEnabled) ThrottleEmerald else MutedSlate)
                                )
                                Text(
                                    text = if (settings.enhancedGraphicsEnabled) {
                                        "AAA ENHANCED ACTIVE • ${settings.enhancedPreset.label}"
                                    } else {
                                        "ENHANCED PIPELINE OFF (DEFAULT STANDARD)"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = CrispWhite
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "PBR ${if (settings.realisticLightingEnabled) "ON" else "OFF"}  •  Shafts ${(settings.sunShaftsStrength * 100f).roundToInt()}%  •  Bloom ${if (settings.bloomEnabled) "${(settings.bloomIntensity * 100f).roundToInt()}%" else "OFF"}  •  Wet Roads ${if (settings.roadReflectionsEnabled) "${(settings.roadReflectionStrength * 100f).roundToInt()}%" else "OFF"}",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = MutedSlate
                            )
                        }
                        Switch(
                            checked = settings.enhancedGraphicsEnabled,
                            onCheckedChange = { enabled ->
                                onUpdateSettings { cur ->
                                    if (enabled && cur.enhancedPreset == EnhancedGraphicsPreset.STANDARD &&
                                        cur.contrast == 1.0f && !cur.roadReflectionsEnabled && !cur.realisticLightingEnabled
                                    ) {
                                        cur.withEnhancedPreset(EnhancedGraphicsPreset.GTA_VI_REALISM)
                                    } else {
                                        cur.copy(enhancedGraphicsEnabled = enabled)
                                    }
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = CrispWhite,
                                checkedTrackColor = ThrottleEmerald,
                                uncheckedThumbColor = MutedSlate,
                                uncheckedTrackColor = ObsidianBg
                            )
                        )
                    }

                    // Combination Presets
                    EnhSectionHeader("CURATED GRAPHICS COMBINATIONS")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EnhancedGraphicsPreset.entries.forEach { preset ->
                            val selected = settings.enhancedPreset == preset &&
                                (preset == EnhancedGraphicsPreset.STANDARD || settings.enhancedGraphicsEnabled)
                            val accent = when (preset) {
                                EnhancedGraphicsPreset.STANDARD -> MutedSlate
                                EnhancedGraphicsPreset.GTA_VI_REALISM -> ApexCyan
                                EnhancedGraphicsPreset.CINEMATIC -> ApexOrange
                                EnhancedGraphicsPreset.WET_ASPHALT -> ApexCyan
                                EnhancedGraphicsPreset.ULTRA_HDR -> SignalAmber
                                EnhancedGraphicsPreset.HIGH_CONTRAST -> ThrottleEmerald
                            }
                            Column(
                                modifier = Modifier
                                    .width(156.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) accent.copy(alpha = 0.22f) else ElevatedCard)
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) accent else BorderSubtle,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable { onSelectPreset(preset) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("enhanced_preset_${preset.name.lowercase()}"),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) CrispWhite else CrispWhite.copy(alpha = 0.85f),
                                    maxLines = 1
                                )
                                Text(
                                    text = preset.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontSize = 10.sp,
                                    lineHeight = 13.sp,
                                    color = MutedSlate,
                                    maxLines = 2
                                )
                            }
                        }
                    }

                    // Time of Day quick-strip (Dusk default + overhauled atmospheric timelines)
                    EnhSectionHeader("SKY & TIME-OF-DAY SHADERS")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AtmospherePreset.entries.forEach { atmo ->
                            val selected = settings.atmosphere == atmo
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) SignalAmber.copy(alpha = 0.20f) else ElevatedCard)
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) SignalAmber else BorderSubtle,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { onSelectAtmosphere(atmo) }
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                                    .testTag("enhanced_atmo_${atmo.name.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(
                                                    Color(atmo.zenithR, atmo.zenithG, atmo.zenithB),
                                                    Color(atmo.horizonR, atmo.horizonG, atmo.horizonB)
                                                )
                                            )
                                        )
                                        .border(1.dp, CrispWhite.copy(alpha = 0.55f), CircleShape)
                                )
                                Text(
                                    text = atmo.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) CrispWhite else MutedSlate
                                )
                            }
                        }
                    }

                    // Weather & Disaster selector (Rain, Disaster Storm, Clear)
                    EnhSectionHeader("DISASTER & WEATHER CONDITIONS")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WeatherDisaster.entries.forEach { w ->
                            val selected = settings.weather == w
                            val accent = when (w) {
                                WeatherDisaster.CLEAR -> MutedSlate
                                WeatherDisaster.RAIN -> ApexCyan
                                WeatherDisaster.THUNDERSTORM -> SignalAmber
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) accent.copy(alpha = 0.22f) else ElevatedCard)
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) accent else BorderSubtle,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { onSelectWeather(w) }
                                    .padding(horizontal = 10.dp)
                                    .testTag("enhanced_weather_${w.name.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = AppIcons.WaterDrop,
                                    contentDescription = null,
                                    tint = if (selected) accent else MutedSlate,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = w.shortLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) CrispWhite else MutedSlate,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // AAA Realism Shaders (Settings-Only)
                    EnhSectionHeader("AAA REALISM SHADERS (SETTINGS ONLY)")
                    EnhToggleRow(
                        title = "PBR Clearcoat & Sky IBL Reflections",
                        subtitle = "Schlick Fresnel reflections, glossy car clearcoat & 4-tap PCF soft shadows",
                        checked = settings.realisticLightingEnabled,
                        tag = "toggle_realistic_lighting",
                        onCheckedChange = { v ->
                            onUpdateSettings { it.copy(enhancedGraphicsEnabled = true, realisticLightingEnabled = v) }
                        }
                    )
                    EnhToggleRow(
                        title = "Volumetric Aerial Haze & ACES Filmic",
                        subtitle = "Mie directional solar haze scattering, horizon mist & cinema tone curve",
                        checked = settings.volumetricAtmosphereEnabled,
                        tag = "toggle_volumetric_atmosphere",
                        onCheckedChange = { v ->
                            onUpdateSettings { it.copy(enhancedGraphicsEnabled = true, volumetricAtmosphereEnabled = v) }
                        }
                    )
                    EnhSliderRow(
                        label = "Volumetric Sun Shafts (God-Rays)",
                        valueText = "${(settings.sunShaftsStrength * 100f).roundToInt()}%",
                        value = settings.sunShaftsStrength,
                        range = 0.0f..1.00f,
                        accent = SignalAmber,
                        tag = "slider_sun_shafts",
                        onValueChange = { v ->
                            onUpdateSettings { it.copy(enhancedGraphicsEnabled = true, sunShaftsStrength = v) }
                        }
                    )
                    EnhToggleRow(
                        title = "Asphalt Micro-Detail & Under-Car AO",
                        subtitle = "Procedural road aggregate grain, surface normal relief & grounded chassis AO",
                        checked = settings.surfaceDetailEnabled,
                        tag = "toggle_surface_detail",
                        onCheckedChange = { v ->
                            onUpdateSettings { it.copy(enhancedGraphicsEnabled = true, surfaceDetailEnabled = v) }
                        }
                    )
                    EnhSliderRow(
                        label = "Optical CAS Sharpening",
                        valueText = "${(settings.sharpness * 100f).roundToInt()}%",
                        value = settings.sharpness,
                        range = 0.0f..1.00f,
                        accent = ApexCyan,
                        tag = "slider_optical_sharpness",
                        onValueChange = { v ->
                            onUpdateSettings { it.copy(enhancedGraphicsEnabled = true, sharpness = v) }
                        }
                    )
                    EnhSliderRow(
                        label = "Lens Chromatic Aberration",
                        valueText = "${(settings.chromaticAberration * 100f).roundToInt()}%",
                        value = settings.chromaticAberration,
                        range = 0.0f..1.00f,
                        accent = ApexOrange,
                        tag = "slider_chromatic_aberration",
                        onValueChange = { v ->
                            onUpdateSettings { it.copy(enhancedGraphicsEnabled = true, chromaticAberration = v) }
                        }
                    )

                    // Color Grading & Contrast
                    EnhSectionHeader("TONE, CONTRAST & COLOR GRADING")
                    EnhSliderRow(
                        label = "Contrast",
                        valueText = "${(settings.contrast * 100f).roundToInt()}%",
                        value = settings.contrast,
                        range = 0.70f..1.45f,
                        accent = ApexOrange,
                        tag = "slider_contrast",
                        onValueChange = { v ->
                            onUpdateSettings { it.copy(enhancedGraphicsEnabled = true, contrast = v) }
                        }
                    )
                    EnhSliderRow(
                        label = "Color Saturation / Vibrance",
                        valueText = "${(settings.saturation * 100f).roundToInt()}%",
                        value = settings.saturation,
                        range = 0.55f..1.50f,
                        accent = ApexCyan,
                        tag = "slider_saturation",
                        onValueChange = { v ->
                            onUpdateSettings { it.copy(enhancedGraphicsEnabled = true, saturation = v) }
                        }
                    )
                    EnhSliderRow(
                        label = "Exposure & Brightness",
                        valueText = "${(settings.exposure * 100f).roundToInt()}%",
                        value = settings.exposure,
                        range = 0.75f..1.40f,
                        accent = SignalAmber,
                        tag = "slider_exposure",
                        onValueChange = { v ->
                            onUpdateSettings { it.copy(enhancedGraphicsEnabled = true, exposure = v) }
                        }
                    )
                    EnhSliderRow(
                        label = "Cinematic Edge Vignette",
                        valueText = "${(settings.vignetteIntensity * 100f).roundToInt()}%",
                        value = settings.vignetteIntensity,
                        range = 0.0f..0.70f,
                        accent = ApexOrange,
                        tag = "slider_vignette",
                        onValueChange = { v ->
                            onUpdateSettings { it.copy(enhancedGraphicsEnabled = true, vignetteIntensity = v) }
                        }
                    )

                    // Reflections & Bloom
                    EnhSectionHeader("ROAD REFLECTIONS & BLOOM")
                    EnhToggleRow(
                        title = "Wet Asphalt & Road Reflections",
                        subtitle = "Glossy rain puddles reflecting sky dome, sunset sun & dynamic headlights",
                        checked = settings.roadReflectionsEnabled,
                        tag = "toggle_road_reflections",
                        onCheckedChange = { v ->
                            onUpdateSettings {
                                it.copy(
                                    enhancedGraphicsEnabled = true,
                                    roadReflectionsEnabled = v,
                                    roadReflectionStrength = if (v && it.roadReflectionStrength < 0.25f) 0.72f else it.roadReflectionStrength
                                )
                            }
                        }
                    )
                    if (settings.roadReflectionsEnabled) {
                        EnhSliderRow(
                            label = "Reflection Gloss & Wetness",
                            valueText = "${(settings.roadReflectionStrength * 100f).roundToInt()}%",
                            value = settings.roadReflectionStrength,
                            range = 0.15f..1.00f,
                            accent = ApexCyan,
                            tag = "slider_road_reflection_strength",
                            onValueChange = { v ->
                                onUpdateSettings {
                                    it.copy(
                                        enhancedGraphicsEnabled = true,
                                        roadReflectionsEnabled = true,
                                        roadReflectionStrength = v
                                    )
                                }
                            }
                        )
                    }

                    EnhToggleRow(
                        title = "Radiant Bloom Effect",
                        subtitle = "Soft glowing halation around sun disc, car headlights & explosions",
                        checked = settings.bloomEnabled,
                        tag = "toggle_enhanced_bloom",
                        onCheckedChange = { v ->
                            onUpdateSettings { it.copy(bloomEnabled = v) }
                        }
                    )
                    if (settings.bloomEnabled) {
                        EnhSliderRow(
                            label = "Bloom Intensity",
                            valueText = "${(settings.bloomIntensity * 100f).roundToInt()}%",
                            value = settings.bloomIntensity,
                            range = 0.15f..1.30f,
                            accent = SignalAmber,
                            tag = "slider_enhanced_bloom_intensity",
                            onValueChange = { v ->
                                onUpdateSettings { it.copy(bloomEnabled = true, bloomIntensity = v) }
                            }
                        )
                    }

                    // Motion Blur & Dynamic Lighting
                    EnhSectionHeader("OPTICAL MOTION BLUR & LIGHTING")
                    EnhToggleRow(
                        title = "Speed & Free-Orbit Motion Blur",
                        subtitle = "Directional streaks on road & horizon during speed runs, drifts & camera sweeps",
                        checked = settings.motionBlurEnabled,
                        tag = "toggle_enhanced_motion_blur",
                        onCheckedChange = { v ->
                            onUpdateSettings { it.copy(motionBlurEnabled = v) }
                        }
                    )
                    if (settings.motionBlurEnabled) {
                        EnhSliderRow(
                            label = "Motion Blur Strength",
                            valueText = "${(settings.motionBlurIntensity * 100f).roundToInt()}%",
                            value = settings.motionBlurIntensity,
                            range = 0.15f..1.40f,
                            accent = ThrottleEmerald,
                            tag = "slider_enhanced_motion_blur_intensity",
                            onValueChange = { v ->
                                onUpdateSettings { it.copy(motionBlurEnabled = true, motionBlurIntensity = v) }
                            }
                        )
                    }

                    EnhToggleRow(
                        title = "Dynamic Headlights & Patrol Strobe",
                        subtitle = "Project real-time headlights, brake tail pools & siren bounce onto wet roads",
                        checked = settings.dynamicLightingEnabled,
                        tag = "toggle_enhanced_dyn_lighting",
                        onCheckedChange = { v ->
                            onUpdateSettings { it.copy(dynamicLightingEnabled = v) }
                        }
                    )
                    EnhToggleRow(
                        title = "Real-Time Directional Shadows",
                        subtitle = "Cast high-detail sunlight shadows under car, buildings & Trevor",
                        checked = settings.shadowsEnabled,
                        tag = "toggle_enhanced_shadows",
                        onCheckedChange = { v ->
                            onUpdateSettings { it.copy(shadowsEnabled = v) }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun EnhSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        color = ApexCyan,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun EnhToggleRow(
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
private fun EnhSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    tag: String,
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
                fontFamily = JetBrainsMonoFamily,
                color = accent
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.testTag(tag),
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = BorderSubtle
            )
        )
    }
}
