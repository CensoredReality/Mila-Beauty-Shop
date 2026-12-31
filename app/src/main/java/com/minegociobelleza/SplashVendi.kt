package com.minegociobelleza

import android.media.MediaPlayer
import android.util.Base64
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** Duración total de la entrada, en milisegundos. */
private const val SPLASH_MS = 2100

/** Partes de texto que juntas forman el sonido de la entrada (2,10 s). */
private val PARTES_SONIDO = intArrayOf(
    R.raw.splash_audio_00a, R.raw.splash_audio_00b,
    R.raw.splash_audio_01, R.raw.splash_audio_02, R.raw.splash_audio_03,
    R.raw.splash_audio_04, R.raw.splash_audio_05, R.raw.splash_audio_06,
    R.raw.splash_audio_07, R.raw.splash_audio_08, R.raw.splash_audio_09
)

/** Segundo en que empieza a revelarse el menú de abajo y desaparece el splash. */
private const val SPLASH_FINAL = 1.80f

private val SPLASH_FONDO = Color(0xFF0B1915)
private val SPLASH_VERDE = Color(0xFF2BE07F)
private val SPLASH_VERDE_CLARO = Color(0xFF9CFFD2)
private val SPLASH_ORO = Color(0xFFFBC02D)

private fun svTramo(desde: Float, hasta: Float, t: Float): Float =
    ((t - desde) / (hasta - desde)).coerceIn(0f, 1f)

private fun svOutCubic(x: Float): Float = 1f - (1f - x).pow(3)

private fun svInOutCubic(x: Float): Float =
    if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f

private fun svBackOut(x: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    return 1f + c3 * (x - 1f).pow(3) + c1 * (x - 1f).pow(2)
}

/**
 * Pantalla de entrada de Vendí con su animación.
 *
 * Ocupa toda la pantalla y tapa el menú mientras dura. Se puede saltar
 * tocando la pantalla. [onFaseFinal] avisa cuando el menú de abajo debe
 * empezar a revelarse; [onTerminar] avisa cuando hay que quitar el splash.
 */
