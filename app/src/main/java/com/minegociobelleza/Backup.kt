package com.minegociobelleza

import android.app.Activity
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

private fun exportBackup(context: Context, uri: Uri) {
    val data = JSONObject()
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all.forEach { (k, v) -> data.put(k, v) }
    val json = JSONObject().put("app", "MiNegocioBelleza").put("data", data)
    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(json.toString().toByteArray()) }
}

private fun importBackup(context: Context, uri: Uri) {
    val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
    val json = JSONObject(text)
    require(json.getString("app") == "MiNegocioBelleza")
    val data = json.getJSONObject("data")
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // Quitar las alarmas actuales antes de reemplazar los datos
    val old = JSONArray(prefs.getString("reminders_json", "[]"))
    for (i in 0 until old.length()) AlarmHelper.cancel(context, old.getJSONObject(i).getLong("id"))

    val editor = prefs.edit().clear()
    data.keys().forEach { k ->
        when (val v = data.get(k)) {
            is String -> editor.putString(k, v)
            is Boolean -> editor.putBoolean(k, v)
            is Int -> editor.putInt(k, v)
        }
    }
    check(editor.commit())
    AlarmHelper.rescheduleAll(context)
}

@Composable
fun BackupButton() {
    val context = LocalContext.current
    var show by remember { mutableStateOf(false) }

    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_LONG).show()

    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    var late by remember { mutableStateOf(false) }
    fun today() = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    // Aviso: hay ventas y la última copia tiene 7 días o más (una vez al día)
    LaunchedEffect(Unit) {
        val last = prefs.getString("last_backup", "")?.toLongOrNull() ?: 0L
        if (prefs.getString("sales_json", "[]") != "[]" &&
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
            runCatching { exportBackup(context, uri) }
                .onSuccess { prefs.edit().putString("last_backup", System.currentTimeMillis().toString()).apply(); toast("Copia guardada ✓") }
                .onFailure { toast("No se pudo guardar la copia") }
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { importBackup(context, uri) }
                .onSuccess {
                    toast("Datos restaurados ✓")
                    (context as? Activity)?.recreate()
                }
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
            text = { Text((if (late) "Hace 7 días o más que no guardas una copia.\n\n" else "") + "Guardar crea un archivo con todos tus datos, incluidos los números completos de tus tarjetas.\n\n⚠️ No compartas ese archivo en grupos ni con personas que no deban verlo.\n\nRestaurar REEMPLAZA los datos actuales por los del archivo que elijas.") },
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
