package com.minegociobelleza

import android.content.Context
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibrationAttributes
import android.os.VibratorManager

/**
 * Interruptores de sonido. El interruptor general manda sobre todos los sonidos.
 * Para un sonido nuevo: agrega su clave aquí y su fila en Ajustes.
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
        if (!vibrador.hasVibrator()) return@runCatching
        if (Build.VERSION.SDK_INT >= 26) {
            val efecto = VibrationEffect.createWaveform(patron, -1)
            if (Build.VERSION.SDK_INT >= 33) {
                // Uso "toque": así el sistema permite la vibración de confirmación
                vibrador.vibrate(efecto, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
            } else {
                vibrador.vibrate(efecto)
            }
        } else {
            @Suppress("DEPRECATION")
            vibrador.vibrate(patron, -1)
        }
    }
}

/** Sonido de impresora térmica al guardar una venta (archivo res/raw/ticket.mp3), a volumen moderado */
fun sonidoLogro(context: Context) {
    if (!Sonidos.activo(context, Sonidos.CLAVE_VENTA)) return
    runCatching {
        val reproductor = MediaPlayer.create(context, R.raw.ticket) ?: return@runCatching
        reproductor.setVolume(0.5f, 0.5f)
        reproductor.setOnCompletionListener { it.release() }
        reproductor.start()
    }
}

/** Toca un tono del sistema a volumen moderado (sin archivos) */
private fun tono(context: Context, tipo: Int, duracionMs: Int = 120, volumen: Int = 50) {
    runCatching {
        val generador = ToneGenerator(AudioManager.STREAM_MUSIC, volumen)
        generador.startTone(tipo, duracionMs)
        // Se libera un poco después para que el tono termine de sonar
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ generador.release() }, (duracionMs + 80).toLong())
    }
}

/** Pop corto al agregar o quitar un producto de la cesta */
fun sonidoPop(context: Context) {
    if (!Sonidos.activo(context, Sonidos.CLAVE_PRODUCTO)) return
    tono(context, ToneGenerator.TONE_PROP_BEEP, 80, 45)
}

/** Campanita suave al guardar datos (tasa, tarjeta, nota, recordatorio, producto, info del negocio, ajustes) */
fun sonidoConfirmacion(context: Context) {
    if (!Sonidos.activo(context, Sonidos.CLAVE_CONFIRMACION)) return
    tono(context, ToneGenerator.TONE_PROP_ACK, 140, 45)
}

/** Ding ascendente al marcar una venta como pagada */
fun sonidoPagado(context: Context) {
    if (!Sonidos.activo(context, Sonidos.CLAVE_PAGADO)) return
    tono(context, ToneGenerator.TONE_PROP_PROMPT, 160, 50)
}

/** Soplo que baja al borrar una venta o producto */
fun sonidoBorrado(context: Context) {
    if (!Sonidos.activo(context, Sonidos.CLAVE_BORRADO)) return
    tono(context, ToneGenerator.TONE_PROP_NACK, 150, 45)
}

/** Aviso corto de error (copia inválida, PIN incorrecto, campos incompletos) */
fun sonidoAviso(context: Context) {
    if (!Sonidos.activo(context, Sonidos.CLAVE_AVISO)) return
    tono(context, ToneGenerator.TONE_PROP_NACK, 100, 55)
}