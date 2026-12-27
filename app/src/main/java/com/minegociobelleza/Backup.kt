package com.minegociobelleza
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import androidx.core.content.FileProvider
import android.content.Intent
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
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
internal const val PREFS = "belleza_prefs"
internal class Copia(val data: JSONObject, val total: Int, val nuevas: Int)
internal suspend fun exportBackup(context: Context, uri: Uri, clave: String) = withContext(Dispatchers.IO) {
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
internal fun abrirCopia(texto: String, clave: String?): JSONObject {
val raw = JSONObject(texto)
val json = if (raw.optBoolean("cifrado")) {
require(!clave.isNullOrEmpty()) { "Falta la contraseña" }
JSONObject(descifrarTexto(raw, clave))
} else raw
require(json.getString("app") == "MiNegocioBelleza")
return json.getJSONObject("data")
}
internal fun ventasDe(data: JSONObject): List<LocalSale> = when {
data.has("sales") -> salesFromJson(data.getJSONArray("sales"))
data.has("sales_json") -> legacySales(data.getString("sales_json"))
else -> emptyList()
}
internal suspend fun leerCopia(context: Context, texto: String, clave: String?): Copia = withContext(Dispatchers.IO) {
val data = abrirCopia(texto, clave)
val ventas = ventasDe(data)
val existentes = AppDatabase.get(context).sales().all().map { it.id }.toSet()
Copia(data, ventas.size, ventas.count { it.id !in existentes })
}
internal suspend fun unirCopia(context: Context, data: JSONObject) = withContext(Dispatchers.IO) {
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
internal suspend fun importBackup(context: Context, data: JSONObject) = withContext(Dispatchers.IO) {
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
@Composable
internal fun PasswordDialog(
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
internal fun compartirCopia(context: Context, texto: String) {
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
