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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.physics.CarLivery
import com.example.physics.CarPreset
import com.example.physics.ControlScheme
import com.example.physics.DriveMode
import com.example.physics.TuningParams
import com.example.ui.theme.ApexCyan
import com.example.ui.theme.ApexOrange
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElevatedCard
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.TelemetrySurface
import com.example.ui.theme.ThrottleEmerald
import kotlin.math.roundToInt

@Composable
fun TuningOverlay(
    state: RacingUiState,
    onClose: () -> Unit,
    onSelectCarPreset: (CarPreset) -> Unit,
    onSummonCar: (CarPreset) -> Unit,
    onSelectDriveMode: (DriveMode) -> Unit,
    onSelectControlScheme: (ControlScheme) -> Unit,
    onSelectLivery: (CarLivery) -> Unit,
    onUpdateTuning: ((TuningParams) -> TuningParams) -> Unit,
    onResetDefaults: () -> Unit
) {
    BackHandler(onBack = onClose)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.58f))
            .clickable(onClick = onClose),
        contentAlignment = Alignment.CenterEnd
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth(0.90f)
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(12.dp)
                .clickable(enabled = false, onClick = {}),
            shape = RoundedCornerShape(24.dp),
            color = TelemetrySurface.copy(alpha = 0.96f),
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "GARAGE & CHASSIS",
                            style = MaterialTheme.typography.titleMedium,
                            color = CrispWhite
                        )
                        Text(
                            text = "Switch supercars, summon & adjust wheels",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlate
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("close_tuning_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close setup",
                            tint = CrispWhite
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Garage & Summon
                    SectionLabel("GARAGE & SUMMON")
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(CarPreset.entries) { preset ->
                            val selected = state.tuning.carPreset == preset
                            CarPresetCard(
                                preset = preset,
                                selected = selected,
                                onClick = { onSelectCarPreset(preset) }
                            )
                        }
                    }

                    Button(
                        onClick = { onSummonCar(state.tuning.carPreset) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("summon_car_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ThrottleEmerald,
                            contentColor = Color(0xFF07120C)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DirectionsCar,
                            contentDescription = "Summon selected car",
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Summon ${state.tuning.carPreset.shortName}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Wheel Adjust
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionLabel("WHEEL ADJUST")
                        TextButton(
                            onClick = {
                                onUpdateTuning {
                                    it.copy(
                                        wheelTrackOffset = 0f,
                                        wheelRideHeight = 0f,
                                        wheelScale = 1f,
                                        wheelLongOffset = 0f
                                    )
                                }
                            },
                            modifier = Modifier.testTag("reset_wheels_button")
                        ) {
                            Text("Reset Stance", color = ApexCyan)
                        }
                    }

                    FormattedSlider(
                        label = "Track Width",
                        valueText = formatSignedMm(state.tuning.wheelTrackOffset),
                        value = state.tuning.wheelTrackOffset,
                        range = -0.12f..0.18f,
                        accent = ApexCyan,
                        modifier = Modifier.testTag("wheel_track_slider"),
                        onValueChange = { v -> onUpdateTuning { it.copy(wheelTrackOffset = v) } }
                    )
                    FormattedSlider(
                        label = "Ride Height",
                        valueText = formatSignedMm(state.tuning.wheelRideHeight),
                        value = state.tuning.wheelRideHeight,
                        range = -0.06f..0.14f,
                        accent = ApexCyan,
                        modifier = Modifier.testTag("wheel_height_slider"),
                        onValueChange = { v -> onUpdateTuning { it.copy(wheelRideHeight = v) } }
                    )
                    FormattedSlider(
                        label = "Wheel Size",
                        valueText = "${(state.tuning.wheelScale * 100f).roundToInt()}%",
                        value = state.tuning.wheelScale,
                        range = 0.82f..1.25f,
                        accent = ApexCyan,
                        modifier = Modifier.testTag("wheel_size_slider"),
                        onValueChange = { v -> onUpdateTuning { it.copy(wheelScale = v) } }
                    )
                    FormattedSlider(
                        label = "Axle Stance",
                        valueText = formatSignedMm(state.tuning.wheelLongOffset),
                        value = state.tuning.wheelLongOffset,
                        range = -0.12f..0.12f,
                        accent = ApexCyan,
                        modifier = Modifier.testTag("wheel_stance_slider"),
                        onValueChange = { v -> onUpdateTuning { it.copy(wheelLongOffset = v) } }
                    )

                    // Drive Mode
                    SectionLabel("HANDLING PRESET")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DriveMode.entries.forEach { mode ->
                            val selected = state.driveMode == mode
                            SelectableChip(
                                label = mode.label,
                                selected = selected,
                                accentColor = ApexOrange,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("drive_mode_${mode.name.lowercase()}"),
                                onClick = { onSelectDriveMode(mode) }
                            )
                        }
                    }
                    Text(
                        text = state.driveMode.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlate
                    )

                    // Control Scheme
                    SectionLabel("STEERING INPUT")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ControlScheme.entries.forEach { scheme ->
                            val selected = state.controlScheme == scheme
                            SelectableChip(
                                label = scheme.label,
                                selected = selected,
                                accentColor = ApexCyan,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("control_scheme_${scheme.name.lowercase()}"),
                                onClick = { onSelectControlScheme(scheme) }
                            )
                        }
                    }

                    // Ferrari F50 Livery
                    if (state.tuning.carPreset == CarPreset.FERRARI_F50) {
                        SectionLabel("FERRARI F50 FINISH")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CarLivery.entries.forEach { livery ->
                                val selected = state.livery == livery
                                val swatchColor = Color(livery.primaryR, livery.primaryG, livery.primaryB)
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) CrispWhite else BorderSubtle,
                                            shape = CircleShape
                                        )
                                        .clickable { onSelectLivery(livery) }
                                        .testTag("livery_${livery.name.lowercase()}")
                                )
                            }
                        }
                    }

                    // Physics & Sensitivity Sliders
                    SectionLabel("TUNING")
                    TuningSlider(
                        label = "Engine Power",
                        value = state.tuning.powerMultiplier,
                        range = 0.70f..1.40f,
                        onValueChange = { v -> onUpdateTuning { it.copy(powerMultiplier = v) } }
                    )
                    TuningSlider(
                        label = "Tire Grip",
                        value = state.tuning.gripMultiplier,
                        range = 0.70f..1.35f,
                        onValueChange = { v -> onUpdateTuning { it.copy(gripMultiplier = v) } }
                    )
                    TuningSlider(
                        label = "Steering Response",
                        value = state.tuning.steeringSensitivity,
                        range = 0.65f..1.45f,
                        onValueChange = { v -> onUpdateTuning { it.copy(steeringSensitivity = v) } }
                    )
                    TuningSlider(
                        label = "Suspension Stiffness",
                        value = state.tuning.suspensionStiffness,
                        range = 0.70f..1.50f,
                        onValueChange = { v -> onUpdateTuning { it.copy(suspensionStiffness = v) } }
                    )
                    if (state.controlScheme == ControlScheme.TILT) {
                        TuningSlider(
                            label = "Tilt Sensitivity",
                            value = state.tuning.tiltSensitivity,
                            range = 0.70f..1.80f,
                            onValueChange = { v -> onUpdateTuning { it.copy(tiltSensitivity = v) } }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onResetDefaults,
                        modifier = Modifier.testTag("reset_tuning_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = ApexCyan
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reset Defaults", color = ApexCyan)
                    }
                }
            }
        }
    }
}

