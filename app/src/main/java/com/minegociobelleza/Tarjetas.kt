@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.minegociobelleza

import android.content.*
import android.os.Build
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Tarjeta(
    val id: Long,
    val name: String,
    val bank: String,
    val currency: String,
    val number: String,
    val phone: String,
    val fav: Boolean,
    val qr: String,
    val themeId: String = "vendi_emerald_neutral",
    val userOverrodeStyle: Boolean = false,
    val issuer: String? = null,
    val qualifier: String? = null,
    val confidence: Float = 0f
)

private fun parsearTarjetas(texto: String): List<Tarjeta> = runCatching {
    val a = JSONArray(texto)
    (0 until a.length()).map { val o = a.getJSONObject(it)
        Tarjeta(
            id = o.getLong("id"),
            name = o.optString("name"),
            bank = o.optString("bank"),
            currency = o.optString("currency", "CUP"),
            number = o.optString("number"),
            phone = o.optString("phone"),
            fav = o.optBoolean("fav"),
            qr = o.optString("qr"),
            themeId = o.optString("themeId", "vendi_emerald_neutral"),
            userOverrodeStyle = o.optBoolean("userOverrodeStyle", false),
            issuer = o.optString("issuer").ifBlank { null },
            qualifier = o.optString("qualifier").ifBlank { null },
            confidence = o.optDouble("confidence", 0.0).toFloat()
        )
    }
}.getOrDefault(emptyList())

/**
 * Lee las tarjetas guardadas. El número y el QR van cifrados con la clave del teléfono.
 * Si vienen de una versión anterior en texto plano, se cifran en ese momento.
 */
private fun blobIlegible(p: SharedPreferences): Boolean {
    val guardado = p.getString("cards_json", null) ?: return false
    return guardado.trimStart().startsWith("{") && descifrarEnDispositivo(guardado) == null
}

/** True si el blob de tarjetas existe pero no se puede descifrar */
fun tarjetasConErrorDescifrado(prefs: SharedPreferences): Boolean = blobIlegible(prefs)

private fun load(p: SharedPreferences): List<Tarjeta> {
    val guardado = p.getString("cards_json", null) ?: return emptyList()
    val lista = if (guardado.trimStart().startsWith("{")) {
        val claro = descifrarEnDispositivo(guardado) ?: return emptyList()
        parsearTarjetas(claro)
    } else {
        val l = parsearTarjetas(guardado)
        if (l.isNotEmpty()) store(p, l)
        l
    }
    // Migración segura: tarjetas antiguas con id=-1 reciben un id único
    val migrada = lista.map { t ->
        if (t.id <= 0L) t.copy(id = nuevoIdUnico()) else t
    }
    if (migrada != lista) store(p, migrada)
    return migrada
}

private fun store(p: SharedPreferences, list: List<Tarjeta>): Boolean {
    if (blobIlegible(p)) return false
    val a = JSONArray()
    list.forEach { t ->
        a.put(JSONObject()
            .put("id", t.id).put("name", t.name).put("bank", t.bank)
            .put("currency", t.currency).put("number", t.number)
            .put("phone", t.phone).put("fav", t.fav).put("qr", t.qr)
            .put("themeId", t.themeId).put("userOverrodeStyle", t.userOverrodeStyle)
            .put("issuer", t.issuer ?: "").put("qualifier", t.qualifier ?: "")
            .put("confidence", t.confidence.toDouble()))
    }
    val cifrado = cifrarEnDispositivo(a.toString()) ?: return false
    p.edit().putString("cards_json", cifrado).apply()
    return true
}

/** Tarjetas guardadas, para otras pantallas como el QR del cobro */
fun tarjetasGuardadas(prefs: SharedPreferences): List<Tarjeta> = load(prefs)

/** Lee el JSON claro de las tarjetas guardadas (descifra con la clave del teléfono) */
internal fun jsonClaroTarjetas(prefs: SharedPreferences): String? {
    val guardado = prefs.getString("cards_json", null) ?: return null
    return if (guardado.trimStart().startsWith("{")) descifrarEnDispositivo(guardado) else guardado
}

