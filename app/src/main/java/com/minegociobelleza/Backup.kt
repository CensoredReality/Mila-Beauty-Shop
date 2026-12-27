package com.minegociobelleza

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import androidx.core.content.FileProvider
import android.content.Intent
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Visibility
import android.app.Activity
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.withStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val PREFS = "belleza_prefs"

/** Copia leída, lista para decidir si unir o reemplazar */
private class Copia(val data: JSONObject, val total: Int, val nuevas: Int)

private suspend fun exportBackup(context: Context, uri: Uri, clave: String) = withContext(Dispatchers.IO) {
    val data = JSONObject()
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all.forEach { (k, v) ->
        if (k != "sales_json") data.put(k, v)
    }
    val db = AppDatabase.get(context)
    data.put("sales", salesToJson(db.sales().all()))
    data.put("products", productsToJson(db.products().all()))
    data.put("pedidos", pedidosToJson(db.pedidos().all()))
    data.put("notas", notasToJson(db.notas().all()))
    val json = JSONObject().put("app", "MiNegocioBelleza").put("data", data).toString()
    val texto = if (clave.isNotBlank()) cifrarTexto(json, clave) else json
    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(texto.toByteArray()) }
    texto
}

/** Abre el texto de una copia (cifrada o no) y devuelve sus datos */
internal fun abrirCopia(texto: String, clave: String?): JSONObject {
    val raw = JSONObject(texto)
    val json = if (raw.optBoolean("cifrado")) {
        require(!clave.isNullOrEmpty()) { "Falta la contraseña" }
        JSONObject(descifrarTexto(raw, clave))
    } else raw
    require(json.getString("app") == "MiNegocioBelleza")
    return json.getJSONObject("data")
}

/** Ventas de la copia, sirva el formato nuevo o el antiguo */
internal fun ventasDe(data: JSONObject): List<LocalSale> = when {
    data.has("sales") -> salesFromJson(data.getJSONArray("sales"))
    data.has("sales_json") -> legacySales(data.getString("sales_json"))
    else -> emptyList()
}

private suspend fun leerCopia(context: Context, texto: String, clave: String?): Copia = withContext(Dispatchers.IO) {
    val data = abrirCopia(texto, clave)
    val ventas = ventasDe(data)
    val existentes = AppDatabase.get(context).sales().all().map { it.id }.toSet()
    Copia(data, ventas.size, ventas.count { it.id !in existentes })
}

/** Une la copia con los datos actuales: añade lo que falta y no cambia lo que ya existe */
private suspend fun unirCopia(context: Context, data: JSONObject) = withContext(Dispatchers.IO) {
    val db = AppDatabase.get(context)
    val ventas = ventasDe(data)
    val idsV = db.sales().all().map { it.id }.toSet()
    db.sales().insertAll(ventas.filter { it.id !in idsV })
    if (data.has("products")) {
        val nuevos = productsFromJson(data.getJSONArray("products"))
        val ids = db.products().all().map { it.id }.toSet()
        db.products().insertAll(nuevos.filter { it.id !in ids })
    }
    if (data.has("pedidos")) {
        val nuevos = pedidosFromJson(data.getJSONArray("pedidos"))
        val ids = db.pedidos().all().map { it.id }.toSet()
        db.pedidos().insertAll(nuevos.filter { it.id !in ids })
    }
    if (data.has("notas")) {
        val nuevos = notasFromJson(data.getJSONArray("notas"))
        val ids = db.notas().all().map { it.id }.toSet()
        db.notas().insertAll(nuevos.filter { it.id !in ids })
    }
    VentasWidget.actualizar(context)
}

/** Reemplaza todo: borra los datos actuales y pone los de la copia */
private suspend fun importBackup(context: Context, data: JSONObject) = withContext(Dispatchers.IO) {
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val sales = ventasDe(data)
    val products = if (data.has("products")) productsFromJson(data.getJSONArray("products")) else null
    val pedidos = if (data.has("pedidos")) pedidosFromJson(data.getJSONArray("pedidos")) else null
    val notas = if (data.has("notas")) notasFromJson(data.getJSONArray("notas")) else null

    val old = JSONArray(prefs.getString("reminders_json", "[]"))
    for (i in 0 until old.length()) AlarmHelper.cancel(context, old.getJSONObject(i).getLong("id"))

    val db = AppDatabase.get(context)
    db.sales().replaceAll(sales)
    products?.let { db.products().replaceAll(it) }
    pedidos?.let { db.pedidos().replaceAll(it) }
    notas?.let { db.notas().replaceAll(it) }

    val editor = prefs.edit().clear()
    data.keys().forEach { k ->
        if (k == "sales" || k == "sales_json" || k == "products" || k == "pedidos" || k == "notas") return@forEach
        when (val v = data.get(k)) {
            is String -> editor.putString(k, v)
            is Boolean -> editor.putBoolean(k, v)
            is Int -> editor.putInt(k, v)
        }
    }
    editor.putBoolean("room_migrated", true)
    check(editor.commit())
    AlarmHelper.rescheduleAll(context)
    VentasWidget.actualizar(context)
}

