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
                runCatching {
                    app.startActivity(
                        Intent.createChooser(send, "Exportar ventas").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    app,
                    "No se pudo crear el Excel: ${e.message ?: "error desconocido"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}
