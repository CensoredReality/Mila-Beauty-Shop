package com.minegociobelleza

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Duración exacta del sonido de impresora (ticket.mp3 = 1,593 s). La animación usa el mismo tiempo */
private const val DURACION_MS = 1593

/** Momentos del sonido: motor 0-900 ms, corte 1150-1450 ms (ver análisis del audio) */
private const val MS_MOTOR = 900f
private const val MS_CORTE = 1150f

private fun clamp01(x: Float) = x.coerceIn(0f, 1f)
private fun easeOut(x: Float) = 1f - (1f - clamp01(x)).pow(3)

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
 * Animación de venta exitosa. Todo se calcula desde un único tiempo (0 a 1593 ms),
 * que es exactamente la duración del sonido. Así suenan y se ven juntos.
 */
@Composable
fun ExitoVenta(onFinish: () -> Unit) {
    val context = LocalContext.current
    val tiempo = remember { Animatable(0f) }
    val particulas = remember { generarParticulas() }
    val color = MaterialTheme.colorScheme.primary

    LaunchedEffect(Unit) {
        sonidoLogro(context)
        tiempo.animateTo(DURACION_MS.toFloat(), tween(DURACION_MS, easing = LinearEasing))
        onFinish()
    }

    val t = tiempo.value
    val anillo = easeOut(t / MS_MOTOR)
    val destello = exp(-((t - 1200f) / 120f).pow(2))
    val check = clamp01((t - MS_CORTE) / 300f)
    val textoAlpha = clamp01((t - 1450f) / 140f)
    val escalaLogo = 0.88f + 0.12f * easeOut(t / 400f) + 0.07f * destello

    Box(
        Modifier.fillMaxSize().background(Color(0xE6000000)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f - 40.dp.toPx()
            val radio = 88.dp.toPx()
            val grosor = 12.dp.toPx()

            // Halo de luz detrás del anillo, que palpita con el corte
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

            // Check con brillo, dibujado en el corte
            if (check > 0f) {
                val p1 = Offset(cx - radio * 0.42f, cy + radio * 0.02f)
                val p2 = Offset(cx - radio * 0.08f, cy + radio * 0.36f)
                val p3 = Offset(cx + radio * 0.46f, cy - radio * 0.30f)
                val a1 = minOf(1f, check * 2f)
                val a2 = clamp01((check - 0.5f) * 2f)
                val seg1 = Offset(p1.x + (p2.x - p1.x) * a1, p1.y + (p2.y - p1.y) * a1)
                val seg2 = Offset(p2.x + (p3.x - p2.x) * a2, p2.y + (p3.y - p2.y) * a2)
                val brillo = 26.dp.toPx()
                val trazo = 11.dp.toPx()
                drawLine(color.copy(alpha = 0.55f * destello), p1, seg1, brillo, StrokeCap.Round)
                drawLine(Color.White, p1, seg1, trazo, StrokeCap.Round)
                if (a2 > 0f) {
                    drawLine(color.copy(alpha = 0.55f * destello), p2, seg2, brillo, StrokeCap.Round)
                    drawLine(Color.White, p2, seg2, trazo, StrokeCap.Round)
                }
            }

            // Confeti que sale con el corte y cae
            val edad = (t - MS_CORTE) / 1000f
            if (edad > 0f) {
                particulas.forEach { p ->
                    val alpha = (1f - edad / 0.45f).coerceIn(0f, 1f)
                    if (alpha > 0f) {
                        val d = p.velocidad * edad * density
                        val x = cx + cos(p.angulo) * d
                        val y = cy + sin(p.angulo) * d + 220.dp.toPx() * edad * edad
                        drawCircle(p.color.copy(alpha = alpha), p.radio * density, Offset(x, y))
                    }
                }
            }
        }

        Image(
            painterResource(R.drawable.ic_logo), null,
            Modifier
                .offset(y = (-40).dp)
                .size(84.dp)
                .graphicsLayer { scaleX = escalaLogo; scaleY = escalaLogo }
        )

        Column(
            Modifier.offset(y = 115.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "¡Venta exitosa!", color = Color.White.copy(alpha = textoAlpha),
                fontSize = 22.sp, fontWeight = FontWeight.Bold
            )
            Text("Vendí", color = color.copy(alpha = textoAlpha), fontSize = 16.sp)
        }
    }
}
