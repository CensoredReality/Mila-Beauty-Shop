package com.minegociobelleza

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Exporta todas las ventas a un archivo CSV que se abre en Excel o Hojas de cálculo.
 * Se usa punto y coma como separador, que es el que Excel en español espera.
 */
fun exportarVentasCsv(context: Context, sales: List<LocalSale>) {
    val cabecera = listOf(
        "Fecha", "Hora", "Cliente", "Producto", "Mayorista", "Total USD",
        "Pagado USD", "Forma pago USD", "Pagado CUP", "Forma pago CUP", "Vuelto CUP",
        "Otra moneda", "Monto otra moneda", "Forma pago otra"
    )
    val filas = sales.sortedBy { it.id }.map { s ->
        val hora = SimpleDateFormat("HH:mm", Locale.US).format(Date(s.id))
        listOf(
            s.dateKey, hora, s.client, s.product, if (s.wholesale) "Sí" else "No", s.amountUsd,
            s.paidUsd, if (s.paidUsd.isBlank()) "" else pagoTexto(s.viaUsd),
            s.paidCup, if (s.paidCup.isBlank()) "" else pagoTexto(s.viaCup),
            s.vueltoCup, s.otherCur, s.otherAmt, if (s.otherAmt.isBlank()) "" else pagoTexto(s.viaOther)
        )
    }
    // BOM al inicio para que Excel reconozca los acentos
    val texto = "\uFEFF" + (listOf(cabecera) + filas)
        .joinToString("\r\n") { fila -> fila.joinToString(";") { celdaCsv(it) } }

    val dir = File(context.cacheDir, "exportar").apply { mkdirs() }
    val file = File(dir, "ventas-${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.csv")
    file.writeText(texto, Charsets.UTF_8)
    val uri = FileProvider.getUriForFile(context, "com.minegociobelleza.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/csv")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(Intent.createChooser(send, "Exportar ventas")) }
}

internal fun celdaCsv(value: String): String {
    val firstMeaningful = value.firstOrNull { !it.isWhitespace() && it != '\u0000' }
    val safe = if (firstMeaningful in listOf('=', '+', '-', '@') || value.firstOrNull() in listOf('\t', '\r', '\n')) {
        "'$value"
    } else {
        value
    }
    return "\"" + safe.replace("\"", "\"\"") + "\""
}
