package com.minegociobelleza

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import android.graphics.pdf.PdfDocument
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color as GColor
import java.util.Locale

/** Tipo MIME del libro .xlsx */
private const val TIPO_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

/**
 * Exporta las ventas a un libro .xlsx real (hojas "Resumen" y "Detalle de Ventas").
 *
 * El archivo se arma en un hilo de entrada/salida: la pantalla no se bloquea.
 * No necesita conexión ni librerías externas.
 */
fun exportarVentasXlsx(context: Context, sales: List<LocalSale>) {
    val app = context.applicationContext
    val prefs = Demo.prefs(app)
    val tasa = MoneyHelper.parse(prefs.getString("rate", "") ?: "") ?: BigDecimal.ZERO
    val negocio = prefs.getString("biz_name", "")?.trim().orEmpty()

    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
            val bytes = construirXlsxVentas(sales, ConfigExportacion(negocio = negocio, tasa = tasa))
            val dir = File(app.cacheDir, "exportar").apply { mkdirs() }
            // En modo demo el nombre del archivo avisa que los datos son de prueba
            val marca = if (Demo.activo) "DEMO-" else ""
            val nombre = "Ventas-Vendi-$marca${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.xlsx"
            val file = File(dir, nombre)
            file.writeBytes(bytes)

            val uri = FileProvider.getUriForFile(app, "com.minegociobelleza.files", file)
            val send = Intent(Intent.ACTION_SEND)
                .setType(TIPO_XLSX)
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, "Ventas · Vendí")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            withContext(Dispatchers.Main) {
                vibrarOk(app)
                sonidoExportOk(app)
                Toast.makeText(app, "Excel listo para compartir", Toast.LENGTH_SHORT).show()
                runCatching {
                    app.startActivity(
                        Intent.createChooser(send, "Exportar ventas").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                vibrarError(app)
                Toast.makeText(
                    app,
                    "No se pudo crear el Excel: ${e.message ?: "error desconocido"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}

/** Cabecera del CSV de ventas */
internal const val CABECERA_CSV_VENTAS = "Fecha,Cliente,Producto,Monto USD,Moneda otra,Monto otra,Composicion USD,Composicion CUP,Vuelto CUP,Via USD,Via CUP,Via otra,Mayorista,Estado"

/** Arma el CSV de ventas: cabecera y una fila por venta, ordenadas por id */
fun ventasACsv(sales: List<LocalSale>): String {
    val sb = StringBuilder()
    sb.appendLine(CABECERA_CSV_VENTAS)
    sales.sortedBy { it.id }.forEach { s ->
        fun csv(v: String): String {
            val t = v.replace("\"", "\"\"")
            return if (t.contains(",") || t.contains("\"") || t.contains("\n")) "\"$t\"" else t
        }
        sb.appendLine(listOf(
            s.dateKey,
            csv(s.client),
            csv(s.product),
            s.amountUsd,
            csv(s.otherCur),
            s.otherAmt,
            s.paidUsd,
            s.paidCup,
            s.vueltoCup,
            csv(s.viaUsd),
            csv(s.viaCup),
            csv(s.viaOther),
            if (s.wholesale) "Mayorista" else "Regular",
            if (s.isPaid) "Cobrada" else "Por cobrar"
        ).joinToString(","))
    }
    return sb.toString()
}

/** Comparte una lista de ventas como CSV (texto separado por comas) */
fun exportarVentasCsv(context: Context, sales: List<LocalSale>) {
    val app = context.applicationContext
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
            val dir = File(app.cacheDir, "exportar").apply { mkdirs() }
            val marca = if (Demo.activo) "DEMO-" else ""
            val nombre = "Ventas-Vendi-$marca${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.csv"
            val file = File(dir, nombre)
            file.writeText(ventasACsv(sales), Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(app, "com.minegociobelleza.files", file)
            val send = Intent(Intent.ACTION_SEND)
                .setType("text/csv")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, "Ventas · Vendí (CSV)")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            withContext(Dispatchers.Main) {
                vibrarOk(app)
                sonidoExportOk(app)
                Toast.makeText(app, "CSV listo para compartir", Toast.LENGTH_SHORT).show()
                runCatching { app.startActivity(Intent.createChooser(send, "Exportar ventas CSV").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                vibrarError(app)
                Toast.makeText(app, "No se pudo crear el CSV: ${e.message ?: "error desconocido"}", Toast.LENGTH_LONG).show()
            }
        }
    }
}

/** Comparte el catálogo completo como CSV para abrirlo en Excel o en la PC */
fun exportarCatalogoCsv(context: Context, products: List<Product>) {
    val app = context.applicationContext
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
            val dir = File(app.cacheDir, "exportar").apply { mkdirs() }
            val marca = if (Demo.activo) "DEMO-" else ""
            val nombre = "Catalogo-Vendi-$marca${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.csv"
            val file = File(dir, nombre)
            file.writeText(catalogoACsv(products), Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(app, "com.minegociobelleza.files", file)
            val send = Intent(Intent.ACTION_SEND)
                .setType("text/csv")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, "Catálogo · Vendí (CSV)")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            withContext(Dispatchers.Main) {
                vibrarOk(app)
                sonidoExportOk(app)
                Toast.makeText(app, "CSV listo para compartir", Toast.LENGTH_SHORT).show()
                runCatching { app.startActivity(Intent.createChooser(send, "Exportar catálogo CSV").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                vibrarError(app)
                Toast.makeText(app, "No se pudo crear el CSV: ${e.message ?: "error desconocido"}", Toast.LENGTH_LONG).show()
            }
        }
    }
}

/** Filas del PDF de ventas: fecha, cliente, producto, monto y estado */
fun filasPdfVentas(sales: List<LocalSale>): List<List<String>> =
    sales.sortedBy { it.id }.map { s ->
        listOf(
            s.dateKey,
            s.client.take(18),
            s.product.take(22),
            s.amountUsd,
            if (s.isPaid) "Cobrada" else "Por cobrar"
        )
    }

/** Comparte una lista de ventas como PDF sencillo */
fun exportarVentasPdf(context: Context, sales: List<LocalSale>) {
    val app = context.applicationContext
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
            val doc = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            val margin = 40f
            val paint = Paint().apply { textSize = 10f; color = GColor.BLACK }
            val bold = Paint().apply { textSize = 10f; color = GColor.BLACK; isFakeBoldText = true }
            val titlePaint = Paint().apply { textSize = 16f; color = GColor.BLACK; isFakeBoldText = true }

            var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
            var canvas: Canvas = page.canvas
            var y = margin
            canvas.drawText("Ventas · Vendí", margin, y, titlePaint)
            y += 20f
            canvas.drawText("Generado: ${SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(Date())}", margin, y, paint)
            y += 20f
            val header = listOf("Fecha", "Cliente", "Producto", "USD", "Estado")
            val cols = floatArrayOf(margin, 110f, 250f, 430f, 500f)
            header.forEachIndexed { i, h -> canvas.drawText(h, cols[i], y, bold) }
            y += 16f
            canvas.drawLine(margin, y, pageWidth - margin, y, paint)
            y += 12f

            filasPdfVentas(sales).forEach { row ->
                if (y > pageHeight - 60f) {
                    doc.finishPage(page)
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, doc.pages.size + 1).create())
                    canvas = page.canvas
                    y = margin
                }
                row.forEachIndexed { i, v -> canvas.drawText(v, cols[i], y, paint) }
                y += 14f
            }

            y += 10f
            canvas.drawText("Total ventas: ${sales.size}", margin, y, bold)
            doc.finishPage(page)

            val dir = File(app.cacheDir, "exportar").apply { mkdirs() }
            val marca = if (Demo.activo) "DEMO-" else ""
            val nombre = "Ventas-Vendi-$marca${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.pdf"
            val file = File(dir, nombre)
            file.outputStream().use { doc.writeTo(it) }
            doc.close()

            val uri = FileProvider.getUriForFile(app, "com.minegociobelleza.files", file)
            val send = Intent(Intent.ACTION_SEND)
                .setType("application/pdf")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, "Ventas · Vendí (PDF)")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            withContext(Dispatchers.Main) {
                vibrarOk(app)
                sonidoExportOk(app)
                Toast.makeText(app, "PDF listo para compartir", Toast.LENGTH_SHORT).show()
                runCatching { app.startActivity(Intent.createChooser(send, "Exportar ventas PDF").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                vibrarError(app)
                Toast.makeText(app, "No se pudo crear el PDF: ${e.message ?: "error desconocido"}", Toast.LENGTH_LONG).show()
            }
        }
    }
}

/** Cabecera del CSV de pedidos */
internal const val CABECERA_CSV_PEDIDOS =
    "ID,Fecha,Cliente,Producto,USD,CUP,Mayorista,Nota,Líneas"

/** Arma el CSV de pedidos: cabecera y una fila por pedido, ordenados por id */
fun pedidosACsv(pedidos: List<Pedido>): String {
    val sb = StringBuilder()
    sb.appendLine(CABECERA_CSV_PEDIDOS)
    pedidos.sortedBy { it.id }.forEach { p ->
        fun csv(v: String): String {
            val t = v.replace("\"", "\"\"")
            return if (t.contains(",") || t.contains("\"") || t.contains("\n")) "\"$t\"" else t
        }
        sb.appendLine(listOf(
            p.id.toString(),
            csv(p.createdKey),
            csv(p.client),
            csv(p.product),
            p.usd,
            p.cup,
            if (p.wholesale) "Mayorista" else "Regular",
            csv(p.note),
            csv(resumenLineasPedido(p))
        ).joinToString(","))
    }
    return sb.toString()
}

/** Comparte una lista de pedidos como CSV */
fun exportarPedidosCsv(context: Context, pedidos: List<Pedido>) {
    val app = context.applicationContext
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
            val dir = File(app.cacheDir, "exportar").apply { mkdirs() }
            val marca = if (Demo.activo) "DEMO-" else ""
            val nombre = "Pedidos-Vendi-$marca${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.csv"
            val file = File(dir, nombre)
            file.writeText(pedidosACsv(pedidos), Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(app, "com.minegociobelleza.files", file)
            val send = Intent(Intent.ACTION_SEND)
                .setType("text/csv")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, "Pedidos · Vendí (CSV)")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            withContext(Dispatchers.Main) {
                vibrarOk(app)
                sonidoExportOk(app)
                Toast.makeText(app, "CSV listo para compartir", Toast.LENGTH_SHORT).show()
                runCatching { app.startActivity(Intent.createChooser(send, "Exportar pedidos CSV").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                vibrarError(app)
                Toast.makeText(app, "No se pudo crear el CSV: ${e.message ?: "error desconocido"}", Toast.LENGTH_LONG).show()
            }
        }
    }
}

/** Comparte una lista de pedidos como XLSX */
fun exportarPedidosXlsx(context: Context, pedidos: List<Pedido>) {
    val app = context.applicationContext
    val prefs = Demo.prefs(app)
    val negocio = prefs.getString("biz_name", "")?.trim().orEmpty()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
            val bytes = construirXlsxPedidos(pedidos, ConfigExportacion(negocio = negocio, tasa = BigDecimal.ZERO))
            val dir = File(app.cacheDir, "exportar").apply { mkdirs() }
            val marca = if (Demo.activo) "DEMO-" else ""
            val nombre = "Pedidos-Vendi-$marca${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.xlsx"
            val file = File(dir, nombre)
            file.writeBytes(bytes)
            val uri = FileProvider.getUriForFile(app, "com.minegociobelleza.files", file)
            val send = Intent(Intent.ACTION_SEND)
                .setType(TIPO_XLSX)
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, "Pedidos · Vendí")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            withContext(Dispatchers.Main) {
                vibrarOk(app)
                sonidoExportOk(app)
                Toast.makeText(app, "Excel listo para compartir", Toast.LENGTH_SHORT).show()
                runCatching { app.startActivity(Intent.createChooser(send, "Exportar pedidos").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                vibrarError(app)
                Toast.makeText(app, "No se pudo crear el Excel: ${e.message ?: "error desconocido"}", Toast.LENGTH_LONG).show()
            }
        }
    }
}
