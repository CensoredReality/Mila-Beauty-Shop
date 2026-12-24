package com.minegociobelleza

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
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

private suspend fun exportBackup(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
    val data = JSONObject()
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all.forEach { (k, v) ->
        if (k != "sales_json") data.put(k, v)
    }
    val db = AppDatabase.get(context)
    data.put("sales", salesToJson(db.sales().all()))
    data.put("products", productsToJson(db.products().all()))
    data.put("pedidos", pedidosToJson(db.pedidos().all()))
    data.put("notas", notasToJson(db.notas().all()))
    val json = JSONObject().put("app", "MiNegocioBelleza").put("data", data)
    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(json.toString().toByteArray()) }
}

private fun leerJson(context: Context, uri: Uri): JSONObject {
    val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
    val json = JSONObject(text)
    require(json.getString("app") == "MiNegocioBelleza")
    return json.getJSONObject("data")
}

/** Ventas de la copia, sirva el formato nuevo o el antiguo */
private fun ventasDe(data: JSONObject): List<LocalSale> = when {
    data.has("sales") -> salesFromJson(data.getJSONArray("sales"))
    data.has("sales_json") -> legacySales(data.getString("sales_json"))
    else -> emptyList()
}

/** Copia leída, lista para decidir si unir o reemplazar */
private class Copia(val uri: Uri, val data: JSONObject, val total: Int, val nuevas: Int)

private suspend fun leerCopia(context: Context, uri: Uri): Copia = withContext(Dispatchers.IO) {
    val data = leerJson(context, uri)
    val ventas = ventasDe(data)
    val existentes = AppDatabase.get(context).sales().all().map { it.id }.toSet()
    Copia(uri, data, ventas.size, ventas.count { it.id !in existentes })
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
}

/** Reemplaza todo: borra los datos actuales y pone los de la copia */
private suspend fun importBackup(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
    val data = leerJson(context, uri)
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
}

@Composable
fun BackupButton() {
    val context = LocalContext.current
    var show by remember { mutableStateOf(false) }
    var late by remember { mutableStateOf(false) }
    var copia by remember { mutableStateOf<Copia?>(null) }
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
            runCatching { exportBackup(context, uri) }
                .onSuccess { prefs.edit().putString("last_backup", System.currentTimeMillis().toString()).apply(); toast("Copia guardada ✓") }
                .onFailure { toast("No se pudo guardar la copia") }
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching { leerCopia(context, uri) }
                .onSuccess { copia = it }
                .onFailure { toast("Ese archivo no es una copia válida") }
        }
    }

    IconButton(onClick = { late = false; show = true }) {
        Icon(Icons.Default.Backup, "Copia de seguridad", tint = MaterialTheme.colorScheme.primary)
    }

    if (show) {
        AlertDialog(
            onDismissRequest = { show = false },
            title = { Text("Copia de seguridad") },
            text = {
                Text(buildAnnotatedString {
                    if (late) append("Hace 7 días o más que no guardas una copia.\n\n")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Guardar") }
                    append(" crea un archivo con todos tus datos, incluidos los números completos de tus tarjetas.\n\n⚠️ No compartas ese archivo en grupos ni con personas que no deban verlo.\n\n")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Restaurar") }
                    append(" te pedirá si quieres unir la copia con tus datos o reemplazarlos.")
                })
            },
            confirmButton = {
                TextButton({
                    show = false
                    save.launch("MiNegocio-copia-${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.json")
                }) { Text("Guardar") }
            },
            dismissButton = {
                TextButton({ show = false; restore.launch(arrayOf("*/*")) }) { Text("Restaurar") }
            }
        )
    }

    copia?.let { c ->
        AlertDialog(
            onDismissRequest = { copia = null },
            title = { Text("Copia detectada") },
            text = {
                Text(
                    if (c.nuevas > 0)
                        "Esta copia tiene ${c.total} ventas, y ${c.nuevas} no están en tu teléfono.\n\n" +
                        "• UNIR: agrega esas ventas, productos, pedidos y notas que faltan. Lo que ya tienes no cambia, y tus tarjetas y ajustes se quedan como están.\n\n" +
                        "• REEMPLAZAR: borra tus datos actuales y pone los de la copia.\n\n" +
                        "• CANCELAR: no cambia nada."
                    else
                        "Esta copia no trae ventas que no tengas ya. Unirla no cambia nada.\n\n" +
                        "• REEMPLAZAR: borra tus datos actuales y pone los de la copia.\n\n" +
                        "• CANCELAR: no cambia nada."
                )
            },
            confirmButton = {
                TextButton({
                    copia = null
                    scope.launch {
                        runCatching { unirCopia(context, c.data) }
                            .onSuccess { toast("Copia unida ✓") }
                            .onFailure { toast("No se pudo unir la copia") }
                    }
                }) { Text("Unir") }
            },
            dismissButton = {
                Row {
                    TextButton({ copia = null }) { Text("Cancelar") }
                    TextButton({
                        copia = null
                        scope.launch {
                            runCatching { importBackup(context, c.uri) }
                                .onSuccess { toast("Datos reemplazados ✓"); (context as? Activity)?.recreate() }
                                .onFailure { toast("No se pudo reemplazar") }
                        }
                    }) { Text("Reemplazar") }
                }
            }
        )
    }
}