/** Pide una contraseña. Con el ojito se puede ver lo escrito; si falla, el campo se pone rojo y vibra */
@Composable
private fun PasswordDialog(
    titulo: String,
    texto: String,
    confirmar: String,
    minLen: Int,
    error: Boolean,
    intento: Int,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    otraTexto: String? = null,
    onOtra: (() -> Unit)? = null
) {
    var clave by remember { mutableStateOf("") }
    var mostrar by remember { mutableStateOf(false) }
    val context = LocalContext.current
    LaunchedEffect(intento) { if (intento > 0) vibrarError(context) }
    val corta = clave.isNotEmpty() && clave.length < minLen
    val hayError = error || corta
    VendiSheet(
        title = titulo,
        onDismiss = onDismiss,
        primaryAction = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Cancelar") }
                PrimaryActionButton(
                    text = confirmar,
                    enabled = clave.length >= minLen,
                    modifier = Modifier.weight(1.5f),
                    onClick = { onConfirm(clave) }
                )
            }
        }
    ) {
        Text(texto, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            clave, { clave = it }, label = { Text("Contraseña") }, singleLine = true,
            isError = hayError,
            shape = RoundedCornerShape(16.dp),
            visualTransformation = if (mostrar) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton({ mostrar = !mostrar }) {
                    Icon(
                        if (mostrar) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        if (mostrar) "Ocultar contraseña" else "Mostrar contraseña"
                    )
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            when {
                error -> "Contraseña incorrecta"
                corta -> "Mínimo $minLen caracteres"
                else -> " "
            },
            fontSize = 12.sp,
            maxLines = 1,
            color = if (hayError) MaterialTheme.colorScheme.error else Color.Transparent,
            modifier = Modifier.padding(start = 10.dp)
        )
        if (otraTexto != null && onOtra != null) {
            TextButton(onClick = onOtra) { Text(otraTexto) }
        }
    }
}

/** Comparte la copia tal como quedó guardada (cifrada si tiene contraseña) */
private fun compartirCopia(context: Context, texto: String) {
    val dir = File(context.cacheDir, "exportar").apply { mkdirs() }
    val nombre = SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date())
    val file = File(dir, "copia-$nombre.json")
    file.writeText(texto, Charsets.UTF_8)
    val uri = FileProvider.getUriForFile(context, "com.minegociobelleza.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/json")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(Intent.createChooser(send, "Compartir copia")) }
}

