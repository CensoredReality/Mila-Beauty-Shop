package com.minegociobelleza

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
fun InfoNegocioDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE) }
    var name by remember { mutableStateOf(prefs.getString("biz_name", "") ?: "") }
    var address by remember { mutableStateOf(prefs.getString("biz_address", "") ?: "") }
    var phone by remember { mutableStateOf(prefs.getString("biz_phone", "") ?: "") }
    var hours by remember { mutableStateOf(prefs.getString("biz_hours", "") ?: "") }
    var extra by remember { mutableStateOf(prefs.getString("biz_extra", "") ?: "") }

    fun guardar() {
        prefs.edit().putString("biz_name", name.trim()).putString("biz_address", address.trim())
            .putString("biz_phone", phone.trim()).putString("biz_hours", hours.trim())
            .putString("biz_extra", extra.trim()).apply()
    }

    fun texto(): String = buildString {
        if (name.isNotBlank()) appendLine(name.trim())
        if (address.isNotBlank()) appendLine("📍 ${address.trim()}")
        if (phone.isNotBlank()) appendLine("📞 ${phone.trim()}")
        if (hours.isNotBlank()) appendLine("🕒 ${hours.trim()}")
        if (extra.isNotBlank()) { appendLine(); append(extra.trim()) }
    }.trim()

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Info del negocio", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Esta información se puede enviar por WhatsApp a tus clientes.", fontSize = 12.sp)
                OutlinedTextField(name, { name = it }, label = { Text("Nombre del negocio") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(address, { address = it }, label = { Text("Dirección") },
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(phone, { phone = it }, label = { Text("Teléfono") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(hours, { hours = it }, label = { Text("Horario de atención") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(extra, { extra = it }, label = { Text("Otra información (formas de pago, entregas…)") },
                    minLines = 4, modifier = Modifier.fillMaxWidth())
                Button({ guardar(); onClose() }, Modifier.fillMaxWidth()) { Text("Guardar") }
                OutlinedButton({
                    guardar()
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto())
                    runCatching { context.startActivity(Intent.createChooser(send, "Enviar info del negocio")) }
                }, Modifier.fillMaxWidth()) { Text("Enviar por WhatsApp") }
                TextButton(onClose, Modifier.fillMaxWidth()) { Text("Cerrar sin guardar") }
            }
        }
    }
}
