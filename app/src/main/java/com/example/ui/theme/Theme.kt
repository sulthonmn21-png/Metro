package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val MetroDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = IndigoNight,
    primaryContainer = CyanContainer,
    onPrimaryContainer = CrispWhite,
    secondary = NeonAmber,
    onSecondary = IndigoNight,
    secondaryContainer = Color(0xFF4A3100),
    onSecondaryContainer = CoinGold,
    tertiary = GraffitiPink,
    onTertiary = CrispWhite,
    background = IndigoNight,
    onBackground = CrispWhite,
    surface = IndigoSurface,
    onSurface = CrispWhite,
    surfaceVariant = IndigoElevated,
    onSurfaceVariant = SoftSlate,
    error = DangerRed,
    onError = CrispWhite
)

private val MetroShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun MetroDashTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = MetroDarkColorScheme,
        typography = MetroTypography,
        shapes = MetroShapes,
        content = content
    )
}
