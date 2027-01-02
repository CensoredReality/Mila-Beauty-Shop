package com.minegociobelleza

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.json.JSONArray

/** Convierte las líneas JSON de un pedido en un texto legible */
internal fun resumenLineasPedido(p: Pedido): String {
    val lineas = runCatching { JSONArray(p.lines) }.getOrNull()
    if (lineas == null || lineas.length() == 0) return p.product
    val partes = mutableListOf<String>()
    for (i in 0 until lineas.length()) {
        val o = runCatching { lineas.getJSONObject(i) }.getOrNull() ?: continue
        val nombre = o.optString("name").ifBlank { p.product }
        val cant = o.optInt("qty", 1).coerceAtLeast(1)
        partes.add("${cant} x $nombre")
    }
    return if (partes.isEmpty()) p.product else partes.joinToString("; ")
}

/** Construye el .xlsx de pedidos: hojas "Resumen" y "Pedidos" */
fun construirXlsxPedidos(pedidos: List<Pedido>, config: ConfigExportacion): ByteArray {
    val ordenados = pedidos.sortedBy { it.id }
    val totalUsd = ordenados.fold(BigDecimal.ZERO) { a, p -> a.add(MoneyHelper.parse(p.usd) ?: BigDecimal.ZERO) }
    val totalCup = ordenados.fold(BigDecimal.ZERO) { a, p -> a.add(MoneyHelper.parse(p.cup) ?: BigDecimal.ZERO) }
    val mayoristas = ordenados.count { it.wholesale }

    val libro = XWorkbook(titulo = "Pedidos · ${config.negocio}", autor = "Vendí")

    // ---------- Hoja Resumen ----------
    val resumen = libro.hoja("Resumen")
    resumen.mostrarCuadricula = false
    resumen.ancho(1, 30.0)
    resumen.ancho(2, 24.0)
    resumen.ancho(3, 22.0)

    val stTitulo = XStyle(bold = true, size = 16.0, fill = COLOR_ESMERALDA, textColor = "FFFFFF", align = XAlign.LEFT, valign = XValign.CENTER)
    val stSubtitulo = XStyle(size = 10.0, fill = COLOR_ESMERALDA, textColor = "D8EEE2", align = XAlign.LEFT, valign = XValign.CENTER)
    val stEtiqueta = XStyle(bold = true, size = 10.0, textColor = COLOR_ESMERALDA, valign = XValign.CENTER)
    val stValor = XStyle(size = 11.0, valign = XValign.CENTER)
    val stSeccion = XStyle(bold = true, size = 12.0, fill = COLOR_ESMERALDA, textColor = "FFFFFF", align = XAlign.LEFT, valign = XValign.CENTER)
    val stKpiEtiqueta = XStyle(bold = true, size = 11.0, fill = COLOR_SUAVE, valign = XValign.CENTER, border = COLOR_BORDE)
    fun stKpi(formato: String) = XStyle(numFmt = formato, bold = true, size = 12.0, fill = COLOR_ORO, align = XAlign.RIGHT, valign = XValign.CENTER, border = COLOR_ORO)

    val negocio = config.negocio.trim().ifEmpty { "Mi Negocio" }
    resumen.fila(38.0).texto(1, negocio, stTitulo).texto(2, "", stTitulo)
    resumen.combinar(1, 1, 1, 3)
    resumen.fila(20.0).texto(1, "Reporte de pedidos · Vendí", stSubtitulo)
    resumen.combinar(2, 1, 2, 3)
    resumen.espacio(8.0)

    resumen.fila(20.0).texto(1, "Pedidos en el archivo", stEtiqueta)
        .numero(2, ordenados.size.toDouble(), XStyle(numFmt = FORMATO_ENTERO, valign = XValign.CENTER))
    resumen.fila(20.0).texto(1, "Total USD", stEtiqueta)
        .numero(2, totalUsd.toDouble(), XStyle(numFmt = FORMATO_USD, valign = XValign.CENTER))
    resumen.fila(20.0).texto(1, "Total CUP", stEtiqueta)
        .numero(2, totalCup.toDouble(), XStyle(numFmt = FORMATO_CUP, valign = XValign.CENTER))
    resumen.fila(20.0).texto(1, "Mayoristas", stEtiqueta)
        .numero(2, mayoristas.toDouble(), XStyle(numFmt = FORMATO_ENTERO, valign = XValign.CENTER))
    resumen.fila(18.0).texto(1, "Generado", stEtiqueta)
        .texto(2, SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("es", "CU")).format(Date(config.generado)), stValor)
    resumen.espacio(10.0)

    resumen.fila(26.0).texto(1, "Los pedidos no son dinero cobrado: son solicitudes pendientes.", XStyle(size = 9.0, textColor = "5C6B62", valign = XValign.CENTER))
    resumen.combinar(10, 1, 10, 3)

    // ---------- Hoja Pedidos ----------
    val detalle = libro.hoja("Pedidos")
    detalle.ancho(1, 10.0)
    detalle.ancho(2, 12.5)
    detalle.ancho(3, 24.0)
    detalle.ancho(4, 28.0)
    detalle.ancho(5, 12.0)
    detalle.ancho(6, 12.0)
    detalle.ancho(7, 11.0)
    detalle.ancho(8, 30.0)
    detalle.ancho(9, 40.0)
    detalle.filasCongeladas = 1
    detalle.autoFiltro = "A1:I${ordenados.size + 1}"

    val cabeceras = listOf("ID", "Fecha", "Cliente", "Producto", "USD", "CUP", "Mayorista", "Nota", "Líneas")
    val stEncabezado = XStyle(bold = true, size = 11.0, fill = COLOR_ESMERALDA, textColor = "FFFFFF", align = XAlign.CENTER, valign = XValign.CENTER, border = COLOR_ESMERALDA)
    val stEncabezadoIzq = stEncabezado.copy(align = XAlign.LEFT)
    val filaCabecera = detalle.fila(28.0)
    cabeceras.forEachIndexed { i, texto ->
        filaCabecera.texto(i + 1, texto, if (i <= 3) stEncabezadoIzq else stEncabezado)
    }

    ordenados.forEachIndexed { i, p ->
        val fondo = if (i % 2 == 1) COLOR_CEBRA else null
        fun estilo(alineacion: XAlign, formato: String? = null) = XStyle(
            numFmt = formato, fill = fondo, align = alineacion, valign = XValign.CENTER, border = COLOR_BORDE
        )
        val fila = detalle.fila(21.0)
        fila.numero(1, p.id.toDouble(), estilo(XAlign.CENTER, FORMATO_ENTERO))
        val serial = serialExcel(p.createdKey)
        if (serial != null) fila.numero(2, serial, estilo(XAlign.CENTER, FORMATO_FECHA))
        else fila.texto(2, p.createdKey, estilo(XAlign.CENTER))
        fila.texto(3, p.client, estilo(XAlign.LEFT))
        fila.texto(4, p.product, estilo(XAlign.LEFT))
        fila.numero(5, (MoneyHelper.parse(p.usd) ?: BigDecimal.ZERO).toDouble(), estilo(XAlign.RIGHT, FORMATO_USD))
        fila.numero(6, (MoneyHelper.parse(p.cup) ?: BigDecimal.ZERO).toDouble(), estilo(XAlign.RIGHT, FORMATO_CUP))
        fila.texto(7, if (p.wholesale) "Sí" else "No", estilo(XAlign.CENTER))
        fila.texto(8, p.note, estilo(XAlign.LEFT))
        fila.texto(9, resumenLineasPedido(p), estilo(XAlign.LEFT))
    }

    return libro.bytes()
}