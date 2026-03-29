package com.example.chatapp.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = BlueAccent,
    background = DeepGray,
    surface = SurfaceGray,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    outline = BorderGray
)

data class CustomThemeColors(
    val accent: Color = BlueAccent
)

val LocalCustomColors = staticCompositionLocalOf { CustomThemeColors() }

@Composable
fun ChatAppTheme(
    accentColor: Color = BlueAccent,
    content: @Composable () -> Unit
) {
    val customColors = CustomThemeColors(accent = accentColor)
    
    val colorScheme = DarkColorScheme.copy(
        primary = accentColor
    )

    CompositionLocalProvider(LocalCustomColors provides customColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}