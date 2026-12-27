package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Dark Neumorphism Palette (strict contrast >= 4.5:1 against #262A33)
val NeuBase = Color(0xFF262A33)
val NeuSurface = Color(0xFF2B303B)
val NeuSurfaceElevated = Color(0xFF303642)
val NeuSurfaceSunken = Color(0xFF1F232B)
val NeuHighlight = Color(0xFF3A4150)
val NeuShadow = Color(0xFF171A20)
val NeuOutline = Color(0xFF3B4252)

// Text colors
val NeuTextPrimary = Color(0xFFE6E9F0)   // ~11.8:1 on #262A33
val NeuTextSecondary = Color(0xFFB0B8C9) // ~6.9:1 on #262A33
val NeuTextMuted = Color(0xFFA3ADBF)     // >= 4.9:1 on #303642 and #24314D

// Accents & semantic
val NeuAccent = Color(0xFF7DA2FF)        // >= 4.9:1 on #303642 and #24314D
val NeuAccentDeep = Color(0xFF567BE0)
val NeuOnAccent = Color(0xFF101520)      // ~8.2:1 on #7DA2FF
val NeuAccentContainer = Color(0xFF24314D)

val NeuSuccess = Color(0xFF5CD6A9)       // ~7.9:1 on #262A33
val NeuSuccessContainer = Color(0xFF213C35)

val NeuWarning = Color(0xFFFFB86B)       // ~7.8:1 on #262A33
val NeuWarningContainer = Color(0xFF3F3124)

val NeuDanger = Color(0xFFFF7A85)        // ~5.4:1 on #262A33
val NeuDangerContainer = Color(0xFF42272D)

// Palette reserved for per-account colors (Tahap 1 default + Tahap 2 picker ready)
val AccountColorPalette = listOf(
    Color(0xFF7DA2FF), // Periwinkle Blue
    Color(0xFF5CD6A9), // Mint
    Color(0xFFFFB86B), // Amber
    Color(0xFFC099FF), // Lavender
    Color(0xFFFF7A85), // Coral
    Color(0xFF63D2FF), // Sky Cyan
)
