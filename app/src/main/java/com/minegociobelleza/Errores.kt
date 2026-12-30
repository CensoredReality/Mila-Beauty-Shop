package com.minegociobelleza

import android.content.Context
import android.content.Intent
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Tamaño máximo del texto de error que se guarda */
private const val MAX_BYTES_ERROR = 64_000

/** Archivo privado con el último error de la app */
internal fun archivoError(context: Context): File =
    File(File(context.filesDir, "errores").apply { mkdirs() }, "ultimo-error.txt")

/** Guarda el error para ofrecer compartirlo la próxima vez que se abra la app */
internal fun guardarError(context: Context, error: Throwable) {
    runCatching {
        val texto = buildString {
            append("Vendí ").append(BuildConfig.VERSION_NAME)
            append(" · Android ").append(Build.VERSION.RELEASE).append(" · ").append(Build.MODEL).append("\n")
            append(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())).append("\n\n")
            append(error.stackTraceToString())
        }.take(MAX_BYTES_ERROR)
        val archivo = archivoError(context.applicationContext)
        val temporal = File(archivo.parentFile, archivo.name + ".tmp")
        temporal.writeText(texto, Charsets.UTF_8)
        if (!temporal.renameTo(archivo)) {
            archivo.writeText(texto, Charsets.UTF_8)
            temporal.delete()
        }
    }
}

/** Instala el capturador de errores una sola vez */
fun instalarCapturaErrores(context: Context) {
    val app = context.applicationContext
    if (Thread.getDefaultUncaughtExceptionHandler() is CapturaErrores) return
    Thread.setDefaultUncaughtExceptionHandler(
        CapturaErrores(app, Thread.getDefaultUncaughtExceptionHandler())
    )
}

private class CapturaErrores(
    private val app: Context,
    private val anterior: Thread.UncaughtExceptionHandler?
) : Thread.UncaughtExceptionHandler {
    override fun uncaughtException(hilo: Thread, error: Throwable) {
        runCatching { guardarError(app, error) }
        anterior?.uncaughtException(hilo, error)
    }
}

/** Texto del último error guardado, o null si no hay ninguno */
internal fun leerErrorPrevio(context: Context): String? {
    val archivo = archivoError(context)
    if (!archivo.isFile) return null
    return runCatching { archivo.readText(Charsets.UTF_8).takeIf { it.isNotBlank() } }.getOrNull()
}

internal fun descartarErrorPrevio(context: Context) {
    runCatching { archivoError(context).delete() }
}

internal fun compartirError(context: Context, texto: String) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, "Error de Vendí")
        .putExtra(Intent.EXTRA_TEXT, texto)
    runCatching { context.startActivity(Intent.createChooser(send, "Compartir error")) }
}

/** Borra archivos temporales viejos de la caché (exportaciones, tickets, QR) */
fun limpiarCacheTemporal(context: Context, edadMs: Long = 24L * 60 * 60 * 1000) {
    val corte = System.currentTimeMillis() - edadMs
    listOf("exportar", "tickets", "qr").forEach { nombre ->
        runCatching {
            File(context.cacheDir, nombre).listFiles()?.forEach { archivo ->
                if (archivo.isFile && archivo.lastModified() < corte) archivo.delete()
            }
        }
    }
}
