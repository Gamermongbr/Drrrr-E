package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import com.example.ui.theme.AppIcons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.physics.CarPreset
import com.example.physics.ControlScheme
import com.example.physics.PlayerMode
import com.example.physics.TelemetryState
import com.example.physics.WeaponType
import com.example.physics.WeatherDisaster
import com.example.physics.WorldMode
import com.example.ui.theme.ApexCyan
import com.example.ui.theme.ApexOrange
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BrakeCrimson
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TelemetrySurfaceGlass
import com.example.ui.theme.ThrottleEmerald

@Composable
fun RacingHudOverlay(
    state: RacingUiState,
    onCycleControls: () -> Unit,
    onCycleDriveMode: () -> Unit,
    onToggleMute: () -> Unit,
    onResetCar: () -> Unit,
    onOpenTuning: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenWorldBuilder: () -> Unit,
    onToggleWorldMode: () -> Unit,
    onCycleWeather: () -> Unit,
    onToggleSiren: () -> Unit,
    onCalibrateTilt: () -> Unit,
    onToggleEnterExitCar: () -> Unit,
    onSummonCar: () -> Unit,
    onLeftSteerChanged: (Boolean) -> Unit,
    onRightSteerChanged: (Boolean) -> Unit,
    onThrottleChanged: (Float) -> Unit,
    onBrakeChanged: (Float) -> Unit,
    onHandbrakeChanged: (Boolean) -> Unit,
    onCharJoystickChanged: (Float, Float) -> Unit,
    onCharRunChanged: (Boolean) -> Unit,
    onCharFireChanged: (Boolean) -> Unit,
    onCharJump: () -> Unit,
    onCharReload: () -> Unit,
    onOpenWeaponWheel: () -> Unit,
    onSelectWeapon: (WeaponType) -> Unit,
    onCloseWeaponWheel: () -> Unit,
    onFreeCameraDrag: (Float, Float) -> Unit,
    onFreeCameraZoom: (Float) -> Unit,
    onResetFreeCamera: () -> Unit
) {
    val t = state.telemetry
    val cfg = state.settings
    val controlScale = cfg.controlSize.scale
    val isDriving = state.playerMode == PlayerMode.DRIVING

    Box(modifier = Modifier.fillMaxSize()) {
        // Full-screen background GTA Free-View gesture layer (behind buttons & pedals)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        if (pan.x != 0f || pan.y != 0f) {
                            onFreeCameraDrag(pan.x, pan.y)
                        }
                        if (zoom < 0.995f || zoom > 1.005f) {
                            onFreeCameraZoom(zoom)
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { onResetFreeCamera() }
                    )
                }
        )

        // Subtle tactical aiming reticle when Trevor holds a firearm
        val hasFirearm = !isDriving && (
            state.equippedWeapon == WeaponType.PISTOL ||
                state.equippedWeapon == WeaponType.ASSAULT_RIFLE ||
                state.equippedWeapon == WeaponType.SHOTGUN
            )
        if (hasFirearm && !state.isWeaponWheelOpen) {
            Canvas(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(28.dp)
            ) {
                val c = Offset(size.width * 0.5f, size.height * 0.5f)
                val gap = 4.dp.toPx()
                val arm = 8.dp.toPx()
                val retColor = CrispWhite.copy(alpha = 0.72f)
                drawLine(retColor, Offset(c.x - arm, c.y), Offset(c.x - gap, c.y), 1.6.dp.toPx(), StrokeCap.Round)
                drawLine(retColor, Offset(c.x + gap, c.y), Offset(c.x + arm, c.y), 1.6.dp.toPx(), StrokeCap.Round)
                drawLine(retColor, Offset(c.x, c.y - arm), Offset(c.x, c.y - gap), 1.6.dp.toPx(), StrokeCap.Round)
                drawLine(retColor, Offset(c.x, c.y + gap), Offset(c.x, c.y + arm), 1.6.dp.toPx(), StrokeCap.Round)
                drawCircle(ApexOrange.copy(alpha = 0.90f), 1.8.dp.toPx(), c)
            }
        }

        val compact = cfg.compactHud
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(
                    horizontal = if (compact) 10.dp else 16.dp,
                    vertical = if (compact) 4.dp else 10.dp
                )
        ) {
            // TOP BAR: Small compact cockpit / character & world controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isDriving) {
                        HudPillButton(
                            label = state.driveMode.label,
                            accent = ApexOrange,
                            compact = compact,
                            tag = "drive_mode_pill",
                            onClick = onCycleDriveMode
                        )
                        HudPillButton(
                            label = if (compact && state.controlScheme == ControlScheme.BUTTONS) "TAP" else state.controlScheme.label,
                            accent = ApexCyan,
                            compact = compact,
                            tag = "control_mode_pill",
                            onClick = onCycleControls
                        )
                    } else {
                        BadgeChip(text = "TREVOR", accent = ApexCyan, compact = compact)
                    }
                    HudActionPill(
                        icon = AppIcons.Construction,
                        label = "BUILD",
                        accent = ThrottleEmerald,
                        compact = compact,
                        contentDescription = stringResource(R.string.cd_open_world_builder),
                        tag = "open_world_builder_button",
                        onClick = onOpenWorldBuilder
                    )
                    if (state.customWorld.roads.isNotEmpty() || state.customWorld.buildings.isNotEmpty() || state.worldMode == WorldMode.CUSTOM_WORLD) {
                        HudPillButton(
                            label = if (state.worldMode == WorldMode.CUSTOM_WORLD) "MY WORLD" else "TEST",
                            accent = if (state.worldMode == WorldMode.CUSTOM_WORLD) ThrottleEmerald else MutedSlate,
                            compact = compact,
                            tag = "toggle_world_mode_pill",
                            onClick = onToggleWorldMode
                        )
                    }
                    val weatherAccent = when (cfg.weather) {
                        WeatherDisaster.CLEAR -> MutedSlate
                        WeatherDisaster.RAIN -> ApexCyan
                        WeatherDisaster.THUNDERSTORM -> SignalAmber
                    }
                    HudPillButton(
                        label = cfg.weather.shortLabel,
                        accent = weatherAccent,
                        compact = compact,
                        tag = "weather_disaster_pill",
                        onClick = onCycleWeather
                    )
                    if (isDriving && state.tuning.carPreset == CarPreset.FERRARI_F50) {
                        HudPillButton(
                            label = "SIREN",
                            accent = if (state.isSirenActive) BrakeCrimson else MutedSlate,
                            compact = compact,
                            tag = "patrol_siren_pill",
                            onClick = onToggleSiren
                        )
                    }
                }

                // Live status badges (Airborne / Drift / Character State / FPS)
                StatusBadges(
                    telemetry = t,
                    isDriving = isDriving,
                    showFps = cfg.showFps,
                    compactHud = compact,
                    showDebugStats = cfg.showDebugStats
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isDriving) {
                        HudActionPill(
                            icon = Icons.AutoMirrored.Rounded.ExitToApp,
                            label = if (compact) "EXIT" else "GET OUT",
                            accent = ApexOrange,
                            compact = compact,
                            contentDescription = stringResource(R.string.cd_exit_car),
                            tag = "exit_car_button",
                            onClick = onToggleEnterExitCar
                        )
                    } else {
                        HudActionPill(
                            icon = AppIcons.DirectionsCar,
                            label = if (compact) "SUMMON" else "SUMMON CAR",
                            accent = ThrottleEmerald,
                            compact = compact,
                            contentDescription = stringResource(R.string.cd_summon_car),
                            tag = "hud_summon_car_button",
                            onClick = onSummonCar
                        )
                    }
                    HudIconPill(
                        icon = Icons.Rounded.Refresh,
                        label = if (compact) null else "RESET",
                        compact = compact,
                        contentDescription = stringResource(R.string.cd_reset_car),
                        tag = "reset_car_button",
                        onClick = onResetCar
                    )
                    HudIconPill(
                        icon = if (state.isMuted) AppIcons.VolumeOff else AppIcons.VolumeUp,
                        label = null,
                        compact = compact,
                        contentDescription = stringResource(R.string.cd_mute_audio),
                        tag = "mute_audio_button",
                        onClick = onToggleMute
                    )
                    HudIconPill(
                        icon = AppIcons.Tune,
                        label = if (compact) null else "GARAGE",
                        compact = compact,
                        contentDescription = stringResource(R.string.cd_open_tuning),
                        tag = "open_tuning_button",
                        onClick = onOpenTuning
                    )
                    HudIconPill(
                        icon = Icons.Rounded.Settings,
                        label = if (compact) null else "SETTINGS",
                        compact = compact,
                        contentDescription = stringResource(R.string.cd_open_settings),
                        tag = "open_settings_button",
                        onClick = onOpenSettings
                    )
                }
            }

            // BOTTOM-CENTER: Speedo / RPM strip in car, or On-Foot telemetry strip for Trevor
            if (isDriving) {
                BottomSpeedStrip(
                    telemetry = t,
                    compact = compact,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = if (compact) 2.dp else 4.dp)
                )
            } else {
                OnFootTelemetryStrip(
                    telemetry = t,
                    compact = compact,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = if (compact) 2.dp else 4.dp)
                )
            }

            // BOTTOM-LEFT: Car tap arrows / Tilt OR Trevor circular Turn Left/Right + 180° / Back
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(bottom = 6.dp)
            ) {
                if (isDriving) {
                    when (state.controlScheme) {
                        ControlScheme.BUTTONS -> TapArrowSteeringCluster(
                            scale = controlScale,
                            hapticsEnabled = cfg.hapticsEnabled,
                            onLeftChanged = onLeftSteerChanged,
                            onRightChanged = onRightSteerChanged
                        )
                        ControlScheme.TILT -> TiltSteeringHud(
                            steerValue = t.steerNormalized,
                            onCalibrate = onCalibrateTilt
                        )
                    }
                } else {
                    CharacterJoystickCluster(
                        scale = controlScale,
                        hapticsEnabled = cfg.hapticsEnabled,
                        onJoystickChanged = onCharJoystickChanged
                    )
                }
            }

            // BOTTOM-RIGHT: Car Pedals OR Trevor Sprint / Get Into Car controls
            if (isDriving) {
                PedalCluster(
                    scale = controlScale,
                    hapticsEnabled = cfg.hapticsEnabled,
                    throttleActive = t.throttleActive,
                    brakeActive = t.brakeActive,
                    handbrakeActive = t.handbrakeActive,
                    onThrottleChanged = onThrottleChanged,
                    onBrakeChanged = onBrakeChanged,
                    onHandbrakeChanged = onHandbrakeChanged,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = 6.dp)
                )
            } else {
                CharacterActionCluster(
                    scale = controlScale,
                    hapticsEnabled = cfg.hapticsEnabled,
                    isNearCar = t.isNearCar,
                    equippedWeapon = state.equippedWeapon,
                    ammoInMag = t.ammoInMag,
                    ammoReserve = t.ammoReserve,
                    isReloading = t.isReloading,
                    onRunChanged = onCharRunChanged,
                    onFireChanged = onCharFireChanged,
                    onJump = onCharJump,
                    onReload = onCharReload,
                    onOpenWeaponWheel = onOpenWeaponWheel,
                    onEnterCar = onToggleEnterExitCar,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = 6.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = !isDriving && state.isWeaponWheelOpen,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            WeaponWheelOverlay(
                currentWeapon = state.equippedWeapon,
                ammoInMag = t.ammoInMag,
                ammoReserve = t.ammoReserve,
                hapticsEnabled = cfg.hapticsEnabled,
                onSelectWeapon = onSelectWeapon,
                onDismiss = onCloseWeaponWheel
            )
        }
    }
}

