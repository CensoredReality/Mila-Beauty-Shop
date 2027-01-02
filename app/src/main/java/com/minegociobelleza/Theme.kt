package com.minegociobelleza

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// Colores de marca de Vendí
val MarcaVerde = Color(0xFF145A43)
val MarcaVerdeOscuro = Color(0xFF1E7B60)
/** Dorado del botón de nueva venta y su texto oscuro */
val MarcaOro = Color(0xFFF6C344)
val MarcaTinta = Color(0xFF0B2E1E)

/** Duraciones y curva comunes de toda la app: un solo lugar para ajustar el ritmo */
object VendiMotion {
    const val FAST_MS = 160
    const val PRESS_MS = 120
    const val TAB_MS = 180
    const val THEME_MS = 220
    const val ENTER_MS = 260
    const val EXIT_MS = 180
    val easing: Easing = FastOutSlowInEasing
}

private val ColoresClaro = lightColorScheme(
    primary = Color(0xFF0E6640),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFBFE0D2),
    onPrimaryContainer = Color(0xFF0B3B31),
    secondary = Color(0xFF0E6640),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF0E6640),
    onSecondaryContainer = Color(0xFFFFFFFF),
    tertiary = Color(0xFF7A4F00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFEBC2),
    onTertiaryContainer = Color(0xFF2E1F00),
    background = Color(0xFFE0EBE5),
    onBackground = Color(0xFF10201A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF10201A),
    surfaceVariant = Color(0xFFD2E4DA),
    onSurfaceVariant = Color(0xFF3F5B4F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4F9F6),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFDAE8E1),
    surfaceContainerHighest = Color(0xFFCDE0D6),
    outline = Color(0xFF5F8072),
    outlineVariant = Color(0xFFA9C2B6),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    inverseSurface = Color(0xFF2B3531),
    inverseOnSurface = Color(0xFFEEF3F0),
    inversePrimary = Color(0xFF7DDDBB),
    surfaceTint = Color(0xFF0E6640),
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

/** Colores con significado propio que Material no trae: éxito y aviso */
@Immutable
data class VendiExtras(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val pill: Color,
    val onPill: Color,
    val plato: Color,
    val ilustracion: Color,
    val oroDecor: Color,
    val bordeTarjeta: Color
)

private val ExtrasClaro = VendiExtras(
    success = Color(0xFF145A43),
    onSuccess = Color.White,
    successContainer = Color(0xFFCDEBE3),
    onSuccessContainer = Color(0xFF0B3B31),
    warning = Color(0xFF7A4F00),
    onWarning = Color.White,
    warningContainer = Color(0xFFFFEBC2),
    onWarningContainer = Color(0xFF2E1F00),
    pill = Color(0xFF0E6640),
    onPill = Color(0xFFFFFFFF),
    plato = Color(0xFFB9D5C7),
    ilustracion = Color(0xFF0B4E33),
    oroDecor = Color(0xFFB5790A),
    bordeTarjeta = Color(0xFF688B7B)
)

private val ExtrasOscuro = VendiExtras(
    success = Color(0xFF7DDDBB),
    onSuccess = Color(0xFF00382D),
    successContainer = Color(0xFF0F3B2E),
    onSuccessContainer = Color(0xFF9EF2D6),
    warning = Color(0xFFFFD37A),
    onWarning = Color(0xFF3A2800),
    warningContainer = Color(0xFF4A3410),
    onWarningContainer = Color(0xFFFFE3A8),
    pill = Color(0xFF1E7B60),
    onPill = Color.White,
    plato = Color.Transparent,
    ilustracion = Color(0xFF1E7B60),
    oroDecor = Color(0xFFFFD37A),
    bordeTarjeta = Color(0xFF20352D)
)

val LocalVendiExtras = staticCompositionLocalOf { ExtrasClaro }

/** Acceso corto a los tokens extra: MaterialTheme.vendi.success, .warning... */
val MaterialTheme.vendi: VendiExtras
    @Composable
    @ReadOnlyComposable
    get() = LocalVendiExtras.current

/** Pasa todos los colores del tema por una transición de 220 ms: sin parpadeo al cambiar claro/oscuro */
@Composable
private fun animarColores(target: ColorScheme): ColorScheme {
    val tr = updateTransition(target, label = "VendiColorScheme")
    return target.copy(
        primary = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.primary }.value,
        onPrimary = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.onPrimary }.value,
        primaryContainer = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.primaryContainer }.value,
        onPrimaryContainer = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.onPrimaryContainer }.value,
        secondary = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.secondary }.value,
        onSecondary = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.onSecondary }.value,
        secondaryContainer = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.secondaryContainer }.value,
        onSecondaryContainer = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.onSecondaryContainer }.value,
        tertiary = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.tertiary }.value,
        onTertiary = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.onTertiary }.value,
        tertiaryContainer = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.tertiaryContainer }.value,
        onTertiaryContainer = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.onTertiaryContainer }.value,
        background = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.background }.value,
        onBackground = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.onBackground }.value,
        surface = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.surface }.value,
        onSurface = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.onSurface }.value,
        surfaceVariant = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.surfaceVariant }.value,
        onSurfaceVariant = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.onSurfaceVariant }.value,
        surfaceContainerLowest = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.surfaceContainerLowest }.value,
        surfaceContainerLow = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.surfaceContainerLow }.value,
        surfaceContainer = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.surfaceContainer }.value,
        surfaceContainerHigh = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.surfaceContainerHigh }.value,
        surfaceContainerHighest = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.surfaceContainerHighest }.value,
        outline = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.outline }.value,
        outlineVariant = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.outlineVariant }.value,
        error = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.error }.value,
        onError = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.onError }.value,
        errorContainer = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.errorContainer }.value,
        onErrorContainer = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.onErrorContainer }.value,
        inverseSurface = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.inverseSurface }.value,
        inverseOnSurface = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.inverseOnSurface }.value,
        inversePrimary = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.inversePrimary }.value,
        surfaceTint = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.surfaceTint }.value,
        scrim = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.scrim }.value
    )
}

@Composable
private fun animarExtras(target: VendiExtras): VendiExtras {
    val tr = updateTransition(target, label = "VendiExtras")
    return VendiExtras(
        success = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.success }.value,
        onSuccess = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.onSuccess }.value,
        successContainer = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.successContainer }.value,
        onSuccessContainer = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.onSuccessContainer }.value,
        warning = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.warning }.value,
        onWarning = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.onWarning }.value,
        warningContainer = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.warningContainer }.value,
        onWarningContainer = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.onWarningContainer }.value,
        pill = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.pill }.value,
        onPill = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.onPill }.value,
        plato = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.plato }.value,
        ilustracion = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.ilustracion }.value,
        oroDecor = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.oroDecor }.value,
        bordeTarjeta = tr.animateColor(transitionSpec = { tween(VendiMotion.THEME_MS, easing = VendiMotion.easing) }) { it.bordeTarjeta }.value
    )
}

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
    val scheme = animarColores(if (darkTheme) ColoresOscuro else ColoresClaro)
    val extras = animarExtras(if (darkTheme) ExtrasOscuro else ExtrasClaro)
    CompositionLocalProvider(LocalVendiExtras provides extras) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = VendiShapes,
            typography = VendiTypography,
            content = content
        )
    }
}

/** Estilo de cifras tabulares para montos que usan un tamaño propio */
val TextStyle.tnum: TextStyle
    get() = copy(fontFeatureSettings = "tnum")
