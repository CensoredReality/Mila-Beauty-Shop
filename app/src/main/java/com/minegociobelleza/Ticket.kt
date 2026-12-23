package com.minegociobelleza

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import org.json.JSONArray
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class TicketLinea(val nombre: String, val cant: Int, val usd: String, val cup: String, val especial: Boolean)

fun parseLineas(json: String): List<TicketLinea> = runCatching {
    val a = JSONArray(json)
    (0 until a.length()).map {
        val o = a.getJSONObject(it)
        TicketLinea(o.getString("name"), o.getInt("qty"), o.getString("usd"), o.getString("cup"), o.optBoolean("especial"))
    }
}.getOrDefault(emptyList())

fun pagoTexto(via: String): String = when {
    via.isEmpty() -> "Efectivo"
    via == "Transferencia" -> "Transferencia"
    else -> "Tarjeta $via"
}

/** Texto del ticket, igual para WhatsApp y para el PDF */
fun ticketLineas(context: Context, cliente: String, productos: String, lineas: List<TicketLinea>,
                 pagos: List<String>, vuelto: String, totalUsd: String, totalCup: String): List<String> {
    val prefs = context.getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE)
    val fecha = SimpleDateFormat("dd/MM/yyyy  h:mm a", Locale.US).format(Date())
    val sep = "-".repeat(40)
    return buildList {
        prefs.getString("biz_name", "")?.takeIf { it.isNotBlank() }?.let { add(it.uppercase()) }
        prefs.getString("biz_address", "")?.takeIf { it.isNotBlank() }?.let { add(it) }
        prefs.getString("biz_phone", "")?.takeIf { it.isNotBlank() }?.let { add("Tel: $it") }
        prefs.getString("biz_hours", "")?.takeIf { it.isNotBlank() }?.let { add("Horario: $it") }
        add(sep)
        add("Fecha: $fecha")
        if (cliente.isNotBlank()) add("Cliente: $cliente")
        add(sep)
        if (lineas.isEmpty()) {
            if (productos.isNotBlank()) add("Detalle: $productos")
        } else {
            lineas.forEach { l ->
                add("${l.cant} x ${l.nombre}")
                val precios = listOfNotNull(
                    l.usd.takeIf { it != "0" }?.let { "$it USD" },
                    l.cup.takeIf { it != "0" }?.let { "$it CUP" }
                ).joinToString(" · ")
                add("   $precios" + if (l.especial) "  (precio especial)" else "")
            }
        }
        add(sep)
        val total = listOfNotNull(
            totalUsd.takeIf { it.isNotBlank() }?.let { "$it USD" },
            totalCup.takeIf { it.isNotBlank() }?.let { "$it CUP" }
        ).joinToString(" + ")
        add("TOTAL: $total")
        add(sep)
        pagos.forEach { add("Pago: $it") }
        if (vuelto.isNotBlank()) add("Vuelto entregado: $vuelto")
        add(sep)
        prefs.getString("biz_extra", "")?.takeIf { it.isNotBlank() }?.let { add(it) }
        add("¡Gracias por tu compra!")
    }
}

fun compartirTicketTexto(context: Context, lines: List<String>) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, lines.joinToString("\n"))
    runCatching { context.startActivity(Intent.createChooser(send, "Enviar ticket")) }
}

fun compartirTicketPdf(context: Context, lines: List<String>) {
    val rows = lines.flatMap { it.chunked(46).ifEmpty { listOf("") } }
    val pdf = PdfDocument()
    val paint = Paint().apply { typeface = Typeface.MONOSPACE; textSize = 10f; isAntiAlias = true }
    val page = pdf.startPage(PdfDocument.PageInfo.Builder(300, 40 + rows.size * 15 + 20, 1).create())
    var y = 30f
    rows.forEach { page.canvas.drawText(it, 14f, y, paint); y += 15f }
    pdf.finishPage(page)
    val dir = File(context.cacheDir, "tickets").apply { mkdirs() }
    val file = File(dir, "ticket-${System.currentTimeMillis()}.pdf")
    file.outputStream().use { pdf.writeTo(it) }
    pdf.close()
    val uri = FileProvider.getUriForFile(context, "com.minegociobelleza.files", file)
    val send = Intent(Intent.ACTION_SEND).setType("application/pdf")
        .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(Intent.createChooser(send, "Enviar ticket")) }
}
