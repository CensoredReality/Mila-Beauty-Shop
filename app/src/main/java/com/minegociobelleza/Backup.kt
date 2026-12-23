package com.minegociobelleza

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import android.app.Activity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val PREFS = "belleza_prefs"

private suspend fun exportBackup(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
    val data = JSONObject()
    // Las ventas van desde la base de datos; "sales_json" es el formato antiguo y no se copia
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all.forEach { (k, v) ->
        if (k != "sales_json") data.put(k, v)
    }
    data.put("sales", salesToJson(AppDatabase.get(context).sales().all()))
    data.put("products", productsToJson(AppDatabase.get(context).products().all()))
    data.put("pedidos", pedidosToJson(AppDatabase.get(context).pedidos().all()))
    data.put("notas", notasToJson(AppDatabase.get(context).notas().all()))
    val json = JSONObject().put("app", "MiNegocioBelleza").put("data", data)
    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(json.toString().toByteArray()) }
}

private suspend fun importBackup(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
    val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
    val json = JSONObject(text)
    require(json.getString("app") == "MiNegocioBelleza")
    val data = json.getJSONObject("data")
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // Se leen las ventas antes de tocar nada; sirve tanto el formato nuevo como el antiguo
    val sales = when {
        data.has("sales") -> salesFromJson(data.getJSONArray("sales"))
        data.has("sales_json") -> legacySales(data.getString("sales_json"))
        else -> emptyList()
    }

    val products = if (data.has("products")) productsFromJson(data.getJSONArray("products")) else null
    val pedidos = if (data.has("pedidos")) pedidosFromJson(data.getJSONArray("pedidos")) else null
    val notas = if (data.has("notas")) notasFromJson(data.getJSONArray("notas")) else null

    // Quitar las alarmas actuales antes de reemplazar los datos
    val old = JSONArray(prefs.getString("reminders_json", "[]"))
    for (i in 0 until old.length()) AlarmHelper.cancel(context, old.getJSONObject(i).getLong("id"))

    // Primero la base de datos: si falla, las preferencias no cambian
    AppDatabase.get(context).sales().replaceAll(sales)
    products?.let { AppDatabase.get(context).products().replaceAll(it) }
    pedidos?.let { AppDatabase.get(context).pedidos().replaceAll(it) }
    notas?.let { AppDatabase.get(context).notas().replaceAll(it) }

    val editor = prefs.edit().clear()
    data.keys().forEach { k ->
        if (k == "sales" || k == "sales_json" || k == "products" || k == "pedidos" || k == "notas") return@forEach
        when (val v = data.get(k)) {
            is String -> editor.putString(k, v)
            is Boolean -> editor.putBoolean(k, v)
            is Int -> editor.putInt(k, v)
        }
    }
    // Las ventas ya están en la base de datos: la migración no debe repetirse
    editor.putBoolean("room_migrated", true)
    check(editor.commit())
    AlarmHelper.rescheduleAll(context)
}

@Composable
fun BackupButton() {
    val context = LocalContext.current
    var show by remember { mutableStateOf(false) }

    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_LONG).show()

    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val scope = rememberCoroutineScope()
    var late by remember { mutableStateOf(false) }
    fun today() = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    // Aviso: hay ventas y la última copia tiene 7 días o más (una vez al día)
    LaunchedEffect(Unit) {
        val last = prefs.getString("last_backup", "")?.toLongOrNull() ?: 0L
        val hasSales = AppDatabase.get(context).sales().count() > 0
        if (hasSales &&
            System.currentTimeMillis() - last >= 7L * 24 * 60 * 60 * 1000 &&
            prefs.getString("last_prompt", "") != today()
        ) {
            prefs.edit().putString("last_prompt", today()).apply()
            late = true
            show = true
        }
    }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching { exportBackup(context, uri) }
                    .onSuccess { prefs.edit().putString("last_backup", System.currentTimeMillis().toString()).apply(); toast("Copia guardada ✓") }
                    .onFailure { toast("No se pudo guardar la copia") }
            }
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching { importBackup(context, uri) }
                    .onSuccess {
                        toast("Datos restaurados ✓")
                        (context as? Activity)?.recreate()
                    }
                    .onFailure { toast("Ese archivo no es una copia válida") }
            }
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
                    append(" REEMPLAZA los datos actuales por los del archivo que elijas.")
                })
            },
            confirmButton = {
                TextButton(onClick = {
                    show = false
                    val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    save.launch("MiNegocio-copia-$day.json")
                }) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = {
                    show = false
                    restore.launch(arrayOf("*/*"))
                }) { Text("Restaurar") }
            }
        )
    }
}
