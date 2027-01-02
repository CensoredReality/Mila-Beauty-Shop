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
import androidx.room.withTransaction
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

/**
 * Claves que una copia nunca lleva ni cambia: la seguridad del teléfono y las tarjetas.
 * Así, restaurar una copia no puede apagar el bloqueo de la app ni borrar las tarjetas.
 */
internal val CLAVES_PROTEGIDAS = setOf(
"cards_json", "lock", "lock_timeout", "bloquear_capturas", "privacy", "welcomed",
"copia_auto_dia", "last_backup", "last_prompt", "traspaso_device_id"
)

/** Tamaño máximo de un archivo de copia, para no llenar la memoria del teléfono */
internal const val MAX_BYTES_COPIA = 20_000_000

/** Lee un texto por partes y corta si pasa del máximo */
internal fun leerTextoConLimite(entrada: java.io.InputStream, max: Int = MAX_BYTES_COPIA): String {
val salida = java.io.ByteArrayOutputStream()
val buffer = ByteArray(8192)
while (true) {
val n = entrada.read(buffer)
if (n < 0) break
require(salida.size() + n <= max) { "Archivo demasiado grande" }
salida.write(buffer, 0, n)
}
return salida.toString(Charsets.UTF_8)
}

/** Todo el contenido de la copia, sin cifrar */
private suspend fun jsonDeCopia(context: Context): String = withContext(Dispatchers.IO) {
val data = JSONObject()
context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all.forEach { (k, v) ->
if (k != "sales_json" && k !in CLAVES_PROTEGIDAS) data.put(k, v)
}
val db = AppDatabase.get(context)
data.put("sales", salesToJson(db.sales().all()))
data.put("products", productsToJson(db.products().all()))
data.put("pedidos", pedidosToJson(db.pedidos().all()))
data.put("notas", notasToJson(db.notas().all()))
data.put("clientes", clientesToJson(db.clientes().all()))
// La huella permite detectar si la copia llegó dañada o incompleta al abrirla
JSONObject()
.put("app", "MiNegocioBelleza")
.put("data", data)
.put("checksum", sha256Texto(data.toString()))
.toString()
}

/** Texto de la copia listo para guardar; cifrado si hay contraseña */
internal suspend fun textoCopia(context: Context, clave: String): String {
val json = jsonDeCopia(context)
return if (clave.isNotBlank()) cifrarTexto(json, clave) else json
}

internal suspend fun exportBackup(context: Context, uri: Uri, clave: String): String {
val texto = textoCopia(context, clave)
withContext(Dispatchers.IO) {
context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(texto.toByteArray()) }
}
return texto
}

// ---------- Copia automática: una por día, dentro de la app ----------

/** Copias automáticas que se conservan; las más viejas se borran solas */
internal const val DIAS_COPIAS_AUTO = 7

/** Día de la última copia automática guardada */
internal const val CLAVE_ULTIMA_AUTO = "copia_auto_dia"

/** Carpeta privada de la app: nadie fuera de ella puede abrir estas copias */
internal fun carpetaCopiasAuto(context: Context): File =
File(File(context.filesDir, "copias"), "auto").apply { mkdirs() }

/** Nombre de la copia automática de un momento dado */
internal fun nombreCopiaAuto(ms: Long): String =
"auto-" + SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date(ms)) + ".json"

/** Día (yyyy-MM-dd) de una copia automática; vacío si el nombre no es de una copia */
internal fun diaDeCopiaAuto(nombre: String): String =
if (nombre.startsWith("auto-") && nombre.length >= 20) nombre.substring(5, 15) else ""

/** Etiqueta corta de una copia automática, para la lista del panel */
internal fun etiquetaCopiaAuto(nombre: String, hoyDia: String): String {
val dia = diaDeCopiaAuto(nombre)
if (dia.isBlank()) return nombre
val hora = nombre.substring(16, 18) + ":" + nombre.substring(18, 20)
val partes = dia.split("-")
if (partes.size != 3) return "$dia, $hora"
val fecha = "${partes[2]}/${partes[1]}/${partes[0]}"
return if (dia == hoyDia) "Hoy, $hora" else "$fecha, $hora"
}

