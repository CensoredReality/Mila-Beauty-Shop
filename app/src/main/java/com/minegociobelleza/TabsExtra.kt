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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemindersTab(reminders: List<LocalReminder>, onSave: (List<LocalReminder>) -> Unit) {
    val focusRequester = remember { FocusRequester() }
    val context = LocalContext.current
    val bottomSpace = vendiBottomSpace()
    var title by remember { mutableStateOf("") }
    var intento by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf("Cobrar") }
    var selectedCal by remember {
        mutableStateOf(Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) })
    }
    val fmt = remember { SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale("es", "CU")) }
    var whenLabel by remember { mutableStateOf(sinCortarHora(fmt.format(selectedCal.time))) }
    var quick by remember { mutableStateOf<String?>(null) }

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
                        whenLabel = sinCortarHora(fmt.format(c.time))
                        quick = null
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
            }) { Text("Borrar recordatorio") } },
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

    Column(
        modifier = Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TextButton({ help = true }) { Text("¿No suenan las alarmas?") }
        VendiCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Nuevo recordatorio", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                AmountInput(
                    value = title,
                    onValueChange = { title = it; if (it.isNotBlank()) intento = false },
                    label = "Título",
                    placeholder = "Ej: Cobrar pedido a Ana",
                    keyboardType = KeyboardType.Text,
                    isError = intento && title.isBlank(),
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
                )
                if (intento && title.isBlank()) {
                    Text(
                        "Escribe un título para el recordatorio.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(start = 10.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Categoría", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("Cobrar", "Entregar", "Comprar").forEach { cat ->
                            FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Cuándo", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = quick == "1h",
                            onClick = {
                                val c = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1); set(Calendar.SECOND, 0) }
                                selectedCal = c
                                whenLabel = sinCortarHora(fmt.format(c.time))
                                quick = "1h"
                            },
                            label = { Text("En 1 hora") }
                        )
                        FilterChip(
                            selected = quick == "manana",
                            onClick = {
                                val c = Calendar.getInstance().apply {
                                    add(Calendar.DAY_OF_YEAR, 1)
                                    set(Calendar.HOUR_OF_DAY, 9)
                                    set(Calendar.MINUTE, 0)
                                    set(Calendar.SECOND, 0)
                                }
                                selectedCal = c
                                whenLabel = sinCortarHora(fmt.format(c.time))
                                quick = "manana"
                            },
                            label = { Text("Mañana 9:00") }
                        )
                    }
                }
                OutlinedButton(
                    onClick = { pickDateAndTime() },
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Alarma: $whenLabel")
                }
                PrimaryActionButton(
                    text = "+ Agregar recordatorio",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        if (title.isBlank()) {
                            intento = true
                        } else {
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
                            if (AlarmHelper.schedule(context, id, cleanTitle, category, triggerAt)) {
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
                                intento = false
                                Toast.makeText(context, "Alarma programada para $whenLabel", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Elige una fecha y hora futuras.", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                )
            }
        }
        if (reminders.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Text("Aún no tienes recordatorios. Crea el primero arriba.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
                        LazyColumn(
                modifier = Modifier.fillMaxWidth().vendiEdgeFade(bottomFadeHeight = bottomSpace + VendiScroll.BottomFadeExtra),
                contentPadding = PaddingValues(top = VendiScroll.ContentPadding, bottom = bottomSpace),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(reminders, key = { it.id }) { item ->
                    VendiCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, fontWeight = FontWeight.SemiBold)
                                Text("${item.category} · ${sinCortarHora(item.whenText)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Checkbox(
                                checked = item.isDone,
                                modifier = Modifier.semantics {
                                    contentDescription = if (item.isDone) "Recordatorio hecho" else "Marcar recordatorio como hecho"
                                },
                                onCheckedChange = { checked ->
                                    if (checked) AlarmHelper.cancel(context, item.id)
                                    onSave(reminders.map { if (it.id == item.id) it.copy(isDone = checked) else it })
                                }
                            )
                            IconButton(onClick = { deleting = item }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Borrar recordatorio: ${item.title}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Une la hora con "a. m." o "PM" para que el formato no se parta en dos líneas */
internal fun sinCortarHora(texto: String): String =
    texto.replace(" a. m.", "\u00A0a.\u00A0m.")
        .replace(" a.\u00A0m.", "\u00A0a.\u00A0m.")
        .replace(" p. m.", "\u00A0p.\u00A0m.")
        .replace(" p.\u00A0m.", "\u00A0p.\u00A0m.")
        .replace(" AM", "\u00A0AM")
        .replace(" PM", "\u00A0PM")
