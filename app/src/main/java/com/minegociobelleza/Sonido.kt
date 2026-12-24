package com.minegociobelleza

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper

/** Sonido corto de confirmación (tipo logro) al guardar una venta. Respeta el volumen de notificaciones */
fun sonidoLogro() {
    runCatching {
        val tono = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
        tono.startTone(ToneGenerator.TONE_PROP_ACK, 250)
        Handler(Looper.getMainLooper()).postDelayed({ tono.release() }, 400)
    }
}
