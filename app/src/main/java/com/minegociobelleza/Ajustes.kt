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

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Ajustes y seguridad") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                if (!secure) Text("Primero pon un PIN, patrón o huella en tu teléfono.", fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton(onClose) { Text("Cerrar") } }
    )
}
