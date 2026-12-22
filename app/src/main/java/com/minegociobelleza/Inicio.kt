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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar
import java.util.Date

@Composable
fun Cabecera(now: Date, today: BigDecimal, pending: BigDecimal, rate: BigDecimal, step: Int) {
    val c = LocalContext.current
    val prefs = remember { c.getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE) }
    var name by remember { mutableStateOf(prefs.getString("biz_name", "") ?: "") }
    var draft by remember { mutableStateOf<String?>(null) }
    val hour = Calendar.getInstance().apply { time = now }.get(Calendar.HOUR_OF_DAY)
    val hello = if (hour in 5..11) "Buenos días" else if (hour in 12..18) "Buenas tardes" else "Buenas noches"
    fun usd(v: BigDecimal) = "${v.setScale(2, RoundingMode.HALF_UP)} USD"

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(hello, fontSize = 13.sp, color = MaterialTheme.colorScheme.secondary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name.ifBlank { "Tu negocio" }, Modifier.weight(1f), fontSize = 24.sp, fontWeight = FontWeight.Bold)
            IconButton({ draft = name }) { Icon(Icons.Default.Edit, "Cambiar nombre del negocio") }
        }
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF146B5C), contentColor = Color.White)) {
            Column(Modifier.padding(20.dp)) {
                Text("Vendido hoy", fontSize = 13.sp)
                Text(usd(today), fontSize = 36.sp, fontWeight = FontWeight.Bold)
                Text("${MoneyHelper.usdToCup(today, rate, step)} CUP", fontSize = 14.sp)
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Color(0xFF6FB5A6))
                Text("Por cobrar: ${usd(pending)}", fontWeight = FontWeight.SemiBold)
            }
        }
    }

    draft?.let { d ->
        AlertDialog(
            onDismissRequest = { draft = null },
            title = { Text("Nombre del negocio") },
            text = { OutlinedTextField(d, { draft = it }, singleLine = true) },
            confirmButton = { TextButton({ name = d.trim(); prefs.edit().putString("biz_name", name).apply(); draft = null }) { Text("Guardar") } },
            dismissButton = { TextButton({ draft = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun Acceso(icon: ImageVector, text: String, modifier: Modifier, onClick: () -> Unit) {
    FilledTonalButton(onClick, modifier.height(76.dp), shape = RoundedCornerShape(18.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null)
            Text(text, fontSize = 13.sp)
        }
    }
}

@Composable
fun Accesos(pendingCount: Int, onNavigate: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Acceso(Icons.Default.AddShoppingCart, "Nueva venta", Modifier.weight(1f)) { onNavigate(2) }
            Acceso(Icons.Default.Calculate, "Cálculo", Modifier.weight(1f)) { onNavigate(1) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Acceso(Icons.Default.CreditCard, "Mis tarjetas", Modifier.weight(1f)) { onNavigate(4) }
            Acceso(Icons.Default.Notifications, "Alarmas ($pendingCount)", Modifier.weight(1f)) { onNavigate(3) }
            // Mensajes se sustituyó por Tarjetas
        }
    }
}
