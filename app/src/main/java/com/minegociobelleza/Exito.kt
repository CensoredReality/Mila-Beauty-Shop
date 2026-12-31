package com.minegociobelleza

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Duración exacta del sonido de impresora (ticket.mp3 = 1,593 s). La animación usa el mismo tiempo */
private const val DURACION_MS = 1593

/** Momentos del sonido: motor 0-900 ms, corte 1150 ms en adelante */
private const val MS_MOTOR = 900f
private const val MS_CORTE = 1150f

private fun clamp01(x: Float) = x.coerceIn(0f, 1f)
private fun easeOut(x: Float) = 1f - (1f - clamp01(x)).pow(3)

/** Empieza suave, acelera y termina suave: el anillo no da tirones al arrancar */
private fun easeInOut(x: Float): Float {
    val c = clamp01(x)
    return if (c < 0.5f) 4f * c * c * c else 1f - (-2f * c + 2f).pow(3) / 2f
}

private class Particula(val angulo: Float, val velocidad: Float, val color: Color, val radio: Float)

private fun generarParticulas(): List<Particula> {
    val rnd = Random(42)
    val colores = listOf(Color(0xFFFFC857), Color.White, Color(0xFF7EF0D4), Color(0xFF2ECC71))
    return List(26) {
        Particula(
            angulo = rnd.nextFloat() * 6.2832f,
            velocidad = 170f + rnd.nextFloat() * 160f,
            color = colores[rnd.nextInt(colores.size)],
            radio = 2f + rnd.nextFloat() * 2.5f
        )
    }
}

/**
 * Animación de venta exitosa. El logo se dibuja completo en código (fondo, palito, V y el palito
 * que se alarga), así todas las piezas usan la misma medida y no se separan en ningún teléfono.
 */
@Composable
fun ExitoVenta(onFinish: () -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val tiempo = remember { Animatable(0f) }
    val scrim = remember { Animatable(0f) }
    val particulas = remember { generarParticulas() }
    val color = MaterialTheme.colorScheme.primary
    var cerrando by remember { mutableStateOf(false) }
    fun cerrar() {
        if (cerrando) return
        cerrando = true
        onFinish()
    }

    LaunchedEffect(Unit) {
        sonidoLogro(context)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        // El velo oscuro entra poco a poco, no de golpe
        launch { scrim.animateTo(1f, tween(VendiMotion.ENTER_MS, easing = FastOutSlowInEasing)) }
        tiempo.animateTo(DURACION_MS.toFloat(), tween(DURACION_MS, easing = LinearEasing))
        cerrar()
    }

    val t = tiempo.value
    val anillo = easeInOut(t / MS_MOTOR)
    val destello = exp(-((t - 1200f) / 120f).pow(2))
    val alargue = clamp01((t - MS_CORTE) / 260f)
    val textoAlpha = clamp01((t - 1450f) / 140f)
    val escalaLogo = 0.88f + 0.12f * easeOut(t / 400f) + 0.07f * destello

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.90f * scrim.value))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                // Se puede descartar tocando la pantalla, pero no en los primeros 650 ms
                if (tiempo.value >= 650f) cerrar()
            }
            .semantics { contentDescription = "Venta guardada" },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f - 40.dp.toPx()
            val radio = 88.dp.toPx()
            val grosor = 12.dp.toPx()

            // Halo de luz que palpita con el corte
            val halo = radio * 2.1f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color.copy(alpha = 0.30f + 0.35f * destello), Color.Transparent),
                    center = Offset(cx, cy), radius = halo
                ),
                radius = halo, center = Offset(cx, cy)
            )

            // Anillo de fondo y anillo que se llena con el motor
            val esquina = Offset(cx - radio, cy - radio)
            val tamaño = Size(radio * 2, radio * 2)
            drawArc(color.copy(alpha = 0.22f), -90f, 360f, false, esquina, tamaño, style = Stroke(grosor))
            drawArc(
                color, -90f, 360f * anillo, false, esquina, tamaño,
                style = Stroke(grosor, cap = StrokeCap.Round)
            )

            // Logo dibujado completo, medido desde un mismo lado (lado = 1)
            val lado = 84.dp.toPx() * escalaLogo
            fun p(x: Float, y: Float) = Offset(cx - lado / 2 + lado * x, cy - lado / 2 + lado * y)

            // Fondo redondeado del logo
            drawRoundRect(
                color = Color(0xFF146B5C),
                topLeft = Offset(cx - lado / 2, cy - lado / 2),
                size = Size(lado, lado),
                cornerRadius = CornerRadius(lado * 0.22f)
            )
            // Palito amarillo de arriba
            drawLine(Color(0xFFFFC857), p(0.48f, 0.31f), p(0.70f, 0.15f), lado * 0.06f, StrokeCap.Round)

            // La V y su palito derecho forman una sola línea continua.
            // El palito se alarga en la misma dirección que el brazo de la V
            val punta = Offset(0.77f, 0.36f)
            val dx = 0.16f * alargue
            val dy = -0.28f * alargue
            val trazo = Path().apply {
                moveTo(p(0.24f, 0.36f).x, p(0.24f, 0.36f).y)
                lineTo(p(0.50f, 0.82f).x, p(0.50f, 0.82f).y)
                lineTo(p(punta.x, punta.y).x, p(punta.x, punta.y).y)
                val fin = p(punta.x + dx, punta.y + dy)
                lineTo(fin.x, fin.y)
            }
            // Brillo detrás del trazo (sube con el corte)
            drawPath(
                trazo, color.copy(alpha = 0.55f * destello),
                style = Stroke(lado * 0.20f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                trazo, Color.White,
                style = Stroke(lado * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Confeti que sale con el corte y cae
            val edad = (t - MS_CORTE) / 1000f
            if (edad > 0f) {
                particulas.forEach { pa ->
                    val alpha = (1f - edad / 0.45f).coerceIn(0f, 1f)
                    if (alpha > 0f) {
                        val d = pa.velocidad * edad * density
                        val x = cx + cos(pa.angulo) * d
                        val y = cy + sin(pa.angulo) * d + 220.dp.toPx() * edad * edad
                        drawCircle(pa.color.copy(alpha = alpha), pa.radio * density, Offset(x, y))
                    }
                }
            }
        }

        Column(
            Modifier.offset(y = 115.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "¡Venta exitosa!", color = Color.White.copy(alpha = textoAlpha),
                fontSize = 22.sp, fontWeight = FontWeight.Bold
            )
            Text("Vendí", color = Color(0xFF7EF0D4).copy(alpha = textoAlpha), fontSize = 16.sp)
        }
    }
}
