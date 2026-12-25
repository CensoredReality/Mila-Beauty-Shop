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

/** Dibuja el widget al tamaño real de la celda (wPx x hPx). El diseño se escala sin deformarse */
fun dibujarWidget(d: DatosWidget, wPx: Int, hPx: Int): Bitmap {
    val bmp = Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val w = wPx.toFloat()
    val h = hPx.toFloat()
    // Diseño base de 720 x 300, escalado para llenar el widget y centrado
    val s = minOf(w / 720f, h / 500f)
    val ox = (w - 720f * s) / 2f
    val oy = (h - 500f * s) / 2f
    val radio = 48f * s

    // Cuerpo de cristal: degradado verde + brillo superior (a tamaño completo)
    c.drawRoundRect(RectF(0f, 0f, w, h), radio, radio, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 0f, w, h,
            intArrayOf(0xFF176F60.toInt(), 0xFF0B2F28.toInt(), 0xFF071D19.toInt()), null, Shader.TileMode.CLAMP)
    })
    c.drawRoundRect(RectF(0f, 0f, w, h), radio, radio, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 0f, 0f, h * 0.55f,
            intArrayOf(0x33FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP)
    })

    c.save()
    c.translate(ox, oy)
    c.scale(s, s)
    dibujarContenido(c, d)
    c.restore()
    return bmp
}

/** Contenido del widget en coordenadas del diseño base (720 x 500) */
private fun dibujarContenido(c: Canvas, d: DatosWidget) {
    // Franja superior: etiqueta, logo y fecha (nada se cruza con el aro)
    c.drawRoundRect(RectF(40f, 30f, 270f, 88f), 29f, 29f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2AFFFFFF })
    c.drawCircle(68f, 59f, 9f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF7EF0D4.toInt() })
    c.drawText("Vendí · Hoy", 88f, 72f, texto(32f, Color.WHITE, true))
    logoMini(c, 616f, 26f, 64f)
    c.drawText(d.fecha, 600f, 118f, texto(26f, 0xCCFFFFFF.toInt(), false, Paint.Align.RIGHT))

    // Aro de reparto: turquesa = USD, amarillo = CUP (a la derecha, debajo de la fecha)
    val cx = 560f
    val cy = 240f
    val r = 92f
    val aro = RectF(cx - r, cy - r, cx + r, cy + r)
    c.drawArc(aro, -90f, 360f, false, trazo(22f, 0x2EFFFFFF))
    if (d.hayVentas) {
        val sweepUsd = 360f * d.parteUsd
        c.drawArc(aro, -90f, 360f, false, trazo(36f, 0x557EF0D4).apply {
            maskFilter = BlurMaskFilter(20f, BlurMaskFilter.Blur.NORMAL)
        })
        c.drawArc(aro, -90f, sweepUsd, false, trazo(22f, 0xFF7EF0D4.toInt()))
        c.drawArc(aro, -90f + sweepUsd, 360f - sweepUsd, false, trazo(22f, 0xFFFFC857.toInt()))
        c.drawText(d.ventas.toString(), cx, cy + 12f, texto(62f, Color.WHITE, true, Paint.Align.CENTER))
        c.drawText("ventas", cx, cy + 46f, texto(26f, 0xBBFFFFFF.toInt(), false, Paint.Align.CENTER))
    } else {
        c.drawArc(aro, -90f, 70f, false, trazo(22f, 0x667EF0D4))
        c.drawText("0", cx, cy + 12f, texto(62f, 0x88FFFFFF.toInt(), true, Paint.Align.CENTER))
    }

    // Cifras principales (a la izquierda del aro)
    if (d.hayVentas) {
        c.drawText(d.textoUsd, 40f, 210f, texto(68f, Color.WHITE, true))
        if (d.textoCup.isNotEmpty()) c.drawText(d.textoCup, 40f, 262f, texto(36f, 0xFFFFC857.toInt()))
        c.drawText("Última venta ${d.ultima}", 40f, 306f, texto(26f, 0xBBFFFFFF.toInt()))
        c.drawText("${d.pedidos} pedidos pendientes", 40f, 342f, texto(26f, 0xBBFFFFFF.toInt()))
    } else {
        c.drawText("Sin ventas aún", 40f, 210f, texto(62f, Color.WHITE, true))
        c.drawText("Toca + Venta para empezar", 40f, 262f, texto(28f, 0xBBFFFFFF.toInt()))
        if (d.pedidos > 0) c.drawText("${d.pedidos} pedidos pendientes", 40f, 306f, texto(26f, 0xFFFFC857.toInt()))
    }

    // Gráfica de los últimos 7 días, a todo el ancho
    val base = 420f
    val maximo = d.semana.maxOrNull() ?: 0f
    val ancho = 60f
    val separacion = 22f
    val inicio = (720f - (7 * ancho + 6 * separacion)) / 2f
    d.semana.forEachIndexed { i, v ->
        val alto = if (maximo > 0f) maxOf(6f, 90f * v / maximo) else 6f
        val x = inicio + i * (ancho + separacion)
        val hoy = i == d.semana.lastIndex
        c.drawRoundRect(RectF(x, base - alto, x + ancho, base), 12f, 12f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (hoy) 0xFF7EF0D4.toInt() else 0x557EF0D4 })
        c.drawText(d.letrasSemana.getOrElse(i) { "" }, x + ancho / 2, base + 36f,
            texto(24f, 0xAAFFFFFF.toInt(), false, Paint.Align.CENTER))
    }
}