/** Exporta las tarjetas a un texto cifrado con la contraseña elegida por el usuario */
internal fun exportarTarjetasCifradas(prefs: SharedPreferences, password: String): String? {
    if (password.length < 6) return null
    val claro = jsonClaroTarjetas(prefs) ?: return null
    if (claro.isBlank()) return null
    return cifrarTexto(claro, password)
}

/** Importa tarjetas desde un texto cifrado con contraseña; valida y re-cifra con la clave del teléfono */
internal fun importarTarjetasCifradas(prefs: SharedPreferences, cifrado: String, password: String): Boolean {
    val claro = runCatching { descifrarTexto(org.json.JSONObject(cifrado), password) }.getOrNull() ?: return false
    if (!claro.trimStart().startsWith("[")) return false
    val lista = parsearTarjetas(claro)
    // Validar que el JSON sea un arreglo válido (aunque esté vacío)
    runCatching { org.json.JSONArray(claro) }.getOrElse { return false }
    return store(prefs, lista)
}

private fun readQr(c: Context, uri: Uri): String? = runCatching {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    c.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, o) }
    var s = 1
    while (maxOf(o.outWidth, o.outHeight) / s > 1600) s *= 2
    val bmp = c.contentResolver.openInputStream(uri)!!.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) }!!
    val out = ByteArrayOutputStream()
    bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out)
    Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}.getOrNull()

private object CardDigits : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text.filter { it.isDigit() }.take(16)
        val out = raw.chunked(4).joinToString("-")
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val o = offset.coerceIn(0, raw.length)
                return o + (if (o > 0) (o - 1) / 4 else 0)
            }
            override fun transformedToOriginal(offset: Int): Int {
                val t = offset.coerceIn(0, out.length)
                return out.substring(0, t).count { it.isDigit() }
            }
        }
        return TransformedText(AnnotatedString(out), mapping)
    }
}

fun formatCardNumber(raw: String): String =
    raw.filter { it.isDigit() }.take(16).chunked(4).joinToString("-")

private fun info(t: Tarjeta) = listOf(t.name, "${t.bank} ${t.currency}".trim(), "Tarjeta: ${formatCardNumber(t.number)}",
    if (t.phone.isBlank()) "" else "Teléfono a confirmar: ${t.phone}").filter { it.isNotBlank() }.joinToString("\n")

private fun share(c: Context, t: Tarjeta) = runCatching {
    val send = Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, info(t)).setType("text/plain")
    if (t.qr.isNotEmpty()) {
        val f = File(File(c.cacheDir, "qr").apply { mkdirs() }, "qr-${t.id}.jpg")
        f.writeBytes(Base64.decode(t.qr, Base64.NO_WRAP))
        val u = FileProvider.getUriForFile(c, "com.minegociobelleza.files", f)
        send.setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri("QR", u)
    }
    c.startActivity(Intent.createChooser(send, "Enviar datos"))
}.onFailure { Toast.makeText(c, "No se pudo compartir", Toast.LENGTH_SHORT).show() }

