package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val NoolLightColorScheme = lightColorScheme(
    primary = ForestGreen,
    onPrimary = OnForestGreen,
    primaryContainer = ForestGreenContainer,
    onPrimaryContainer = OnForestGreenContainer,
    secondary = WarmAmber,
    onSecondary = Color.White,
    secondaryContainer = SandAccent,
    onSecondaryContainer = OnSandAccent,
    tertiary = Color(0xFF565083),
    onTertiary = Color.White,
    tertiaryContainer = SoftLavender,
    onTertiaryContainer = OnSoftLavender,
    background = WarmCream,
    onBackground = DeepInk,
    surface = WarmCreamCard,
    onSurface = DeepInk,
    surfaceVariant = LightSage,
    onSurfaceVariant = MutedInk,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = WarmCreamCard,
    surfaceContainer = LightSage,
    surfaceContainerHigh = WarmSurfaceVariant,
    surfaceContainerHighest = Color(0xFFE3DDD0),
    outline = SubtleOutline,
    outlineVariant = SoftDivider,
    error = TerracottaError,
    onError = Color.White,
    errorContainer = TerracottaContainer,
    onErrorContainer = OnTerracottaContainer
)

private val NoolDarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkTextPrimary,
    tertiary = DarkTertiary,
    onTertiary = Color(0xFF211C3C),
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkTextPrimary,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = Color(0xFF0E1410),
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceElevated,
    surfaceContainerHigh = DarkSurfaceVariant,
    surfaceContainerHighest = Color(0xFF33433A),
    outline = DarkOutline,
    outlineVariant = Color(0xFF2E3D34),
    error = DarkError,
    onError = Color(0xFF42100C),
    errorContainer = DarkErrorContainer,
    onErrorContainer = Color(0xFFFFDAD6)
)

data class NoolSemanticColors(
    val sageTint: Color,
    val sandTint: Color,
    val lavenderTint: Color,
    val overdueTint: Color,
    val overdueText: Color,
    val readyTint: Color,
    val readyText: Color
)

val LocalNoolColors = staticCompositionLocalOf {
    NoolSemanticColors(
        sageTint = LightSage,
        sandTint = SandAccent,
        lavenderTint = SoftLavender,
        overdueTint = TerracottaContainer,
        overdueText = TerracottaError,
        readyTint = ForestGreenContainer,
        readyText = ForestGreen
    )
}

val NoolShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun NoolTheme(
    themeMode: String = "SYSTEM",
    isMalayalam: Boolean = true,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        "DARK" -> true
        "LIGHT" -> false
        else -> isSystemInDarkTheme()
    }

    val colorScheme = if (darkTheme) NoolDarkColorScheme else NoolLightColorScheme
    val semanticColors = if (darkTheme) {
        NoolSemanticColors(
            sageTint = DarkSurfaceElevated,
            sandTint = DarkSecondaryContainer,
            lavenderTint = DarkTertiaryContainer,
            overdueTint = DarkErrorContainer,
            overdueText = DarkError,
            readyTint = DarkPrimaryContainer,
            readyText = DarkPrimary
        )
    } else {
        NoolSemanticColors(
            sageTint = LightSage,
            sandTint = SandAccent,
            lavenderTint = SoftLavender,
            overdueTint = TerracottaContainer,
            overdueText = TerracottaError,
            readyTint = ForestGreenContainer,
            readyText = ForestGreen
        )
    }

    CompositionLocalProvider(LocalNoolColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = noolTypography(isMalayalam = isMalayalam),
            shapes = NoolShapes,
            content = content
        )
    }
}
