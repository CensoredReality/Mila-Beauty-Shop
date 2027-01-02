package com.minegociobelleza

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

/** Código que confirma que los dos teléfonos son los que quieren enlazarse */
internal suspend fun enviarBytes(
    server: ServerSocket,
    bytes: ByteArray,
    codigo: String,
    onSocket: (Socket) -> Unit,
    onDispositivo: suspend (String) -> Unit,
    onCodigoIncorrecto: suspend () -> Unit = {},
    onProgreso: suspend (Long, Long, Long) -> Unit
) = withContext(Dispatchers.IO) {
    // Espera hasta que se conecte un teléfono que escriba el código correcto
    var client: Socket? = null
    var intentosIncorrectos = 0
    while (client == null) {
        val c = server.accept()
        c.soTimeout = 30000
        val entrada = DataInputStream(BufferedInputStream(c.getInputStream()))
        val nombre = runCatching { entrada.readUTF() }.getOrDefault("Dispositivo conectado")
        val recibido = runCatching { entrada.readUTF() }.getOrDefault("")
        if (!codigoCoincide(codigo, recibido)) {
            runCatching {
                val salida = DataOutputStream(BufferedOutputStream(c.getOutputStream()))
                salida.writeInt(0)
                salida.flush()
            }
            runCatching { c.close() }
            onCodigoIncorrecto()
            intentosIncorrectos++
            if (intentosIncorrectos >= 5) {
                runCatching { server.close() }
                throw IllegalStateException("Demasiados códigos incorrectos. Cancela el traspaso y vuelve a intentarlo.")
            }
            continue
        }
        val salida = DataOutputStream(BufferedOutputStream(c.getOutputStream()))
        salida.writeInt(1)
        salida.flush()
        onSocket(c)
        onDispositivo(nombre)
        salida.writeInt(bytes.size)
        salida.flush()
        var enviado = 0
        val inicio = System.nanoTime()
        var ultimo = 0L
        while (enviado < bytes.size) {
            val n = minOf(4096, bytes.size - enviado)
            salida.write(bytes, enviado, n)
            salida.flush()
            enviado += n
            val ahora = System.nanoTime()
            if (ahora - ultimo >= 80_000_000L || enviado == bytes.size) {
                ultimo = ahora
                onProgreso(enviado.toLong(), bytes.size.toLong(), velocidadBps(enviado.toLong(), inicio))
            }
        }
        salida.flush()
        runCatching { c.close() }
        runCatching { server.close() }
        client = c
    }
}

/** Recibe el paquete comprimido por el enlace local y avisa avance y velocidad */
internal suspend fun recibirBytes(
    ip: String,
    codigo: String,
    onSocket: (Socket) -> Unit,
    onTotal: suspend (Int) -> Unit,
    onProgreso: suspend (Long, Long, Long) -> Unit
): ByteArray = withContext(Dispatchers.IO) {
    var socket: Socket? = null
    var ultimoError: Exception? = null
    // El emisor puede tardar en abrir el puerto luego de crear el grupo: reintentar hasta 20 s
    val limite = System.currentTimeMillis() + 20_000L
    while (System.currentTimeMillis() < limite && currentCoroutineContext().isActive) {
        try {
            val s = Socket()
            s.soTimeout = 30000
            s.connect(InetSocketAddress(ip, PUERTO_TRASPASO), 3000)
            socket = s
            break
        } catch (e: Exception) {
            ultimoError = e
            delay(350)
        }
    }
    val client = socket ?: throw IllegalStateException(
        "No se pudo conectar con el teléfono emisor. Revisa que siga mostrando el traspaso e inténtalo de nuevo.",
        ultimoError
    )
    onSocket(client)
    val out = DataOutputStream(BufferedOutputStream(client.getOutputStream()))
    out.writeUTF(nombreDispositivo())
    out.writeUTF(limpiarCodigoEnlace(codigo))
    out.flush()
    val input = DataInputStream(BufferedInputStream(client.getInputStream()))
    val aceptado = runCatching { input.readInt() }.getOrDefault(0)
    require(aceptado == 1) { "Código de enlace incorrecto. Revisa el código que muestra el otro teléfono." }
    val total = input.readInt()
    require(total in 1..MAX_BYTES_TRASPASO) { "Paquete fuera de rango" }
    onTotal(total)
    val buffer = ByteArray(total)
    var leido = 0
    val inicio = System.nanoTime()
    var ultimo = 0L
    while (leido < total) {
        val n = input.read(buffer, leido, minOf(8192, total - leido))
        if (n < 0) throw IllegalStateException("Conexión interrumpida")
        leido += n
        val ahora = System.nanoTime()
        if (ahora - ultimo >= 80_000_000L || leido == total) {
            ultimo = ahora
            onProgreso(leido.toLong(), total.toLong(), velocidadBps(leido.toLong(), inicio))
        }
    }
    buffer
}
