package com.minegociobelleza

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/** Vibración corta de confirmación al guardar una venta */
fun vibrarOk(context: Context) = vibrar(context, longArrayOf(0, 60))

/** Vibración doble de error (contraseña incorrecta) */
fun vibrarError(context: Context) = vibrar(context, longArrayOf(0, 90, 70, 90))

private fun vibrar(context: Context, patron: LongArray) {
    runCatching {
        val vibrador = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        if (Build.VERSION.SDK_INT >= 26) {
            vibrador.vibrate(VibrationEffect.createWaveform(patron, -1))
        } else {
            @Suppress("DEPRECATION")
            vibrador.vibrate(patron, -1)
        }
    }
}

/** Campanita suave de dos notas al guardar una venta. Se genera aquí, sin archivos de audio */
fun sonidoLogro() {
    runCatching {
        val rate = 22050
        val n = (rate * 1.1).toInt()
        val mezcla = DoubleArray(n)
        // Dos notas tipo campanita (E6 y A6), con armónicos inarmónicos y caída suave
        listOf(1318.5 to 0.0, 1760.0 to 0.16).forEach { (freq, inicio) ->
            val ini = (inicio * rate).toInt()
            for (i in ini until n) {
                val t = (i - ini).toDouble() / rate
                val env = exp(-5.0 * t)
                mezcla[i] += (sin(2 * PI * freq * t) +
                        0.45 * sin(2 * PI * freq * 2.76 * t) +
                        0.2 * sin(2 * PI * freq * 5.4 * t)) * env
            }
        }
        val pico = mezcla.maxOf { abs(it) }.takeIf { it > 0 } ?: 1.0
        val audio = ShortArray(n) { (mezcla[it] / pico * 0.6 * Short.MAX_VALUE).toInt().toShort() }
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(audio.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(audio, 0, audio.size)
        track.play()
        Handler(Looper.getMainLooper()).postDelayed({ track.release() }, 1400)
    }
}
