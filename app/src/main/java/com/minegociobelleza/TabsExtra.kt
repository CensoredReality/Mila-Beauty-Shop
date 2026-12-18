package com.minegociobelleza

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.math.RoundingMode

@Composable
fun RemindersTab(reminders: List<LocalReminder>, onSave: (List<LocalReminder>) -> Unit) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Cobrar") }
    var whenLabel by remember { mutableStateOf("Hoy") }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Nuevo recordatorio rápido", fontWeight = FontWeight.Bold)
                OutlinedTextField(value = title, onValueChange = { title = it }, placeholder = { Text("Ej: Cobrar labial a Laura") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Cobrar", "Entregar", "Comprar").forEach { cat ->
                        FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("En 1 hora", "Mañana 9:00").forEach { w ->
                        AssistChip(onClick = { whenLabel = w }, label = { Text(w) })
                    }
                }
                Button(
                    onClick = {
                        if (title.isNotBlank()) {
                            onSave(listOf(LocalReminder(System.currentTimeMillis(), title.trim(), category, whenLabel)) + reminders)
                            title = ""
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
                    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, fontWeight = FontWeight.SemiBold)
                                Text("${item.category} · ${item.whenText}", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
                            }
                            Checkbox(checked = item.isDone, onCheckedChange = { checked -> onSave(reminders.map { if (it.id == item.id) it.copy(isDone = checked) else it }) })
                            IconButton(onClick = { onSave(reminders.filterNot { it.id == item.id }) }) {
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
        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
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
                Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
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
