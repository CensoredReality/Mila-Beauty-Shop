package com.minegociobelleza

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Arma el libro de ventas: dos hojas (Resumen y Detalle de Ventas) con fórmulas
 * reales de Excel, estilos de Vendí, filtros y encabezado congelado.
 *
 * Todo el cálculo es local: no hace falta conexión.
 */

/** Datos del negocio que van en la cabecera del libro */
data class ConfigExportacion(
    val negocio: String,
    val tasa: BigDecimal,
    val generado: Long = System.currentTimeMillis()
)

internal const val COLOR_ESMERALDA = "0E6640"
internal const val COLOR_ORO = "F6C344"
internal const val COLOR_CEBRA = "F2F8F4"
internal const val COLOR_BORDE = "D6E2DA"
internal const val COLOR_SUAVE = "EAF2ED"

internal const val FORMATO_USD = "\"\$\"#,##0.00"
internal const val FORMATO_CUP = "#,##0.00\" CUP\""
internal const val FORMATO_TASA = "#,##0.00\" CUP por 1 USD\""
internal const val FORMATO_FECHA = "dd/mm/yyyy"
internal const val FORMATO_ENTERO = "0"
internal const val FORMATO_DECIMAL = "#,##0.00"

private const val HOJA_RESUMEN = "Resumen"
private const val HOJA_DETALLE = "Detalle de Ventas"
private const val REF_DETALLE = "'Detalle de Ventas'"

/** Una línea del detalle de ventas: una venta puede tener varias */
internal data class FilaDetalle(
    val venta: Int,
    val fecha: String,
    val hora: String,
    val cliente: String,
    val producto: String,
    val cantidad: Int,
    val precioUnitario: BigDecimal,
    val moneda: String,
    val subtotal: BigDecimal,
    val equivUsd: BigDecimal,
    val equivCup: BigDecimal
)

internal fun dinero(texto: String?): BigDecimal {
    val limpio = texto?.trim()?.replace(",", ".") ?: ""
    if (limpio.isEmpty()) return BigDecimal.ZERO
    return runCatching { BigDecimal(limpio) }.getOrDefault(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP)
}

/** Moneda principal de la venta, según cómo se cobró */
internal fun monedaDeVenta(venta: LocalSale): String {
    val usd = dinero(venta.paidUsd)
    val cup = dinero(venta.paidCup)
    val otro = dinero(venta.otherAmt)
    val otraMoneda = venta.otherCur.trim().uppercase()
    return when {
        otro.signum() > 0 && usd.signum() <= 0 && cup.signum() <= 0 && otraMoneda.isNotEmpty() -> otraMoneda
        cup.signum() > 0 && usd.signum() <= 0 -> "CUP"
        else -> "USD"
    }
}

private fun aUsd(monto: BigDecimal, tasa: BigDecimal): BigDecimal =
    if (tasa.signum() > 0) monto.divide(tasa, 2, RoundingMode.HALF_UP) else BigDecimal.ZERO

/** Número de serie de Excel para una fecha "yyyy-MM-dd" (formato real, no texto) */
internal fun serialExcel(fecha: String): Double? {
    val formato = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
        isLenient = false
    }
    val ms = runCatching { formato.parse(fecha.trim())?.time }.getOrNull() ?: return null
    return ms / 86_400_000.0 + 25569.0
}

