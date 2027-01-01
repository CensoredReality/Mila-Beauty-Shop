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

// Colores de texto: miden 4,5:1 o más sobre la zona más clara del degradado de la tarjeta
private val SECUNDARIO = 0xFFE3EFEA.toInt()
private val ORO = 0xFFFFE49E.toInt()
private val TURQUESA = 0xFF7EF0D4.toInt()

private class LineaWidget(
    val texto: String,
    val tam: Float,
    val color: Int,
    val negrita: Boolean,
    val y: Float
)

/** "1 pedido pendiente" / "2 pedidos pendientes" */
internal fun textoPedidosPendientes(n: Int): String =
    if (n == 1) "1 pedido pendiente" else "$n pedidos pendientes"

/**
 * Texto para el lector de pantalla. Las cifras del widget se dibujan en un mapa de bits,
 * así que se resumen aquí para que se puedan escuchar.
 */
fun descripcionWidget(d: DatosWidget): String {
    val partes = mutableListOf<String>()
    if (d.hayVentas) {
        val cup = d.textoCup.removePrefix("+ ").trim()
        val cifras = "Hoy: ${d.ventas} ${if (d.ventas == 1) "venta" else "ventas"}, ${d.textoUsd}" +
            if (cup.isNotEmpty()) " y $cup" else ""
        partes.add(cifras)
        partes.add("Última venta ${d.ultima}")
    } else {
        partes.add("Sin ventas aún hoy")
    }
    if (d.pedidos > 0) partes.add(textoPedidosPendientes(d.pedidos))
    return partes.joinToString(". ") + ". Toca para abrir Vendí."
}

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

/**
 * Dibuja el widget ocupando todo el espacio disponible (wPx x hPx). El fondo lo pone la tarjeta.
 * [densidad] sirve para alinear el contenido con el borde de los botones (3dp de margen).
 */
