package com.minegociobelleza

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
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
    fun leer(k: String) = prefs.getString(k, "") ?: ""
    var name by remember { mutableStateOf(leer("biz_name")) }
    var address by remember { mutableStateOf(leer("biz_address")) }
    var phone by remember { mutableStateOf(leer("biz_phone")) }
    var hours by remember { mutableStateOf(leer("biz_hours")) }
    var delivery by remember { mutableStateOf(leer("biz_delivery_hours")) }
    var weekend by remember { mutableStateOf(leer("biz_weekend_hours")) }
    var location by remember { mutableStateOf(leer("biz_location")) }
    var extra by remember { mutableStateOf(leer("biz_extra")) }
    var logo by remember { mutableStateOf(leer("biz_logo")) }
    var mapa by remember { mutableStateOf(leer("biz_map")) }

    val pickLogo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { imagenABase64(context, it, 400) }?.let { logo = it }
    }
    val pickMapa = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { imagenABase64(context, it, 900) }?.let { mapa = it }
    }

    fun guardar() {
        prefs.edit()
            .putString("biz_name", name.trim()).putString("biz_address", address.trim())
            .putString("biz_phone", phone.trim()).putString("biz_hours", hours.trim())
            .putString("biz_delivery_hours", delivery.trim()).putString("biz_weekend_hours", weekend.trim())
            .putString("biz_location", location.trim()).putString("biz_extra", extra.trim())
            .putString("biz_logo", logo).putString("biz_map", mapa)
            .apply()
    }

    fun texto(): String = buildString {
        if (name.isNotBlank()) appendLine(name.trim().uppercase())
        if (address.isNotBlank()) appendLine("📍 ${address.trim()}")
        if (phone.isNotBlank()) appendLine("📞 ${phone.trim()}")
        if (hours.isNotBlank()) appendLine("🕒 Atención: ${hours.trim()}")
        if (delivery.isNotBlank()) appendLine("🚚 Mensajería a domicilio: ${delivery.trim()}")
        if (weekend.isNotBlank()) appendLine("📅 Fin de semana: ${weekend.trim()}")
        if (location.isNotBlank()) appendLine("🗺️ ${location.trim()}")
        if (extra.isNotBlank()) { appendLine(); append(extra.trim()) }
    }.trim()

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Info del negocio", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Esta información aparece en los tickets y se puede enviar por WhatsApp.", fontSize = 12.sp)

                Text("Logo", fontWeight = FontWeight.SemiBold)
                if (logo.isNotBlank()) base64ABitmap(logo)?.let {
                    Image(it.asImageBitmap(), "Logo del negocio", Modifier.height(80.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ pickLogo.launch("image/*") }) { Text(if (logo.isBlank()) "Elegir logo" else "Cambiar logo") }
                    if (logo.isNotBlank()) TextButton({ logo = "" }) { Text("Quitar") }
                }

                OutlinedTextField(name, { name = it }, label = { Text("Nombre del negocio") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(address, { address = it }, label = { Text("Dirección") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(phone, { phone = it }, label = { Text("Teléfono") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(hours, { hours = it }, label = { Text("Horario de atención (lunes a viernes)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(delivery, { delivery = it }, label = { Text("Horario de mensajería (llevamos la mercancía)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(weekend, { weekend = it }, label = { Text("Horario de fin de semana") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(location, { location = it }, label = { Text("Enlace de ubicación (Google Maps)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())

                Text("Imagen de la ubicación (captura del mapa)", fontWeight = FontWeight.SemiBold)
                if (mapa.isNotBlank()) base64ABitmap(mapa)?.let {
                    Image(it.asImageBitmap(), "Mapa", Modifier.fillMaxWidth().height(140.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ pickMapa.launch("image/*") }) { Text(if (mapa.isBlank()) "Elegir imagen" else "Cambiar imagen") }
                    if (mapa.isNotBlank()) TextButton({ mapa = "" }) { Text("Quitar") }
                }

                OutlinedTextField(extra, { extra = it }, label = { Text("Otra información (formas de pago, entregas…)") },
                    minLines = 3, modifier = Modifier.fillMaxWidth())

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