@Composable
private fun StatusBadges(
    telemetry: TelemetryState,
    isDriving: Boolean,
    showFps: Boolean,
    compactHud: Boolean,
    showDebugStats: Boolean
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(if (compactHud) 5.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isDriving) {
            AnimatedVisibility(visible = telemetry.isAirborne, enter = fadeIn(), exit = fadeOut()) {
                BadgeChip(text = "AIR", accent = SignalAmber, compact = compactHud)
            }
            AnimatedVisibility(
                visible = !telemetry.isAirborne && telemetry.isDrifting && telemetry.driftAngleDeg >= 8,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                BadgeChip(text = "DRIFT ${telemetry.driftAngleDeg}°", accent = ApexOrange, compact = compactHud)
            }
            if (!compactHud && telemetry.topSpeedKmh > 10) {
                BadgeChip(text = "MAX ${telemetry.topSpeedKmh}", accent = MutedSlate, compact = false)
            }
        } else {
            val animAccent = when (telemetry.characterAnimLabel) {
                "RUNNING" -> ThrottleEmerald
                "TURNING" -> SignalAmber
                "WALKING" -> ApexCyan
                else -> MutedSlate
            }
            BadgeChip(text = telemetry.characterAnimLabel, accent = animAccent, compact = compactHud)
        }
        if (!compactHud && telemetry.conesHit > 0) {
            BadgeChip(text = "PROPS ${telemetry.conesHit}", accent = ApexCyan, compact = false)
        }
        if (showFps || showDebugStats) {
            val fpsText = if (showDebugStats) {
                "${telemetry.fps} FPS • ${String.format("%.1f", telemetry.frameTimeMs)}ms"
            } else {
                "${telemetry.fps} FPS"
            }
            BadgeChip(
                text = fpsText,
                accent = if (telemetry.fps >= 45) ThrottleEmerald else SignalAmber,
                compact = compactHud
            )
        }
    }
}

