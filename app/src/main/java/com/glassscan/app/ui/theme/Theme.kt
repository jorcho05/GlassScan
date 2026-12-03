package com.glassscan.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class GlassPalette(
    val dark: Boolean,
    val bgTop: Color,
    val bgBottom: Color,
    val blobs: List<Color>,
    /** Tinte que se aplica sobre el fondo desenfocado. */
    val glassTint: Color,
    /** Relleno cuando no hay desenfoque disponible. */
    val glassFallback: Color,
    val gloss: Float,
    val rimLight: Color,
    val rimDark: Color,
    val text: Color,
    val textSecondary: Color,
    val accent: Color,
    val accent2: Color,
    val danger: Color,
    val paperShadow: Color,
)

val Accent = Color(0xFF2F7BFF)
val Accent2 = Color(0xFF7B5CFF)

private val LightPalette = GlassPalette(
    dark = false,
    bgTop = Color(0xFFF2F5FF),
    bgBottom = Color(0xFFE9EDF8),
    blobs = listOf(Color(0xFF8DB6FF), Color(0xFFFFB3D9), Color(0xFF9AF0D6), Color(0xFFC6B5FF)),
    glassTint = Color.White.copy(alpha = 0.42f),
    glassFallback = Color.White.copy(alpha = 0.86f),
    gloss = 0.35f,
    rimLight = Color.White.copy(alpha = 0.95f),
    rimDark = Color.White.copy(alpha = 0.25f),
    text = Color(0xFF0E1222),
    textSecondary = Color(0xFF5B6275),
    accent = Accent,
    accent2 = Accent2,
    danger = Color(0xFFFF3B30),
    paperShadow = Color(0x33203060),
)

private val DarkPalette = GlassPalette(
    dark = true,
    bgTop = Color(0xFF0B0E1A),
    bgBottom = Color(0xFF05060C),
    blobs = listOf(Color(0xFF1F4DB8), Color(0xFF7A2C8F), Color(0xFF0F6E66), Color(0xFF4630A8)),
    glassTint = Color(0xFF1A1D2B).copy(alpha = 0.38f),
    glassFallback = Color(0xFF1A1D2B).copy(alpha = 0.92f),
    gloss = 0.12f,
    rimLight = Color.White.copy(alpha = 0.45f),
    rimDark = Color.White.copy(alpha = 0.08f),
    text = Color(0xFFF3F5FF),
    textSecondary = Color(0xFFA3A9BD),
    accent = Color(0xFF4C8DFF),
    accent2 = Color(0xFF9277FF),
    danger = Color(0xFFFF453A),
    paperShadow = Color(0x66000000),
)

/** Paleta fija para pantallas oscuras (cámara, recorte). */
val CameraPalette = DarkPalette.copy(
    glassTint = Color(0xFF101218).copy(alpha = 0.30f),
    glassFallback = Color(0xFF15171F).copy(alpha = 0.78f),
)

val LocalGlass = staticCompositionLocalOf { LightPalette }

private val AppTypography = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 15.sp),
    bodySmall = TextStyle(fontSize = 13.sp),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun GlassScanTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val palette = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) darkColorScheme(
        primary = palette.accent, secondary = palette.accent2, background = palette.bgBottom,
        surface = Color(0xFF151826), onSurface = palette.text, onBackground = palette.text,
    ) else lightColorScheme(
        primary = palette.accent, secondary = palette.accent2, background = palette.bgBottom,
        surface = Color.White, onSurface = palette.text, onBackground = palette.text,
    )
    CompositionLocalProvider(LocalGlass provides palette) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, content = content)
    }
}