/** Convierte una lista de ventas en las filas del detalle */
internal fun filasDetalle(ventas: List<LocalSale>, tasa: BigDecimal): List<FilaDetalle> {
    val salida = mutableListOf<FilaDetalle>()
    val reloj = SimpleDateFormat("HH:mm", Locale.US)
    ventas.forEachIndexed { indice, venta ->
        val numero = indice + 1
        val hora = runCatching { reloj.format(Date(venta.id)) }.getOrDefault("")
        val monedaVenta = monedaDeVenta(venta)
        val totalVentaUsd = dinero(venta.amountUsd).let {
            if (it.signum() > 0) it else dinero(venta.paidUsd).add(aUsd(dinero(venta.paidCup), tasa))
        }
        val lineas = parseLineas(venta.lines)

        fun agregar(producto: String, cantidad: Int, unitario: BigDecimal, moneda: String, subtotal: BigDecimal, equivUsd: BigDecimal) {
            salida.add(
                FilaDetalle(
                    venta = numero,
                    fecha = venta.dateKey,
                    hora = hora,
                    cliente = venta.client,
                    producto = producto,
                    cantidad = if (cantidad > 0) cantidad else 1,
                    precioUnitario = unitario.setScale(2, RoundingMode.HALF_UP),
                    moneda = moneda,
                    subtotal = subtotal.setScale(2, RoundingMode.HALF_UP),
                    equivUsd = equivUsd.setScale(2, RoundingMode.HALF_UP),
                    equivCup = equivUsd.multiply(tasa).setScale(2, RoundingMode.HALF_UP)
                )
            )
        }

        if (lineas.isEmpty()) {
            val usd = dinero(venta.paidUsd)
            val cup = dinero(venta.paidCup)
            val otro = dinero(venta.otherAmt)
            when (monedaVenta) {
                "CUP" -> {
                    val monto = if (cup.signum() > 0) cup else totalVentaUsd.multiply(tasa)
                    agregar(venta.product, 1, monto, "CUP", monto, aUsd(monto, tasa))
                }
                "USD" -> {
                    val monto = if (usd.signum() > 0) usd else totalVentaUsd
                    agregar(venta.product, 1, monto, "USD", monto, monto)
                }
                else -> agregar(
                    venta.product, 1,
                    if (otro.signum() > 0) otro else BigDecimal.ZERO,
                    monedaVenta,
                    if (otro.signum() > 0) otro else BigDecimal.ZERO,
                    totalVentaUsd
                )
            }
        } else {
            lineas.forEach { linea ->
                val qty = if (linea.cant > 0) linea.cant else 1
                val usdLinea = dinero(linea.usd)
                val cupLinea = dinero(linea.cup)
                val esCup = monedaVenta == "CUP" && cupLinea.signum() > 0
                val moneda = if (esCup) "CUP" else "USD"
                val subtotal = if (esCup) cupLinea else usdLinea
                val unitario = if (esCup) dinero(linea.uCup) else dinero(linea.uUsd)
                val unitarioFinal = if (unitario.signum() > 0) unitario
                    else subtotal.divide(BigDecimal(qty), 2, RoundingMode.HALF_UP)
                val equiv = if (esCup) aUsd(cupLinea, tasa) else usdLinea
                agregar(linea.nombre, qty, unitarioFinal, moneda, subtotal, equiv)
            }
        }
    }
    return salida
}

/** Top de productos: unidades y equivalente en USD */
internal fun topProductos(filas: List<FilaDetalle>, maximo: Int = 8): List<Triple<String, Int, BigDecimal>> =
    filas.groupBy { if (it.producto.isBlank()) "Sin nombre" else it.producto }
        .map { (nombre, grupo) ->
            Triple(
                nombre,
                grupo.sumOf { it.cantidad },
                grupo.fold(BigDecimal.ZERO) { a, f -> a.add(f.equivUsd) }.setScale(2, RoundingMode.HALF_UP)
            )
        }
        .sortedWith(compareByDescending<Triple<String, Int, BigDecimal>> { it.second }.thenByDescending { it.third })
        .take(maximo)

