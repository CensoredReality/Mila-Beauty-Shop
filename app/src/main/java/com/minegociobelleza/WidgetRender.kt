package com.minegociobelleza

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface

/** Datos que muestra el widget, ya calculados */
class DatosWidget(
    val hayVentas: Boolean,
    val fecha: String,
    val textoUsd: String,
    val textoCup: String,
    val ventas: Int,
    val ultima: String,
    val pedidos: Int,
    val parteUsd: Float,
    val semana: List<Float>,
    val letrasSemana: List<String>
)

private fun texto(size: Float, color: Int, bold: Boolean = false, alinear: Paint.Align = Paint.Align.LEFT) =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = Typeface.create("sans-serif-medium", if (bold) Typeface.BOLD else Typeface.NORMAL)
        textAlign = alinear
    }

private fun trazo(ancho: Float, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeWidth = ancho
    this.color = color
}

/** Logo de Vendí dibujado a mano, para usarlo en el widget */
private fun logoMini(c: Canvas, x: Float, y: Float, s: Float) {
    fun p(fx: Float, fy: Float) = floatArrayOf(x + s * fx, y + s * fy)
    val fondo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF146B5C.toInt() }
    c.drawRoundRect(RectF(x, y, x + s, y + s), s * 0.22f, s * 0.22f, fondo)
    val palito = p(0.48f, 0.31f); val palito2 = p(0.70f, 0.15f)
    c.drawLine(palito[0], palito[1], palito2[0], palito2[1], trazo(s * 0.06f, 0xFFFFC857.toInt()).apply { strokeCap = Paint.Cap.ROUND })
    val a = p(0.24f, 0.36f); val b = p(0.50f, 0.82f); val d = p(0.77f, 0.36f)
    val v = trazo(s * 0.11f, Color.WHITE).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    c.drawLine(a[0], a[1], b[0], b[1], v)
    c.drawLine(b[0], b[1], d[0], d[1], v)
}

/** Dibuja el widget ocupando todo el espacio disponible (wPx x hPx). El fondo lo pone la tarjeta */
fun dibujarWidget(d: DatosWidget, wPx: Int, hPx: Int): Bitmap {
    val bmp = Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    // Escala uniforme por ancho: los círculos no se deforman y el alto se reparte solo
    val s = wPx / 720f
    val altoLogico = hPx / s
    c.scale(s, s)
    dibujarContenido(c, d, altoLogico)
    return bmp
}

/**
 * Contenido del widget en cuadrícula (ancho 720, alto H). Cada zona tiene su espacio:
 *  - Franja superior (0 a 112): etiqueta, logo y fecha
 *  - Zona central (118 a H-130): cifras a la izquierda, aro a la derecha
 *  - Franja inferior (H-118 a H): gráfica de la semana
 */
private fun dibujarContenido(c: Canvas, d: DatosWidget, H: Float) {
    val topCuerpo = 118f
    val bottomCuerpo = H - 130f
    val midCuerpo = (topCuerpo + bottomCuerpo) / 2f

    // --- Franja superior ---
    c.drawRoundRect(RectF(36f, 26f, 262f, 82f), 28f, 28f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2AFFFFFF })
    c.drawCircle(62f, 54f, 9f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF7EF0D4.toInt() })
    c.drawText("Vendí · Hoy", 82f, 66f, texto(30f, Color.WHITE, true))
    logoMini(c, 620f, 22f, 64f)
    c.drawText(d.fecha, 690f, 110f, texto(24f, 0xCCFFFFFF.toInt(), false, Paint.Align.RIGHT))

    // --- Zona central: aro a la derecha ---
    val r = minOf(84f, maxOf(40f, (bottomCuerpo - topCuerpo) / 2f - 14f))
    val cx = 720f - 36f - r - 4f
    val cy = midCuerpo
    val aro = RectF(cx - r, cy - r, cx + r, cy + r)
    c.drawArc(aro, -90f, 360f, false, trazo(22f, 0x2EFFFFFF))
    if (d.hayVentas) {
        val sweepUsd = 360f * d.parteUsd
        c.drawArc(aro, -90f, 360f, false, trazo(34f, 0x557EF0D4).apply {
            maskFilter = BlurMaskFilter(18f, BlurMaskFilter.Blur.NORMAL)
        })
        c.drawArc(aro, -90f, sweepUsd, false, trazo(22f, 0xFF7EF0D4.toInt()))
        c.drawArc(aro, -90f + sweepUsd, 360f - sweepUsd, false, trazo(22f, 0xFFFFC857.toInt()))
        c.drawText(d.ventas.toString(), cx, cy + 10f, texto(56f, Color.WHITE, true, Paint.Align.CENTER))
        c.drawText("ventas", cx, cy + 40f, texto(22f, 0xBBFFFFFF.toInt(), false, Paint.Align.CENTER))
    } else {
        c.drawArc(aro, -90f, 70f, false, trazo(22f, 0x667EF0D4))
        c.drawText("0", cx, cy + 10f, texto(56f, 0x88FFFFFF.toInt(), true, Paint.Align.CENTER))
    }

    // --- Zona central: cifras a la izquierda, en líneas separadas ---
    val x = 36f
    if (d.hayVentas) {
        c.drawText(d.textoUsd, x, topCuerpo + 52f, texto(60f, Color.WHITE, true))
        if (d.textoCup.isNotEmpty()) c.drawText(d.textoCup, x, topCuerpo + 96f, texto(32f, 0xFFFFC857.toInt()))
        c.drawText("Última venta ${d.ultima}", x, topCuerpo + 132f, texto(24f, 0xBBFFFFFF.toInt()))
        c.drawText("${d.pedidos} pedidos pendientes", x, topCuerpo + 162f, texto(24f, 0xBBFFFFFF.toInt()))
    } else {
        c.drawText("Sin ventas aún", x, topCuerpo + 52f, texto(56f, Color.WHITE, true))
        c.drawText("Toca + Venta para empezar", x, topCuerpo + 96f, texto(26f, 0xBBFFFFFF.toInt()))
        if (d.pedidos > 0) c.drawText("${d.pedidos} pedidos pendientes", x, topCuerpo + 132f, texto(24f, 0xFFFFC857.toInt()))
    }

    // --- Franja inferior: gráfica de la semana ---
    val base = H - 58f
    val maximo = d.semana.maxOrNull() ?: 0f
    val ancho = 60f
    val separacion = 20f
    val inicio = (720f - (7 * ancho + 6 * separacion)) / 2f
    d.semana.forEachIndexed { i, v ->
        val alto = if (maximo > 0f) maxOf(6f, 56f * v / maximo) else 6f
        val bx = inicio + i * (ancho + separacion)
        val hoy = i == d.semana.lastIndex
        c.drawRoundRect(RectF(bx, base - alto, bx + ancho, base), 12f, 12f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (hoy) 0xFF7EF0D4.toInt() else 0x557EF0D4 })
        c.drawText(d.letrasSemana.getOrElse(i) { "" }, bx + ancho / 2, base + 30f,
            texto(22f, 0xAAFFFFFF.toInt(), false, Paint.Align.CENTER))
    }
}
