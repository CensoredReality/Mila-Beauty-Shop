@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.minegociobelleza

import android.content.*
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.runtime.*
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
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

private fun load(p: SharedPreferences): List<Tarjeta> = runCatching {
    val a = JSONArray(p.getString("cards_json", "[]"))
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

private fun store(p: SharedPreferences, list: List<Tarjeta>) {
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
    p.edit().putString("cards_json", a.toString()).apply()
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

fun themeLabel(id: String): String = when (id) {
    "bandec_cardinal" -> "BANDEC clásico"
    "bpa_classic_light" -> "BPA claro"
    "metropolitano_lime_light" -> "Metropolitano"
    "clasica_incentivos_navy" -> "Clásica"
    "ais_split_blue" -> "AIS bicolor"
    "bandec_tropical_aqua" -> "BANDEC tropical"
    "vendi_emerald_neutral" -> "Neutral"
    else -> id
}

fun swatchBrush(theme: VisualTheme): Brush =
    if (theme.kind == "split_card") {
        Brush.verticalGradient(
            listOf(
                theme.color(theme.topColor),
                theme.color(theme.bottomGradient.firstOrNull() ?: "#163B73")
            )
        )
    } else {
        Brush.linearGradient(theme.gradient.map { theme.color(it) })
    }

@Composable
fun TarjetasTab() {
    val c = LocalContext.current
    val prefs = remember { c.getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE) }
    val catalog = remember { loadCatalog(c) }
    var cards by remember { mutableStateOf(load(prefs)) }
    var open by remember { mutableStateOf<Tarjeta?>(null) }
    var edit by remember { mutableStateOf<Tarjeta?>(null) }
    fun save(l: List<Tarjeta>) { cards = l; store(prefs, l) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Button(
                onClick = { edit = Tarjeta(System.currentTimeMillis(), "", "", "CUP", "", "", false, "") },
                Modifier.fillMaxWidth()
            ) { Text("+ Agregar tarjeta") }
        }
        items(cards.sortedByDescending { it.fav }, key = { it.id }) { t ->
            BankCardItem(
                t = t,
                catalog = catalog,
                onClick = { open = t },
                onFav = { save(cards.map { if (it.id == t.id) it.copy(fav = !it.fav) else it }) }
            )
        }
    }

    open?.let { t ->
        Dialog({ open = null }, DialogProperties(
            usePlatformDefaultWidth = false,
            securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn
        )) {
            val window = (LocalView.current.parent as? DialogWindowProvider)?.window
            SideEffect { window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = 1f } } }
            Column(Modifier.fillMaxSize()
                .privacidadBlur()
                .background(Color.White).verticalScroll(rememberScrollState()).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val bmp = remember(t.qr) { runCatching { Base64.decode(t.qr, Base64.NO_WRAP).let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.asImageBitmap() }.getOrNull() }
                if (bmp != null) Image(bmp, "Código QR", Modifier.fillMaxWidth().heightIn(max = 420.dp))
                else Text("Sin código QR", color = Color.Black)
                Text(info(t), color = Color.Black, fontSize = 18.sp)
                Button({
                    (c.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Tarjeta", t.number.filter { it.isDigit() }))
                    Toast.makeText(c, "Número copiado ✓", Toast.LENGTH_SHORT).show()
                }, Modifier.fillMaxWidth()) { Text("Copiar número") }
                Button({ share(c, t) }, Modifier.fillMaxWidth()) { Text("Enviar por WhatsApp") }
                Row {
                    TextButton({ edit = t; open = null }) { Text("Editar") }
                    TextButton({ open = null }) { Text("Cerrar") }
                }
            }
        }
    }

    edit?.let { start ->
        var t by remember(start.id) { mutableStateOf(start.copy(number = start.number.filter { it.isDigit() }.take(16))) }
        var confirm by remember(start.id) { mutableStateOf(false) }
        val exists = cards.any { it.id == start.id }
        val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
            if (u != null) readQr(c, u)?.let { t = t.copy(qr = it) }
                ?: Toast.makeText(c, "No se pudo leer la imagen", Toast.LENGTH_SHORT).show()
        }
        val valida = t.name.isNotBlank()
        val autoCls = remember(t.number, t.name) { classifyCard(catalog, t.number, t.name) }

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
            onDismiss = { edit = null },
            primaryAction = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { edit = null }, modifier = Modifier.weight(1f)) { Text("Cancelar") }
                    PrimaryActionButton(
                        text = "Guardar",
                        enabled = valida,
                        modifier = Modifier.weight(1.5f),
                        onClick = {
                            save(if (exists) cards.map { if (it.id == t.id) t else it } else cards + t)
                            edit = null
                        }
                    )
                }
            }
        ) {
            AmountField(
                value = t.name,
                onValueChange = { t = t.copy(name = it.uppercase()) },
                label = "Nombre",
                keyboardType = KeyboardType.Text,
                error = if (t.name.isBlank()) "El nombre es obligatorio" else null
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
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton({ pick.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                Text(if (t.qr.isEmpty()) "Elegir imagen del QR" else "QR cargado ✓ (cambiar)")
            }

            // Selector de estilo visual
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Estilo visual", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text(
                        "Automático: ${themeLabel(autoCls.themeId)}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Opcion automatica
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable { t = t.copy(userOverrodeStyle = false) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp, 34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(swatchBrush(catalog.themes.getOrElse(autoCls.themeId) { catalog.themes["vendi_emerald_neutral"]!! }))
                                    .border(
                                        width = if (!t.userOverrodeStyle) 2.dp else 1.dp,
                                        color = if (!t.userOverrodeStyle) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.25f),
                                        shape = RoundedCornerShape(8.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!t.userOverrodeStyle) Text("✓", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                            Text("Automático", fontSize = 10.sp, maxLines = 1)
                        }
                        catalog.themes.values.forEach { th ->
                            val selected = t.userOverrodeStyle && t.themeId == th.id
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickable { t = t.copy(themeId = th.id, userOverrodeStyle = true) }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp, 34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(swatchBrush(th))
                                        .border(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.25f),
                                            shape = RoundedCornerShape(8.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) Text("✓", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                                Text(themeLabel(th.id), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            if (exists) TextButton({
                if (confirm) { save(cards.filter { it.id != t.id }); edit = null } else confirm = true
            }) { Text(if (confirm) "Toca otra vez para borrar" else "Borrar tarjeta", color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
fun MonthlyCard(sales: List<LocalSale>, rate: BigDecimal, step: Int, modifier: Modifier = Modifier) {
    var show by remember { mutableStateOf(false) }
    val month = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
    val list = sales.filter { it.dateKey.startsWith(month) }
    VendiCard(onClick = { show = true }, modifier = modifier, shape = RoundedCornerShape(16.dp)) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text("Este mes", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${list.size} ${if (list.size == 1) "venta" else "ventas"}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                AmountText(cobrado(list), fontSize = 15, maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                Text(equivalente(list), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
    if (show) VendiFullScreen(title = "Registro mensual", onClose = { show = false }) {
        if (list.isEmpty()) Text("Sin ventas este mes.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        list.groupBy { it.dateKey }.toSortedMap(reverseOrder()).forEach { (day, l) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${day.takeLast(2)}/${day.substring(5, 7)}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                AmountText(cobrado(l), fontSize = 13, maxLines = 1, textAlign = TextAlign.End)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        Text(
            "Total del mes: ${cobrado(list)}",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.secondary,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
    }
}
