package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AutoCareColorScheme = lightColorScheme(
    primary = DeepNavy,
    onPrimary = PureWhite,
    primaryContainer = MutedBlueSoft,
    onPrimaryContainer = DeepNavy,
    secondary = MutedSteelBlue,
    onSecondary = PureWhite,
    secondaryContainer = ColorTokens.SecondaryContainer,
    onSecondaryContainer = DeepNavy,
    tertiary = SoftTeal,
    onTertiary = PureWhite,
    background = CanvasBackground,
    onBackground = CharcoalText,
    surface = PureWhite,
    onSurface = CharcoalText,
    surfaceVariant = SubtleSurface,
    onSurfaceVariant = SlateSecondary,
    outline = BorderHairline,
    outlineVariant = DividerLight,
    error = SoftRed,
    onError = PureWhite,
    errorContainer = SoftRedBg,
    onErrorContainer = SoftRed
)

private object ColorTokens {
    val SecondaryContainer = MutedBlueSoft
}

val AutoCareShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun AutoCareTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AutoCareColorScheme,
        typography = AppTypography,
        shapes = AutoCareShapes,
        content = content
    )
}
