package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val RtoShieldDarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = TextPrimary,
    primaryContainer = ElectricBlueContainer,
    onPrimaryContainer = CyanAccent,
    secondary = CyanAccent,
    onSecondary = NavyBackground,
    secondaryContainer = CyanContainer,
    onSecondaryContainer = CyanAccent,
    tertiary = IndigoAccent,
    onTertiary = TextPrimary,
    background = NavyBackground,
    onBackground = TextPrimary,
    surface = CharcoalSurface,
    onSurface = TextPrimary,
    surfaceVariant = CharcoalElevated,
    onSurfaceVariant = TextSecondary,
    outline = CharcoalBorder,
    outlineVariant = CharcoalBorder,
    error = RiskHighRed,
    onError = TextPrimary,
    errorContainer = RiskHighBg,
    onErrorContainer = ColorTokens.ErrorText
)

private object ColorTokens {
    val ErrorText = androidx.compose.ui.graphics.Color(0xFFFCA5A5)
}

val RtoShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun RtoShieldTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = RtoShieldDarkColorScheme,
        typography = AppTypography,
        shapes = RtoShapes,
        content = content
    )
}
