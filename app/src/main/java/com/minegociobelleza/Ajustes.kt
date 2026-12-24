package com.minegociobelleza

import android.app.KeyguardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AjustesDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE) }
    val secure = (context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceSecure
    var lock by remember { mutableStateOf(prefs.getBoolean("lock", false)) }
    var privacy by remember { mutableStateOf(prefs.getBoolean("privacy", false)) }
    var pedirPrivacidad by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Seguridad y privacidad") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Pedir el bloqueo del teléfono al abrir")
                        Text("Usa tu PIN, patrón o huella.", fontSize = 12.sp)
                    }
                    Switch(
                        checked = lock && secure,
                        onCheckedChange = { lock = it; prefs.edit().putBoolean("lock", it).apply() },
                        enabled = secure
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Modo privacidad")
                        Text("Cubre con un velo las ventas, el cierre, las tarjetas y las notas.", fontSize = 12.sp)
                    }
                    Switch(
                        checked = privacy && secure,
                        onCheckedChange = { on ->
                            if (on) pedirPrivacidad = true
                            else {
                                privacy = false
                                prefs.edit().putBoolean("privacy", false).apply()
                                Privacidad.oculto = false
                                Privacidad.velado = false
                            }
                        },
                        enabled = secure
                    )
                }
                if (!secure) Text("Para estas opciones, primero pon un PIN, patrón o huella en tu teléfono.", fontSize = 12.sp)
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
}
