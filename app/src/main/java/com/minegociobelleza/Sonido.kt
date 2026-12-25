package com.minegociobelleza

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.minegociobelleza.R

/**
 * Interruptores de sonido. El interruptor general manda sobre todos.
 * Para un sonido nuevo: agrega su clave aquí y una fila en Ajustes.
 */
object Sonidos {
    const val CLAVE_GENERAL = "sonidos"
    const val CLAVE_ENTRADA = "sonido_entrada"
    const val CLAVE_VENTA = "sonido_venta"
    const val CLAVE_PRODUCTO = "sonido_producto"
    const val CLAVE_CONFIRMACION = "sonido_confirmacion"
    const val CLAVE_PAGADO = "sonido_pagado"
    const val CLAVE_BORRADO = "sonido_borrado"
    const val CLAVE_AVISO = "sonido_aviso"

    /** Un sonido suena solo si el interruptor general y el suyo propio están encendidos */
    fun activo(context: Context, clave: String): Boolean {
        val prefs = context.getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE)
        return prefs.getBoolean(CLAVE_GENERAL, true) && prefs.getBoolean(clave, true)
    }
}

/** Vibración corta de confirmación al guardar una venta */
fun vibrarOk(context: Context) = vibrar(context, longArrayOf(0, 60))

/** Vibración doble de error (contraseña incorrecta) */
fun vibrarError(context: Context) = vibrar(context, longArrayOf(0, 90, 70, 90))

private fun vibrar(context: Context, patron: LongArray) {
    runCatching {
        val vibrador: Vibrator = if (Build.VERSION.SDK_INT >= 31) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        if (!vibrador.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= 26) {
            vibrador.vibrate(VibrationEffect.createWaveform(patron, -1))
        } else {
            @Suppress("DEPRECATION")
            vibrador.vibrate(patron, -1)
        }
    }
}

/** Sonido de impresora térmica al guardar una venta (archivo res/raw/ticket.mp3) */
fun sonidoLogro(context: Context) {
    if (!Sonidos.activo(context, Sonidos.CLAVE_VENTA)) return
    runCatching {
        val reproductor = MediaPlayer.create(context, R.raw.ticket) ?: return
        reproductor.setVolume(0.5f, 0.5f)
        reproductor.setOnCompletionListener { it.release() }
        reproductor.start()
    }
}

/**
 * Sintetiza un sonido a partir de una lista de notas (frecuencia Hz, duración ms).
 * Cada nota lleva envolvente exponencial y armónicos suaves para sonar menos plano.
 */
private fun sintetizar(context: Context, notas: List<Pair<Double, Int>>, volumen: Float = 0.4f) {
    runCatching {
        val tasaMuestreo = 22050
        val silencioEntre = tasaMuestreo * 25 / 1000
        val totalMs = notas.sumOf { it.second } + 80
        val totalMuestras = tasaMuestreo * totalMs / 1000
        val buffer = ShortArray(totalMuestras)
        var desplazamiento = 0
        for ((frecuencia, duracion) in notas) {
            val muestrasNota = tasaMuestreo * duracion / 1000
            for (i in 0 until muestrasNota) {
                val t = i.toDouble() / tasaMuestreo
                val envolvente = kotlin.math.exp(-t * 7.0).coerceAtLeast(0.0)
                val fase = 2.0 * Math.PI * frecuencia * t
                val muestra = (kotlin.math.sin(fase)
                        + 0.28 * kotlin.math.sin(2.0 * fase)
                        + 0.10 * kotlin.math.sin(3.0 * fase)) * envolvente
                val idx = desplazamiento + i
                if (idx < buffer.size) {
                    buffer[idx] = (muestra * 32767.0 * volumen)
                        .toInt().coerceIn(-32768, 32767).toShort()
                }
            }
            desplazamiento += muestrasNota + silencioEntre
        }
        val pista = if (Build.VERSION.SDK_INT >= 21) {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build())
                .setAudioFormat(AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(tasaMuestreo)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build())
                .setBufferSizeInBytes(buffer.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        } else {
            @Suppress("DEPRECATION")
            AudioTrack(AudioManager.STREAM_NOTIFICATION, tasaMuestreo, AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT, buffer.size * 2, AudioTrack.MODE_STATIC)
        }
        pista.write(buffer, 0, buffer.size)
        pista.play()
        Handler(Looper.getMainLooper()).postDelayed({ runCatching { pista.release() } },
            (totalMs + 250).toLong())
    }
}

/** Pop corto al agregar o quitar un producto de la cesta */
fun sonidoPop(context: Context) {
    if (!Sonidos.activo(context, Sonidos.CLAVE_PRODUCTO)) return
    sintetizar(context, listOf(660.0 to 45, 990.0 to 35), 0.30f)
}

/** Campanita al guardar datos (tasa, tarjeta, nota, recordatorio, producto, info del negocio, venta) */
fun sonidoConfirmacion(context: Context) {
    if (!Sonidos.activo(context, Sonidos.CLAVE_CONFIRMACION)) return
    sintetizar(context, listOf(784.0 to 90, 1046.0 to 150), 0.35f)
}

/** Ding ascendente al marcar una venta como pagada */
fun sonidoPagado(context: Context) {
    if (!Sonidos.activo(context, Sonidos.CLAVE_PAGADO)) return
    sintetizar(context, listOf(988.0 to 80, 1318.0 to 80, 1568.0 to 170), 0.40f)
}

/** Bajada suave al borrar una venta o producto */
fun sonidoBorrado(context: Context) {
    if (!Sonidos.activo(context, Sonidos.CLAVE_BORRADO)) return
    sintetizar(context, listOf(440.0 to 80, 330.0 to 130), 0.32f)
}

/** Aviso corto de error (copia inválida, PIN incorrecto, campos incompletos) */
fun sonidoAviso(context: Context) {
    if (!Sonidos.activo(context, Sonidos.CLAVE_AVISO)) return
    sintetizar(context, listOf(740.0 to 90, 740.0 to 90), 0.34f)
}