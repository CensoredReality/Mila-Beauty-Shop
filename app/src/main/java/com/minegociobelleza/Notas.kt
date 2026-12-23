package com.minegociobelleza

import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Entity(tableName = "notas")
data class Nota(
    @PrimaryKey val id: Long,
    val title: String,
    val body: String,
    val pinned: Boolean,
    val updated: Long
)

@Dao
abstract class NotaDao {
    @Query("SELECT * FROM notas ORDER BY pinned DESC, updated DESC")
    abstract fun observeAll(): Flow<List<Nota>>

    @Query("SELECT * FROM notas ORDER BY pinned DESC, updated DESC")
    abstract suspend fun all(): List<Nota>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun save(n: Nota)

    @Query("DELETE FROM notas WHERE id = :id")
    abstract suspend fun delete(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertAll(list: List<Nota>)

    @Query("DELETE FROM notas")
    abstract suspend fun clear()

    @Transaction
    open suspend fun replaceAll(list: List<Nota>) {
        clear()
        insertAll(list)
    }
}

fun notasToJson(list: List<Nota>): JSONArray {
    val arr = JSONArray()
    list.forEach { n ->
        arr.put(JSONObject().put("id", n.id).put("title", n.title).put("body", n.body)
            .put("pinned", n.pinned).put("updated", n.updated))
    }
    return arr
}

fun notasFromJson(arr: JSONArray): List<Nota> {
    val list = mutableListOf<Nota>()
    for (i in 0 until arr.length()) runCatching {
        val o = arr.getJSONObject(i)
        list.add(Nota(o.getLong("id"), o.optString("title"), o.optString("body"),
            o.optBoolean("pinned", false), o.optLong("updated")))
    }
    return list
}

private fun compartirNota(context: Context, n: Nota) {
    val text = listOf(n.title, n.body).filter { it.isNotBlank() }.joinToString("\n")
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { context.startActivity(Intent.createChooser(send, "Compartir nota")) }
}

@Composable
fun NotasPanel() {
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context) }
    val scope = rememberCoroutineScope()
    val notas by db.notas().observeAll().collectAsState(initial = emptyList())
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Nota?>(null) }

    // La nota rápida de la versión anterior pasa a ser una nota normal
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE)
        val old = prefs.getString("quick_notes", "") ?: ""
        if (old.isNotBlank()) {
            db.notas().save(Nota(System.currentTimeMillis(), "Nota rápida", old, false, System.currentTimeMillis()))
        }
        prefs.edit().remove("quick_notes").apply()
    }

    val visible = if (query.isBlank()) notas
        else notas.filter { it.title.contains(query, true) || it.body.contains(query, true) }
    val fecha = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = { editing = Nota(System.currentTimeMillis(), "", "", false, System.currentTimeMillis()) },
            modifier = Modifier.fillMaxWidth()
        ) { Text("+ Nueva nota") }
        OutlinedTextField(query, { query = it }, label = { Text("Buscar en notas") }, singleLine = true,
            modifier = Modifier.fillMaxWidth())
        if (visible.isEmpty()) Text(if (notas.isEmpty()) "Aún no hay notas." else "Nada coincide con la búsqueda.")
        Column(Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
            visible.forEach { n ->
                Card(Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable { editing = n }) {
                    Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                            Text((if (n.pinned) "📌 " else "") + n.title.ifBlank { "Sin título" },
                                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (n.body.isNotBlank()) Text(n.body, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                            Text(fecha.format(Date(n.updated)), fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary)
                        }
                        TextButton({ compartirNota(context, n) }) { Text("Enviar") }
                    }
                }
            }
        }
    }

    editing?.let { start ->
        var title by remember(start.id) { mutableStateOf(start.title) }
        var body by remember(start.id) { mutableStateOf(start.body) }
        var pinned by remember(start.id) { mutableStateOf(start.pinned) }
        var confirmDelete by remember(start.id) { mutableStateOf(false) }
        val focus = remember(start.id) { FocusRequester() }
        val keyboard = LocalSoftwareKeyboardController.current
        val teclado = LocalSoftwareKeyboardController.current
        // Al abrir la nota, el cursor va al texto y se muestra el teclado
        LaunchedEffect(start.id) {
            delay(400)
            runCatching { focus.requestFocus(); keyboard?.show() }
            teclado?.show()
        }
        val exists = notas.any { it.id == start.id }

        fun guardar() {
            if (title.isNotBlank() || body.isNotBlank()) {
                val changed = title != start.title || body != start.body || pinned != start.pinned
                if (changed || !exists) scope.launch {
                    db.notas().save(Nota(start.id, title.trim(), body, pinned, System.currentTimeMillis()))
                }
            }
            editing = null
        }

        // Cerrar con "atrás" también guarda, para no perder lo escrito
        Dialog(onDismissRequest = { guardar() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize()) {
                Column(Modifier.padding(16.dp).imePadding().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Título") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(body, { body = it }, label = { Text("Nota") }, minLines = 10,
                        modifier = Modifier.fillMaxWidth().focusRequester(focus)
                            .onFocusChanged { if (it.isFocused) keyboard?.show() })
                    // Dictado con el reconocimiento de voz del teléfono
                    val dictado = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
                        val dicho = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
                        if (!dicho.isNullOrBlank()) body = if (body.isBlank()) dicho else "${body.trimEnd()} $dicho"
                    }
                    Button({
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES")
                            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Habla ahora")
                        runCatching { dictado.launch(intent) }.onFailure {
                            Toast.makeText(context, "Este teléfono no tiene dictado por voz disponible", Toast.LENGTH_LONG).show()
                        }
                    }, Modifier.fillMaxWidth()) { Text("🎤 Dictar") }
                    FilterChip(selected = pinned, onClick = { pinned = !pinned }, label = { Text("📌 Fijar arriba") })
                    Button({ guardar() }, Modifier.fillMaxWidth()) { Text("Guardar") }
                    OutlinedButton({ compartirNota(context, Nota(start.id, title, body, pinned, start.updated)) },
                        Modifier.fillMaxWidth()) { Text("Enviar por WhatsApp") }
                    if (exists) TextButton({ confirmDelete = true }, Modifier.fillMaxWidth()) { Text("Borrar nota") }
                    TextButton({ editing = null }, Modifier.fillMaxWidth()) { Text("Cancelar cambios") }
                }
            }
        }

        if (confirmDelete) AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("¿Borrar esta nota?") },
            confirmButton = { TextButton({
                scope.launch { db.notas().delete(start.id) }
                confirmDelete = false
                editing = null
            }) { Text("Borrar") } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("Cancelar") } }
        )
    }
}