@Composable
private fun BadgeChip(text: String, accent: Color, compact: Boolean = true) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(if (compact) 8.dp else 10.dp))
            .background(TelemetrySurfaceGlass)
            .border(1.dp, accent.copy(alpha = 0.72f), RoundedCornerShape(if (compact) 8.dp else 10.dp))
            .padding(
                horizontal = if (compact) 7.dp else 10.dp,
                vertical = if (compact) 3.dp else 5.dp
            )
    ) {
        Text(
            text = text,
            fontSize = if (compact) 10.sp else 12.sp,
            fontWeight = FontWeight.Bold,
            color = accent
        )
    }
}

@Composable
private fun OnFootTelemetryStrip(
    telemetry: TelemetryState,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(if (compact) 14.dp else 18.dp))
            .background(TelemetrySurfaceGlass)
            .border(1.dp, BorderSubtle, RoundedCornerShape(if (compact) 14.dp else 18.dp))
            .padding(
                horizontal = if (compact) 10.dp else 16.dp,
                vertical = if (compact) 5.dp else 8.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 28.dp else 36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(ApexCyan.copy(alpha = 0.22f))
                .border(1.dp, ApexCyan, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (telemetry.characterAnimLabel == "RUNNING") {
                    AppIcons.DirectionsRun
                } else {
                    AppIcons.DirectionsWalk
                },
                contentDescription = null,
                tint = CrispWhite,
                modifier = Modifier.size(if (compact) 16.dp else 20.dp)
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "${telemetry.speedKmh}",
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 18.sp else 24.sp,
                    color = CrispWhite
                )
                Text(
                    text = "KM/H",
                    fontSize = if (compact) 9.sp else 11.sp,
                    color = MutedSlate,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
            Text(
                text = if (telemetry.isNearCar) "IN RANGE" else telemetry.characterAnimLabel,
                fontSize = if (compact) 9.sp else 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (telemetry.isNearCar) ThrottleEmerald else MutedSlate
            )
        }
    }
}

