package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.physics.WeaponType
import com.example.ui.theme.ApexCyan
import com.example.ui.theme.ApexOrange
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TelemetrySurfaceGlass
import com.example.ui.theme.ThrottleEmerald
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun WeaponWheelOverlay(
    currentWeapon: WeaponType,
    ammoInMag: Int,
    ammoReserve: Int,
    hapticsEnabled: Boolean,
    onSelectWeapon: (WeaponType) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)

    val weapons = remember { WeaponType.entries }
    val sliceSweep = 360f / weapons.size
    val initialIdx = weapons.indexOf(currentWeapon).coerceAtLeast(0)
    var hoveredIdx by remember(currentWeapon) { mutableIntStateOf(initialIdx) }
    val haptic = LocalHapticFeedback.current

    val wheelDiameter: Dp = 312.dp
    val highlighted = weapons[hoveredIdx]

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xA8060A12))
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onDismiss()
                }
            }
            .testTag("weapon_wheel_overlay"),
        contentAlignment = Alignment.Center
    ) {
        // Radial Weapon Wheel Container
        Box(
            modifier = Modifier
                .size(wheelDiameter)
                .pointerInput(hapticsEnabled) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val cx = size.width * 0.5f
                        val cy = size.height * 0.5f

                        fun resolveSliceIndex(pos: Offset): Int {
                            val dx = pos.x - cx
                            val dy = pos.y - cy
                            val dist = hypot(dx, dy)
                            if (dist < size.width * 0.14f) return hoveredIdx
                            // Top center (-90 deg) = index 0
                            var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f + sliceSweep * 0.5f
                            deg = ((deg % 360f) + 360f) % 360f
                            return (deg / sliceSweep).toInt().coerceIn(0, weapons.lastIndex)
                        }

                        val startIdx = resolveSliceIndex(down.position)
                        if (startIdx != hoveredIdx) {
                            hoveredIdx = startIdx
                            if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        down.consume()

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed || event.type == PointerEventType.Release) {
                                break
                            }
                            val idx = resolveSliceIndex(change.position)
                            if (idx != hoveredIdx) {
                                hoveredIdx = idx
                                if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            change.consume()
                        }

                        val distRelease = hypot(down.position.x - cx, down.position.y - cy)
                        if (hoveredIdx in weapons.indices && distRelease >= 0f) {
                            onSelectWeapon(weapons[hoveredIdx])
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            // Wheel sectors Canvas
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = size.minDimension * 0.48f
                val innerRadius = radius * 0.36f
                val ringThickness = radius - innerRadius
                val midStrokeRadius = innerRadius + ringThickness * 0.5f

                for (i in weapons.indices) {
                    val isSel = i == hoveredIdx
                    val isCurrent = weapons[i] == currentWeapon
                    val startAngle = -90f - sliceSweep * 0.5f + i * sliceSweep + 2.2f
                    val sweep = sliceSweep - 4.4f

                    val sectorColor = when {
                        isSel -> ApexOrange.copy(alpha = 0.40f)
                        isCurrent -> ApexCyan.copy(alpha = 0.24f)
                        else -> Color(0xCC111824)
                    }
                    val borderCol = when {
                        isSel -> ApexOrange
                        isCurrent -> ApexCyan.copy(alpha = 0.78f)
                        else -> BorderSubtle.copy(alpha = 0.85f)
                    }

                    drawArc(
                        color = sectorColor,
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(center.x - midStrokeRadius, center.y - midStrokeRadius),
                        size = Size(midStrokeRadius * 2f, midStrokeRadius * 2f),
                        style = Stroke(width = ringThickness)
                    )
                    drawArc(
                        color = borderCol,
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(center.x - radius, center.y - radius),
                        size = Size(radius * 2f, radius * 2f),
                        style = Stroke(width = if (isSel) 3.dp.toPx() else 1.5.dp.toPx())
                    )
                }

                // Center Hub Disc
                drawCircle(
                    color = Color(0xEE0D121B),
                    radius = innerRadius * 0.94f,
                    center = center
                )
                drawCircle(
                    color = ApexOrange.copy(alpha = 0.88f),
                    radius = innerRadius * 0.94f,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            // Sector Weapon Icons & Short Labels
            val ringCenterRadiusPx = 104f
            weapons.forEachIndexed { idx, w ->
                val angleRad = Math.toRadians((-90f + idx * sliceSweep).toDouble()).toFloat()
                val offsetX = (cos(angleRad) * ringCenterRadiusPx).dp
                val offsetY = (sin(angleRad) * ringCenterRadiusPx).dp
                val isSel = idx == hoveredIdx

                Column(
                    modifier = Modifier
                        .offset(x = offsetX, y = offsetY)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectWeapon(w) }
                        .padding(4.dp)
                        .testTag("weapon_wheel_slot_${w.name.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Canvas(modifier = Modifier.size(44.dp, 26.dp)) {
                        drawWeaponSilhouette(
                            weapon = w,
                            tint = if (isSel) CrispWhite else CrispWhite.copy(alpha = 0.84f),
                            accent = if (isSel) ApexOrange else ApexCyan
                        )
                    }
                    Text(
                        text = w.shortLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isSel) ApexOrange else CrispWhite
                    )
                }
            }

            // Center Hub Weapon Readout
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(horizontal = 10.dp)
            ) {
                Text(
                    text = highlighted.category,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = ApexCyan
                )
                Text(
                    text = highlighted.shortLabel,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = CrispWhite
                )
                val ammoLabel = when {
                    highlighted == WeaponType.UNARMED -> "MELEE"
                    highlighted == currentWeapon -> "$ammoInMag / $ammoReserve"
                    else -> "${highlighted.magSize} / ${highlighted.reserveStart}"
                }
                Text(
                    text = ammoLabel,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (highlighted == WeaponType.UNARMED) MutedSlate else SignalAmber
                )
            }
        }

        // Top prompt + Close pill
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 18.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(TelemetrySurfaceGlass)
                .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "WEAPON WHEEL • ${highlighted.label.uppercase()}",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = CrispWhite
            )
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 36.dp, minHeight = 36.dp)
                    .clip(CircleShape)
                    .background(Color(0x66FFFFFF))
                    .clickable(onClick = onDismiss)
                    .testTag("close_weapon_wheel_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close weapon wheel",
                    tint = CrispWhite,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun WeaponSilhouetteIcon(
    weapon: WeaponType,
    tint: Color = CrispWhite,
    accent: Color = ApexOrange,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        drawWeaponSilhouette(weapon, tint, accent)
    }
}

