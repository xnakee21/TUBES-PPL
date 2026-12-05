package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = PrimaryBlue,
    onPrimary = Color.White,
    primaryContainer = PrimaryBlueBg,
    onPrimaryContainer = PrimaryBlueDark,
    secondary = SkyAccent,
    onSecondary = Color.White,
    secondaryContainer = SkyAccentBg,
    onSecondaryContainer = Color(0xFF0369A1),
    tertiary = GenuineGreen,
    onTertiary = Color.White,
    tertiaryContainer = GenuineGreenBg,
    onTertiaryContainer = GenuineGreenText,
    background = SurfaceLightBg,
    onBackground = TextPrimary,
    surface = SurfaceLightCard,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceLightCardAlt,
    onSurfaceVariant = TextSecondary,
    outline = SurfaceLightBorder,
    error = ForgeryRed,
    onError = Color.White,
    errorContainer = ForgeryRedBg,
    onErrorContainer = ForgeryRedText
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = false, // Explicitly friendly light theme as requested ("jangan warna gelap")
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LightColorScheme,
        typography = Typography,
        content = content
    )
}