@Composable
private fun BottomSpeedStrip(
    telemetry: TelemetryState,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val rpmFraction = (telemetry.rpm.toFloat() / telemetry.maxRpm.toFloat()).coerceIn(0f, 1f)
    val isRedline = telemetry.rpm > 7600

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(if (compact) 14.dp else 18.dp))
            .background(TelemetrySurfaceGlass)
            .border(1.dp, BorderSubtle, RoundedCornerShape(if (compact) 14.dp else 18.dp))
            .padding(
                horizontal = if (compact) 10.dp else 16.dp,
                vertical = if (compact) 5.dp else 8.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 14.dp)
    ) {
        // Gear box
        Box(
            modifier = Modifier
                .size(if (compact) 28.dp else 38.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(
                    if (telemetry.gearLabel == "R") BrakeCrimson.copy(alpha = 0.28f)
                    else ApexOrange.copy(alpha = 0.22f)
                )
                .border(
                    1.dp,
                    if (telemetry.gearLabel == "R") BrakeCrimson else ApexOrange,
                    RoundedCornerShape(8.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = telemetry.gearLabel,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = if (compact) 14.sp else 18.sp,
                color = if (telemetry.gearLabel == "R") BrakeCrimson else CrispWhite
            )
        }

        // Digital speed + RPM progress bar
        Column(
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "${telemetry.speedKmh}",
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 19.sp else 26.sp,
                    color = CrispWhite
                )
                Text(
                    text = "KM/H",
                    fontSize = if (compact) 9.sp else 11.sp,
                    color = MutedSlate,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
                if (!compact) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${telemetry.rpm}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isRedline) BrakeCrimson else MutedSlate,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
            }

            // Segmented RPM bar
            Canvas(
                modifier = Modifier
                    .width(if (compact) 108.dp else 164.dp)
                    .height(if (compact) 4.dp else 6.dp)
            ) {
                val segments = if (compact) 12 else 16
                val gap = 2.dp.toPx()
                val segW = (size.width - gap * (segments - 1)) / segments
                val filled = (rpmFraction * segments).toInt()
                for (i in 0 until segments) {
                    val segColor = when {
                        i >= filled -> BorderSubtle.copy(alpha = 0.65f)
                        i >= (segments * 0.8f).toInt() -> BrakeCrimson
                        i >= (segments * 0.56f).toInt() -> ApexOrange
                        else -> ApexCyan
                    }
                    drawRoundRect(
                        color = segColor,
                        topLeft = Offset(i * (segW + gap), 0f),
                        size = Size(segW, size.height),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                }
            }
        }

        // Compact G-force indicator
        Canvas(modifier = Modifier.size(if (compact) 24.dp else 34.dp)) {
            val r = size.minDimension / 2f
            val c = Offset(r, r)
            drawCircle(color = BorderSubtle, radius = r, center = c, style = Stroke(1.3.dp.toPx()))
            drawLine(BorderSubtle.copy(alpha = 0.5f), Offset(0f, r), Offset(size.width, r), 1f)
            drawLine(BorderSubtle.copy(alpha = 0.5f), Offset(r, 0f), Offset(r, size.height), 1f)
            val gx = (telemetry.gLat / 1.6f).coerceIn(-1f, 1f) * (r - 2.5.dp.toPx())
            val gy = (-telemetry.gLong / 1.6f).coerceIn(-1f, 1f) * (r - 2.5.dp.toPx())
            drawCircle(color = ApexCyan, radius = 2.8.dp.toPx(), center = Offset(c.x + gx, c.y + gy))
        }
    }
}

@Composable
private fun CharacterJoystickCluster(
    scale: Float,
    hapticsEnabled: Boolean,
    onJoystickChanged: (Float, Float) -> Unit
) {
    CharacterAnalogJoystick(
        scale = scale,
        hapticsEnabled = hapticsEnabled,
        onJoystickChanged = onJoystickChanged,
        modifier = Modifier
            .size((138f * scale).dp)
            .testTag("char_joystick")
    )
}