@Composable
fun TarjetasTab() {
    val c = LocalContext.current
    val bottomSpace = vendiBottomSpace()
    val prefs = remember { Demo.prefs(c) }
    val catalog = remember { loadCatalog(c) }
    var cards by remember { mutableStateOf(load(prefs)) }
    // Solo se guarda el identificador (el QR en base64 rompería el Bundle si se guardara el objeto completo)
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var exportPassword by remember { mutableStateOf("") }
    var showExport by remember { mutableStateOf(false) }
    var importPassword by remember { mutableStateOf("") }
    var showImport by remember { mutableStateOf(false) }
    var pendingImportText by remember { mutableStateOf<String?>(null) }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) runCatching {
            c.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() }
        }.getOrNull()?.let { pendingImportText = it; showImport = true }
            ?: Toast.makeText(c, "No se pudo leer el archivo", Toast.LENGTH_SHORT).show()
    }
    var editId by rememberSaveable { mutableStateOf<Long?>(null) }
    val open = openId?.let { id -> cards.firstOrNull { it.id == id } }
    val edit = editId?.let { id ->
        if (id == -1L) Tarjeta(nuevoIdUnico(), "", "", "CUP", "", "", false, "") else cards.firstOrNull { it.id == id }
    }
    fun save(l: List<Tarjeta>) {
        if (store(prefs, l)) cards = l
        else Toast.makeText(c, "No se pudo guardar la tarjeta", Toast.LENGTH_SHORT).show()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().vendiEdgeFade(bottomFadeHeight = bottomSpace + VendiScroll.BottomFadeExtra),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = VendiScroll.ContentPadding,
            bottom = bottomSpace
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            VendiPrimaryButton(
                text = "Agregar tarjeta",
                icon = Icons.Default.Add,
                onClick = { editId = -1L },
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Las tarjetas se cifran con este teléfono y no viajan en la copia general. " +
                        "Para usarlas en otro teléfono, expórtalas con contraseña y luego impórtalas allí.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { showExport = true },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                    ) { Text("Exportar tarjetas") }
                    OutlinedButton(
                        onClick = { importPicker.launch("*/*") },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                    ) { Text("Importar tarjetas") }
                }
            }
        }
        if (cards.isEmpty()) {
            item {
                VendiEmptyState(
                    titulo = "Aún no tienes tarjetas guardadas.",
                    detalle = "Toca «Agregar tarjeta» para guardar una tarjeta con su número y su QR.",
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        items(cards.sortedByDescending { it.fav }, key = { it.id }) { t ->
            BankCardItem(
                t = t,
                catalog = catalog,
                onClick = { openId = t.id },
                onFav = { save(cards.map { if (it.id == t.id) it.copy(fav = !it.fav) else it }) },
                modifier = Modifier.animateItem(
                    fadeInSpec = tween(VendiMotion.FAST_MS, easing = VendiMotion.easing),
                    fadeOutSpec = tween(VendiMotion.EXIT_MS, easing = VendiMotion.easing),
                    placementSpec = tween(VendiMotion.ENTER_MS, easing = VendiMotion.easing)
                )
            )
        }
    }

    open?.let { t ->
        Dialog({ openId = null }, DialogProperties(
            usePlatformDefaultWidth = false,
            securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn
        )) {
            val window = (LocalView.current.parent as? DialogWindowProvider)?.window
            SideEffect { window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = 1f } } }
            Column(Modifier.fillMaxSize()
                .privacidadBlur()
                // Fondo blanco intencional: máxima legibilidad del QR y del texto, independiente del tema.
                .background(Color.White).verticalScroll(rememberScrollState()).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val bmp = remember(t.qr) { runCatching { Base64.decode(t.qr, Base64.NO_WRAP).let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.asImageBitmap() }.getOrNull() }
                if (bmp != null) Image(bmp, "Código QR de ${t.name.ifBlank { t.bank }}", Modifier.fillMaxWidth().heightIn(max = 420.dp))
                else Text("Sin código QR", color = Color.Black)
                Text(info(t), color = Color.Black, fontSize = 18.sp)
                VendiPrimaryButton(
                    text = "Copiar número",
                    onClick = {
                        val clip = ClipData.newPlainText("Tarjeta", t.number.filter { it.isDigit() })
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            clip.description.extras = android.os.PersistableBundle().apply {
                                putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
                            }
                        }
                        (c.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                            .setPrimaryClip(clip)
                        Toast.makeText(c, "Número copiado ✓", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                VendiSecondaryButton(
                    text = "Compartir datos",
                    onClick = { share(c, t) },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VendiSecondaryButton(
                        text = "Editar",
                        onClick = { editId = t.id; openId = null },
                        modifier = Modifier.weight(1f)
                    )
                    VendiSecondaryButton(
                        text = "Cerrar",
                        onClick = { openId = null },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    edit?.let { start ->
        var t by remember(start.id) { mutableStateOf(start.copy(number = start.number.filter { it.isDigit() }.take(16))) }
        var borrarDialog by remember(start.id) { mutableStateOf(false) }
        var intento by remember(start.id) { mutableStateOf(false) }
        val exists = cards.any { it.id == start.id }
        val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
            if (u != null) readQr(c, u)?.let { t = t.copy(qr = it) }
                ?: Toast.makeText(c, "No se pudo leer la imagen", Toast.LENGTH_SHORT).show()
        }

        // Auto-clasificacion (si no hay override manual)
        LaunchedEffect(t.number, t.name) {
            if (!t.userOverrodeStyle) {
                val cls = classifyCard(catalog, t.number, t.name)
                t = t.copy(
                    currency = cls.currency ?: t.currency,
                    qualifier = cls.qualifier ?: t.qualifier,
                    themeId = cls.themeId,
                    issuer = cls.issuer ?: t.issuer,
                    bank = if (t.bank.isBlank()) (cls.issuerName ?: t.bank) else t.bank,
                    confidence = cls.confidence
                )
            }
        }

        VendiSheet(
            title = if (exists) "Editar tarjeta" else "Nueva tarjeta",
            onDismiss = { editId = null },
            primaryAction = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { editId = null }, modifier = Modifier.weight(1f)) { Text("Cancelar") }
                    PrimaryActionButton(
                        text = "Guardar",
                        modifier = Modifier.weight(1.5f),
                        onClick = {
                            if (t.name.isBlank()) {
                                intento = true
                            } else {
                                save(if (exists) cards.map { if (it.id == t.id) t else it } else cards + t)
                                editId = null
                            }
                        }
                    )
                }
            }
        ) {
            // Vista previa en vivo: pinta lo escrito, sin tocar la tarjeta guardada
            val prevista = remember(t.themeId, catalog) {
                catalog.themes[t.themeId] ?: catalog.themes["vendi_emerald_neutral"]
            }
            BankCardItem(
                t = t,
                catalog = catalog,
                onClick = {},
                onFav = {},
                preview = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (prevista != null) Text(
                text = previewTarjeta(catalog, t.name, t.bank, t.currency, t.number, prevista.id, t.issuer).styleLabel,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            AmountField(
                value = t.name,
                onValueChange = { t = t.copy(name = it.uppercase()); if (it.isNotBlank()) intento = false },
                label = "Nombre del titular",
                keyboardType = KeyboardType.Text,
                error = if (intento && t.name.isBlank()) "Escribe el nombre del titular" else null
            )
            AmountField(
                value = t.bank,
                onValueChange = { t = t.copy(bank = it.uppercase()) },
                label = "Banco",
                keyboardType = KeyboardType.Text
            )
            AmountField(
                value = t.currency,
                onValueChange = { t = t.copy(currency = it.uppercase()) },
                label = "Moneda",
                keyboardType = KeyboardType.Text
            )
            OutlinedTextField(
                t.number,
                { t = t.copy(number = it.filter { c -> c.isDigit() }.take(16)) },
                label = { Text("Número de tarjeta") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                supportingText = { Text("${t.number.length}/16 dígitos") },
                visualTransformation = CardDigits,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.secondary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.fillMaxWidth()
            )
            if (t.issuer != null || t.qualifier != null) {
                Text(
                    text = listOfNotNull(t.issuer?.let { catalog.issuers[it]?.name ?: it }, t.qualifier)
                        .joinToString(" · ") + " · confianza ${(t.confidence * 100).toInt()}%",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedTextField(
                t.phone,
                { t = t.copy(phone = it.filter { c -> c.isDigit() || c == '+' }) },
                label = { Text("Teléfono a confirmar") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.secondary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = { pick.launch("image/*") },
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant),
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
            ) {
                Text(if (t.qr.isEmpty()) "Elegir imagen del QR" else "QR cargado ✓ (cambiar)")
            }

            // Selector de estilo visual: nombres legibles y muestra de color
            Text("Estilo visual", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !t.userOverrodeStyle,
                    onClick = { t = t.copy(userOverrodeStyle = false) },
                    label = { Text("Automático") }
                )
            }
            // Un solo grupo de estilos: el chip Automático y las muestras comparten selección
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(catalog.themes.values.toList(), key = { it.id }) { th ->
                    ThemeSwatch(
                        theme = th,
                        label = themeLabel(th.id),
                        selected = t.userOverrodeStyle && t.themeId == th.id,
                        onClick = { t = t.copy(themeId = th.id, userOverrodeStyle = true) }
                    )
                }
            }

            if (exists) TextButton({ borrarDialog = true }) {
                Text("Borrar tarjeta", color = MaterialTheme.colorScheme.error)
            }
        }
        if (borrarDialog) AlertDialog(
            onDismissRequest = { borrarDialog = false },
            title = { Text("¿Borrar esta tarjeta?") },
            text = {
                Text(
                    listOf(
                        t.name.ifBlank { "Sin titular" },
                        t.bank,
                        t.number.takeLast(4).let { if (it.isNotBlank()) "•••• $it" else "" }
                    ).filter { it.isNotBlank() }.joinToString(" · ")
                )
            },
            confirmButton = {
                TextButton({
                    save(cards.filter { it.id != t.id })
                    borrarDialog = false
                    editId = null
                }) { Text("Borrar tarjeta") }
            },
            dismissButton = { TextButton({ borrarDialog = false }) { Text("Cancelar") } }
        )
    }

    if (showExport) {
        AlertDialog(
            onDismissRequest = { showExport = false; exportPassword = "" },
            title = { Text("Exportar tarjetas") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Se cifrarán con la contraseña que elijas. Sin ella no se podrán importar en otro teléfono.", fontSize = 13.sp)
                    OutlinedTextField(
                        exportPassword, { exportPassword = it },
                        label = { Text("Contraseña") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                    if (exportPassword.isNotEmpty() && exportPassword.length < 6) {
                        Text("Mínimo 6 caracteres", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton({
                    val cifrado = exportarTarjetasCifradas(prefs, exportPassword)
                    if (cifrado != null) {
                        val dir = File(c.cacheDir, "exportar").apply { mkdirs() }
                        dir.listFiles()?.forEach { if (it.isFile) it.delete() }
                        val file = File(dir, "tarjetas.vendi-cards")
                        file.writeText(cifrado, Charsets.UTF_8)
                        val uri = FileProvider.getUriForFile(c, "com.minegociobelleza.files", file)
                        val send = Intent(Intent.ACTION_SEND).setType("application/json")
                            .putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        runCatching { c.startActivity(Intent.createChooser(send, "Compartir tarjetas")) }
                        Toast.makeText(c, "Tarjetas exportadas", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(c, "No hay tarjetas o no se pudo cifrar", Toast.LENGTH_SHORT).show()
                    }
                    showExport = false
                    exportPassword = ""
                }, enabled = exportPassword.length >= 6) { Text("Exportar") }
            },
            dismissButton = { TextButton({ showExport = false; exportPassword = "" }) { Text("Cancelar") } }
        )
    }

    if (showImport) {
        AlertDialog(
            onDismissRequest = { showImport = false; importPassword = ""; pendingImportText = null },
            title = { Text("Importar tarjetas") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Escribe la contraseña con la que se exportaron las tarjetas.", fontSize = 13.sp)
                    OutlinedTextField(
                        importPassword, { importPassword = it },
                        label = { Text("Contraseña") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                }
            },
            confirmButton = {
                TextButton({
                    val texto = pendingImportText
                    val ok = texto != null && importarTarjetasCifradas(prefs, texto, importPassword)
                    if (ok) {
                        cards = load(prefs)
                        Toast.makeText(c, "Tarjetas importadas", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(c, "Contraseña incorrecta o archivo inválido", Toast.LENGTH_SHORT).show()
                    }
                    showImport = false
                    importPassword = ""
                    pendingImportText = null
                }) { Text("Importar") }
            },
            dismissButton = { TextButton({ showImport = false; importPassword = ""; pendingImportText = null }) { Text("Cancelar") } }
        )
    }
}
