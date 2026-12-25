package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.roomtape.core.model.ThemeMode

private val LightColors = lightColorScheme(
    primary = RtTealLight,
    onPrimary = Color.White,
    primaryContainer = RtTealLightContainer,
    onPrimaryContainer = RtTealOnLightContainer,
    secondary = RtInkSecondary,
    onSecondary = Color.White,
    background = RtPaperBg,
    onBackground = RtInkPrimary,
    surface = RtPaperSurface,
    onSurface = RtInkPrimary,
    surfaceVariant = RtPaperSurfaceVariant,
    onSurfaceVariant = RtInkSecondary,
    outline = RtPaperOutline,
    error = RtErrorRedLight,
    onError = Color.White,
    errorContainer = RtErrorContainerLight,
    onErrorContainer = RtErrorRedLight
)

private val DarkColors = darkColorScheme(
    primary = RtTealDark,
    onPrimary = RtSlateOnPrimary,
    primaryContainer = RtTealDarkContainer,
    onPrimaryContainer = RtTealOnDarkContainer,
    secondary = RtSlateTextSecondary,
    onSecondary = RtSlateBg,
    background = RtSlateBg,
    onBackground = RtSlateText,
    surface = RtSlateSurface,
    onSurface = RtSlateText,
    surfaceVariant = RtSlateSurfaceVariant,
    onSurfaceVariant = RtSlateTextSecondary,
    outline = RtSlateOutline,
    error = RtErrorRedDark,
    onError = RtSlateBg,
    errorContainer = RtErrorContainerDark,
    onErrorContainer = RtErrorRedDark
)

val RoomTapeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RoomTapeTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (useDark) DarkColors else LightColors,
        typography = RoomTapeTypography,
        shapes = RoomTapeShapes,
        content = content
    )
}
