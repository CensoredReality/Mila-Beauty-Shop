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
import androidx.compose.ui.text.style.TextOverflow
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
@Composable
private fun OpcionRespaldo(
icono: ImageVector,
titulo: String,
texto: String,
onClick: () -> Unit
) {
VendiCard(modifier = Modifier.fillMaxWidth(), onClick = onClick, shape = RoundedCornerShape(16.dp)) {
Row(
modifier = Modifier.fillMaxWidth().padding(14.dp),
verticalAlignment = Alignment.CenterVertically,
horizontalArrangement = Arrangement.spacedBy(12.dp)
) {
Icon(icono, null, tint = MaterialTheme.colorScheme.primary)
Column(Modifier.weight(1f)) {
Text(titulo, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
Text(texto, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
}
}
}
@Composable
fun BackupButton(onExportar: () -> Unit = {}, onTraspaso: () -> Unit = {}) {
val context = LocalContext.current
var menu by remember { mutableStateOf(false) }
var show by remember { mutableStateOf(false) }
var late by remember { mutableStateOf(false) }
var copia by remember { mutableStateOf<Copia?>(null) }
var textoCifrado by remember { mutableStateOf<String?>(null) }
var errorClave by remember { mutableStateOf(false) }
var intentosClave by remember { mutableStateOf(0) }
var pidiendoClave by remember { mutableStateOf(false) }
var pidiendoConfirmacionSinClave by remember { mutableStateOf(false) }
var textoParaCompartir by remember { mutableStateOf<String?>(null) }
var claveGuardar by remember { mutableStateOf("") }
var restaurando by remember { mutableStateOf<File?>(null) }
var copiaPorReemplazar by remember { mutableStateOf<Copia?>(null) }
val scope = rememberCoroutineScope()
val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
fun today() = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
LaunchedEffect(Unit) {
// En modo demo no se piden copias: los datos son de prueba
if (Demo.activo) return@LaunchedEffect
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
val texto = runCatching {
withContext(Dispatchers.IO) {
context.contentResolver.openInputStream(uri)?.use { leerTextoConLimite(it) }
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
val interaccion = remember { MutableInteractionSource() }
val presionado by interaccion.collectIsPressedAsState()
val escalaPress by animateFloatAsState(
targetValue = if (presionado) 0.86f else 1f,
animationSpec = tween(55, easing = FastOutSlowInEasing),
label = "respaldoEscalaPress"
)
val caidaPress by animateFloatAsState(
targetValue = if (presionado) 2f else 0f,
animationSpec = tween(55, easing = FastOutSlowInEasing),
label = "respaldoCaidaPress"
)
val escalaTap = remember { Animatable(1f) }
val caidaTap = remember { Animatable(0f) }
var animando by remember { mutableStateOf(false) }
IconButton(
interactionSource = interaccion,
onClick = {
menu = true
if (!animando) {
animando = true
scope.launch {
try {
launch { escalaTap.animateTo(0.85f, tween(45, easing = FastOutSlowInEasing)) }
caidaTap.animateTo(3f, tween(45, easing = FastOutSlowInEasing))
launch { escalaTap.animateTo(1f, tween(90, easing = FastOutSlowInEasing)) }
caidaTap.animateTo(0f, tween(90, easing = FastOutSlowInEasing))
} finally {
animando = false
}
}
}
}
) {
Icon(
Icons.Default.Backup,
"Copia de seguridad",
tint = MaterialTheme.colorScheme.primary,
modifier = Modifier.graphicsLayer {
val s = minOf(escalaPress, escalaTap.value)
scaleX = s
scaleY = s
translationY = maxOf(caidaPress, caidaTap.value).dp.toPx()
}
)
}
if (menu) {
VendiSheet(
title = "Copia de seguridad",
onDismiss = { menu = false }
) {
Text(
"Elige qué quieres hacer.",
color = MaterialTheme.colorScheme.onSurfaceVariant
)
OpcionRespaldo(
Icons.Default.Backup,
"Copia de seguridad",
"Guardar o restaurar todos tus datos."
) {
if (Demo.activo) toast("El Modo demo no guarda copias de seguridad")
else { menu = false; late = false; show = true }
}
OpcionRespaldo(
Icons.Default.Share,
"Exportar ventas (Excel)",
"Comparte tus ventas en un archivo que abre Excel."
) { menu = false; onExportar() }
OpcionRespaldo(
Icons.Default.Share,
"Compartir copia en la nube",
"Crea una copia y la comparte con Drive, correo u otra app."
) {
if (Demo.activo) toast("El Modo demo no guarda copias de seguridad")
else {
menu = false
scope.launch {
val texto = textoCopia(context, "")
compartirCopia(context, texto)
}
}
}
OpcionRespaldo(
Icons.Default.SwapHoriz,
"Traspaso rápido (sin conexión)",
"Pasa ventas, catálogo y pedidos a otro teléfono."
) {
if (Demo.activo) toast("El Modo demo no pasa datos a otro teléfono")
else { menu = false; onTraspaso() }
}
}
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
append(" crea un archivo con tus ventas, catálogo, pedidos, clientes y ajustes. Te recomendamos ponerle una contraseña para que nadie más pueda leerlo. Tus tarjetas no van en la copia: siguen solo en este teléfono.\n\n")
withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Restaurar") }
append(" te pedirá la contraseña (si la tiene) y después si quieres unir la copia con tus datos o reemplazarlos.")
},
color = MaterialTheme.colorScheme.onSurfaceVariant
)
val hoy = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
val copias = remember(show) { copiasAuto(context) }
HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
Text(
"Copia automática",
fontWeight = FontWeight.Bold,
color = MaterialTheme.colorScheme.onSurface
)
if (copias.isEmpty()) {
Text(
"Vendí guarda una copia por día dentro de la app, sin que tengas que hacer nada. Todavía no hay ninguna: aparece cuando abres la app con ventas anotadas.",
fontSize = 12.sp,
color = MaterialTheme.colorScheme.onSurfaceVariant
)
} else {
Text(
"Una por día, dentro de la app. Se guardan las últimas ${DIAS_COPIAS_AUTO}. " +
"Sirven si te equivocas con los datos, pero se pierden si pierdes el teléfono o borras la app. " +
"Guarda una copia fuera al menos una vez al mes con el botón Guardar.",
fontSize = 12.sp,
color = MaterialTheme.colorScheme.onSurfaceVariant
)
copias.forEach { archivo ->
Row(
modifier = Modifier.fillMaxWidth(),
verticalAlignment = Alignment.CenterVertically
) {
Text(
"Copia del ${etiquetaCopiaAuto(archivo.name, hoy)}",
fontSize = 13.sp,
color = MaterialTheme.colorScheme.onSurface,
modifier = Modifier.weight(1f),
maxLines = 1,
overflow = TextOverflow.Ellipsis
)
TextButton(onClick = { restaurando = archivo }) { Text("Restaurar") }
}
}
}
}
}
restaurando?.let { archivo ->
val hoyDia = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
AlertDialog(
onDismissRequest = { restaurando = null },
title = { Text("¿Restaurar esta copia?") },
text = {
Text(
"Copia del ${etiquetaCopiaAuto(archivo.name, hoyDia)}. Se agregan las ventas, productos, pedidos y notas que falten. Lo que ya tienes no cambia."
)
},
confirmButton = {
TextButton({
restaurando = null
scope.launch {
val ok = restaurarCopiaAuto(context, archivo)
toast(if (ok) "Copia restaurada ✓" else "No se pudo restaurar la copia")
}
}) { Text("Restaurar") }
},
dismissButton = { TextButton({ restaurando = null }) { Text("Cancelar") } }
)
}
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
otraTexto = "Sin contraseña (aviso)",
onOtra = {
pidiendoClave = false
pidiendoConfirmacionSinClave = true
}
)
if (pidiendoConfirmacionSinClave) {
    AlertDialog(
        onDismissRequest = { pidiendoConfirmacionSinClave = false },
        title = { Text("Copia sin contraseña") },
        text = { Text("La copia quedará legible por cualquiera que la reciba. ¿Continuar sin contraseña?") },
        confirmButton = {
            TextButton({
                claveGuardar = ""
                pidiendoConfirmacionSinClave = false
                save.launch("MiNegocio-copia-${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.json")
            }) { Text("Continuar") }
        },
        dismissButton = { TextButton({ pidiendoConfirmacionSinClave = false }) { Text("Cancelar") } }
    )
}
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
copiaPorReemplazar = c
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
copiaPorReemplazar?.let { c ->
AlertDialog(
onDismissRequest = { copiaPorReemplazar = null },
title = { Text("¿Reemplazar todos tus datos?") },
text = {
Text(
"Se borrarán tus ventas, catálogo, pedidos, notas y clientes actuales, y se pondrán los de la copia (${c.total} ventas). " +
"Tus tarjetas y tu bloqueo no cambian. Esta acción no se puede deshacer."
)
},
confirmButton = {
TextButton({
val datos = c.data
copiaPorReemplazar = null
scope.launch {
runCatching { importBackup(context, datos) }
.onSuccess { toast("Datos reemplazados ✓"); (context as? Activity)?.recreate() }
.onFailure { toast("No se pudo reemplazar") }
}
}) { Text("Reemplazar", color = MaterialTheme.colorScheme.error) }
},
dismissButton = { TextButton({ copiaPorReemplazar = null }) { Text("Cancelar") } }
)
}
}