/** Construye el .xlsx completo */
fun construirXlsxVentas(ventas: List<LocalSale>, config: ConfigExportacion): ByteArray {
    val ordenadas = ventas.sortedBy { it.id }
    val tasa = if (config.tasa.signum() > 0) config.tasa else BigDecimal.ZERO
    val filas = filasDetalle(ordenadas, tasa)

    val totalLineas = filas.size
    val hayDatos = totalLineas > 0
    // Última fila con datos del detalle (la 1 es el encabezado)
    val ultimaFilaDetalle = if (hayDatos) 1 + totalLineas else 1

    val ventasContadas = ordenadas.size
    val facturadoUsd = filas.filter { it.moneda == "USD" }.fold(BigDecimal.ZERO) { a, f -> a.add(f.subtotal) }
    val facturadoCup = filas.filter { it.moneda == "CUP" }.fold(BigDecimal.ZERO) { a, f -> a.add(f.subtotal) }
    val totalUsd = filas.fold(BigDecimal.ZERO) { a, f -> a.add(f.equivUsd) }
    val ticketPromedio = if (ventasContadas > 0) totalUsd.divide(BigDecimal(ventasContadas), 2, RoundingMode.HALF_UP) else BigDecimal.ZERO
    val promedioLinea = if (totalLineas > 0) totalUsd.divide(BigDecimal(totalLineas), 2, RoundingMode.HALF_UP) else BigDecimal.ZERO

    val libro = XWorkbook(titulo = "Ventas · ${config.negocio}", autor = "Vendí")

    // ---------- Hoja Resumen ----------
    val resumen = libro.hoja(HOJA_RESUMEN)
    resumen.mostrarCuadricula = false
    resumen.ancho(1, 30.0)
    resumen.ancho(2, 24.0)
    resumen.ancho(3, 22.0)
    resumen.ancho(4, 18.0)
    resumen.ancho(5, 14.0)
    resumen.ancho(6, 14.0)

    val stTitulo = XStyle(bold = true, size = 16.0, fill = COLOR_ESMERALDA, textColor = "FFFFFF",
        align = XAlign.LEFT, valign = XValign.CENTER)
    val stSubtitulo = XStyle(size = 10.0, fill = COLOR_ESMERALDA, textColor = "D8EEE2",
        align = XAlign.LEFT, valign = XValign.CENTER)
    val stEtiqueta = XStyle(bold = true, size = 10.0, textColor = COLOR_ESMERALDA, valign = XValign.CENTER)
    val stValor = XStyle(size = 11.0, valign = XValign.CENTER)
    val stSeccion = XStyle(bold = true, size = 12.0, fill = COLOR_ESMERALDA, textColor = "FFFFFF",
        align = XAlign.LEFT, valign = XValign.CENTER)
    val stKpiEtiqueta = XStyle(bold = true, size = 11.0, fill = COLOR_SUAVE, valign = XValign.CENTER,
        border = COLOR_BORDE)
    fun stKpi(formato: String, alineacion: XAlign = XAlign.RIGHT) = XStyle(
        numFmt = formato, bold = true, size = 12.0, fill = COLOR_ORO, align = alineacion,
        valign = XValign.CENTER, border = COLOR_ORO
    )
    val stEncabezado = XStyle(bold = true, size = 11.0, fill = COLOR_ESMERALDA, textColor = "FFFFFF",
        align = XAlign.CENTER, valign = XValign.CENTER, border = COLOR_ESMERALDA)
    val stEncabezadoIzq = stEncabezado.copy(align = XAlign.LEFT)

    val negocio = config.negocio.trim().ifEmpty { "Mi Negocio" }
    val rangoFechas = runCatching {
        val formato = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val salida = SimpleDateFormat("dd/MM/yyyy", Locale("es", "CU"))
        fun fecha(clave: String?): String? = clave
            ?.let { k -> runCatching { formato.parse(k) }.getOrNull() }
            ?.let { d -> salida.format(d) }
        val desde = fecha(ordenadas.firstOrNull()?.dateKey)
        val hasta = fecha(ordenadas.lastOrNull()?.dateKey)
        when {
            desde == null || hasta == null -> "Sin ventas en el período"
            desde == hasta -> desde
            else -> "$desde – $hasta"
        }
    }.getOrDefault("Sin ventas en el período")

    resumen.fila(38.0).texto(1, negocio, stTitulo).texto(2, "", stTitulo)
    resumen.combinar(1, 1, 1, 6)
    resumen.fila(20.0).texto(1, "Reporte de ventas · Vendí", stSubtitulo)
    resumen.combinar(2, 1, 2, 6)
    resumen.espacio(8.0)

    resumen.fila(20.0).texto(1, "Período exportado", stEtiqueta).texto(2, rangoFechas, stValor)
    resumen.combinar(4, 2, 4, 6)
    resumen.fila(20.0).texto(1, "Tasa de cambio usada", stEtiqueta)
        .numero(2, tasa.toDouble(), XStyle(numFmt = FORMATO_TASA, valign = XValign.CENTER))
    resumen.fila(20.0).texto(1, "Ventas en el archivo", stEtiqueta)
        .numero(2, ventasContadas.toDouble(), XStyle(numFmt = FORMATO_ENTERO, valign = XValign.CENTER))
    resumen.fila(18.0).texto(1, "Generado", stEtiqueta)
        .texto(2, SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("es", "CU")).format(Date(config.generado)), stValor)
    resumen.combinar(7, 2, 7, 3)
    resumen.fila(16.0).texto(
        1,
        "Los equivalentes y los totales quedan congelados con la tasa de la fila 5. " +
            "Si la tasa cambia después, este archivo no cambia.",
        XStyle(size = 9.0, textColor = "5C6B62", valign = XValign.CENTER)
    )
    resumen.combinar(8, 1, 8, 6)
    resumen.espacio(10.0)

    resumen.fila(26.0).texto(1, "Indicadores del período", stSeccion)
    resumen.combinar(10, 1, 10, 6)

    val rangoVentas = "${REF_DETALLE}!K2:K$ultimaFilaDetalle"
    val formulaVentas = if (hayDatos) "SUMPRODUCT(1/COUNTIF($rangoVentas,$rangoVentas))" else "0"

    fun kpi(etiqueta: String, formula: String?, cache: BigDecimal, formato: String) {
        val r = resumen.fila(22.0).texto(1, etiqueta, stKpiEtiqueta)
        val estilo = stKpi(formato)
        if (formula != null) r.formula(2, formula, cache.toDouble(), estilo)
        else r.numero(2, cache.toDouble(), estilo)
    }

    val rangoMoneda = "${REF_DETALLE}!G2:G$ultimaFilaDetalle"
    val rangoSubtotal = "${REF_DETALLE}!H2:H$ultimaFilaDetalle"
    val rangoEquiv = "${REF_DETALLE}!I2:I$ultimaFilaDetalle"

    kpi("Total Ventas", formulaVentas, BigDecimal(ventasContadas), FORMATO_ENTERO)
    kpi(
        "Facturación USD",
        if (hayDatos) "SUMIF($rangoMoneda,\"USD\",$rangoSubtotal)" else null,
        facturadoUsd, FORMATO_USD
    )
    kpi(
        "Facturación CUP",
        if (hayDatos) "SUMIF($rangoMoneda,\"CUP\",$rangoSubtotal)" else null,
        facturadoCup, FORMATO_CUP
    )
    kpi("Equivalente Total USD", if (hayDatos) "SUM($rangoEquiv)" else null, totalUsd, FORMATO_USD)
    kpi("Ticket Promedio", if (hayDatos) "IFERROR(B14/B11,0)" else null, ticketPromedio, FORMATO_USD)
    kpi("Promedio por línea", if (hayDatos) "IFERROR(AVERAGE($rangoEquiv),0)" else null, promedioLinea, FORMATO_USD)
    resumen.espacio(10.0)

    resumen.fila(26.0).texto(1, "Top productos más vendidos", stSeccion)
    resumen.combinar(18, 1, 18, 6)
    resumen.fila(22.0)
        .texto(1, "Producto", stEncabezadoIzq)
        .texto(2, "Unidades", stEncabezado)
        .texto(3, "Equiv. USD", stEncabezado)

    val top = topProductos(filas)
    if (top.isEmpty()) {
        resumen.fila(20.0).texto(1, "Sin ventas en este período.", stValor)
        resumen.combinar(20, 1, 20, 3)
    } else {
        top.forEachIndexed { i, (nombre, unidades, usd) ->
            val fondo = if (i % 2 == 1) COLOR_CEBRA else null
            resumen.fila(20.0)
                .texto(1, nombre, XStyle(fill = fondo, valign = XValign.CENTER, border = COLOR_BORDE))
                .numero(2, unidades.toDouble(), XStyle(numFmt = FORMATO_ENTERO, fill = fondo, align = XAlign.CENTER, valign = XValign.CENTER, border = COLOR_BORDE))
                .numero(3, usd.toDouble(), XStyle(numFmt = FORMATO_USD, fill = fondo, align = XAlign.RIGHT, valign = XValign.CENTER, border = COLOR_BORDE))
        }
    }

    // ---------- Hoja Detalle de Ventas ----------
    val detalle = libro.hoja(HOJA_DETALLE)
    detalle.ancho(1, 12.5)
    detalle.ancho(2, 8.0)
    detalle.ancho(3, anchoPara(filas.map { it.cliente }, 12.0, 34.0))
    detalle.ancho(4, anchoPara(filas.map { it.producto }, 20.0, 44.0))
    detalle.ancho(5, 10.0)
    detalle.ancho(6, 15.0)
    detalle.ancho(7, 10.0)
    detalle.ancho(8, 15.0)
    detalle.ancho(9, 15.0)
    detalle.ancho(10, 16.0)
    detalle.ancho(11, 9.0)
    detalle.ancho(12, 26.0)
    detalle.filasCongeladas = 1
    detalle.autoFiltro = "A1:L$ultimaFilaDetalle"

    val cabeceras = listOf(
        "Fecha", "Hora", "Cliente", "Producto", "Cantidad",
        "Precio Unit.", "Moneda", "Subtotal", "Equiv. USD", "Equiv. CUP", "Venta",
        "Tasa del momento"
    )
    val filaCabecera = detalle.fila(28.0)
    cabeceras.forEachIndexed { i, texto ->
        filaCabecera.texto(i + 1, texto, if (i <= 3) stEncabezadoIzq else stEncabezado)
    }

    filas.forEachIndexed { i, f ->
        val fondo = if (i % 2 == 1) COLOR_CEBRA else null
        fun estilo(alineacion: XAlign, formato: String? = null, negrita: Boolean = false) = XStyle(
            numFmt = formato, bold = negrita, fill = fondo, align = alineacion,
            valign = XValign.CENTER, border = COLOR_BORDE
        )
        val formatoMoneda = if (f.moneda == "CUP") FORMATO_CUP else FORMATO_USD
        val numero = serialExcel(f.fecha)
        val fila = detalle.fila(21.0)
        if (numero != null) fila.numero(1, numero, estilo(XAlign.CENTER, FORMATO_FECHA))
        else fila.texto(1, f.fecha, estilo(XAlign.CENTER))
        fila.texto(2, f.hora, estilo(XAlign.CENTER))
        fila.texto(3, f.cliente, estilo(XAlign.LEFT))
        fila.texto(4, f.producto, estilo(XAlign.LEFT))
        fila.numero(5, f.cantidad.toDouble(), estilo(XAlign.CENTER, FORMATO_ENTERO))
        fila.numero(6, f.precioUnitario.toDouble(), estilo(XAlign.RIGHT, formatoMoneda))
        fila.texto(7, f.moneda, estilo(XAlign.CENTER, null, true))
        fila.numero(8, f.subtotal.toDouble(), estilo(XAlign.RIGHT, formatoMoneda, true))
        fila.numero(9, f.equivUsd.toDouble(), estilo(XAlign.RIGHT, FORMATO_USD))
        fila.numero(10, f.equivCup.toDouble(), estilo(XAlign.RIGHT, FORMATO_CUP))
        fila.numero(11, f.venta.toDouble(), estilo(XAlign.CENTER, FORMATO_ENTERO))
        // Tasa congelada: si el CUP cambia después, este archivo no cambia
        fila.numero(12, tasa.toDouble(), estilo(XAlign.RIGHT, FORMATO_TASA))
    }

    val stTotalTexto = XStyle(bold = true, size = 11.0, fill = COLOR_ORO, valign = XValign.CENTER,
        border = COLOR_ORO, align = XAlign.LEFT)
    fun stTotal(formato: String, alineacion: XAlign = XAlign.RIGHT) = XStyle(
        numFmt = formato, bold = true, size = 11.0, fill = COLOR_ORO, align = alineacion,
        valign = XValign.CENTER, border = COLOR_ORO
    )
    val totalCantidad = filas.sumOf { it.cantidad }.toDouble()
    val totalCup = filas.fold(BigDecimal.ZERO) { a, f -> a.add(f.equivCup) }.toDouble()
    val filaTotales = detalle.fila(26.0)
        .texto(1, "TOTALES", stTotalTexto)
        .texto(2, "", stTotalTexto)
        .texto(3, "", stTotalTexto)
        .texto(4, "", stTotalTexto)
        .texto(6, "", stTotalTexto)
        .texto(7, "", stTotalTexto)
        .texto(8, "Monedas mixtas", stTotalTexto)
        .texto(11, "", stTotalTexto)
        .texto(12, "", stTotalTexto)
    if (hayDatos) {
        filaTotales
            .formula(5, "SUM(E2:E$ultimaFilaDetalle)", totalCantidad, stTotal(FORMATO_ENTERO, XAlign.CENTER))
            .formula(9, "SUM(I2:I$ultimaFilaDetalle)", totalUsd.toDouble(), stTotal(FORMATO_USD))
            .formula(10, "SUM(J2:J$ultimaFilaDetalle)", totalCup, stTotal(FORMATO_CUP))
    } else {
        filaTotales
            .numero(5, 0.0, stTotal(FORMATO_ENTERO, XAlign.CENTER))
            .numero(9, 0.0, stTotal(FORMATO_USD))
            .numero(10, 0.0, stTotal(FORMATO_CUP))
    }

    return libro.bytes()
}

/** Ancho de columna según el texto más largo, con un margen */
internal fun anchoPara(textos: List<String>, minimo: Double, maximo: Double): Double {
    val largo = textos.maxOfOrNull { it.length } ?: 0
    if (largo == 0) return minimo
    return (largo + 4).coerceIn(minimo.toInt(), maximo.toInt()).toDouble()
}
