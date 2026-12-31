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
    private const val MIN_ASR = 30_000_000L
    private const val MIN_VAD = 500_000L

    // El APK solo empaqueta la librería nativa arm64-v8a
    fun soportado(): Boolean = Build.SUPPORTED_ABIS.any { it == "arm64-v8a" }

    fun carpeta(ctx: Context): File = File(ctx.filesDir, "tinyasr/$VERSION").apply { mkdirs() }

    fun asr(ctx: Context): File = File(carpeta(ctx), "en-es-it-pt.tzf")

    fun vad(ctx: Context): File = File(carpeta(ctx), "silero_vad.onnx")

    fun listo(ctx: Context): Boolean =
        asr(ctx).let { it.isFile && it.length() > MIN_ASR } &&
            vad(ctx).let { it.isFile && it.length() > MIN_VAD }

    private var cache: Model? = null

    /**
     * Modelo compartido por todos los motores de voz.
     * Cargarlo tarda varios segundos: se carga una vez y se reutiliza para que
     * la escucha en primer y segundo plano empiece al instante.
     */
    @Synchronized
    fun modelo(ctx: Context): Model? {
        cache?.let { return it }
        if (!soportado() || !listo(ctx)) return null
        val nucleos = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)
        val m = runCatching { Model(asr(ctx), vad(ctx), null, nucleos) }.getOrNull() ?: return null
        cache = m
        return m
    }

    /** Carga el modelo en segundo plano para que el primer «Vendí» no espere */
    fun precalentar(ctx: Context) {
        val app = ctx.applicationContext
        if (cache != null || !soportado() || !listo(app)) return
        Thread({ runCatching { modelo(app) } }, "voz-precalentar").start()
    }

    /** Cierra el modelo compartido (al borrar los archivos del modelo) */
    @Synchronized
    fun liberar() {
        runCatching { cache?.close() }
        cache = null
    }

    /** Borra el modelo descargado: se vuelve a pedir la próxima vez que se use la voz */
    fun borrar(ctx: Context) {
        liberar()
        asr(ctx).delete()
        vad(ctx).delete()
        File(carpeta(ctx), "en-es-it-pt.tzf.tmp").delete()
        File(carpeta(ctx), "silero_vad.onnx.tmp").delete()
    }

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
        val destinoAsr = asr(ctx)
        if (destinoAsr.isFile && destinoAsr.length() > MIN_ASR) {
            avisar(TAM_ASR)
        } else {
            descargarGz(URL("$BASE/$ASR_GZ"), destinoAsr) { delta -> avisar(delta) }
        }
        val destinoVad = vad(ctx)
        if (destinoVad.isFile && destinoVad.length() > MIN_VAD) {
            avisar(TAM_VAD)
        } else {
            descargarGz(URL("$BASE/$VAD_GZ"), destinoVad) { delta -> avisar(delta) }
        }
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
 *
 * Primero espera la palabra clave «Vendí»; al oírla avisa con onPalabra y
 * pasa a capturar la orden hasta que el usuario calla. Todo el trabajo es
 * bloqueante: hay que llamar a ejecutar() en un hilo de fondo.
 *
 * Con [continuo] = true no devuelve el control tras cada orden: vuelve a esperar
 * «Vendí» y entrega cada orden con onOrden. Así funciona el modo en segundo plano.
 */
class VozMotor(private val ctx: Context, private val continuo: Boolean = false) {
    @Volatile var detener: Boolean = false
    var onEscucha: () -> Unit = {}
    var onPalabra: (String) -> Unit = {}
    var onParcial: (String) -> Unit = {}
    var onFin: (String) -> Unit = {}
    var onOrden: (String) -> Unit = {}
    var onError: (String) -> Unit = {}

