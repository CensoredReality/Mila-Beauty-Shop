package com.minegociobelleza

import android.app.KeyguardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val OPCIONES_ESPERA = listOf(0 to "Al instante", 60 to "1 minuto", 300 to "5 minutos")

/** Fila con un texto a la izquierda y un interruptor a la derecha */
@Composable
private fun FilaSwitch(
    titulo: String,
    detalle: String,
    marcado: Boolean,
    activado: Boolean = true,
    onCambio: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(titulo)
            Text(detalle, fontSize = 12.sp)
        }
        Switch(checked = marcado, onCheckedChange = onCambio, enabled = activado)
    }
}

@Composable
fun AjustesDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE) }
    val secure = (context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceSecure
    var lock by remember { mutableStateOf(prefs.getBoolean("lock", false)) }
    var espera by remember { mutableIntStateOf(prefs.getInt("lock_timeout", 60)) }
    var privacy by remember { mutableStateOf(prefs.getBoolean("privacy", false)) }
    var capturas by remember { mutableStateOf(prefs.getBoolean("bloquear_capturas", true)) }
    var pedirPrivacidad by remember { mutableStateOf(false) }
    var pedirCapturas by remember { mutableStateOf(false) }
    var sonidos by remember { mutableStateOf(prefs.getBoolean(Sonidos.CLAVE_GENERAL, true)) }
    var sonidoEntrada by remember { mutableStateOf(prefs.getBoolean(Sonidos.CLAVE_ENTRADA, true)) }
    var sonidoVenta by remember { mutableStateOf(prefs.getBoolean(Sonidos.CLAVE_VENTA, true)) }
    var sonidoProducto by remember { mutableStateOf(prefs.getBoolean(Sonidos.CLAVE_PRODUCTO, true)) }
    var sonidoConfirmacion by remember { mutableStateOf(prefs.getBoolean(Sonidos.CLAVE_CONFIRMACION, true)) }
    var sonidoPagado by remember { mutableStateOf(prefs.getBoolean(Sonidos.CLAVE_PAGADO, true)) }
    var sonidoBorrado by remember { mutableStateOf(prefs.getBoolean(Sonidos.CLAVE_BORRADO, true)) }
    var sonidoAviso by remember { mutableStateOf(prefs.getBoolean(Sonidos.CLAVE_AVISO, true)) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Ajustes") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Sonidos", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                FilaSwitch(
                    "Sonidos de la app", "Entrada y venta guardada.", sonidos
                ) { on ->
                    sonidos = on
                    prefs.edit().putBoolean(Sonidos.CLAVE_GENERAL, on).apply()
                }
                FilaSwitch(
                    "Entrada", "Al abrir la app.", sonidoEntrada, sonidos
                ) { on ->
                    sonidoEntrada = on
                    prefs.edit().putBoolean(Sonidos.CLAVE_ENTRADA, on).apply()
                }
                FilaSwitch(
                    "Venta guardada", "Sonido de impresora al guardar una venta.", sonidoVenta, sonidos
                ) { on ->
                    sonidoVenta = on
                    prefs.edit().putBoolean(Sonidos.CLAVE_VENTA, on).apply()
                }
                FilaSwitch(
                    "Producto agregado", "Pop al sumar o quitar en la cesta.", sonidoProducto, sonidos
                ) { on ->
                    sonidoProducto = on
                    prefs.edit().putBoolean(Sonidos.CLAVE_PRODUCTO, on).apply()
                }
                FilaSwitch(
                    "Confirmación", "Campanita al guardar datos.", sonidoConfirmacion, sonidos
                ) { on ->
                    sonidoConfirmacion = on
                    prefs.edit().putBoolean(Sonidos.CLAVE_CONFIRMACION, on).apply()
                }
                FilaSwitch(
                    "Pagado", "Ding al marcar una venta como pagada.", sonidoPagado, sonidos
                ) { on ->
                    sonidoPagado = on
                    prefs.edit().putBoolean(Sonidos.CLAVE_PAGADO, on).apply()
                }
                FilaSwitch(
                    "Borrado", "Soplo al borrar una venta o producto.", sonidoBorrado, sonidos
                ) { on ->
                    sonidoBorrado = on
                    prefs.edit().putBoolean(Sonidos.CLAVE_BORRADO, on).apply()
                }
                FilaSwitch(
                    "Aviso", "Beep corto de error.", sonidoAviso, sonidos
                ) { on ->
                    sonidoAviso = on
                    prefs.edit().putBoolean(Sonidos.CLAVE_AVISO, on).apply()
                }

                HorizontalDivider()

                Text("Seguridad y privacidad", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                FilaSwitch(
                    "Pedir el bloqueo del teléfono al abrir", "Usa tu PIN, patrón o huella.", lock && secure, secure
                ) { on ->
                    lock = on
                    prefs.edit().putBoolean("lock", on).apply()
                }
                if (lock && secure) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Al salir y volver a la app, pedir bloqueo:", fontSize = 12.sp)
                        OPCIONES_ESPERA.forEach { (valor, texto) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(
                                    selected = espera == valor,
                                    onClick = {
                                        espera = valor
                                        prefs.edit().putInt("lock_timeout", valor).apply()
                                    }
                                )
                                Text(texto)
                            }
                        }
                    }
                }
                FilaSwitch(
                    "Modo privacidad",
                    "Cubre con un velo las ventas, el cierre, las tarjetas y las notas.",
                    privacy && secure, secure
                ) { on ->
                    if (on) pedirPrivacidad = true
                    else {
                        privacy = false
                        prefs.edit().putBoolean("privacy", false).apply()
                        Privacidad.oculto = false
                        Privacidad.velado = false
                    }
                }
                FilaSwitch(
                    "Impedir capturas de pantalla",
                    "Bloquea las capturas y grabaciones dentro de Vendí.",
                    capturas
                ) { on ->
                    if (on) pedirCapturas = true
                    else {
                        capturas = false
                        prefs.edit().putBoolean("bloquear_capturas", false).apply()
                        aplicarBloqueoCapturas(context, false)
                    }
                }
                if (!secure) Text(
                    "Para el bloqueo y el modo privacidad, primero pon un PIN, patrón o huella en tu teléfono.",
                    fontSize = 12.sp
                )
            }
        },
        confirmButton = { TextButton(onClose) { Text("Cerrar") } }
    )

    if (pedirPrivacidad) AlertDialog(
        onDismissRequest = { pedirPrivacidad = false },
        title = { Text("¿Activar modo privacidad?") },
        text = {
            Text(
                "Qué hace: cubre con un velo las ventas, el cierre de caja, las tarjetas y las notas, " +
                "para que el cliente no las vea.\n\n" +
                "Usar la app: sigues pudiendo usar todo con normalidad.\n\n" +
                "Mostrar u ocultar: toca el ojo que aparece arriba al centro.\n\n" +
                "Para quitar el modo: apágalo aquí."
            )
        },
        confirmButton = {
            TextButton({
                privacy = true
                prefs.edit().putBoolean("privacy", true).apply()
                Privacidad.oculto = true
                Privacidad.velado = true
                pedirPrivacidad = false
                onClose()
            }) { Text("Activar") }
        },
        dismissButton = { TextButton({ pedirPrivacidad = false }) { Text("Volver atrás") } }
    )

    if (pedirCapturas) AlertDialog(
        onDismissRequest = { pedirCapturas = false },
        title = { Text("¿Impedir capturas de pantalla?") },
        text = {
            Text(
                "Qué hace: Android bloquea las capturas y las grabaciones de pantalla mientras usas Vendí.\n\n" +
                "Por qué: la app maneja información sensible de tu negocio: ventas, datos de clientes y " +
                "números completos de tarjetas. Una captura puede quedar en la galería o enviarse sin querer, " +
                "y esos datos pueden llegar a otras manos.\n\n" +
                "Al intentar una captura: la imagen no se guarda o sale en negro, y el teléfono avisa que la " +
                "captura no está permitida. Android bloquea la captura antes de que Vendí pueda mostrar su " +
                "propio aviso.\n\n" +
                "Para quitar el bloqueo: apaga esta opción aquí."
            )
        },
        confirmButton = {
            TextButton({
                capturas = true
                prefs.edit().putBoolean("bloquear_capturas", true).apply()
                aplicarBloqueoCapturas(context, true)
                pedirCapturas = false
            }) { Text("Activar") }
        },
        dismissButton = { TextButton({ pedirCapturas = false }) { Text("Volver atrás") } }
    )
}