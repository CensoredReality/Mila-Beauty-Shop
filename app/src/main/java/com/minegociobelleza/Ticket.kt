package com.minegociobelleza

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.util.Base64
import androidx.core.content.FileProvider
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class TicketLinea(val nombre: String, val cant: Int, val usd: String, val cup: String, val especial: Boolean,
                       val uUsd: String = "", val uCup: String = "")

fun parseLineas(json: String): List<TicketLinea> = runCatching {
    val a = JSONArray(json)
    (0 until a.length()).map {
        val o = a.getJSONObject(it)
        TicketLinea(o.getString("name"), o.getInt("qty"), o.getString("usd"), o.getString("cup"), o.optBoolean("especial"),
            o.optString("uUsd"), o.optString("uCup"))
    }
}.getOrDefault(emptyList())

fun pagoTexto(via: String): String = when {
    via.isEmpty() -> "Efectivo"
    via == "Transferencia" -> "Transferencia"
    else -> "Tarjeta $via"
}

/** Convierte una foto de la galería en texto base64 (JPEG reducido para guardarlo en los ajustes) */
fun imagenABase64(context: Context, uri: android.net.Uri, maxPx: Int): String? = runCatching {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, opts) }
    var s = 1
    while (maxOf(opts.outWidth, opts.outHeight) / s > maxPx) s *= 2
    val bmp = context.contentResolver.openInputStream(uri)!!.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s })
    }!!
    val out = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
    Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}.getOrNull()

fun base64ABitmap(texto: String): Bitmap? = runCatching {
    val bytes = Base64.decode(texto, Base64.NO_WRAP)
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
}.getOrNull()

/** Texto del ticket, igual para WhatsApp y para el PDF */
fun ticketLineas(context: Context, cliente: String, productos: String, lineas: List<TicketLinea>,
                 pagos: List<String>, vuelto: String, totalUsd: String, totalCup: String): List<String> {
    val prefs = context.getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE)
    fun ajuste(k: String) = prefs.getString(k, "")?.trim().orEmpty()
    val fecha = SimpleDateFormat("dd/MM/yyyy  h:mm a", Locale.US).format(Date())
    val sep = "-".repeat(40)
    return buildList {
        ajuste("biz_name").takeIf { it.isNotBlank() }?.let { add(it.uppercase()) }
        ajuste("biz_address").takeIf { it.isNotBlank() }?.let { add(it) }
        ajuste("biz_phone").takeIf { it.isNotBlank() }?.let { add("Tel: $it") }
        ajuste("biz_hours").takeIf { it.isNotBlank() }?.let { add("Horario de atención: $it") }
        ajuste("biz_delivery_hours").takeIf { it.isNotBlank() }?.let { add("Mensajería a domicilio: $it") }
        ajuste("biz_weekend_hours").takeIf { it.isNotBlank() }?.let { add("Fin de semana: $it") }
        ajuste("biz_location").takeIf { it.isNotBlank() }?.let { add("Ubicación: $it") }
        add(sep)
        add("Fecha: $fecha")
        if (cliente.isNotBlank()) add("Cliente: $cliente")
        add(sep)
        if (lineas.isEmpty()) {
            if (productos.isNotBlank()) add("Detalle: $productos")
        } else {
            lineas.forEachIndexed { idx, l ->
                val valor = listOfNotNull(
                    l.uUsd.takeIf { it.isNotBlank() && it != "0" }?.let { "$it USD" },
                    l.uCup.takeIf { it.isNotBlank() && it != "0" }?.let { "$it CUP" }
                ).joinToString(" · ")
                add(if (valor.isNotEmpty()) "${l.nombre} — valor: $valor" else l.nombre)
                add("${l.cant} x ${l.nombre}")
                val total = listOfNotNull(
                    l.usd.takeIf { it != "0" }?.let { "$it USD" },
                    l.cup.takeIf { it != "0" }?.let { "$it CUP" }
                ).joinToString(" · ")
                add("   Total: $total" + if (l.especial) "  (precio especial)" else "")
                if (idx < lineas.lastIndex) add("")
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
        ajuste("biz_extra").takeIf { it.isNotBlank() }?.let { add(it) }
        add("¡Gracias por tu compra!")
    }
}

fun compartirTicketTexto(context: Context, lines: List<String>) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, lines.joinToString("\n"))
    runCatching { context.startActivity(Intent.createChooser(send, "Enviar ticket")) }
}

/** Imagen del ticket (PNG): logo arriba y texto. Se comparte como foto */
fun compartirTicketImagen(context: Context, lines: List<String>) {
    val prefs = context.getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE)
    val logo = prefs.getString("biz_logo", "")?.takeIf { it.isNotBlank() }?.let { base64ABitmap(it) }
    val ancho = 600
    val margen = 28f
    val linea = 30f
    val rows = lines.flatMap { it.chunked(46).ifEmpty { listOf("") } }

    val logoH = logo?.let { minOf(160f, 240f * it.height / it.width) } ?: 0f
    val logoW = logo?.let { logoH * it.width / it.height } ?: 0f
    val alto = (margen + (if (logo != null) logoH + 20f else 0f) + rows.size * linea +
        margen).toInt()

    val bmp = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    canvas.drawColor(Color.WHITE)
    val paint = Paint().apply { typeface = Typeface.MONOSPACE; textSize = 20f; isAntiAlias = true; color = Color.BLACK }
    var y = margen
    if (logo != null) {
        val escalado = Bitmap.createScaledBitmap(logo, logoW.toInt(), logoH.toInt(), true)
        canvas.drawBitmap(escalado, (ancho - logoW) / 2f, y, null)
        y += logoH + 20f
    }
    rows.forEach { canvas.drawText(it, margen, y + 22f, paint); y += linea }

    val dir = File(context.cacheDir, "tickets").apply { mkdirs() }
    val file = File(dir, "ticket-${System.currentTimeMillis()}.png")
    file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(context, "com.minegociobelleza.files", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(Intent.createChooser(send, "Enviar ticket")) }
}
