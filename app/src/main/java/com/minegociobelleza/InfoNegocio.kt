@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Selector de horario con reloj: "Apertura" y "Cierre". Se guarda como "08:00 - 17:00" */
@Composable
private fun HorarioCampo(titulo: String, valor: String, onChange: (String) -> Unit) {
    val partes = valor.split("-").map { it.trim() }
    var inicio by remember(valor) { mutableStateOf(partes.getOrNull(0)?.takeIf { it.isNotBlank() }) }
    var fin by remember(valor) { mutableStateOf(partes.getOrNull(1)?.takeIf { it.isNotBlank() }) }
    var editando by remember { mutableStateOf<Int?>(null) }

    Text(titulo, fontWeight = FontWeight.SemiBold)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({ editando = 0 }, Modifier.weight(1f)) { Text("Apertura: ${inicio ?: "--:--"}") }
        OutlinedButton({ editando = 1 }, Modifier.weight(1f)) { Text("Cierre: ${fin ?: "--:--"}") }
    }
    if (valor.isNotBlank()) TextButton({ inicio = null; fin = null; onChange("") }) { Text("Quitar horario", fontSize = 12.sp) }

    editando?.let { cual ->
        val hora = if (cual == 0) inicio else fin
        val h0 = hora?.substringBefore(":")?.toIntOrNull() ?: if (cual == 0) 8 else 17
        val m0 = hora?.substringAfter(":")?.toIntOrNull() ?: 0
        val state = rememberTimePickerState(initialHour = h0, initialMinute = m0, is24Hour = true)
        AlertDialog(
            onDismissRequest = { editando = null },
            title = { Text(if (cual == 0) "Hora de apertura" else "Hora de cierre") },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton({
                    val elegida = "%02d:%02d".format(state.hour, state.minute)
                    if (cual == 0) inicio = elegida else fin = elegida
                    val i = if (cual == 0) elegida else inicio
                    val f = if (cual == 1) elegida else fin
                    if (i != null && f != null) onChange("$i - $f")
                    editando = null
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton({ editando = null }) { Text("Cancelar") } }
        )
    }
}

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
        sonidoConfirmacion(context)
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
                Modifier.fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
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

                HorarioCampo("Horario de atención (lunes a viernes)", hours) { hours = it }
                HorarioCampo("Horario de mensajería", delivery) { delivery = it }
                HorarioCampo("Horario de fin de semana", weekend) { weekend = it }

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
                Spacer(Modifier.height(120.dp))
            }
        }
    }
}