fun dibujarWidget(d: DatosWidget, wPx: Int, hPx: Int, densidad: Float = 1f): Bitmap {
    val bmp = Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    // Todo se dibuja en un lienzo lógico de 720 de ancho. El alto lógico sale del tamaño
    // real del widget, así el contenido usa todo el espacio sin deformarse.
    val s = wPx / 720f
    val altoLogico = hPx / s
    c.scale(s, s)
    // Mismo margen lateral que los botones de abajo: relleno de la tarjeta (8dp) + margen (3dp)
    val margen = (3f * densidad * 720f / wPx).coerceIn(4f, 30f)
    dibujarContenido(c, d, altoLogico, margen)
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
private fun dibujarContenido(c: Canvas, d: DatosWidget, H: Float, margen: Float) {
    // t = 0 en un widget bajo (H <= 200) y t = 1 en uno alto (H >= 560)
    val t = ((H - 200f) / 360f).coerceIn(0f, 1f)
    fun lp(compacto: Float, alto: Float) = compacto + (alto - compacto) * t
    val izq = margen
    val der = 720f - margen

    // --- Franja inferior: gráfica de la semana ---
    val letraTam = lp(28f, 32f)
    val letraBase = H - lp(8f, 20f)
    val barraBase = letraBase - letraTam - lp(4f, 6f)
    val barraMax = lp(20f, 50f)
    val graficaTop = barraBase - barraMax

    // --- Cabecera ---
    val cabeceraTop = lp(12f, 22f)
    val pastillaAlto = lp(34f, 60f)
    val pastillaTam = pastillaAlto * 0.56f
    val logoTam = lp(30f, 64f)
    val fechaTam = lp(26f, 30f)
    val fechaBase = cabeceraTop + logoTam + fechaTam * 0.9f + lp(2f, 5f)
    val cabeceraFin = maxOf(cabeceraTop + pastillaAlto, fechaBase + fechaTam * 0.25f)

    val etiqueta = "Vendí · Hoy"
    val pEtiqueta = texto(pastillaTam, Color.WHITE, true)
    val etiquetaAncho = pEtiqueta.measureText(etiqueta)
    val relleno = pastillaAlto * 0.55f
    val puntoR = pastillaAlto * 0.16f
    val puntoX = izq + relleno + puntoR
    val etiquetaX = puntoX + puntoR + pastillaAlto * 0.24f
    val pastillaFin = etiquetaX + etiquetaAncho + relleno
    val pastillaMedio = cabeceraTop + pastillaAlto / 2f
    // Fondo oscuro translúcido: el texto blanco supera 4,5:1 también en la zona clara
    c.drawRoundRect(RectF(izq, cabeceraTop, pastillaFin, cabeceraTop + pastillaAlto),
        pastillaAlto / 2f, pastillaAlto / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x40000000 })
    c.drawCircle(puntoX, pastillaMedio, puntoR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TURQUESA })
    c.drawText(etiqueta, etiquetaX, pastillaMedio + pastillaTam * 0.36f, pEtiqueta)
    logoMini(c, der - logoTam, cabeceraTop, logoTam)
    c.drawText(d.fecha, der, fechaBase, texto(fechaTam, SECUNDARIO, false, Paint.Align.RIGHT))

    // --- Zona central: espacio libre entre la cabecera y la gráfica ---
    val centroTop = cabeceraFin + lp(4f, 12f)
    val centroFin = graficaTop - lp(6f, 14f)
    val centroAlto = (centroFin - centroTop).coerceAtLeast(1f)
    val centroMedio = centroTop + centroAlto / 2f

    // --- Zona central: aro a la derecha ---
    // El radio sale del alto libre de la zona, así el aro queda siempre debajo de la fecha.
    // El tramo claro es USD (como el texto en blanco) y el dorado es CUP (como su texto),
    // separados por un hueco para que no dependan solo del color.
    val trazoAro = lp(14f, 22f)
    val radio = minOf(lp(30f, 78f), centroAlto / 2f - trazoAro * 0.5f - lp(2f, 8f)).coerceAtLeast(10f)
    val aroX = der - (radio + trazoAro / 2f)
    val aroY = centroMedio
    val aro = RectF(aroX - radio, aroY - radio, aroX + radio, aroY + radio)
    c.drawArc(aro, -90f, 360f, false, trazo(trazoAro, 0x2EFFFFFF))
    val numTam = radio * 0.72f
    if (d.hayVentas) {
        val barrido = 360f * d.parteUsd
        c.drawArc(aro, -90f, 360f, false, trazo(trazoAro * 1.55f, 0x33E3EFEA).apply {
            maskFilter = BlurMaskFilter(trazoAro * 0.82f, BlurMaskFilter.Blur.NORMAL)
        })
        val hueco = 8f
        if (barrido > hueco * 2f) {
            c.drawArc(aro, -90f + hueco / 2f, barrido - hueco, false, trazo(trazoAro, SECUNDARIO))
        }
        val resto = 360f - barrido
        if (resto > hueco * 2f) {
            c.drawArc(aro, -90f + barrido + hueco / 2f, resto - hueco, false, trazo(trazoAro, ORO))
        }
        if (radio >= 40f) {
            val etiquetaAro = if (d.ventas == 1) "venta" else "ventas"
            val pEtiquetaAro = texto(radio * 0.42f, SECUNDARIO, false, Paint.Align.CENTER)
            val desplazamiento = radio * 0.38f
            val radioInterior = radio - trazoAro / 2f
            val mediaCuerda = kotlin.math.sqrt(
                (radioInterior * radioInterior - desplazamiento * desplazamiento).coerceAtLeast(0f)
            )
            // La palabra va debajo del número solo si cabe dentro del aro sin tocar el trazo
            val cabeEtiqueta = pEtiquetaAro.measureText(etiquetaAro) / 2f <= mediaCuerda - radio * 0.05f
            if (cabeEtiqueta) {
                c.drawText(d.ventas.toString(), aroX, aroY - radio * 0.02f, texto(numTam, Color.WHITE, true, Paint.Align.CENTER))
                c.drawText(etiquetaAro, aroX, aroY + desplazamiento, pEtiquetaAro)
            } else {
                c.drawText(d.ventas.toString(), aroX, aroY + numTam * 0.36f, texto(numTam, Color.WHITE, true, Paint.Align.CENTER))
            }
        } else {
            c.drawText(d.ventas.toString(), aroX, aroY + numTam * 0.36f, texto(numTam, Color.WHITE, true, Paint.Align.CENTER))
        }
    } else {
        c.drawArc(aro, -90f, 70f, false, trazo(trazoAro, 0x667EF0D4))
        c.drawText("0", aroX, aroY + numTam * 0.36f, texto(numTam, SECUNDARIO, true, Paint.Align.CENTER))
    }

    // --- Zona central: cifras a la izquierda ---
    // Cada línea avanza según su tamaño real, así las de abajo no se pisan al crecer
    val grande = lp(30f, 60f)
    val cupTam = grande * 0.62f
    val chico = lp(26f, 34f)
    val lineas = mutableListOf<LineaWidget>()
    var cursor = 0f
    fun agregar(txt: String, tam: Float, color: Int, negrita: Boolean) {
        cursor += tam * 0.85f
        lineas.add(LineaWidget(txt, tam, color, negrita, cursor))
        cursor += tam * 0.30f
    }
    if (d.hayVentas) {
        agregar(d.textoUsd, grande, Color.WHITE, true)
        if (d.textoCup.isNotEmpty()) agregar(d.textoCup, cupTam, ORO, false)
        agregar("Última venta ${d.ultima}", chico, SECUNDARIO, false)
        agregar(textoPedidosPendientes(d.pedidos), chico, SECUNDARIO, false)
    } else {
        agregar("Sin ventas aún", grande * 0.95f, Color.WHITE, true)
        agregar("Toca Vender para empezar", chico * 1.08f, SECUNDARIO, false)
        if (d.pedidos > 0) agregar(textoPedidosPendientes(d.pedidos), chico, ORO, false)
    }
    fun altoBloque(): Float = lineas.last().let { it.y + it.tam * 0.30f }
    // Si el espacio no alcanza, se quitan las líneas menos importantes (primero pedidos, luego última venta)
    while (lineas.size > 1 && altoBloque() > centroAlto) lineas.removeAt(lineas.lastIndex)
    val bloqueTop = centroTop + maxOf(0f, (centroAlto - altoBloque()) / 2f)
    lineas.forEach { l ->
        c.drawText(l.texto, izq, bloqueTop + l.y, texto(l.tam, l.color, l.negrita))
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
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (hoy) TURQUESA else 0x557EF0D4 })
        c.drawText(d.letrasSemana.getOrElse(i) { "" }, bx + barraAncho / 2f, letraBase,
            texto(letraTam, SECUNDARIO, false, Paint.Align.CENTER))
    }
}
