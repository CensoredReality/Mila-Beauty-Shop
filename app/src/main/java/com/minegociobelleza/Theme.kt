package com.minegociobelleza

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Colores de marca de Vendí
val MarcaVerde = Color(0xFF145A43)
val MarcaVerdeOscuro = Color(0xFF1E7B60)

private val ColoresClaro = lightColorScheme(
    primary = Color(0xFF145A43),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEBE3),
    onPrimaryContainer = Color(0xFF0B3B31),
    secondary = Color(0xFF146B5C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD7EFE7),
    onSecondaryContainer = Color(0xFF0B3B31),
    tertiary = Color(0xFF8A5A00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFEBC2),
    onTertiaryContainer = Color(0xFF2E1F00),
    background = Color(0xFFF5F8F6),
    onBackground = Color(0xFF10201A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF10201A),
    surfaceVariant = Color(0xFFEEF4F1),
    onSurfaceVariant = Color(0xFF566B63),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF9FBFA),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFECF3EF),
    surfaceContainerHighest = Color(0xFFE4EEE9),
    outline = Color(0xFF8EA39A),
    outlineVariant = Color(0xFFDCE6E1),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    inverseSurface = Color(0xFF2B3531),
    inverseOnSurface = Color(0xFFEEF3F0),
    inversePrimary = Color(0xFF7DDDBB),
    surfaceTint = Color(0xFF145A43),
    scrim = Color.Black
)

private val ColoresOscuro = darkColorScheme(
    primary = Color(0xFF1E7B60),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0F3B2E),
    onPrimaryContainer = Color(0xFF9EF2D6),
    secondary = Color(0xFF7EF0D4),
    onSecondary = Color(0xFF00382D),
    secondaryContainer = Color(0xFF1F4D45),
    onSecondaryContainer = Color(0xFFCFF7EC),
    tertiary = Color(0xFFFFD37A),
    onTertiary = Color(0xFF3A2800),
    tertiaryContainer = Color(0xFF4A3410),
    onTertiaryContainer = Color(0xFFFFE3A8),
    background = Color(0xFF080E0C),
    onBackground = Color(0xFFE3EDE8),
    surface = Color(0xFF111C18),
    onSurface = Color(0xFFE3EDE8),
    surfaceVariant = Color(0xFF1A2A24),
    onSurfaceVariant = Color(0xFFA4B8AF),
    surfaceContainerLowest = Color(0xFF0A120F),
    surfaceContainerLow = Color(0xFF0E1714),
    surfaceContainer = Color(0xFF111C18),
    surfaceContainerHigh = Color(0xFF17251F),
    surfaceContainerHighest = Color(0xFF1D2E27),
    outline = Color(0xFF3B544A),
    outlineVariant = Color(0xFF20352D),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFE3EDE8),
    inverseOnSurface = Color(0xFF28332E),
    inversePrimary = Color(0xFF145A43),
    surfaceTint = Color(0xFF1E7B60),
    scrim = Color.Black
)

/** Cifras tabulares: los montos no cambian de ancho al actualizarse */
private fun TextStyle.num() = copy(fontFeatureSettings = "tnum")

private val BaseTypography = Typography()
val VendiTypography = Typography(
    displayLarge = BaseTypography.displayLarge.num().copy(fontWeight = FontWeight.Bold),
    displayMedium = BaseTypography.displayMedium.num().copy(fontWeight = FontWeight.Bold),
    displaySmall = BaseTypography.displaySmall.num().copy(fontWeight = FontWeight.Bold),
    headlineLarge = BaseTypography.headlineLarge.num().copy(fontWeight = FontWeight.Bold),
    headlineMedium = BaseTypography.headlineMedium.num().copy(fontWeight = FontWeight.Bold),
    headlineSmall = BaseTypography.headlineSmall.num().copy(fontWeight = FontWeight.Bold),
    titleLarge = BaseTypography.titleLarge.num().copy(fontWeight = FontWeight.Bold),
    titleMedium = BaseTypography.titleMedium.num().copy(fontWeight = FontWeight.SemiBold),
    titleSmall = BaseTypography.titleSmall.num().copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = BaseTypography.bodyLarge.num(),
    bodyMedium = BaseTypography.bodyMedium.num(),
    bodySmall = BaseTypography.bodySmall.num(),
    labelLarge = BaseTypography.labelLarge.num(),
    labelMedium = BaseTypography.labelMedium.num(),
    labelSmall = BaseTypography.labelSmall.num()
)

/** 24dp tarjetas y diálogos · 16dp inputs y botones · 12dp/8dp detalles */
val VendiShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun VendiTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) ColoresOscuro else ColoresClaro,
        shapes = VendiShapes,
        typography = VendiTypography,
        content = content
    )
}

/** Estilo de cifras tabulares para montos que usan un tamaño propio */
val TextStyle.tnum: TextStyle
    get() = copy(fontFeatureSettings = "tnum")