/** Verdadero si toca guardar la copia automática de hoy: basta con que haya datos relevantes y no se haya copiado ya hoy */
internal fun tocaCopiaAuto(ultimaDia: String?, hoy: String, hayDatos: Boolean): Boolean =
hayDatos && ultimaDia != hoy

/** Nombres que sobran: se borran para dejar solo las [conservar] más nuevas */
internal fun copiasAutoSobrantes(nombres: List<String>, conservar: Int = DIAS_COPIAS_AUTO): List<String> =
if (conservar <= 0) emptyList() else nombres.sortedDescending().drop(conservar)

/** Copias automáticas guardadas, de la más nueva a la más vieja */
internal fun copiasAuto(context: Context): List<File> =
(carpetaCopiasAuto(context).listFiles() ?: emptyArray())
.filter { it.isFile && diaDeCopiaAuto(it.name).isNotEmpty() }
.sortedByDescending { it.name }

/** Guarda la copia de hoy y borra las sobrantes. Devuelve el archivo, o null si falló */
internal suspend fun guardarCopiaAuto(context: Context): File? = withContext(Dispatchers.IO) {
runCatching {
val ahora = System.currentTimeMillis()
val carpeta = carpetaCopiasAuto(context)
val file = File(carpeta, nombreCopiaAuto(ahora))
file.writeText(textoCopia(context, ""), Charsets.UTF_8)
context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
.putString(CLAVE_ULTIMA_AUTO, diaDeCopiaAuto(file.name))
.apply()
copiasAutoSobrantes(carpeta.listFiles()?.map { it.name } ?: emptyList())
.forEach { File(carpeta, it).delete() }
file
}.getOrNull()
}

