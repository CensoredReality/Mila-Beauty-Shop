package com.minegociobelleza

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun RemindersTab(reminders: List<LocalReminder>, onSave: (List<LocalReminder>) -> Unit) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Cobrar") }
    var selectedCal by remember {
        mutableStateOf(Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) })
    }
    val fmt = remember { SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale("es", "CU")) }
    var whenLabel by remember { mutableStateOf(fmt.format(selectedCal.time)) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(context, "Activa las notificaciones para escuchar la alarma", Toast.LENGTH_LONG).show()
        }
    }

    fun pickDateAndTime() {
        val c = selectedCal.clone() as Calendar
        DatePickerDialog(
            context,
            { _, year, month, day ->
                c.set(Calendar.YEAR, year)
                c.set(Calendar.MONTH, month)
                c.set(Calendar.DAY_OF_MONTH, day)
                TimePickerDialog(
                    context,
                    { _, hour, minute ->
                        c.set(Calendar.HOUR_OF_DAY, hour)
                        c.set(Calendar.MINUTE, minute)
                        c.set(Calendar.SECOND, 0)
                        selectedCal = c
                        whenLabel = fmt.format(c.time)
                    },
                    c.get(Calendar.HOUR_OF_DAY),
                    c.get(Calendar.MINUTE),
                    false
                ).show()
            },
            c.get(Calendar.YEAR),
            c.get(Calendar.MONTH),
            c.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    var deleting by remember { mutableStateOf<LocalReminder?>(null) }
    var help by remember { mutableStateOf(false) }
    deleting?.let { item ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("¿Borrar este recordatorio?") },
            text = { Text(item.title) },
            confirmButton = { TextButton({
                AlarmHelper.cancel(context, item.id)
                onSave(reminders.filterNot { it.id == item.id }); deleting = null
            }) { Text("Borrar") } },
            dismissButton = { TextButton({ deleting = null }) { Text("Cancelar") } }
        )
    }
    if (help) AlertDialog(
        onDismissRequest = { help = false },
        title = { Text("Si las alarmas no suenan") },
        text = { Text("Algunos móviles (como Xiaomi y Redmi) las bloquean para ahorrar batería.\n\nEn los ajustes de la app: activa las notificaciones y el inicio automático, y en Batería elige \"Sin restricciones\".") },
        confirmButton = { TextButton({
            help = false
            runCatching {
                context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.fromParts("package", context.packageName, null)))
            }
        }) { Text("Abrir ajustes") } },
        dismissButton = { TextButton({ help = false }) { Text("Cerrar") } }
    )

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TextButton({ help = true }) { Text("¿No suenan las alarmas?") }
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Nuevo recordatorio con alarma", fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = { Text("Ej: Cobrar pedido a un cliente") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Cobrar", "Entregar", "Comprar").forEach { cat ->
                        FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip(
                        onClick = {
                            val c = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1); set(Calendar.SECOND, 0) }
                            selectedCal = c
                            whenLabel = fmt.format(c.time)
                        },
                        label = { Text("En 1 hora") }
                    )
                    AssistChip(
                        onClick = {
                            val c = Calendar.getInstance().apply {
                                add(Calendar.DAY_OF_YEAR, 1)
                                set(Calendar.HOUR_OF_DAY, 9)
                                set(Calendar.MINUTE, 0)
                                set(Calendar.SECOND, 0)
                            }
                            selectedCal = c
                            whenLabel = fmt.format(c.time)
                        },
                        label = { Text("Mañana 9:00") }
                    )
                }
                OutlinedButton(onClick = { pickDateAndTime() }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Alarma: $whenLabel")
                }
                Button(
                    onClick = {
                        if (title.isNotBlank()) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val hasPerm = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) == PackageManager.PERMISSION_GRANTED
                                if (!hasPerm) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }
                            val id = System.currentTimeMillis()
                            val cleanTitle = title.trim()
                            val triggerAt = selectedCal.timeInMillis
                            AlarmHelper.schedule(context, id, cleanTitle, category, triggerAt)
                            onSave(
                                listOf(
                                    LocalReminder(
                                        id = id,
                                        title = cleanTitle,
                                        category = category,
                                        whenText = whenLabel,
                                        isDone = false,
                                        triggerAtMillis = triggerAt
                                    )
                                ) + reminders
                            )
                            title = ""
                            Toast.makeText(context, "Alarma programada para $whenLabel", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("+ Agregar recordatorio") }
            }
        }
        if (reminders.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Text("Aún no tienes recordatorios. Crea el primero arriba.", color = MaterialTheme.colorScheme.secondary)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(reminders, key = { it.id }) { item ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, fontWeight = FontWeight.SemiBold)
                                Text("${item.category} · ${item.whenText}", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
                            }
                            Checkbox(
                                checked = item.isDone,
                                onCheckedChange = { checked ->
                                    if (checked) AlarmHelper.cancel(context, item.id)
                                    onSave(reminders.map { if (it.id == item.id) it.copy(isDone = checked) else it })
                                }
                            )
                            IconButton(onClick = { deleting = item }) {
                                Icon(Icons.Default.Delete, contentDescription = "Borrar", tint = MaterialTheme.colorScheme.secondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MessagesTab(rate: BigDecimal, roundingStep: Int) {
    val context = LocalContext.current
    var clientName by remember { mutableStateOf("") }
    var product by remember { mutableStateOf("") }
    var priceUsd by remember { mutableStateOf("10") }
    val pUsd = MoneyHelper.parse(priceUsd) ?: BigDecimal.ZERO
    val pCup = MoneyHelper.usdToCup(pUsd, rate, roundingStep)

    fun formatMsg(template: String): String = template
        .replace("{nombre}", clientName.ifBlank { "amiga" })
        .replace("{producto}", product.ifBlank { "producto" })
        .replace("{precio_usd}", pUsd.setScale(2, RoundingMode.HALF_UP).toPlainString())
        .replace("{precio_cup}", pCup.toPlainString())
        .replace("{tasa}", rate.stripTrailingZeros().toPlainString())

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Rellena una vez (opcional)", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = clientName, onValueChange = { clientName = it }, label = { Text("Clienta") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = priceUsd, onValueChange = { priceUsd = it }, label = { Text("USD") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(0.6f))
                }
                OutlinedTextField(value = product, onValueChange = { product = it }, label = { Text("Producto") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(defaultTemplates) { tpl ->
                val text = formatMsg(tpl.body)
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${tpl.category} · ${tpl.title}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(text, fontSize = 14.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cb.setPrimaryClip(ClipData.newPlainText("mensaje", text))
                                Toast.makeText(context, "Copiado ✓", Toast.LENGTH_SHORT).show()
                            }, modifier = Modifier.weight(1f)) { Text("Copiar") }
                            OutlinedButton(onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/?text=" + Uri.encode(text))))
                            }, modifier = Modifier.weight(1f)) { Text("WhatsApp") }
                        }
                    }
                }
            }
        }
    }
}