@Composable
private fun CharacterAnalogJoystick(
    scale: Float,
    hapticsEnabled: Boolean,
    onJoystickChanged: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val latestOnJoystickChanged by rememberUpdatedState(onJoystickChanged)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)
    var stickX by remember { mutableStateOf(0f) }
    var stickY by remember { mutableStateOf(0f) }
    var isActive by remember { mutableStateOf(false) }

    val mag = kotlin.math.sqrt(stickX * stickX + stickY * stickY).coerceIn(0f, 1f)
    val isSprintZone = mag > 0.72f
    val ringAccent = when {
        !isActive -> Color.White.copy(alpha = 0.50f)
        isSprintZone -> ThrottleEmerald
        else -> ApexCyan
    }

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0x7810151E))
            .border(
                width = if (isActive) 2.2.dp else 1.5.dp,
                color = ringAccent,
                shape = CircleShape
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    isActive = true
                    var wasSprint = false
                    if (latestHaptics) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }

                    val centerX = size.width / 2f
                    val centerY = size.height / 2f
                    val maxRadius = (minOf(size.width, size.height) * 0.36f).coerceAtLeast(16f)

                    fun updateFromPos(pos: Offset) {
                        var dx = pos.x - centerX
                        var dy = pos.y - centerY
                        val dist = kotlin.math.hypot(dx, dy)
                        if (dist > maxRadius) {
                            val s = maxRadius / dist
                            dx *= s
                            dy *= s
                        }
                        val nx = (dx / maxRadius).coerceIn(-1f, 1f)
                        val ny = (dy / maxRadius).coerceIn(-1f, 1f)
                        stickX = nx
                        stickY = ny
                        val nowSprint = (nx * nx + ny * ny) > (0.72f * 0.72f)
                        if (nowSprint && !wasSprint && latestHaptics) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        wasSprint = nowSprint
                        latestOnJoystickChanged(nx, ny)
                    }

                    try {
                        updateFromPos(down.position)
                        down.consume()

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) {
                                break
                            }
                            updateFromPos(change.position)
                            change.consume()
                        }
                    } finally {
                        isActive = false
                        stickX = 0f
                        stickY = 0f
                        latestOnJoystickChanged(0f, 0f)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val maxR = size.minDimension * 0.36f
            val knobR = 23.dp.toPx() * scale

            // Inner walk/sprint zone ring
            drawCircle(
                color = if (isSprintZone && isActive) ThrottleEmerald.copy(alpha = 0.45f)
                else BorderSubtle.copy(alpha = 0.55f),
                radius = maxR * 0.72f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.3.dp.toPx())
            )

            // Cardinal cross ticks
            val tickInner = maxR * 0.85f
            val tickOuter = maxR * 1.02f
            drawLine(BorderSubtle, Offset(cx, cy - tickOuter), Offset(cx, cy - tickInner), 1.5.dp.toPx())
            drawLine(BorderSubtle, Offset(cx, cy + tickInner), Offset(cx, cy + tickOuter), 1.5.dp.toPx())
            drawLine(BorderSubtle, Offset(cx - tickOuter, cy), Offset(cx - tickInner, cy), 1.5.dp.toPx())
            drawLine(BorderSubtle, Offset(cx + tickInner, cy), Offset(cx + tickOuter, cy), 1.5.dp.toPx())

            val knobCenter = Offset(cx + stickX * maxR, cy + stickY * maxR)

            // Direction stem line from center to thumbstick
            if (mag > 0.08f) {
                drawLine(
                    color = ringAccent.copy(alpha = 0.7f),
                    start = Offset(cx, cy),
                    end = knobCenter,
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Outer thumbstick glow & core
            drawCircle(
                color = if (isActive) ringAccent.copy(alpha = 0.35f) else Color(0xAA1F2937),
                radius = knobR,
                center = knobCenter
            )
            drawCircle(
                color = if (isActive) ringAccent else CrispWhite.copy(alpha = 0.80f),
                radius = knobR,
                center = knobCenter,
                style = Stroke(width = 2.2.dp.toPx())
            )
            drawCircle(
                color = CrispWhite.copy(alpha = if (isActive) 0.95f else 0.7f),
                radius = knobR * 0.36f,
                center = knobCenter
            )
        }
    }
}

