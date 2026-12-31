package com.minegociobelleza

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import io.github.cayde6.tinyasr.Model
import io.github.cayde6.tinyasr.RecognitionEvent
import io.github.cayde6.tinyasr.Word
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream
import kotlin.math.abs

/** Archivos del modelo TinyASR para español y su descarga única. */
object VozModelo {
    private const val VERSION = "0.3.0"
    private const val BASE =
        "https://huggingface.co/TelegramMessenger/TinyASR/resolve/0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239/models"
    private const val ASR_GZ = "en-es-it-pt.tzf.gz"
    private const val VAD_GZ = "silero_vad.onnx.gz"
    private const val TAM_ASR = 32_201_841L
    private const val TAM_VAD = 1_936_861L

    // El APK solo empaqueta la librería nativa arm64-v8a
    fun soportado(): Boolean = Build.SUPPORTED_ABIS.any { it == "arm64-v8a" }

    fun carpeta(ctx: Context): File = File(ctx.filesDir, "tinyasr/$VERSION").apply { mkdirs() }

    fun asr(ctx: Context): File = File(carpeta(ctx), "en-es-it-pt.tzf")

    fun vad(ctx: Context): File = File(carpeta(ctx), "silero_vad.onnx")

    fun listo(ctx: Context): Boolean =
        asr(ctx).let { it.isFile && it.length() > 30_000_000L } &&
            vad(ctx).let { it.isFile && it.length() > 500_000L }

    /** Descarga y descomprime los dos archivos. Llama a onProgreso entre 0 y 1. */
    fun descargar(ctx: Context, onProgreso: (Float) -> Unit) {
        val dir = carpeta(ctx)
        val total = TAM_ASR + TAM_VAD
        var hecho = 0L
        var ultimoAviso = 0L
        fun avisar(delta: Long) {
            hecho += delta
            if (hecho - ultimoAviso >= 128 * 1024 || hecho >= total) {
                ultimoAviso = hecho
                onProgreso((hecho.toFloat() / total).coerceIn(0f, 1f))
            }
        }
        descargarGz(URL("$BASE/$ASR_GZ"), File(dir, "en-es-it-pt.tzf")) { delta -> avisar(delta) }
        descargarGz(URL("$BASE/$VAD_GZ"), File(dir, "silero_vad.onnx")) { delta -> avisar(delta) }
        onProgreso(1f)
    }

    private fun descargarGz(url: URL, destino: File, onBytes: (Long) -> Unit) {
        val tmp = File(destino.parentFile, destino.name + ".tmp")
        tmp.delete()
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Vendi/1.0")
        }
        try {
            conn.connect()
            if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
            conn.inputStream.use { raw ->
                GZIPInputStream(raw.buffered(64 * 1024)).use { gz ->
                    tmp.outputStream().buffered(64 * 1024).use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = gz.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            onBytes(n.toLong())
                        }
                    }
                }
            }
            if (tmp.length() <= 0L) error("El archivo llegó vacío")
            if (destino.exists()) destino.delete()
            if (!tmp.renameTo(destino)) error("No se pudo guardar el modelo")
        } catch (e: Throwable) {
            tmp.delete()
            throw e
        } finally {
            conn.disconnect()
        }
    }
}

/**
 * Captura el micrófono y lo pasa a TinyASR en vivo (16 kHz, mono, Float32).
 * Todo el trabajo es bloqueante: hay que llamar a ejecutar() en un hilo de fondo.
 */
class VozMotor(private val ctx: Context) {
    @Volatile var detener: Boolean = false
    var onEscucha: () -> Unit = {}
    var onParcial: (String) -> Unit = {}
    var onFin: (String) -> Unit = {}
    var onError: (String) -> Unit = {}

    @SuppressLint("MissingPermission")
    fun ejecutar() {
        var grabadora: AudioRecord? = null
        try {
            val asr = VozModelo.asr(ctx)
            val vad = VozModelo.vad(ctx)
            if (!asr.isFile || !vad.isFile) {
                onError("Falta el modelo de voz.")
                return
            }
            val minBuf = AudioRecord.getMinBufferSize(
                TASA, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            val bytes = maxOf(if (minBuf > 0) minBuf else 0, TASA * 2)
            val rec = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                TASA,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bytes
            )
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release()
                onError("No se pudo abrir el micrófono.")
                return
            }
            grabadora = rec
            Model(asr, vad).use { modelo ->
                modelo.makeStreamingRecognizer(language = "es").use { reconocedor ->
                    runCatching { reconocedor.setContextPhrases(PISTAS) }
                    rec.startRecording()
                    onEscucha()
                    val cortos = ShortArray(1600) // 100 ms
                    val dichas = mutableListOf<Word>()
                    val inicio = System.currentTimeMillis()
                    var silencioMs = 0
                    var hablo = false
                    var eou = 0.0
                    while (!detener && System.currentTimeMillis() - inicio < MAX_MS) {
                        val leidos = rec.read(cortos, 0, cortos.size)
                        if (leidos <= 0) {
                            if (leidos < 0) break
                            continue
                        }
                        val pcm = FloatArray(leidos) { cortos[it] / 32768f }
                        var eouLocal = 0.0
                        for (ev in reconocedor.push(pcm)) {
                            when (ev) {
                                is RecognitionEvent.Commit -> dichas += ev.words
                                is RecognitionEvent.Replace -> {
                                    dichas.clear()
                                    dichas += ev.words
                                }
                                is RecognitionEvent.Partial -> {
                                    val texto = Word.render(dichas + ev.open + ev.tail)
                                    if (texto.isNotBlank()) onParcial(texto)
                                }
                                is RecognitionEvent.EndOfUtterance -> eouLocal = maxOf(eouLocal, ev.probability)
                                is RecognitionEvent.Unknown -> {}
                            }
                        }
                        if (eouLocal > 0.0) eou = eouLocal
                        var pico = 0
                        for (k in 0 until leidos) {
                            val a = abs(cortos[k].toInt())
                            if (a > pico) pico = a
                        }
                        if (pico > UMBRAL_VOZ) {
                            hablo = true
                            silencioMs = 0
                        } else if (hablo) {
                            silencioMs += 100
                        }
                        if (hablo && dichas.isNotEmpty() && silencioMs >= SILENCIO_MS) break
                        if (hablo && eou >= 0.75 && silencioMs >= 400) break
                    }
                    runCatching { rec.stop() }
                    for (ev in reconocedor.finish()) {
                        when (ev) {
                            is RecognitionEvent.Commit -> dichas += ev.words
                            is RecognitionEvent.Replace -> {
                                dichas.clear()
                                dichas += ev.words
                            }
                            else -> {}
                        }
                    }
                    onFin(Word.render(dichas).trim())
                }
            }
        } catch (e: Throwable) {
            onError(e.message ?: "No se pudo reconocer la voz.")
        } finally {
            grabadora?.let {
                runCatching { it.stop() }
                runCatching { it.release() }
            }
        }
    }

    companion object {
        private const val TASA = 16000
        private const val MAX_MS = 20_000L
        private const val SILENCIO_MS = 1600
        private const val UMBRAL_VOZ = 900
        private val PISTAS = listOf(
            "dólares", "pesos", "cup", "efectivo", "transferencia", "cliente",
            "esmalte", "perfume", "crema", "labial"
        )
    }
}
