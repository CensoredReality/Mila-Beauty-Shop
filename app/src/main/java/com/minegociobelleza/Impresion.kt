package com.minegociobelleza

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

private val SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
private const val CLAVE_PRINTER_MAC = "printer_mac"
private const val TIMEOUT_IMPRESION_MS = 8000L

/** Texto corto para comprobar que la impresora responde */
fun textoTicketPrueba(): String =
    "Vendí — prueba de impresión\n${java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.US).format(java.util.Date())}\n\n\n"

/** True si el permiso de Bluetooth (Android 12+) está concedido o no aplica */
fun tienePermisoBluetooth(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    return ContextCompat.checkSelfPermission(
        context, android.Manifest.permission.BLUETOOTH_CONNECT
    ) == PackageManager.PERMISSION_GRANTED
}

/** MAC de la impresora guardada, si la hay */
fun printerMacGuardada(context: Context): String? =
    Demo.prefs(context).getString(CLAVE_PRINTER_MAC, null)?.takeIf { it.isNotBlank() }

/** Guarda la MAC elegida como impresora por defecto */
fun guardarPrinterMac(context: Context, address: String) {
    Demo.prefs(context).edit().putString(CLAVE_PRINTER_MAC, address.trim()).apply()
}

/** Olvida la impresora guardada */
fun olvidarPrinterMac(context: Context) {
    Demo.prefs(context).edit().remove(CLAVE_PRINTER_MAC).apply()
}

/** Lista de dispositivos Bluetooth vinculados (requiere permiso en Android 12+) */
fun impresorasVinculadas(context: Context): List<BluetoothDevice> {
    if (!tienePermisoBluetooth(context)) return emptyList()
    val adapter = BluetoothAdapter.getDefaultAdapter() ?: return emptyList()
    if (!adapter.isEnabled) return emptyList()
    return (adapter.bondedDevices ?: emptySet()).sortedBy { runCatching { it.name }.getOrNull().orEmpty() }
}

/** Envía texto a un dispositivo concreto (por MAC), con timeout y cierre garantizado */
suspend fun imprimirEnDispositivo(context: Context, address: String, texto: String): Result<Unit> =
    withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(
                    context, android.Manifest.permission.BLUETOOTH_CONNECT
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return@withContext Result.failure(SecurityException("Falta permiso de Bluetooth"))
            }
        }
        val adapter = BluetoothAdapter.getDefaultAdapter()
            ?: return@withContext Result.failure(Exception("Este teléfono no tiene Bluetooth"))
        if (!adapter.isEnabled) return@withContext Result.failure(Exception("Activa el Bluetooth"))

        val device = runCatching { adapter.getRemoteDevice(address) }.getOrElse {
            return@withContext Result.failure(Exception("Impresora no encontrada"))
        }

        var socket: BluetoothSocket? = null
        var agotado = false
        val vigilante = Thread {
            try { Thread.sleep(TIMEOUT_IMPRESION_MS.toLong()) } catch (_: InterruptedException) { return@Thread }
            agotado = true
            runCatching { socket?.close() }
        }.apply { isDaemon = true; start() }
        return@withContext try {
            socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
            socket!!.connect()
            socket!!.outputStream.write((texto + "\n\n\n").toByteArray(Charsets.UTF_8))
            socket!!.outputStream.flush()
            vigilante.interrupt()
            Result.success(Unit)
        } catch (e: Exception) {
            if (agotado) Result.failure(Exception("Tiempo agotado al imprimir. Revisa la impresora."))
            else Result.failure(e)
        } finally {
            runCatching { socket?.close() }
            vigilante.interrupt()
        }
    }

/**
 * Imprime usando la impresora guardada. Si no hay una guardada, devuelve error claro
 * para que el usuario la seleccione explícitamente (nunca conecta a ciegas).
 */
suspend fun imprimirTicketBluetooth(context: Context, texto: String): Result<Unit> {
    val mac = printerMacGuardada(context)
        ?: return Result.failure(Exception("Selecciona una impresora Bluetooth primero"))
    return imprimirEnDispositivo(context, mac, texto)
}