private fun DrawScope.drawWeaponSilhouette(
    weapon: WeaponType,
    tint: Color,
    accent: Color
) {
    val w = size.width
    val h = size.height
    when (weapon) {
        WeaponType.UNARMED -> {
            // Fist silhouette
            drawRoundRect(
                color = tint,
                topLeft = Offset(w * 0.30f, h * 0.22f),
                size = Size(w * 0.40f, h * 0.48f),
                cornerRadius = CornerRadius(h * 0.14f, h * 0.14f)
            )
            drawRoundRect(
                color = accent,
                topLeft = Offset(w * 0.36f, h * 0.68f),
                size = Size(w * 0.28f, h * 0.20f),
                cornerRadius = CornerRadius(h * 0.06f, h * 0.06f)
            )
        }
        WeaponType.PISTOL -> {
            // Slide
            drawRoundRect(
                color = tint,
                topLeft = Offset(w * 0.20f, h * 0.20f),
                size = Size(w * 0.58f, h * 0.25f),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
            // Grip
            val grip = Path().apply {
                moveTo(w * 0.24f, h * 0.44f)
                lineTo(w * 0.40f, h * 0.44f)
                lineTo(w * 0.34f, h * 0.88f)
                lineTo(w * 0.18f, h * 0.88f)
                close()
            }
            drawPath(grip, color = tint)
            // Trigger guard
            drawRoundRect(
                color = accent,
                topLeft = Offset(w * 0.40f, h * 0.45f),
                size = Size(w * 0.14f, h * 0.17f),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                style = Stroke(width = 1.6.dp.toPx())
            )
        }
        WeaponType.ASSAULT_RIFLE -> {
            // Stock + Receiver + Long Barrel
            drawRoundRect(
                color = tint,
                topLeft = Offset(w * 0.06f, h * 0.34f),
                size = Size(w * 0.20f, h * 0.28f),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
            drawRoundRect(
                color = tint,
                topLeft = Offset(w * 0.24f, h * 0.30f),
                size = Size(w * 0.42f, h * 0.24f),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
            // Barrel
            drawLine(
                color = tint,
                start = Offset(w * 0.65f, h * 0.39f),
                end = Offset(w * 0.94f, h * 0.39f),
                strokeWidth = 2.6.dp.toPx(),
                cap = StrokeCap.Round
            )
            // Reflex optic
            drawRoundRect(
                color = accent,
                topLeft = Offset(w * 0.36f, h * 0.17f),
                size = Size(w * 0.16f, h * 0.12f),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
            // Curved 30-rd Mag
            val mag = Path().apply {
                moveTo(w * 0.47f, h * 0.54f)
                lineTo(w * 0.57f, h * 0.54f)
                lineTo(w * 0.62f, h * 0.88f)
                lineTo(w * 0.51f, h * 0.88f)
                close()
            }
            drawPath(mag, color = accent)
            // Pistol grip
            drawLine(
                color = tint,
                start = Offset(w * 0.33f, h * 0.52f),
                end = Offset(w * 0.28f, h * 0.82f),
                strokeWidth = 3.2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
        WeaponType.SHOTGUN -> {
            // Long pump shotgun silhouette
            val stock = Path().apply {
                moveTo(w * 0.06f, h * 0.42f)
                lineTo(w * 0.28f, h * 0.34f)
                lineTo(w * 0.28f, h * 0.54f)
                lineTo(w * 0.06f, h * 0.68f)
                close()
            }
            drawPath(stock, color = tint)
            drawRoundRect(
                color = tint,
                topLeft = Offset(w * 0.27f, h * 0.32f),
                size = Size(w * 0.26f, h * 0.22f),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
            // Barrel + tube mag
            drawLine(
                color = tint,
                start = Offset(w * 0.52f, h * 0.36f),
                end = Offset(w * 0.94f, h * 0.36f),
                strokeWidth = 2.8.dp.toPx(),
                cap = StrokeCap.Round
            )
            // Pump grip
            drawRoundRect(
                color = accent,
                topLeft = Offset(w * 0.56f, h * 0.43f),
                size = Size(w * 0.22f, h * 0.14f),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
        }
        WeaponType.GRENADE -> {
            // Pineapple grenade body + spoon
            drawOval(
                color = tint,
                topLeft = Offset(w * 0.34f, h * 0.32f),
                size = Size(w * 0.32f, h * 0.56f)
            )
            drawRoundRect(
                color = accent,
                topLeft = Offset(w * 0.42f, h * 0.14f),
                size = Size(w * 0.16f, h * 0.19f),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
            drawCircle(
                color = accent,
                radius = 4.dp.toPx(),
                center = Offset(w * 0.34f, h * 0.23f),
                style = Stroke(width = 1.6.dp.toPx())
            )
        }
    }
}
