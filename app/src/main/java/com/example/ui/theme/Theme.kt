package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val ApexDarkColorScheme = darkColorScheme(
    primary = ApexOrange,
    onPrimary = CrispWhite,
    secondary = ApexCyan,
    onSecondary = ObsidianBg,
    tertiary = ThrottleEmerald,
    background = ObsidianBg,
    onBackground = CrispWhite,
    surface = TelemetrySurface,
    onSurface = CrispWhite,
    surfaceVariant = ElevatedCard,
    onSurfaceVariant = MutedSlate,
    outline = BorderSubtle,
    error = BrakeCrimson,
    onError = CrispWhite
)

@Composable
fun ApexDriveTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ApexDarkColorScheme,
        typography = ApexTypography,
        content = content
    )
}