/** Une una copia automática con los datos actuales: no borra nada */
internal suspend fun restaurarCopiaAuto(context: Context, archivo: File): Boolean = withContext(Dispatchers.IO) {
runCatching {
val texto = archivo.inputStream().use { leerTextoConLimite(it) }
unirCopia(context, abrirCopia(texto, null))
true
}.getOrDefault(false)
}
internal fun abrirCopia(texto: String, clave: String?): JSONObject {
val raw = JSONObject(texto)
val json = if (raw.optBoolean("cifrado")) {
require(!clave.isNullOrEmpty()) { "Falta la contraseña" }
JSONObject(descifrarTexto(raw, clave))
} else raw
require(json.getString("app") == "MiNegocioBelleza")
val data = json.getJSONObject("data")
// Las copias nuevas traen huella; las viejas no la traen y se abren igual
val huella = json.optString("checksum")
if (huella.isNotEmpty()) {
require(huella == sha256Texto(data.toString())) { "La copia está dañada" }
}
return data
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
val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
val ventas = ventasDe(data)
// Todo se une en una sola transacción: o entra completo, o no entra nada
db.withTransaction {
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
if (data.has("clientes")) {
// Un cliente se reconoce por su nombre: si ya está en el teléfono, no se toca
val dao = db.clientes()
val existentes = dao.all().map { it.nombreNorm }.toSet()
clientesFromJson(data.getJSONArray("clientes"))
.filter { it.nombreNorm !in existentes }
.forEach { dao.save(it) }
}
// Abonos: fusionar por id sin duplicar
if (data.has(CLAVE_ABONOS)) {
val actualesAbonos = leerAbonos(prefs)
val idsAbonos = actualesAbonos.map { it.id }.toSet()
val nuevosAbonos = abonosDesdeJson(data.getString(CLAVE_ABONOS)).filter { it.id !in idsAbonos }
prefs.edit().putString(CLAVE_ABONOS, abonosAJson(actualesAbonos + nuevosAbonos)).apply()
}
// Cierres: fusionar por day
if (data.has(CLAVE_CIERRES_HISTORIAL)) {
val actualesCierres = leerCierresHistorial(prefs)
val days = actualesCierres.map { it.day }.toSet()
val nuevosCierres = cierresDesdeJson(data.getString(CLAVE_CIERRES_HISTORIAL)).filter { it.day !in days }
val fusion = (actualesCierres.filter { it.day !in nuevosCierres.map { c -> c.day } } + nuevosCierres)
.sortedByDescending { it.day }.take(MAX_CIERRES_HISTORIAL)
prefs.edit().putString(CLAVE_CIERRES_HISTORIAL, cierresAJson(fusion)).apply()
}
}
VentasWidget.actualizar(context)
}
/** Escribe un valor de preferencias con su tipo real */
private fun ponerEnEditor(editor: android.content.SharedPreferences.Editor, k: String, v: Any?) {
when (v) {
is String -> editor.putString(k, v)
is Boolean -> editor.putBoolean(k, v)
is Int -> editor.putInt(k, v)
is Long -> editor.putLong(k, v)
is Float -> editor.putFloat(k, v)
is Set<*> -> @Suppress("UNCHECKED_CAST") editor.putStringSet(k, v as Set<String>)
}
}
internal suspend fun importBackup(context: Context, data: JSONObject) = withContext(Dispatchers.IO) {
val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
val db = AppDatabase.get(context)
// Foto completa de lo actual: sirve para deshacer si algo falla a mitad de camino
val prefsAntes = prefs.all.toMap()
val salesAntes = db.sales().all()
val productsAntes = db.products().all()
val pedidosAntes = db.pedidos().all()
val notasAntes = db.notas().all()
val clientesAntes = db.clientes().all()
if (!data.has("sales") && !data.has("sales_json")) {
    throw IllegalStateException("La copia no contiene ventas")
}
val sales = ventasDe(data)
if (data.has("sales")) {
    val arr = data.getJSONArray("sales")
    if (sales.size != arr.length()) throw IllegalStateException("La copia tiene ventas ilegibles")
} else if (data.has("sales_json")) {
    val arr = org.json.JSONArray(data.getString("sales_json"))
    if (sales.size != arr.length()) throw IllegalStateException("La copia tiene ventas ilegibles")
}
val products = if (data.has("products")) productsFromJson(data.getJSONArray("products")) else null
val pedidos = if (data.has("pedidos")) pedidosFromJson(data.getJSONArray("pedidos")) else null
val notas = if (data.has("notas")) notasFromJson(data.getJSONArray("notas")) else null
val clientes = if (data.has("clientes")) clientesFromJson(data.getJSONArray("clientes")) else null
val viejosRecordatorios = JSONArray(prefs.getString("reminders_json", "[]"))
// Valores actuales de las claves protegidas: se devuelven después de limpiar
val protegidas = prefsAntes.filterKeys { it in CLAVES_PROTEGIDAS }
val editor = prefs.edit().clear()
protegidas.forEach { (k, v) -> ponerEnEditor(editor, k, v) }
data.keys().forEach { k ->
if (k in CLAVES_PROTEGIDAS || k == "sales" || k == "sales_json" || k == "products" || k == "pedidos" || k == "notas" || k == "clientes") return@forEach
if (k == CLAVE_CIERRES_HISTORIAL) {
  val recortado = cierresAJson(cierresDesdeJson(data.getString(k)).sortedByDescending { it.day }.take(MAX_CIERRES_HISTORIAL))
  editor.putString(k, recortado)
} else {
  ponerEnEditor(editor, k, data.get(k))
}
}
editor.putBoolean("room_migrated", true)
try {
// Las tablas se reemplazan juntas: si una falla, no se cambia ninguna
db.withTransaction {
db.sales().replaceAll(sales)
products?.let { db.products().replaceAll(it) }
pedidos?.let { db.pedidos().replaceAll(it) }
notas?.let { db.notas().replaceAll(it) }
clientes?.let { db.clientes().replaceAll(it) }
}
// Los ajustes se guardan después; si no se pueden guardar, se deshace todo lo anterior
check(editor.commit())
} catch (e: Exception) {
runCatching {
val atras = prefs.edit().clear()
prefsAntes.forEach { (k, v) -> ponerEnEditor(atras, k, v) }
atras.commit()
}
runCatching {
db.withTransaction {
db.sales().replaceAll(salesAntes)
db.products().replaceAll(productsAntes)
db.pedidos().replaceAll(pedidosAntes)
db.notas().replaceAll(notasAntes)
db.clientes().replaceAll(clientesAntes)
}
}
throw e
}
for (i in 0 until viejosRecordatorios.length()) {
AlarmHelper.cancel(context, viejosRecordatorios.getJSONObject(i).getLong("id"))
}
AlarmHelper.rescheduleAll(context)
CierreAviso.programar(context)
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
dir.listFiles()?.forEach { if (it.isFile) it.delete() }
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