@Composable
private fun CharacterActionCluster(
    scale: Float,
    hapticsEnabled: Boolean,
    isNearCar: Boolean,
    equippedWeapon: WeaponType,
    ammoInMag: Int,
    ammoReserve: Int,
    isReloading: Boolean,
    onRunChanged: (Boolean) -> Unit,
    onFireChanged: (Boolean) -> Unit,
    onJump: () -> Unit,
    onReload: () -> Unit,
    onOpenWeaponWheel: () -> Unit,
    onEnterCar: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy((8f * scale).dp),
        horizontalAlignment = Alignment.End
    ) {
        // Top row: Weapon Wheel Pill + Get In Car Pill
        Row(
            horizontalArrangement = Arrangement.spacedBy((8f * scale).dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Compact GTA Weapon Picker trigger showing active weapon & ammo
            Row(
                modifier = Modifier
                    .height((48f * scale).coerceAtLeast(48f).dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(TelemetrySurfaceGlass)
                    .border(
                        width = 1.6.dp,
                        color = if (equippedWeapon == WeaponType.UNARMED) ApexCyan.copy(alpha = 0.72f) else ApexOrange,
                        shape = RoundedCornerShape(24.dp)
                    )
                    .clickable(onClick = onOpenWeaponWheel)
                    .padding(horizontal = 12.dp)
                    .testTag("open_weapon_wheel_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WeaponSilhouetteIcon(
                    weapon = equippedWeapon,
                    tint = CrispWhite,
                    accent = ApexOrange,
                    modifier = Modifier.size(30.dp, 18.dp)
                )
                Column(verticalArrangement = Arrangement.Center) {
                    Text(
                        text = equippedWeapon.shortLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = CrispWhite
                    )
                    if (equippedWeapon != WeaponType.UNARMED) {
                        Text(
                            text = if (isReloading) "RELOAD..." else "$ammoInMag/$ammoReserve",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (ammoInMag == 0) BrakeCrimson else SignalAmber
                        )
                    }
                }
            }

            // Prominent GTA-style GET IN CAR button
            val enterAccent = if (isNearCar) ThrottleEmerald else MutedSlate
            Row(
                modifier = Modifier
                    .height((48f * scale).coerceAtLeast(48f).dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        if (isNearCar) ThrottleEmerald.copy(alpha = 0.28f) else TelemetrySurfaceGlass
                    )
                    .border(
                        width = if (isNearCar) 2.dp else 1.dp,
                        color = if (isNearCar) ThrottleEmerald else BorderSubtle,
                        shape = RoundedCornerShape(24.dp)
                    )
                    .clickable(onClick = onEnterCar)
                    .padding(horizontal = 14.dp)
                    .testTag("enter_car_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = AppIcons.DirectionsCar,
                    contentDescription = stringResource(R.string.cd_enter_car),
                    tint = if (isNearCar) CrispWhite else enterAccent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (isNearCar) "GET IN CAR" else "WALK TO CAR",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isNearCar) CrispWhite else enterAccent
                )
            }
        }

        // Bottom combat/movement row: Optional Reload + Jump + Fire/Shove + Sprint
        Row(
            horizontalArrangement = Arrangement.spacedBy((10f * scale).dp),
            verticalAlignment = Alignment.Bottom
        ) {
            val canReload = equippedWeapon != WeaponType.UNARMED &&
                equippedWeapon != WeaponType.GRENADE &&
                !isReloading &&
                ammoInMag < equippedWeapon.magSize &&
                ammoReserve > 0
            if (canReload) {
                CircularActionTapButton(
                    icon = Icons.Rounded.Refresh,
                    label = "RELOAD",
                    accentColor = SignalAmber,
                    hapticsEnabled = hapticsEnabled,
                    contentDescription = stringResource(R.string.cd_weapon_reload),
                    modifier = Modifier
                        .size((52f * scale).coerceAtLeast(48f).dp)
                        .testTag("weapon_reload_button"),
                    onClick = onReload
                )
            }

            CircularActionTapButton(
                icon = AppIcons.ArrowUpward,
                label = "JUMP",
                accentColor = ApexCyan,
                hapticsEnabled = hapticsEnabled,
                contentDescription = stringResource(R.string.cd_char_jump),
                modifier = Modifier
                    .size((54f * scale).coerceAtLeast(48f).dp)
                    .testTag("char_jump_button"),
                onClick = onJump
            )

            if (equippedWeapon != WeaponType.UNARMED) {
                val fireLabel = if (equippedWeapon == WeaponType.GRENADE) "THROW" else "FIRE"
                CircularHoldIconButton(
                    icon = AppIcons.GpsFixed,
                    label = fireLabel,
                    accentColor = ApexOrange,
                    hapticsEnabled = hapticsEnabled,
                    contentDescription = stringResource(R.string.cd_weapon_fire),
                    modifier = Modifier
                        .size((78f * scale).coerceAtLeast(62f).dp)
                        .testTag("weapon_fire_button"),
                    onPressChange = onFireChanged
                )
            }

            CircularHoldIconButton(
                icon = AppIcons.DirectionsRun,
                label = "SPRINT",
                accentColor = ThrottleEmerald,
                hapticsEnabled = hapticsEnabled,
                contentDescription = stringResource(R.string.cd_char_run),
                modifier = Modifier
                    .size((84f * scale).dp)
                    .testTag("char_run_button"),
                onPressChange = onRunChanged
            )
        }
    }
}

@Composable
private fun CircularHoldIconButton(
    icon: ImageVector,
    label: String,
    accentColor: Color,
    hapticsEnabled: Boolean,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onPressChange: (Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val latestOnPressChange by rememberUpdatedState(onPressChange)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)
    var pressed by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(
                if (pressed) accentColor.copy(alpha = 0.28f) else Color(0x8810151E)
            )
            .border(
                width = if (pressed) 2.5.dp else 1.8.dp,
                color = if (pressed) accentColor else Color.White.copy(alpha = 0.65f),
                shape = CircleShape
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    if (latestHaptics) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    try {
                        latestOnPressChange(true)
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) {
                                break
                            }
                            change.consume()
                        }
                    } finally {
                        pressed = false
                        latestOnPressChange(false)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (pressed) accentColor else CrispWhite.copy(alpha = 0.92f),
                modifier = Modifier.size(26.dp)
            )
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (pressed) CrispWhite else accentColor
            )
        }
    }
}

@Composable
private fun CircularActionTapButton(
    icon: ImageVector,
    label: String,
    accentColor: Color,
    hapticsEnabled: Boolean,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val latestOnClick by rememberUpdatedState(onClick)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)
    var pressed by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (pressed) accentColor.copy(alpha = 0.24f) else Color(0x8810151E))
            .border(if (pressed) 2.2.dp else 1.8.dp, accentColor.copy(alpha = 0.85f), CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    down.consume()
                    var shouldFire = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null) break
                            if (!change.pressed) {
                                shouldFire = change.position.x in -24f..(size.width + 24f) &&
                                    change.position.y in -24f..(size.height + 24f)
                                change.consume()
                                break
                            }
                            change.consume()
                        }
                    } finally {
                        pressed = false
                    }
                    if (shouldFire) {
                        if (latestHaptics) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        latestOnClick()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = CrispWhite
            )
        }
    }
}

