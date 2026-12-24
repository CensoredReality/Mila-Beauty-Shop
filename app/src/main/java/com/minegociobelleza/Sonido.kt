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
import android.os.VibrationAttributes
import android.os.VibratorManager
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

/** Sonido de impresora térmica de tickets: motor con clics rápidos y corte de papel al final */
fun sonidoLogro() {
    runCatching {
        val rate = 22050
        val n = (rate * 1.2).toInt()
        val mezcla = DoubleArray(n)
        val rnd = java.util.Random(7)
        // Motor de la impresora: clics muy cortos y seguidos
        var t0 = 0.05
        while (t0 < 0.75) {
            val ini = (t0 * rate).toInt()
            for (i in ini until minOf(n, ini + (0.012 * rate).toInt())) {
                val t = (i - ini).toDouble() / rate
                mezcla[i] += (rnd.nextDouble() * 2 - 1) * exp(-t * 350) * 0.8
            }
            t0 += 0.028
        }
        // Corte del papel al final: ruido más largo que se apaga
        val corte = (0.80 * rate).toInt()
        for (i in corte until n) {
            val t = (i - corte).toDouble() / rate
            mezcla[i] += (rnd.nextDouble() * 2 - 1) * exp(-t * 9) * 0.6
        }
        // Suavizado para quitar el chasquido más agudo
        val suave = DoubleArray(n) { i -> if (i == 0) mezcla[0] else (mezcla[i] + mezcla[i - 1]) / 2 }
        val pico = suave.maxOf { abs(it) }.takeIf { it > 0 } ?: 1.0
        val audio = ShortArray(n) { (suave[it] / pico * 0.2 * Short.MAX_VALUE).toInt().toShort() }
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
        Handler(Looper.getMainLooper()).postDelayed({ track.release() }, 1500)
    }
}
