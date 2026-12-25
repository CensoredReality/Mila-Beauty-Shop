package com.minegociobelleza

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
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

private class LineaWidget(
    val texto: String,
    val tam: Float,
    val color: Int,
    val negrita: Boolean,
    val y: Float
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
    // Todo se dibuja en un lienzo lógico de 720 de ancho. El alto lógico sale del tamaño
    // real del widget, así el contenido usa todo el espacio sin deformarse.
    val s = wPx / 720f
    val altoLogico = hPx / s
    c.scale(s, s)
    dibujarContenido(c, d, altoLogico)
    return bmp
}

/**
 * Contenido del widget en un lienzo lógico de 720 de ancho y alto H.
 * Cada zona tiene su propio espacio para que los elementos nunca se pisen:
 *  - Cabecera: etiqueta "Vendí · Hoy" a la izquierda; logo y fecha a la derecha
 *  - Zona central: cifras a la izquierda y aro a la derecha, siempre debajo de la fecha
 *  - Franja inferior: barras y letras de la semana
 * Cuando el widget es bajo, los tamaños y las barras se reducen; si aun así no caben
 * las líneas de texto, se quitan primero las menos importantes.
 */
private fun dibujarContenido(c: Canvas, d: DatosWidget, H: Float) {
    // t = 0 en un widget bajo (H <= 200) y t = 1 en uno alto (H >= 560)
    val t = ((H - 200f) / 360f).coerceIn(0f, 1f)
    fun lp(compacto: Float, alto: Float) = compacto + (alto - compacto) * t

    // --- Franja inferior: gráfica de la semana ---
    val letraTam = lp(13f, 22f)
    val letraBase = H - lp(8f, 20f)
    val barraBase = letraBase - letraTam - lp(4f, 6f)
    val barraMax = lp(20f, 50f)
    val graficaTop = barraBase - barraMax

    // --- Cabecera ---
    val cabeceraTop = lp(12f, 22f)
    val pastillaAlto = lp(26f, 56f)
    val pastillaTam = pastillaAlto * 0.54f
    val logoTam = lp(30f, 64f)
    val fechaTam = lp(15f, 24f)
    val fechaBase = cabeceraTop + logoTam + fechaTam * 0.9f + lp(2f, 5f)
    val cabeceraFin = maxOf(cabeceraTop + pastillaAlto, fechaBase + fechaTam * 0.25f)

    val etiqueta = "Vendí · Hoy"
    val pEtiqueta = texto(pastillaTam, Color.WHITE, true)
    val etiquetaAncho = pEtiqueta.measureText(etiqueta)
    val relleno = pastillaAlto * 0.55f
    val puntoR = pastillaAlto * 0.16f
    val puntoX = 36f + relleno + puntoR
    val etiquetaX = puntoX + puntoR + pastillaAlto * 0.24f
    val pastillaFin = etiquetaX + etiquetaAncho + relleno
    val pastillaMedio = cabeceraTop + pastillaAlto / 2f
    c.drawRoundRect(RectF(36f, cabeceraTop, pastillaFin, cabeceraTop + pastillaAlto),
        pastillaAlto / 2f, pastillaAlto / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2AFFFFFF })
    c.drawCircle(puntoX, pastillaMedio, puntoR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF7EF0D4.toInt() })
    c.drawText(etiqueta, etiquetaX, pastillaMedio + pastillaTam * 0.36f, pEtiqueta)
    logoMini(c, 684f - logoTam, cabeceraTop, logoTam)
    c.drawText(d.fecha, 684f, fechaBase, texto(fechaTam, 0xCCFFFFFF.toInt(), false, Paint.Align.RIGHT))

    // --- Zona central: espacio libre entre la cabecera y la gráfica ---
    val centroTop = cabeceraFin + lp(4f, 12f)
    val centroFin = graficaTop - lp(6f, 14f)
    val centroAlto = (centroFin - centroTop).coerceAtLeast(1f)
    val centroMedio = centroTop + centroAlto / 2f

    // --- Zona central: aro a la derecha ---
    // El radio sale del alto libre de la zona, así el aro queda siempre debajo de la fecha
    val trazoAro = lp(14f, 22f)
    val radio = minOf(lp(30f, 78f), centroAlto / 2f - trazoAro * 0.5f - lp(2f, 8f)).coerceAtLeast(10f)
    val aroX = 684f - (radio + trazoAro / 2f)
    val aroY = centroMedio
    val aro = RectF(aroX - radio, aroY - radio, aroX + radio, aroY + radio)
    c.drawArc(aro, -90f, 360f, false, trazo(trazoAro, 0x2EFFFFFF))
    val numTam = radio * 0.72f
    if (d.hayVentas) {
        val barrido = 360f * d.parteUsd
        c.drawArc(aro, -90f, 360f, false, trazo(trazoAro * 1.55f, 0x557EF0D4).apply {
            maskFilter = BlurMaskFilter(trazoAro * 0.82f, BlurMaskFilter.Blur.NORMAL)
        })
        c.drawArc(aro, -90f, barrido, false, trazo(trazoAro, 0xFF7EF0D4.toInt()))
        c.drawArc(aro, -90f + barrido, 360f - barrido, false, trazo(trazoAro, 0xFFFFC857.toInt()))
        if (radio >= 40f) {
            c.drawText(d.ventas.toString(), aroX, aroY + radio * 0.13f, texto(numTam, Color.WHITE, true, Paint.Align.CENTER))
            c.drawText("ventas", aroX, aroY + radio * 0.53f, texto(radio * 0.28f, 0xBBFFFFFF.toInt(), false, Paint.Align.CENTER))
        } else {
            c.drawText(d.ventas.toString(), aroX, aroY + numTam * 0.36f, texto(numTam, Color.WHITE, true, Paint.Align.CENTER))
        }
    } else {
        c.drawArc(aro, -90f, 70f, false, trazo(trazoAro, 0x667EF0D4))
        c.drawText("0", aroX, aroY + numTam * 0.36f, texto(numTam, 0x88FFFFFF.toInt(), true, Paint.Align.CENTER))
    }

    // --- Zona central: cifras a la izquierda ---
    // Los tamaños bajan cuando el widget es bajo; q reescala las alturas de línea
    val grande = lp(30f, 60f)
    val q = grande / 60f
    val chico = lp(15f, 24f)
    val lineas = mutableListOf<LineaWidget>()
    if (d.hayVentas) {
        lineas.add(LineaWidget(d.textoUsd, grande, Color.WHITE, true, 52f * q))
        if (d.textoCup.isNotEmpty()) lineas.add(LineaWidget(d.textoCup, grande * 0.55f, 0xFFFFC857.toInt(), false, 96f * q))
        lineas.add(LineaWidget("Última venta ${d.ultima}", chico, 0xBBFFFFFF.toInt(), false, 132f * q))
        lineas.add(LineaWidget("${d.pedidos} pedidos pendientes", chico, 0xBBFFFFFF.toInt(), false, 162f * q))
    } else {
        lineas.add(LineaWidget("Sin ventas aún", grande * 0.95f, Color.WHITE, true, 52f * q))
        lineas.add(LineaWidget("Toca + Venta para empezar", chico * 1.08f, 0xBBFFFFFF.toInt(), false, 96f * q))
        if (d.pedidos > 0) lineas.add(LineaWidget("${d.pedidos} pedidos pendientes", chico, 0xFFFFC857.toInt(), false, 132f * q))
    }
    fun altoBloque(): Float = lineas.last().let { it.y + it.tam * 0.28f }
    // Si el espacio no alcanza, se quitan las líneas menos importantes (primero pedidos, luego última venta)
    while (lineas.size > 1 && altoBloque() > centroAlto) lineas.removeAt(lineas.lastIndex)
    val bloqueTop = centroTop + maxOf(0f, (centroAlto - altoBloque()) / 2f)
    lineas.forEach { l ->
        c.drawText(l.texto, 36f, bloqueTop + l.y, texto(l.tam, l.color, l.negrita))
    }

    // --- Franja inferior: barras y letras de la semana ---
    val maximo = d.semana.maxOrNull() ?: 0f
    val barraAncho = lp(40f, 60f)
    val separacion = lp(14f, 20f)
    val inicio = (720f - (7 * barraAncho + 6 * separacion)) / 2f
    val radioBarra = minOf(12f, barraMax * 0.30f)
    d.semana.forEachIndexed { i, v ->
        val alto = if (maximo > 0f) maxOf(6f, barraMax * v / maximo) else 6f
        val bx = inicio + i * (barraAncho + separacion)
        val hoy = i == d.semana.lastIndex
        c.drawRoundRect(RectF(bx, barraBase - alto, bx + barraAncho, barraBase), radioBarra, radioBarra,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (hoy) 0xFF7EF0D4.toInt() else 0x557EF0D4 })
        c.drawText(d.letrasSemana.getOrElse(i) { "" }, bx + barraAncho / 2f, letraBase,
            texto(letraTam, 0xAAFFFFFF.toInt(), false, Paint.Align.CENTER))
    }
}