@Composable
private fun HudActionPill(
    icon: ImageVector,
    label: String,
    accent: Color,
    compact: Boolean,
    contentDescription: String,
    tag: String,
    onClick: () -> Unit
) {
    val h = if (compact) 32.dp else 42.dp
    val corner = if (compact) 10.dp else 14.dp
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 44.dp, minHeight = 48.dp)
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .height(h)
                .clip(RoundedCornerShape(corner))
                .background(accent.copy(alpha = 0.22f))
                .border(1.2.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(corner))
                .padding(horizontal = if (compact) 8.dp else 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = CrispWhite,
                    modifier = Modifier.size(if (compact) 15.dp else 18.dp)
                )
                Text(
                    text = label,
                    fontSize = if (compact) 10.sp else 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = CrispWhite
                )
            }
        }
    }
}

@Composable
private fun TapArrowSteeringCluster(
    scale: Float,
    hapticsEnabled: Boolean,
    onLeftChanged: (Boolean) -> Unit,
    onRightChanged: (Boolean) -> Unit
) {
    val btnSize = (88f * scale).dp
    Row(
        horizontalArrangement = Arrangement.spacedBy((16f * scale).dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularTapArrowButton(
            isLeft = true,
            hapticsEnabled = hapticsEnabled,
            contentDescription = stringResource(R.string.cd_steer_left),
            modifier = Modifier
                .size(btnSize)
                .testTag("steer_left_button"),
            onPressChange = onLeftChanged
        )
        CircularTapArrowButton(
            isLeft = false,
            hapticsEnabled = hapticsEnabled,
            contentDescription = stringResource(R.string.cd_steer_right),
            modifier = Modifier
                .size(btnSize)
                .testTag("steer_right_button"),
            onPressChange = onRightChanged
        )
    }
}

@Composable
private fun CircularTapArrowButton(
    isLeft: Boolean,
    hapticsEnabled: Boolean,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onPressChange: (Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val latestOnPressChange by rememberUpdatedState(onPressChange)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)
    var pressed by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(
                if (pressed) Color.White.copy(alpha = 0.24f) else Color(0x8810151E)
            )
            .border(
                width = if (pressed) 2.5.dp else 1.8.dp,
                color = if (pressed) ApexCyan else Color.White.copy(alpha = 0.65f),
                shape = CircleShape
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    if (latestHaptics) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    try {
                        latestOnPressChange(true)
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) {
                                break
                            }
                            change.consume()
                        }
                    } finally {
                        pressed = false
                        latestOnPressChange(false)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isLeft) Icons.AutoMirrored.Rounded.ArrowBack else Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = contentDescription,
            tint = if (pressed) ApexCyan else CrispWhite.copy(alpha = 0.92f),
            modifier = Modifier.size(44.dp)
        )
    }
}

