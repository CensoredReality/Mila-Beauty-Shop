package com.minegociobelleza

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * oculto: el modo privacidad está activado.
 * velado: la información está tapada en este momento (el ojo lo alterna).
 * El velo no bloquea la app: se puede seguir usando todo.
 */
object Privacidad {
    var oculto by mutableStateOf(false)
    var velado by mutableStateOf(false)
}

/** Aplica el velo de privacidad (blur) cuando el modo privacidad está activo. */
fun Modifier.privacidadBlur(): Modifier =
    this.then(if (Privacidad.oculto && Privacidad.velado) Modifier.blur(24.dp) else Modifier)

/** Ojo arriba al centro: muestra u oculta la información mientras el modo privacidad está activo */
@Composable
fun CapaPrivacidad() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE) }
    // Al abrir la app, si el modo estaba activado, la información arranca tapada
    remember {
        Privacidad.oculto = prefs.getBoolean("privacy", false)
        Privacidad.velado = Privacidad.oculto
    }

    if (Privacidad.oculto) {
        Box(Modifier.fillMaxWidth().statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
            IconButton(onClick = { Privacidad.velado = !Privacidad.velado }) {
                if (Privacidad.velado) Icon(Icons.Default.VisibilityOff, "Mostrar la información",
                    Modifier.size(36.dp), tint = MaterialTheme.colorScheme.secondary)
                else Icon(Icons.Default.Visibility, "Ocultar la información",
                    Modifier.size(36.dp), tint = MaterialTheme.colorScheme.secondary)
            }
        }
    }
}
