package com.minegociobelleza

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import java.util.Date

@Composable
fun Cabecera(now: Date, today: List<LocalSale>) {
    val c = LocalContext.current
    val prefs = remember { c.getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE) }
    var name by remember { mutableStateOf(prefs.getString("biz_name", "") ?: "") }
    var draft by remember { mutableStateOf<String?>(null) }
    val hour = Calendar.getInstance().apply { time = now }.get(Calendar.HOUR_OF_DAY)
    val hello = if (hour in 5..11) "Buenos días" else if (hour in 12..18) "Buenas tardes" else "Buenas noches"

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(hello, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name.ifBlank { "Tu negocio" }, Modifier.weight(1f), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            IconButton({ draft = name }) {
                Icon(Icons.Default.Edit, "Cambiar nombre del negocio", tint = MaterialTheme.colorScheme.secondary)
            }
        }
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Cobrado hoy", fontSize = 13.sp)
                AmountText(cobrado(today), fontSize = 20, color = MaterialTheme.colorScheme.onPrimary, maxLines = 1)
                Text(equivalente(today), fontSize = 14.sp)
            }
        }
    }

    draft?.let { d ->
        AlertDialog(
            onDismissRequest = { draft = null },
            title = { Text("Nombre del negocio") },
            text = { AmountInput(d, { draft = it }, label = "Nombre", keyboardType = androidx.compose.ui.text.input.KeyboardType.Text) },
            confirmButton = {
                TextButton({
                    name = d.trim()
                    prefs.edit().putString("biz_name", name).apply()
                    draft = null
                }) { Text("Guardar") }
            },
            dismissButton = { TextButton({ draft = null }) { Text("Cancelar") } }
        )
    }
}

/** Acción principal de Inicio. Las demás secciones ya están en la barra inferior. */
@Composable
fun Accesos(onNavigate: (Int) -> Unit) {
    PrimaryActionButton(
        text = "+ Nueva venta",
        onClick = { onNavigate(5) },
        modifier = Modifier.fillMaxWidth()
    )
}