    @SuppressLint("MissingPermission")
    fun ejecutar() {
        var grabadora: AudioRecord? = null
        try {
            val modelo = VozModelo.modelo(ctx) ?: run {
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
            while (!detener) {
                    var esperaAgotada = false
                    var textoFinal = ""
                    // beam 1 = decodificación voraz (la más rápida) con pistas del dominio
                    modelo.makeStreamingRecognizer(language = "es", beamWidth = 1, lowCpu = false).use { reconocedor ->
                        runCatching { reconocedor.setContextPhrases(PISTAS, 1.5f) }
                        rec.startRecording()
                        onEscucha()
                        val cortos = ShortArray(800) // 50 ms: reacción más rápida a «Vendí»
                        val dichas = mutableListOf<Word>()
                        val inicio = System.currentTimeMillis()
                        var inicioOrden = 0L
                        var despierto = false
                        var silencioMs = 0
                        var hablo = false
                        var eou = 0.0

                        fun revisarLlamada(texto: String) {
                            if (despierto) return
                            if (!VozParser.contieneLlamada(texto)) return
                            despierto = true
                            inicioOrden = System.currentTimeMillis()
                            hablo = false
                            silencioMs = 0
                            eou = 0.0
                            onPalabra(texto)
                        }

                        while (!detener) {
                            val leidos = rec.read(cortos, 0, cortos.size)
                            if (leidos <= 0) {
                                if (leidos < 0) break
                                continue
                            }
                            val pcm = FloatArray(leidos) { cortos[it] / 32768f }
                            var eouLocal = 0.0
                            for (ev in reconocedor.push(pcm)) {
                                when (ev) {
                                    is RecognitionEvent.Commit -> {
                                        dichas += ev.words
                                        val texto = Word.render(dichas).trim()
                                        revisarLlamada(texto)
                                        if (despierto && texto.isNotBlank()) onParcial(texto)
                                    }
                                    is RecognitionEvent.Replace -> {
                                        dichas.clear()
                                        dichas += ev.words
                                        val texto = Word.render(dichas).trim()
                                        revisarLlamada(texto)
                                        if (despierto && texto.isNotBlank()) onParcial(texto)
                                    }
                                    is RecognitionEvent.Partial -> {
                                        val texto = Word.render(dichas + ev.open + ev.tail).trim()
                                        revisarLlamada(texto)
                                        if (despierto && texto.isNotBlank()) onParcial(texto)
                                    }
                                    is RecognitionEvent.EndOfUtterance -> {
                                        if (despierto) eouLocal = maxOf(eouLocal, ev.probability)
                                    }
                                    is RecognitionEvent.Unknown -> {}
                                }
                            }
                            if (eouLocal > 0.0) eou = eouLocal
                            var pico = 0
                            for (k in 0 until leidos) {
                                val a = abs(cortos[k].toInt())
                                if (a > pico) pico = a
                            }
                            val ahora = System.currentTimeMillis()
                            if (!despierto) {
                                if (ahora - inicio >= MAX_ESPERA_MS) {
                                    esperaAgotada = true
                                    break
                                }
                                continue
                            }
                            if (pico > UMBRAL_VOZ) {
                                hablo = true
                                silencioMs = 0
                            } else {
                                silencioMs += 50
                            }
                            // Solo dijo «Vendí» y se calló: cierra y vuelve a esperar
                            if (!hablo && silencioMs >= SIN_ORDEN_MS) break
                            if (hablo && dichas.isNotEmpty() && silencioMs >= SILENCIO_MS) break
                            if (hablo && eou >= 0.75 && silencioMs >= 250) break
                            if (ahora - inicioOrden >= MAX_ORDEN_MS) break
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
                        textoFinal = Word.render(dichas).trim()
                    }
                    if (detener) break
                    if (esperaAgotada) {
                        if (continuo) continue
                        onError("No escuché «Vendí». Vuelve a intentarlo.")
                        return
                    }
                    if (continuo) {
                        if (textoFinal.isNotBlank() && !VozParser.soloLlamada(textoFinal)) {
                            onOrden(textoFinal)
                        }
                    } else {
                        onFin(textoFinal)
                        return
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
        private const val MAX_ESPERA_MS = 60_000L
        private const val MAX_ORDEN_MS = 15_000L
        private const val SIN_ORDEN_MS = 900
        private const val SILENCIO_MS = 1100
        private const val UMBRAL_VOZ = 900
        private val PISTAS = listOf(
            "vendí", "vendi", "dólares", "dólar", "pesos", "cup", "efectivo", "transferencia",
            "cliente", "para", "crea una venta", "anota una venta", "fiado", "abono",
            "cuánto vendí hoy", "cuántas ventas hoy", "quién me debe", "cuánto me deben",
            "cuánto debe", "producto más vendido", "cuánto está el dólar", "la tasa",
            "abre clientes", "cierra la caja", "abre el catálogo", "abre ajustes",
            "esmalte", "perfume", "crema", "labial", "esmaltes", "perfumes", "cremas", "labiales"
        )
    }
}