@Composable
private fun TiltSteeringHud(
    steerValue: Float,
    onCalibrate: () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Box(
            modifier = Modifier
                .width(168.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(TelemetrySurfaceGlass)
                .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cy = size.height / 2f
                val cx = size.width / 2f
                drawLine(BorderSubtle, Offset(8f, cy), Offset(size.width - 8f, cy), 3.dp.toPx(), StrokeCap.Round)
                val dotX = cx + steerValue * (cx - 12.dp.toPx())
                drawCircle(ApexCyan, 6.dp.toPx(), Offset(dotX, cy))
            }
        }
        Row(
            modifier = Modifier
                .height(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(TelemetrySurfaceGlass)
                .border(1.dp, ApexCyan.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                .clickable(onClick = onCalibrate)
                .padding(horizontal = 14.dp)
                .testTag("calibrate_tilt_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = AppIcons.CenterFocusStrong,
                contentDescription = stringResource(R.string.cd_calibrate_tilt),
                tint = ApexCyan,
                modifier = Modifier.size(18.dp)
            )
            Text("CENTER TILT", style = MaterialTheme.typography.labelLarge, color = CrispWhite)
        }
    }
}

@Composable
private fun PedalCluster(
    scale: Float,
    hapticsEnabled: Boolean,
    throttleActive: Float,
    brakeActive: Float,
    handbrakeActive: Boolean,
    onThrottleChanged: (Float) -> Unit,
    onBrakeChanged: (Float) -> Unit,
    onHandbrakeChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy((14f * scale).dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy((10f * scale).dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MultiTouchPillButton(
                label = "DRIFT",
                active = handbrakeActive,
                hapticsEnabled = hapticsEnabled,
                accentColor = SignalAmber,
                modifier = Modifier
                    .width((76f * scale).dp)
                    .height((44f * scale).dp)
                    .testTag("handbrake_button"),
                onPressChange = onHandbrakeChanged
            )
            CircularPedalButton(
                isGas = false,
                hapticsEnabled = hapticsEnabled,
                activeValue = brakeActive,
                accentColor = BrakeCrimson,
                label = "BRAKE",
                modifier = Modifier
                    .size((82f * scale).dp)
                    .testTag("brake_pedal"),
                onValueChange = onBrakeChanged
            )
        }

        CircularPedalButton(
            isGas = true,
            hapticsEnabled = hapticsEnabled,
            activeValue = throttleActive,
            accentColor = ThrottleEmerald,
            label = "GAS",
            modifier = Modifier
                .size((96f * scale).dp)
                .testTag("gas_pedal"),
            onValueChange = onThrottleChanged
        )
    }
}

@Composable
private fun CircularPedalButton(
    isGas: Boolean,
    hapticsEnabled: Boolean,
    activeValue: Float,
    accentColor: Color,
    label: String,
    modifier: Modifier = Modifier,
    onValueChange: (Float) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)
    var pressed by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(
                if (pressed || activeValue > 0.05f) accentColor.copy(alpha = 0.28f) else Color(0x8810151E)
            )
            .border(
                width = if (pressed) 2.5.dp else 1.8.dp,
                color = if (pressed) accentColor else Color.White.copy(alpha = 0.65f),
                shape = CircleShape
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    if (latestHaptics) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    try {
                        latestOnValueChange(1f)
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) {
                                break
                            }
                            change.consume()
                        }
                    } finally {
                        pressed = false
                        latestOnValueChange(0f)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(18.dp)) {
            val w = size.width
            val h = size.height
            val tint = if (pressed) CrispWhite else CrispWhite.copy(alpha = 0.86f)
            if (isGas) {
                val path = Path().apply {
                    moveTo(w * 0.28f, h * 0.10f)
                    lineTo(w * 0.72f, h * 0.10f)
                    lineTo(w * 0.80f, h * 0.90f)
                    lineTo(w * 0.20f, h * 0.90f)
                    close()
                }
                drawPath(path, color = tint, style = Stroke(width = 2.4.dp.toPx()))
                for (i in 1..4) {
                    val y = h * (0.16f + i * 0.15f)
                    drawLine(
                        color = tint,
                        start = Offset(w * 0.32f, y),
                        end = Offset(w * 0.68f, y),
                        strokeWidth = 2.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            } else {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.10f, h * 0.22f),
                    size = Size(w * 0.80f, h * 0.56f),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    style = Stroke(width = 2.4.dp.toPx())
                )
                for (i in 1..3) {
                    val y = h * (0.24f + i * 0.13f)
                    drawLine(
                        color = tint,
                        start = Offset(w * 0.22f, y),
                        end = Offset(w * 0.78f, y),
                        strokeWidth = 2.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

@Composable
private fun MultiTouchPillButton(
    label: String,
    active: Boolean,
    hapticsEnabled: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onPressChange: (Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val latestOnPressChange by rememberUpdatedState(onPressChange)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)
    var pressed by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(if (pressed || active) accentColor.copy(alpha = 0.30f) else Color(0x8810151E))
            .border(
                width = if (pressed || active) 2.dp else 1.5.dp,
                color = if (pressed || active) accentColor else Color.White.copy(alpha = 0.55f),
                shape = RoundedCornerShape(22.dp)
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    if (latestHaptics) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    try {
                        latestOnPressChange(true)
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) {
                                break
                            }
                            change.consume()
                        }
                    } finally {
                        pressed = false
                        latestOnPressChange(false)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (pressed || active) CrispWhite else accentColor
        )
    }
}

@Composable
private fun HudPillButton(
    label: String,
    accent: Color,
    compact: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    val h = if (compact) 32.dp else 42.dp
    val corner = if (compact) 10.dp else 14.dp
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 44.dp, minHeight = 48.dp)
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .height(h)
                .clip(RoundedCornerShape(corner))
                .background(TelemetrySurfaceGlass)
                .border(1.1.dp, accent.copy(alpha = 0.72f), RoundedCornerShape(corner))
                .padding(horizontal = if (compact) 8.dp else 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(if (compact) 5.dp else 7.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Text(
                    text = label,
                    fontSize = if (compact) 10.sp else 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = CrispWhite
                )
            }
        }
    }
}

@Composable
private fun HudIconPill(
    icon: ImageVector,
    label: String?,
    compact: Boolean,
    contentDescription: String,
    tag: String,
    onClick: () -> Unit
) {
    val h = if (compact) 32.dp else 42.dp
    val corner = if (compact) 10.dp else 14.dp
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 44.dp, minHeight = 48.dp)
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .height(h)
                .clip(RoundedCornerShape(corner))
                .background(TelemetrySurfaceGlass)
                .border(1.dp, BorderSubtle, RoundedCornerShape(corner))
                .padding(horizontal = if (label != null) 10.dp else if (compact) 8.dp else 11.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = CrispWhite,
                    modifier = Modifier.size(if (compact) 16.dp else 18.dp)
                )
                if (label != null) {
                    Text(
                        text = label,
                        fontSize = if (compact) 10.sp else 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = CrispWhite
                    )
                }
            }
        }
    }
}
