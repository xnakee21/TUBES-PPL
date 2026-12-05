package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Friendly, Fresh Light Palette (No dark colors!)
val SurfaceLightBg = Color(0xFFF8FAFC)        // Clean soft slate background
val SurfaceLightCard = Color(0xFFFFFFFF)      // Pure crisp white card surface
val SurfaceLightCardAlt = Color(0xFFF1F5F9)   // Subtle light gray surface
val SurfaceLightBorder = Color(0xFFE2E8F0)    // Soft crisp border
val SurfaceLightBorderFocus = Color(0xFF93C5FD)

// Primary Brand Colors: Inviting Royal Blue & Modern Indigo
val PrimaryBlue = Color(0xFF2563EB)
val PrimaryBlueDark = Color(0xFF1D4ED8)
val PrimaryBlueHover = Color(0xFF1E40AF)
val PrimaryBlueBg = Color(0xFFEFF6FF)
val PrimaryBlueBorder = Color(0xFFBFDBFE)

// Secondary Accent Colors
val SkyAccent = Color(0xFF0284C7)
val SkyAccentBg = Color(0xFFE0F2FE)
val IndigoAccent = Color(0xFF4F46E5)
val VioletAccentBg = Color(0xFFEEF2FF)

// Text Colors (High Contrast & Pleasant Readability)
val TextPrimary = Color(0xFF0F172A)     // Deep slate for titles & main copy
val TextSecondary = Color(0xFF475569)   // Medium slate for explanations
val TextTertiary = Color(0xFF94A3B8)    // Muted slate for timestamps & hints

// Verification Verdict Colors (Fresh, clear, accessible)
val GenuineGreen = Color(0xFF10B981)
val GenuineGreenText = Color(0xFF047857)
val GenuineGreenBg = Color(0xFFECFDF5)
val GenuineGreenBorder = Color(0xFFA7F3D0)
val GenuineGreenGlow = Color(0x3310B981)

val ForgeryRed = Color(0xFFEF4444)
val ForgeryRedText = Color(0xFFB91C1C)
val ForgeryRedBg = Color(0xFFFEF2F2)
val ForgeryRedBorder = Color(0xFFFECACA)
val ForgeryRedGlow = Color(0x33EF4444)

val WarningAmber = Color(0xFFF59E0B)
val WarningAmberText = Color(0xFFB45309)
val WarningAmberBg = Color(0xFFFFFBEB)
val WarningAmberBorder = Color(0xFFFDE68A)

// Gradients (Vibrant, Fresh, Inviting)
val PrimaryBrandGradient = Brush.horizontalGradient(
    listOf(Color(0xFF2563EB), Color(0xFF4F46E5))
)

val HeroBannerGradient = Brush.linearGradient(
    listOf(Color(0xFF1E40AF), Color(0xFF2563EB), Color(0xFF3B82F6))
)

val CardGlowGradient = Brush.verticalGradient(
    listOf(Color(0xFFFFFFFF), Color(0xFFF8FAFC))
)

val SoftSkyGradient = Brush.horizontalGradient(
    listOf(Color(0xFFEFF6FF), Color(0xFFF0FDF4))
)

val GenuineVerdictGradient = Brush.linearGradient(
    listOf(Color(0xFF10B981), Color(0xFF059669))
)

val ForgeryVerdictGradient = Brush.linearGradient(
    listOf(Color(0xFFEF4444), Color(0xFFDC2626))
)

// Legacy compatibility aliases mapped to modern light tokens
val CyanAccent = PrimaryBlue
val CyanAccentDark = PrimaryBlueDark
val CyanAccentGlow = PrimaryBlueBg
val ElectricBlue = SkyAccent
val SoftIndigo = IndigoAccent
val NeonPurple = Color(0xFF7C3AED)

val MidnightDark = SurfaceLightBg
val MidnightDarker = Color(0xFFF1F5F9)
val MidnightSurface = SurfaceLightCard
val MidnightSurfaceVariant = SurfaceLightCardAlt
val MidnightCardBg = SurfaceLightCard
val MidnightBorder = SurfaceLightBorder
val MidnightBorderGlow = PrimaryBlueBorder

val TextPrimaryDark = TextPrimary
val TextSecondaryDark = TextSecondary
val TextTertiaryDark = TextTertiary

val TextPrimaryLight = TextPrimary
val TextSecondaryLight = TextSecondary

val GenuineGreenLight = GenuineGreen
val ForgeryRedLight = ForgeryRed

val PrimaryCyberGradient = PrimaryBrandGradient
val CardGlassGradient = CardGlowGradient
val HeroGlowGradient = SoftSkyGradient