@Composable
private fun CarPresetCard(
    preset: CarPreset,
    selected: Boolean,
    onClick: () -> Unit
) {
    val accent = Color(preset.accentR, preset.accentG, preset.accentB)
    Column(
        modifier = Modifier
            .width(152.dp)
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) ApexOrange.copy(alpha = 0.20f) else ElevatedCard)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) ApexOrange else BorderSubtle,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("car_preset_${preset.name.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(accent)
                    .border(1.dp, CrispWhite.copy(alpha = 0.5f), CircleShape)
            )
            Text(
                text = preset.shortName,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = CrispWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = preset.tagline,
            style = MaterialTheme.typography.bodySmall,
            color = MutedSlate,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatSignedMm(meters: Float): String {
    val mm = (meters * 1000f).roundToInt()
    return if (mm > 0) "+${mm} mm" else "${mm} mm"
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MutedSlate
    )
}

@Composable
private fun SelectableChip(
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
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (selected) CrispWhite else MutedSlate
        )
    }
}

@Composable
private fun FormattedSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    modifier: Modifier = Modifier,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge, color = CrispWhite)
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                color = accent
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = modifier,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = BorderSubtle
            )
        )
    }
}

@Composable
private fun TuningSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    FormattedSlider(
        label = label,
        valueText = "${(value * 100f).roundToInt()}%",
        value = value,
        range = range,
        accent = ApexOrange,
        onValueChange = onValueChange
    )
}
