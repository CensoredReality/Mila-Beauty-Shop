package com.minegociobelleza

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.TileMode
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

@Composable
fun VendiBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val dark = MaterialTheme.colorScheme.background.red + MaterialTheme.colorScheme.background.green + MaterialTheme.colorScheme.background.blue < 1.5f
    val density = LocalDensity.current

    val noiseBrush = remember(dark) {
        val side = 128
        val bmp = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val rnd = java.util.Random(0x56454E44L)
        for (y in 0 until side) {
            for (x in 0 until side) {
                val v = rnd.nextInt(256)
                val alpha = if (dark) (v * 0.05f).toInt().coerceIn(0, 12)
                else (v * 0.04f).toInt().coerceIn(0, 10)
                val rgb = if (dark) 255 else 0
                bmp.setPixel(x, y, android.graphics.Color.argb(alpha, rgb, rgb, rgb))
            }
        }
        val image: ImageBitmap = bmp.asImageBitmap()
        ShaderBrush(ImageShader(image, TileMode.Repeated, TileMode.Repeated))
    }

    val cornerEffect = remember { PathEffect.cornerPathEffect(16.dp.value * density.density) }

    Box(
        modifier = modifier.drawBehind {
            val w = size.width
            val h = size.height

            if (dark) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF060B08), Color(0xFF080F0C))
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF0E3222).copy(alpha = 0.18f),
                            Color.Transparent
                        ),
                        center = Offset(w / 2f, h * 0.16f),
                        radius = w * 0.72f
                    )
                )
            } else {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFF4F8F5), Color(0xFFF8FAF7))
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFE4EFEA).copy(alpha = 0.12f),
                            Color.Transparent
                        ),
                        center = Offset(w / 2f, h * 0.12f),
                        radius = w * 0.82f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFAF3DC).copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.72f, h * 0.06f),
                        radius = w * 0.5f
                    )
                )
            }

            val strokeColorBase = if (dark) Color(0xFF144933) else Color(0xFFDFE8E2)
            val lineCount = 7
            val stroke = Stroke(
                width = 1.dp.toPx(),
                pathEffect = cornerEffect,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
            for (i in 0 until lineCount) {
                val path = Path()
                val startY = h * (0.10f + i * 0.11f)
                path.moveTo(-w * 0.1f, startY)
                var x = -w * 0.1f
                var y = startY
                val segments = 5
                for (s in 0 until segments) {
                    val amp = (28f + i * 6f) * (if (s % 2 == 0) 1f else -1f)
                    val cx1 = x + w * 0.12f
                    val cy1 = y + amp
                    val cx2 = x + w * 0.24f
                    val cy2 = y - amp * 0.6f
                    val nx = x + w * 0.25f
                    val ny = y + (i % 3 - 1) * 4f
                    path.cubicTo(cx1, cy1, cx2, cy2, nx, ny)
                    x = nx
                    y = ny
                }
                val alpha = if (dark) {
                    (0.02f + i * 0.0025f).coerceAtMost(0.04f)
                } else {
                    (0.03f + i * 0.0025f).coerceAtMost(0.05f)
                }
                drawPath(path, strokeColorBase.copy(alpha = alpha), style = stroke)
            }

            if (dark) {
                val amberPath = Path().apply {
                    moveTo(-w * 0.1f, h * 0.42f)
                    cubicTo(w * 0.2f, h * 0.36f, w * 0.55f, h * 0.48f, w * 1.1f, h * 0.40f)
                }
                drawPath(amberPath, Color(0xFFD49B35).copy(alpha = 0.02f), style = stroke)
            }

            drawRect(brush = noiseBrush, alpha = if (dark) 0.22f else 0.18f)
        }
    ) {
        content()
    }
}