@Composable
fun SplashVendi(
    duracionMs: Int = SPLASH_MS,
    onFaseFinal: () -> Unit = {},
    onTerminar: () -> Unit
) {
    val tiempo = remember { Animatable(0f) }
    var salir by remember { mutableStateOf(false) }
    val medidor = rememberTextMeasurer()
    val duracionS = duracionMs / 1000f

    // Sonido de la entrada: dura lo mismo que la animación (2,10 s).
    // El audio está guardado en partes de texto; aquí se arma y se reproduce.
    // Se corta al saltar la pantalla o al terminar, porque este bloque se libera.
    // Si los sonidos están apagados en Ajustes, no se reproduce.
    val contexto = LocalContext.current
    DisposableEffect(Unit) {
        val sonido = if (!Sonidos.activo(contexto, Sonidos.CLAVE_ENTRADA)) null else runCatching {
            val texto = StringBuilder()
            for (id in PARTES_SONIDO) {
                texto.append(contexto.resources.openRawResource(id).bufferedReader().use { it.readText() })
            }
            val archivo = File(contexto.cacheDir, "splash_vendi.ogg")
            archivo.writeBytes(Base64.decode(texto.toString(), Base64.DEFAULT))
            MediaPlayer().apply {
                setDataSource(archivo.absolutePath)
                prepare()
                start()
            }
        }.getOrNull()
        onDispose {
            runCatching { sonido?.stop() }
            runCatching { sonido?.release() }
        }
    }

    LaunchedEffect(Unit) {
        launch {
            delay((SPLASH_FINAL * 1000f).toLong())
            onFaseFinal()
        }
        tiempo.animateTo(1f, tween(duracionMs, easing = LinearEasing))
        salir = true
    }
    LaunchedEffect(salir) {
        if (salir) onTerminar()
    }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val t = tiempo.value * duracionS
                val pFin = svTramo(SPLASH_FINAL, duracionS, t)
                alpha = 1f - pFin * pFin
            }
            .semantics {
                contentDescription = "Entrada de Vendí"
                onClick(label = "Saltar la entrada") { salir = true; true }
            }
            .pointerInput(Unit) {
                detectTapGestures { salir = true }
            }
    ) {
        val u = density
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h * 0.40f
        val t = tiempo.value * duracionS

        // Fondo verde oscuro con un brillo suave detrás del logo
        drawRect(color = SPLASH_FONDO)
        val pulsoFondo = svTramo(0f, 0.5f, t) * (1f - 0.7f * svTramo(1.2f, 1.8f, t))
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF1A4A36).copy(alpha = 0.35f + 0.55f * pulsoFondo),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = w * 0.85f
            )
        )

        // Paso 1: destello de luz concéntrico que sale del centro
        if (t < 0.85f) {
            for (i in 0..2) {
                val q = svOutCubic(svTramo(0f, 0.85f, t) * 1.15f - i * 20f / 100f)
                if (q > 0f && q < 1f) {
                    val radio = (54f + 130f * q) * u
                    val alfa = sin(PI * q).toFloat() * 0.28f * (1f - 0.3f * i)
                    drawCircle(
                        color = SPLASH_VERDE_CLARO.copy(alpha = alfa),
                        radius = radio,
                        center = Offset(cx, cy),
                        style = Stroke(width = (1.6f - 0.3f * i) * u)
                    )
                }
            }
        }

        val p1 = svTramo(0f, 0.5f, t)
        val p2 = svTramo(0.5f, 1.2f, t)
        val p3 = svTramo(1.2f, 1.8f, t)

        val alfaNucleo = svOutCubic(p1)
        val alfaTarjeta = svOutCubic(p2)
        val alfaAro = svOutCubic(svTramo(0.5f, 0.72f, t))

        // Halo suave del núcleo
        if (alfaNucleo > 0f) {
            val radioHalo = 76f * u
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF5FE5AB).copy(alpha = 0.32f * alfaNucleo),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = radioHalo
                ),
                radius = radioHalo,
                center = Offset(cx, cy)
            )
        }

        // Destello de impacto al cerrarse el aro (fase 3)
        val pImpacto = svTramo(1.2f, 1.56f, t)
        if (pImpacto > 0f && pImpacto < 1f) {
            val q = svOutCubic(pImpacto)
            val radioFlash = 160f * u
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        SPLASH_VERDE_CLARO.copy(alpha = 0.30f * (1f - q)),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = radioFlash
                ),
                radius = radioFlash,
                center = Offset(cx, cy)
            )
        }

        val radioAro = 84f * u

        // Pista tenue y resplandor del aro
        if (alfaAro > 0f) {
            drawCircle(
                color = Color(0xFF1A4E3A).copy(alpha = 0.55f * alfaAro),
                radius = radioAro,
                center = Offset(cx, cy),
                style = Stroke(width = 9f * u)
            )
            drawCircle(
                color = SPLASH_VERDE.copy(alpha = 0.10f * alfaAro),
                radius = radioAro,
                center = Offset(cx, cy),
                style = Stroke(width = 18f * u)
            )
            drawCircle(
                color = SPLASH_VERDE.copy(alpha = 0.16f * alfaAro),
                radius = radioAro,
                center = Offset(cx, cy),
                style = Stroke(width = 11f * u)
            )
        }

        // Escala del logo: emerge, se asienta y rebota en el impacto
        val escalaEmerger = 0.55f + 0.45f * svBackOut(p1)
        val escalaTarjeta = 0.72f + 0.28f * svBackOut(svOutCubic(p2))
        val p3e = svOutCubic(p3)
        val escalaRebote = 1f + 0.10f * sin(PI * p3e).toFloat() * (1f - p3e) * 1.6f
        val escalaLogo = escalaEmerger * escalaTarjeta * escalaRebote

        // Contenedor verde redondeado con textura de cristal (fase 2)
        if (alfaTarjeta > 0f) {
            scale(escalaLogo, escalaLogo, pivot = Offset(cx, cy)) {
                val esquina = CornerRadius(30f * u, 30f * u)
                // Sombra
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.30f * alfaTarjeta),
                    topLeft = Offset(cx - 54f * u, cy - 48f * u),
                    size = Size(108f * u, 108f * u),
                    cornerRadius = esquina
                )
                // Relleno con degradado de cristal
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF2F936C).copy(alpha = 0.96f * alfaTarjeta),
                            Color(0xFF155B43).copy(alpha = 0.96f * alfaTarjeta),
                            Color(0xFF0B2C22).copy(alpha = 0.96f * alfaTarjeta)
                        ),
                        start = Offset(cx - 54f * u, cy - 54f * u),
                        end = Offset(cx + 54f * u, cy + 54f * u)
                    ),
                    topLeft = Offset(cx - 54f * u, cy - 54f * u),
                    size = Size(108f * u, 108f * u),
                    cornerRadius = esquina
                )
                // Reflejo superior
                val recorte = Path().apply {
                    addRoundRect(
                        RoundRect(
                            Rect(cx - 54f * u, cy - 54f * u, cx + 54f * u, cy + 54f * u),
                            esquina
                        )
                    )
                }
                clipPath(recorte) {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.18f * alfaTarjeta),
                                Color.Transparent
                            ),
                            start = Offset(cx, cy - 54f * u),
                            end = Offset(cx, cy + 8f * u)
                        ),
                        topLeft = Offset(cx - 54f * u, cy - 54f * u),
                        size = Size(108f * u, 108f * u)
                    )
                }
                // Borde de cristal
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.22f * alfaTarjeta),
                    topLeft = Offset(cx - 54f * u, cy - 54f * u),
                    size = Size(108f * u, 108f * u),
                    cornerRadius = esquina,
                    style = Stroke(width = 1.4f * u)
                )
            }
        }

        // Núcleo: la "V" blanca y el trazo amarillo inclinado
        if (alfaNucleo > 0f) {
            scale(escalaLogo, escalaLogo, pivot = Offset(cx, cy)) {
                val v = Path().apply {
                    moveTo(cx - 25f * u, cy - 22f * u)
                    lineTo(cx + 0.5f * u, cy + 26f * u)
                    lineTo(cx + 25f * u, cy - 22f * u)
                }
                drawPath(
                    path = v,
                    color = Color.White.copy(alpha = alfaNucleo),
                    style = Stroke(
                        width = 7.5f * u,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
                drawLine(
                    color = SPLASH_ORO.copy(alpha = alfaNucleo),
                    start = Offset(cx + 7f * u, cy - 30f * u),
                    end = Offset(cx + 31f * u, cy - 43f * u),
                    strokeWidth = 7f * u,
                    cap = StrokeCap.Round
                )
            }
        }

        // Aro orbital verde que gira y se cierra en el impacto (fases 2 y 3)
        if (alfaAro > 0f) {
            val barrido = 40f + 260f * svInOutCubic(p2) + 60f * svOutCubic(p3)
            val giro = -90f + (t - 0.5f).coerceAtLeast(0f) * 250f
            val pincel = Brush.sweepGradient(
                colors = listOf(
                    Color(0xFF0E5A3A),
                    SPLASH_VERDE,
                    Color(0xFFB6FFDA),
                    SPLASH_VERDE,
                    Color(0xFF0E5A3A)
                ),
                center = Offset(cx, cy)
            )
            drawArc(
                brush = pincel,
                startAngle = giro,
                sweepAngle = barrido.coerceAtMost(359f),
                useCenter = false,
                topLeft = Offset(cx - radioAro, cy - radioAro),
                size = Size(radioAro * 2f, radioAro * 2f),
                alpha = alfaAro,
                style = Stroke(width = 7.5f * u, cap = StrokeCap.Round)
            )
        }

        // Onda de choque al cerrar el aro
        if (pImpacto > 0f && pImpacto < 1f) {
            val q = svOutCubic(pImpacto)
            drawCircle(
                color = Color(0xFF7CF7BD).copy(alpha = (1f - q) * 0.50f),
                radius = radioAro + 60f * u * q,
                center = Offset(cx, cy),
                style = Stroke(width = (6f * (1f - q) + 1f) * u)
            )
            drawCircle(
                color = Color(0xFFE6C766).copy(alpha = (1f - q) * 0.35f),
                radius = radioAro + 34f * u * q,
                center = Offset(cx, cy),
                style = Stroke(width = (3f * (1f - q) + 0.8f) * u)
            )
        }

        // Partículas doradas sutiles (fase 3)
        val pParticulas = svTramo(1.2f, 1.78f, t)
        if (pParticulas > 0f && pParticulas < 1f) {
            val q = svOutCubic(pParticulas)
            for (i in 0 until 18) {
                val semilla = ((i * 73) % 100) / 100f
                val ang = (i / 18f) * 2f * PI.toFloat() + (semilla - 0.5f) * 0.5f
                val dist = (98f + 52f * semilla + 34f * q) * u
                val px = cx + cos(ang) * dist
                val py = cy + sin(ang) * dist
                val alfa = (1f - q).pow(1.5f) * (0.45f + 0.5f * semilla)
                val tam = (4.2f - 2.0f * q) * u * (0.6f + 0.6f * semilla)
                val color = if (i % 3 == 0) SPLASH_ORO else Color(0xFFE9D7A0)
                if (i % 2 == 0) {
                    drawCircle(color.copy(alpha = alfa), radius = tam, center = Offset(px, py))
                } else {
                    val dir = ang + 1.2f
                    drawLine(
                        color = color.copy(alpha = alfa),
                        start = Offset(px - cos(dir) * tam * 1.6f, py - sin(dir) * tam * 1.6f),
                        end = Offset(px + cos(dir) * tam * 1.6f, py + sin(dir) * tam * 1.6f),
                        strokeWidth = tam * 0.8f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        // Nombre y subtítulo (fase 3)
        val tt = svTramo(1.32f, 1.68f, t)
        if (tt > 0f) {
            val ae = svOutCubic(tt)
            val titulo = medidor.measure(
                AnnotatedString("Vendí"),
                TextStyle(
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    letterSpacing = (-0.5).sp
                )
            )
            val yTitulo = cy + 130f * u + (1f - ae) * 16f * u
            drawText(
                textLayoutResult = titulo,
                topLeft = Offset(cx - titulo.size.width / 2f, yTitulo),
                alpha = ae
            )
            val sub = medidor.measure(
                AnnotatedString("Tus ventas en control"),
                TextStyle(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFFB7C7C0),
                    letterSpacing = 0.3.sp
                )
            )
            val ySub = yTitulo + titulo.size.height - 2f * u
            drawText(
                textLayoutResult = sub,
                topLeft = Offset(cx - sub.size.width / 2f, ySub + (1f - ae) * 10f * u),
                alpha = ae
            )
        }
    }
}
