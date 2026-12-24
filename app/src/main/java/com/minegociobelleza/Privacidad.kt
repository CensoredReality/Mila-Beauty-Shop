package com.minegociobelleza

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Estado del modo privacidad: si es true, la pantalla queda cubierta */
object Privacidad {
    var oculto by mutableStateOf(false)
}

/** Cubre la app mientras el modo privacidad está activo. Arriba al centro hay un ojo para salir. */
@Composable
fun CapaPrivacidad() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE) }
    // Al abrir la app, el modo vuelve a estar activo si se dejó activado
    remember { Privacidad.oculto = prefs.getBoolean("privacy", false) }
    var preguntarSalida by remember { mutableStateOf(false) }

    if (Privacidad.oculto) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 32.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                IconButton(onClick = { preguntarSalida = true }) {
                    Icon(Icons.Default.Visibility, "Salir del modo privacidad", Modifier.size(40.dp),
                        tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.weight(1f))
                Icon(Icons.Default.Lock, null, Modifier.size(56.dp))
                Spacer(Modifier.height(16.dp))
                Text("Modo privacidad activo", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("La información está oculta. Toca el ojo de arriba para salir.",
                    fontSize = 14.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.weight(1f))
            }
        }
    }

    if (preguntarSalida) AlertDialog(
        onDismissRequest = { preguntarSalida = false },
        title = { Text("Modo privacidad") },
        text = { Text("¿Desea salir del modo privacidad?") },
        confirmButton = {
            TextButton({
                preguntarSalida = false
                prefs.edit().putBoolean("privacy", false).apply()
                Privacidad.oculto = false
            }) { Text("SÍ") }
        },
        dismissButton = { TextButton({ preguntarSalida = false }) { Text("NO") } }
    )
}
