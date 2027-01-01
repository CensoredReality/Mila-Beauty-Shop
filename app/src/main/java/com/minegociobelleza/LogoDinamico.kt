package com.minegociobelleza

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.dp
import kotlin.math.floor

private data class PoseLogo(val angulo: Float, val tx: Float, val ty: Float)

@Composable
fun LogoDinamico(pagerState: PagerState, darkMode: Boolean) {
    val colorV = if (darkMode) Color.White else Color(0xFF145A43)
    val colorOro = if (darkMode) Color(0xFFFFCA4B) else Color(0xFF8A5A00)

    val trazoV = remember {
        Path().apply {
            moveTo(30f, 43f)
            lineTo(54f, 82f)
            lineTo(78f, 43f)
        }
    }
    val trazoOro = remember {
        Path().apply {
            moveTo(56f, 31f)
            lineTo(73f, 19f)
        }
    }

    val posesV = remember {
        arrayOf(
            PoseLogo(180f, 0f, 2f),
            PoseLogo(0f, 0f, 0f),
            PoseLogo(-90f, 0f, -1f),
            PoseLogo(180f, 0f, 1f),
            PoseLogo(0f, 0f, 3f)
        )
    }
    val posesOro = remember {
        arrayOf(
            PoseLogo(0f, 0f, 11f),
            PoseLogo(-42f, 0f, 0f),
            PoseLogo(45f, 7f, 7f),
            PoseLogo(-90f, 0f, 9f),
            PoseLogo(0f, 0f, -12f)
        )
    }

    Box(Modifier.size(32.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val progreso = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 4f)
                    val (a, tx, ty) = interpolar(posesV, progreso)
                    rotationZ = a
                    translationX = tx * density
                    translationY = ty * density
                    transformOrigin = TransformOrigin(54f / 108f, 56f / 108f)
                }
        ) {
            val s = size.width / 108f
            scale(s, s) {
                drawPath(
                    path = trazoV,
                    color = colorV,
                    style = Stroke(width = 12f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val progreso = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 4f)
                    val (a, tx, ty) = interpolar(posesOro, progreso)
                    rotationZ = a
                    translationX = tx * density
                    translationY = ty * density
                    transformOrigin = TransformOrigin(64.5f / 108f, 25f / 108f)
                }
        ) {
            val s = size.width / 108f
            scale(s, s) {
                drawPath(
                    path = trazoOro,
                    color = colorOro,
                    style = Stroke(width = 10f, cap = StrokeCap.Round)
                )
            }
        }
    }
}

private fun interpolar(poses: Array<PoseLogo>, progreso: Float): Triple<Float, Float, Float> {
    val from = floor(progreso).toInt().coerceIn(0, poses.size - 2)
    val to = from + 1
    val t = progreso - from
    val angulo = lerpAngulo(poses[from].angulo, poses[to].angulo, t)
    val tx = poses[from].tx + (poses[to].tx - poses[from].tx) * t
    val ty = poses[from].ty + (poses[to].ty - poses[from].ty) * t
    return Triple(angulo, tx, ty)
}

private fun lerpAngulo(a: Float, b: Float, t: Float): Float {
    var diff = (b - a) % 360f
    if (diff > 180f) diff -= 360f
    if (diff < -180f) diff += 360f
    return a + diff * t
}