@Composable
fun BackupButton() {
    val context = LocalContext.current
    var show by remember { mutableStateOf(false) }
    var showTransfer by remember { mutableStateOf(false) }
    var late by remember { mutableStateOf(false) }
    var copia by remember { mutableStateOf<Copia?>(null) }
    var textoCifrado by remember { mutableStateOf<String?>(null) }
    var errorClave by remember { mutableStateOf(false) }
    var intentosClave by remember { mutableStateOf(0) }
    var pidiendoClave by remember { mutableStateOf(false) }
    var textoParaCompartir by remember { mutableStateOf<String?>(null) }
    var claveGuardar by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
    fun today() = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    // Aviso: hay ventas y la última copia tiene 7 días o más (una vez al día)
    LaunchedEffect(Unit) {
        val last = prefs.getString("last_backup", "")?.toLongOrNull() ?: 0L
        val hasSales = AppDatabase.get(context).sales().count() > 0
        if (hasSales && System.currentTimeMillis() - last >= 7L * 24 * 60 * 60 * 1000 &&
            prefs.getString("last_prompt", "") != today()
        ) {
            prefs.edit().putString("last_prompt", today()).apply()
            late = true
            show = true
        }
    }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            runCatching { exportBackup(context, uri, claveGuardar) }
                .onSuccess {
                    prefs.edit().putString("last_backup", System.currentTimeMillis().toString()).apply()
                    textoParaCompartir = it
                }
                .onFailure { toast("No se pudo guardar la copia") }
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            // Si el archivo no se puede leer, se avisa igual que si no fuera una copia
            val texto = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                        ?: error("No se pudo abrir el archivo")
                }
            }.getOrNull()
            if (texto == null) {
                toast("Ese archivo no es una copia válida")
            } else {
                val cifrada = runCatching { JSONObject(texto).optBoolean("cifrado") }.getOrDefault(false)
                if (cifrada) {
                    errorClave = false
                    textoCifrado = texto
                } else {
                    runCatching { leerCopia(context, texto, null) }
                        .onSuccess { copia = it }
                        .onFailure { toast("Ese archivo no es una copia válida") }
                }
            }
        }
    }

    IconButton(onClick = { late = false; show = true }) {
        Icon(Icons.Default.Backup, "Copia de seguridad", tint = MaterialTheme.colorScheme.primary)
    }

    if (show) {
        VendiSheet(
            title = "Copia de seguridad",
            onDismiss = { show = false },
            primaryAction = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { show = false; restore.launch(arrayOf("*/*")) },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                    ) { Text("Restaurar") }
                    PrimaryActionButton(
                        text = "Guardar",
                        modifier = Modifier.weight(1.5f),
                        onClick = {
                            show = false
                            pidiendoClave = true
                        }
                    )
                }
            }
        ) {
            Text(
                buildAnnotatedString {
                    if (late) append("Hace 7 días o más que no guardas una copia.\n\n")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Guardar") }
                    append(" crea un archivo con todos tus datos. Te recomendamos ponerle una contraseña, porque el archivo incluye los números completos de tus tarjetas.\n\n")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Restaurar") }
                    append(" te pedirá la contraseña (si la tiene) y después si quieres unir la copia con tus datos o reemplazarlos.")
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
                onClick = {
                    show = false
                    showTransfer = true
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Traspaso rápido (sin conexión) →") }
        }
    }

    if (showTransfer) TraspasoRapidoSheet { showTransfer = false }

    if (pidiendoClave) PasswordDialog(
        titulo = "Contraseña de la copia",
        texto = "Escribe una contraseña de al menos 6 caracteres. Guárdala en un lugar seguro: sin ella no se puede abrir la copia.",
        confirmar = "Guardar cifrada",
        minLen = 6,
        error = false,
        intento = 0,
        onConfirm = {
            claveGuardar = it
            pidiendoClave = false
            save.launch("MiNegocio-copia-${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.json")
        },
        onDismiss = { pidiendoClave = false },
        otraTexto = "Sin contraseña",
        onOtra = {
            claveGuardar = ""
            pidiendoClave = false
            save.launch("MiNegocio-copia-${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.json")
        }
    )

    textoCifrado?.let { texto ->
        PasswordDialog(
            titulo = "Copia cifrada",
            texto = "Escribe la contraseña con la que se guardó esta copia.",
            confirmar = "Abrir",
            minLen = 1,
            error = errorClave,
            intento = intentosClave,
            onConfirm = { clave ->
                scope.launch {
                    runCatching { leerCopia(context, texto, clave) }
                        .onSuccess { copia = it; textoCifrado = null; errorClave = false }
                        .onFailure { errorClave = true; intentosClave++ }
                }
            },
            onDismiss = { textoCifrado = null }
        )
    }

    textoParaCompartir?.let { texto ->
        VendiSheet(
            title = "Copia guardada ✓",
            onDismiss = { textoParaCompartir = null },
            primaryAction = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { textoParaCompartir = null }, modifier = Modifier.weight(1f)) { Text("Cerrar") }
                    PrimaryActionButton(
                        text = "Compartir",
                        modifier = Modifier.weight(1.5f),
                        onClick = { compartirCopia(context, texto); textoParaCompartir = null }
                    )
                }
            }
        ) {
            Text("Tu copia de seguridad se guardó. ¿Deseas compartirla?", color = MaterialTheme.colorScheme.onSurface)
            Text(
                "⚠ No la compartas en grupos. Contiene todos tus datos; si no tiene contraseña, " +
                    "cualquiera que la abra podrá ver tu información.",
                color = MaterialTheme.colorScheme.error
            )
        }
    }

    copia?.let { c ->
        VendiSheet(
            title = "Copia detectada",
            onDismiss = { copia = null },
            primaryAction = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PrimaryActionButton(
                        text = "Unir",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            copia = null
                            scope.launch {
                                runCatching { unirCopia(context, c.data) }
                                    .onSuccess { toast("Copia unida ✓") }
                                    .onFailure { toast("No se pudo unir la copia") }
                            }
                        }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton({ copia = null }) { Text("Cancelar") }
                        TextButton({
                            copia = null
                            scope.launch {
                                runCatching { importBackup(context, c.data) }
                                    .onSuccess { toast("Datos reemplazados ✓"); (context as? Activity)?.recreate() }
                                    .onFailure { toast("No se pudo reemplazar") }
                            }
                        }) { Text("Reemplazar", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        ) {
            Text(
                if (c.nuevas > 0)
                    "Esta copia tiene ${c.total} ventas, y ${c.nuevas} no están en tu teléfono.\n\n" +
                    "• UNIR: agrega esas ventas, productos, pedidos y notas que faltan. Lo que ya tienes no cambia, y tus tarjetas y ajustes se quedan como están.\n\n" +
                    "• REEMPLAZAR: borra tus datos actuales y pone los de la copia.\n\n" +
                    "• CANCELAR: no cambia nada."
                else
                    "Esta copia no trae ventas que no tengas ya. Unirla no cambia nada.\n\n" +
                    "• REEMPLAZAR: borra tus datos actuales y pone los de la copia.\n\n" +
                    "• CANCELAR: no cambia nada.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
