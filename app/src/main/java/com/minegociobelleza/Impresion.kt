package com.minegociobelleza

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

private val SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

/** Envía el texto del ticket a una impresora Bluetooth vinculada (SPP). */
suspend fun imprimirTicketBluetooth(context: Context, texto: String): Result<Unit> = withContext(Dispatchers.IO) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            return@withContext Result.failure(SecurityException("Falta permiso de Bluetooth"))
        }
    }
    val adapter = BluetoothAdapter.getDefaultAdapter()
        ?: return@withContext Result.failure(Exception("Este teléfono no tiene Bluetooth"))
    if (!adapter.isEnabled) return@withContext Result.failure(Exception("Activa el Bluetooth"))
    val vinculadas = adapter.bondedDevices ?: emptySet()
    val candidatas = vinculadas.filter { d ->
        val nombre = runCatching { d.name }.getOrNull().orEmpty()
        nombre.contains("print", true) || nombre.contains("printer", true) ||
            nombre.contains("pos", true) || nombre.contains("thermal", true)
    }.ifEmpty { vinculadas.toList() }
    if (candidatas.isEmpty()) return@withContext Result.failure(Exception("No hay impresoras Bluetooth vinculadas"))

    var ultimo: Exception? = null
    for (device in candidatas) {
        var socket: BluetoothSocket? = null
        try {
            socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
            socket.connect()
            socket.outputStream.write((texto + "\n\n\n").toByteArray(Charsets.UTF_8))
            socket.outputStream.flush()
            socket.close()
            return@withContext Result.success(Unit)
        } catch (e: Exception) {
            ultimo = e
            runCatching { socket?.close() }
        }
    }
    return@withContext Result.failure(ultimo ?: Exception("No se pudo imprimir"))
}