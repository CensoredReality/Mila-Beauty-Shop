package com.minegociobelleza

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.util.Calendar
import java.util.Date

@Composable
fun PantallaBienvenida(
    onFinish: (businessName: String, initialRate: String) -> Unit
) {
    var businessName by remember { mutableStateOf("") }
    var rateInput by remember { mutableStateOf("") }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_logo),
                contentDescription = "Logo Vendí",
                modifier = Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(22.dp))
            )

            Spacer(Modifier.height(16.dp))

            Text(
                text = "Bienvenido a Vendí",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = "Tu negocio en orden, sin internet y en un solo lugar.",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.secondary,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(28.dp))

            OutlinedTextField(
                value = businessName,
                onValueChange = { businessName = it },
                label = { Text("Nombre de tu negocio (opcional)") },
                placeholder = { Text("Ej: Mi Tienda, Café Central...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = rateInput,
                onValueChange = { rateInput = it },
                label = { Text("Tasa USD → CUP (opcional)") },
                placeholder = { Text("Puedes ponerla ahora o más tarde") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = "No es obligatorio definir la tasa ahora; podrás editarla cuando quieras en Inicio.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.secondary,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(24.dp))

            Button(
                onClick = {
                    val cleanName = businessName.trim().ifBlank { "Vendí" }
                    val parsed = MoneyHelper.parse(rateInput)
                    val cleanRate = if (parsed != null && parsed > BigDecimal.ZERO) {
                        rateInput.trim().replace(",", ".")
                    } else {
                        "400"
                    }
                    onFinish(cleanName, cleanRate)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Empezar", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }

            Spacer(Modifier.height(6.dp))

            TextButton(
                onClick = {
                    val cleanName = businessName.trim().ifBlank { "Vendí" }
                    onFinish(cleanName, "400")
                }
            ) {
                Text(
                    "Omitir tasa por ahora",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

@Composable
fun Cabecera(now: Date, today: List<LocalSale>) {
    val c = LocalContext.current
    val prefs = remember { c.getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE) }
    var name by remember { mutableStateOf(prefs.getString("biz_name", "") ?: "") }
    var draft by remember { mutableStateOf<String?>(null) }
    val hour = Calendar.getInstance().apply { time = now }.get(Calendar.HOUR_OF_DAY)
    val hello = if (hour in 5..11) "Buenos días" else if (hour in 12..18) "Buenas tardes" else "Buenas noches"

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(hello, fontSize = 13.sp, color = MaterialTheme.colorScheme.secondary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name.ifBlank { "Tu negocio" }, Modifier.weight(1f), fontSize = 24.sp, fontWeight = FontWeight.Bold)
            IconButton({ draft = name }) { Icon(Icons.Default.Edit, "Cambiar nombre del negocio") }
        }
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF146B5C), contentColor = Color.White)
        ) {
            Column(Modifier.padding(20.dp)) {
                Text("Cobrado hoy", fontSize = 13.sp)
                Text(cobrado(today), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(equivalente(today), fontSize = 14.sp)
            }
        }
    }

    draft?.let { d ->
        AlertDialog(
            onDismissRequest = { draft = null },
            title = { Text("Nombre del negocio") },
            text = {
                Column {
                    OutlinedTextField(d, { draft = it }, singleLine = true)
                    val secure = (c.getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager).isDeviceSecure
                    var lock by remember { mutableStateOf(prefs.getBoolean("lock", false)) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Pedir el bloqueo del teléfono al abrir", Modifier.weight(1f))
                        Switch(lock && secure, { lock = it; prefs.edit().putBoolean("lock", it).apply() }, enabled = secure)
                    }
                    if (!secure) Text("Primero pon un PIN, patrón o huella en tu teléfono.", fontSize = 12.sp)
                }
            },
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
            Acceso(Icons.Default.AddShoppingCart, "Nueva venta", Modifier.weight(1f)) { onNavigate(5) }
            Acceso(Icons.Default.Calculate, "Cálculo", Modifier.weight(1f)) { onNavigate(1) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Acceso(Icons.Default.CreditCard, "Mis tarjetas", Modifier.weight(1f)) { onNavigate(4) }
            Acceso(Icons.Default.Notifications, "Alarmas ($pendingCount)", Modifier.weight(1f)) { onNavigate(3) }
        }
    }
}
