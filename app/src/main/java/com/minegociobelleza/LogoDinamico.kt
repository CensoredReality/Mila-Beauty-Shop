package com.minegociobelleza

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

private data class PoseLogo(
    val anguloV: Float, val txV: Float, val tyV: Float,
    val anguloO: Float, val txO: Float, val tyO: Float
)

@Composable
fun LogoDinamico(pagerState: PagerState, darkMode: Boolean) {
    val colorV = if (darkMode) Color.White else Color(0xFF145A43)
    val colorOro = if (darkMode) Color(0xFFFFCA4B) else Color(0xFF8A5A00)

    val pathV = remember {
        Path().apply {
            moveTo(-24f, -19.5f)
            lineTo(0f, 19.5f)
            lineTo(24f, -19.5f)
        }
    }
    val pathOro = remember {
        Path().apply {
            moveTo(-16f, 0f)
            lineTo(16f, 0f)
        }
    }

    val poses = remember {
        arrayOf(
            PoseLogo(180f, 0f, -4f, 0f, 0f, 24f),
            PoseLogo(0f, 0f, 2f, -35f, 9f, -16f),
            PoseLogo(-90f, -6f, 0f, -45f, 14f, 16f),
            PoseLogo(180f, 0f, -12f, 90f, 0f, 18f),
            PoseLogo(0f, 0f, 4f, 0f, 0f, -24f)
        )
    }

    val vSegmentos = remember {
        listOf(
            Pair(Offset(-24f, -19.5f), Offset(0f, 19.5f)),
            Pair(Offset(0f, 19.5f), Offset(24f, -19.5f))
        )
    }
    val oroSegmentos = remember {
        listOf(Pair(Offset(-16f, 0f), Offset(16f, 0f)))
    }

    Canvas(Modifier.size(44.dp)) {
        val progreso = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 4f)
        val from = floor(progreso).toInt().coerceIn(0, poses.size - 2)
        val to = from + 1
        val t = progreso - from

        val anguloV = lerpAngulo(poses[from].anguloV, poses[to].anguloV, t)
        val txV = poses[from].txV + (poses[to].txV - poses[from].txV) * t
        val tyV = poses[from].tyV + (poses[to].tyV - poses[from].tyV) * t
        val anguloO = lerpAngulo(poses[from].anguloO, poses[to].anguloO, t)
        val txO = poses[from].txO + (poses[to].txO - poses[from].txO) * t
        val tyO = poses[from].tyO + (poses[to].tyO - poses[from].tyO) * t

        val centro = centroCombinado(
            anguloV, txV, tyV, 6.5f, vSegmentos,
            anguloO, txO, tyO, 5.5f, oroSegmentos
        )
        val evx = txV - centro.x
        val evy = tyV - centro.y
        val eox = txO - centro.x
        val eoy = tyO - centro.y

        val s = size.minDimension / 108f
        scale(s, s, pivot = Offset.Zero) {
            translate(54f + evx, 54f + evy) {
                rotate(anguloV, pivot = Offset.Zero) {
                    drawPath(
                        path = pathV,
                        color = colorV,
                        style = Stroke(width = 13f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
            translate(54f + eox, 54f + eoy) {
                rotate(anguloO, pivot = Offset.Zero) {
                    drawPath(
                        path = pathOro,
                        color = colorOro,
                        style = Stroke(width = 11f, cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}

private fun lerpAngulo(a: Float, b: Float, t: Float): Float {
    var diff = (b - a) % 360f
    if (diff > 180f) diff -= 360f
    if (diff < -180f) diff += 360f
    return a + diff * t
}

private fun rotar(p: Offset, grados: Float): Offset {
    val r = Math.toRadians(grados.toDouble())
    val c = cos(r).toFloat()
    val s = sin(r).toFloat()
    return Offset(p.x * c - p.y * s, p.x * s + p.y * c)
}

private fun cajaElemento(
    segmentos: List<Pair<Offset, Offset>>,
    radio: Float,
    angulo: Float,
    tx: Float,
    ty: Float
): Rect {
    var minX = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    for ((a, b) in segmentos) {
        val ra = rotar(a, angulo)
        val rb = rotar(b, angulo)
        minX = min(minX, min(ra.x, rb.x))
        maxX = max(maxX, max(ra.x, rb.x))
        minY = min(minY, min(ra.y, rb.y))
        maxY = max(maxY, max(ra.y, rb.y))
    }
    return Rect(minX - radio + tx, minY - radio + ty, maxX + radio + tx, maxY + radio + ty)
}

private fun centroCombinado(
    anguloV: Float, txV: Float, tyV: Float, radioV: Float, segV: List<Pair<Offset, Offset>>,
    anguloO: Float, txO: Float, tyO: Float, radioO: Float, segO: List<Pair<Offset, Offset>>
): Offset {
    val rv = cajaElemento(segV, radioV, anguloV, txV, tyV)
    val ro = cajaElemento(segO, radioO, anguloO, txO, tyO)
    val minX = min(rv.left, ro.left)
    val maxX = max(rv.right, ro.right)
    val minY = min(rv.top, ro.top)
    val maxY = max(rv.bottom, ro.bottom)
    return Offset((minX + maxX) / 2f, (minY + maxY) / 2f)
}

private fun min(a: Float, b: Float): Float = if (a < b) a else b
private fun max(a: Float, b: Float): Float = if (a > b) a else b
private fun cos(x: Double): Double = kotlin.math.cos(x)
private fun sin(x: Double): Double = kotlin.math.sin(x)
