package com.minegociobelleza

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

private const val PREFS = "belleza_prefs"

enum class TransferScope { DELTA_SINCE_LAST_CUT, TODAY, FULL_HISTORY }

data class TransferManifest(
    val schemaVersion: Int = 1,
    val deviceId: String,
    val exportedAt: Long,
    val rangeFrom: String?,
    val rangeTo: String?,
    val salesCount: Int,
    val ratesSnapshotCount: Int = 0,
    val checksum: String
)

data class ImportPreview(
    val manifest: TransferManifest,
    val newCount: Int,
    val duplicateCount: Int,
    val sales: List<LocalSale>,
    val ratesSnapshot: Map<String, String>
)

private fun sha256(text: String): String {
    val md = MessageDigest.getInstance("SHA-256")
    return md.digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
}

private fun comprimir(texto: String): ByteArray {
    val bos = ByteArrayOutputStream()
    GZIPOutputStream(bos).use { it.write(texto.toByteArray(Charsets.UTF_8)) }
    return bos.toByteArray()
}

private fun descomprimir(bytes: ByteArray): String {
    return GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes().decodeToString() }
}

private fun deviceId(context: Context): String =
    android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.ANDROID_ID)
        ?: UUID.randomUUID().toString()

private fun scopeDateKeys(scope: TransferScope, context: Context): Pair<String?, String?> {
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    return when (scope) {
        TransferScope.TODAY -> today to today
        TransferScope.FULL_HISTORY -> null to null
        TransferScope.DELTA_SINCE_LAST_CUT -> {
            val lastCut = prefs.getString("last_transfer_cut", null)
            lastCut to today
        }
    }
}

private suspend fun exportarTraspaso(
    context: Context,
    scope: TransferScope,
    clave: String
): Pair<String, TransferManifest> = withContext(Dispatchers.IO) {
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val db = AppDatabase.get(context)
    val (from, to) = scopeDateKeys(scope, context)
    val allSales = db.sales().all()
    val filtered = allSales.filter { s ->
        (from == null || s.dateKey >= from) && (to == null || s.dateKey <= to)
    }
    val ratesSnapshot = mapOf(
        "rate" to (prefs.getString("rate", "") ?: ""),
        "rateUsd" to (prefs.getString("rateUsd", "") ?: "")
    )
    val data = JSONObject()
    data.put("sales", salesToJson(filtered))
    data.put("rates", JSONObject(ratesSnapshot))
    val json = JSONObject()
        .put("app", "Vendi")
        .put("data", data)
        .toString()
    val checksum = sha256(json)
    val manifest = TransferManifest(
        deviceId = deviceId(context),
        exportedAt = System.currentTimeMillis(),
        rangeFrom = from,
        rangeTo = to,
        salesCount = filtered.size,
        ratesSnapshotCount = ratesSnapshot.size,
        checksum = checksum
    )
    val manifestJson = JSONObject().apply {
        put("schemaVersion", manifest.schemaVersion)
        put("deviceId", manifest.deviceId)
        put("exportedAt", manifest.exportedAt)
        put("rangeFrom", manifest.rangeFrom ?: "")
        put("rangeTo", manifest.rangeTo ?: "")
        put("salesCount", manifest.salesCount)
        put("ratesSnapshotCount", manifest.ratesSnapshotCount)
        put("checksum", manifest.checksum)
    }
    val fullJson = JSONObject()
        .put("app", "Vendi")
        .put("manifest", manifestJson)
        .put("data", data)
        .put("checksum", checksum)
        .toString()
    val texto = if (clave.isNotBlank()) {
        val comprimido = comprimir(fullJson)
        val b64 = android.util.Base64.encodeToString(comprimido, android.util.Base64.NO_WRAP)
        cifrarTexto(b64, clave)
    } else {
        fullJson
    }
    texto to manifest
}

private suspend fun leerTraspaso(
    context: Context,
    texto: String,
    clave: String?
): ImportPreview = withContext(Dispatchers.IO) {
    val raw = JSONObject(texto)
    val json = if (raw.optBoolean("cifrado")) {
        require(!clave.isNullOrEmpty()) { "Falta la contrasena" }
        val b64 = descifrarTexto(raw, clave)
        val comprimido = android.util.Base64.decode(b64, android.util.Base64.NO_WRAP)
        descomprimir(comprimido)
    } else texto
    val root = JSONObject(json)
    require(root.getString("app") == "Vendi")
    val manifestJson = root.getJSONObject("manifest")
    val manifest = TransferManifest(
        schemaVersion = manifestJson.optInt("schemaVersion", 1),
        deviceId = manifestJson.getString("deviceId"),
        exportedAt = manifestJson.getLong("exportedAt"),
        rangeFrom = manifestJson.optString("rangeFrom").ifBlank { null },
        rangeTo = manifestJson.optString("rangeTo").ifBlank { null },
        salesCount = manifestJson.getInt("salesCount"),
        ratesSnapshotCount = manifestJson.optInt("ratesSnapshotCount", 0),
        checksum = manifestJson.getString("checksum")
    )
    val data = root.getJSONObject("data")
    val recomputed = sha256(JSONObject().put("app", "Vendi").put("data", data).toString())
    require(recomputed == manifest.checksum) { "Checksum no coincide" }
    val sales = salesFromJson(data.getJSONArray("sales"))
    val ratesObj = data.optJSONObject("rates")
    val ratesSnapshot = mutableMapOf<String, String>()
    ratesObj?.keys()?.forEach { k -> ratesSnapshot[k] = ratesObj.optString(k) }
    val existentes = AppDatabase.get(context).sales().all().map { it.id }.toSet()
    val newCount = sales.count { it.id !in existentes }
    val duplicateCount = sales.size - newCount
    ImportPreview(manifest, newCount, duplicateCount, sales, ratesSnapshot)
}

private suspend fun unirTraspaso(context: Context, preview: ImportPreview) = withContext(Dispatchers.IO) {
    val db = AppDatabase.get(context)
    val existentes = db.sales().all().map { it.id }.toSet()
    db.sales().insertAll(preview.sales.filter { it.id !in existentes })
    VentasWidget.actualizar(context)
}

private suspend fun reemplazarTraspaso(context: Context, preview: ImportPreview): Boolean = withContext(Dispatchers.IO) {
    val db = AppDatabase.get(context)
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val backup = JSONObject()
    backup.put("sales", salesToJson(db.sales().all()))
    prefs.edit().putString("transfer_backup", backup.toString()).apply()
    return@withContext try {
        db.sales().replaceAll(preview.sales)
        VentasWidget.actualizar(context)
        true
    } catch (e: Exception) {
        val b = prefs.getString("transfer_backup", null)
        if (b != null) {
            val data = JSONObject(b)
            val sales = salesFromJson(data.getJSONArray("sales"))
            db.sales().replaceAll(sales)
        }
        false
    }
}

@Composable
fun TraspasoRapidoSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var etapa by remember { mutableStateOf(1) }
    var rol by remember { mutableStateOf<String?>(null) }
    var metodo by remember { mutableStateOf("qr") }
    var scopeSel by remember { mutableStateOf(TransferScope.DELTA_SINCE_LAST_CUT) }
    var clave by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<ImportPreview?>(null) }
    var progreso by remember { mutableStateOf(0f) }
    var bytesInfo by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var cargando by remember { mutableStateOf(false) }
    var qrTextoEnviar by remember { mutableStateOf<String?>(null) }
    var mostrarQrEnviar by remember { mutableStateOf(false) }
    var mostrarQrRecibir by remember { mutableStateOf(false) }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) scope.launch {
            cargando = true
            progreso = 0f
            runCatching {
                val (texto, manifest) = exportarTraspaso(context, scopeSel, clave)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(texto.toByteArray()) }
                }
                progreso = 1f
                bytesInfo = "${manifest.salesCount} ventas"
                etapa = 2
            }.onFailure { error = it.message ?: "Error al generar el paquete" }
            cargando = false
        }
    }

    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            cargando = true
            error = null
            runCatching {
                val texto = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                        ?: error("No se pudo abrir el archivo")
                }
                val p = leerTraspaso(context, texto, clave.ifBlank { null })
                preview = p
                etapa = 3
            }.onFailure { error = it.message ?: "Archivo no valido" }
            cargando = false
        }
    }

    Box {
    VendiSheet(
        title = "Traspaso rapido",
        onDismiss = onDismiss
    ) {
        when (etapa) {
            1 -> {
                Text("Elige que quieres hacer", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = rol == "enviar", onClick = { rol = "enviar" }, label = { Text("Enviar caja") })
                    FilterChip(selected = rol == "recibir", onClick = { rol = "recibir" }, label = { Text("Recibir caja") })
                }
                if (rol != null) {
                    Spacer(Modifier.height(8.dp))
                    Text("Metodo", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = metodo == "qr", onClick = { metodo = "qr" }, label = { Text("QR (sin contacto)") })
                        FilterChip(selected = metodo == "archivo", onClick = { metodo = "archivo" }, label = { Text("Archivo") })
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (rol == "enviar") {
                    Text("Alcance", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = scopeSel == TransferScope.DELTA_SINCE_LAST_CUT, onClick = { scopeSel = TransferScope.DELTA_SINCE_LAST_CUT }, label = { Text("Desde ultimo corte") })
                        FilterChip(selected = scopeSel == TransferScope.TODAY, onClick = { scopeSel = TransferScope.TODAY }, label = { Text("Hoy") })
                        FilterChip(selected = scopeSel == TransferScope.FULL_HISTORY, onClick = { scopeSel = TransferScope.FULL_HISTORY }, label = { Text("Todo") })
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = clave, onValueChange = { clave = it },
                        label = { Text("Contrasena (opcional)") }, singleLine = true,
                        shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    if (metodo == "archivo") {
                        PrimaryActionButton(
                            text = "Generar paquete",
                            enabled = !cargando,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { saveLauncher.launch("traspaso-${SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date())}.vendi") }
                        )
                    } else {
                        PrimaryActionButton(
                            text = "Mostrar QR",
                            enabled = !cargando,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                scope.launch {
                                    cargando = true
                                    runCatching {
                                        val (texto, _) = exportarTraspaso(context, scopeSel, clave)
                                        dividirEnChunks(texto)
                                        qrTextoEnviar = texto
                                        mostrarQrEnviar = true
                                    }.onFailure { error = it.message ?: "Error al generar el QR" }
                                    cargando = false
                                }
                            }
                        )
                    }
                } else if (rol == "recibir") {
                    if (metodo == "archivo") {
                        Text("Abre un archivo .vendi para importar.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = clave, onValueChange = { clave = it },
                            label = { Text("Contrasena (si tiene)") }, singleLine = true,
                            shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(12.dp))
                        PrimaryActionButton(
                            text = "Abrir archivo .vendi",
                            enabled = !cargando,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { openLauncher.launch(arrayOf("*/*")) }
                        )
                    } else {
                        Text("Escanea los QR del emisor con la camara.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = clave, onValueChange = { clave = it },
                            label = { Text("Contrasena (si tiene)") }, singleLine = true,
                            shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(12.dp))
                        PrimaryActionButton(
                            text = "Abrir camara para escanear QR",
                            enabled = !cargando,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { mostrarQrRecibir = true }
                        )
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                if (cargando) {
                    Spacer(Modifier.height(8.dp))
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
            }
            2 -> {
                Text("Paquete generado", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                Spacer(Modifier.height(8.dp))
                Text(bytesInfo, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(120.dp)) {
                    CircularProgressIndicator(progress = { progreso }, modifier = Modifier.fillMaxSize(), strokeWidth = 8.dp)
                    Text("${(progreso * 100).toInt()}%", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(16.dp))
                TextButton(onClick = { etapa = 1; progreso = 0f }) { Text("Volver") }
            }
            3 -> {
                val p = preview
                if (p != null) {
                    Text("Paquete de ${p.manifest.deviceId.take(8)}", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                    Text("Exportado: ${SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(Date(p.manifest.exportedAt))}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Card(modifier = Modifier.weight(1f)) {
                            Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${p.newCount}", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text("Nuevas", fontSize = 12.sp)
                            }
                        }
                        Card(modifier = Modifier.weight(1f)) {
                            Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${p.duplicateCount}", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
                                Text("Duplicadas", fontSize = 12.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Rango: ${p.manifest.rangeFrom ?: "todo"} a ${p.manifest.rangeTo ?: "todo"}", fontSize = 13.sp)
                    Spacer(Modifier.height(16.dp))
                    PrimaryActionButton(
                        text = "Unir sin perder mi caja",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            scope.launch {
                                runCatching { unirTraspaso(context, p) }
                                    .onSuccess { Toast.makeText(context, "Ventas unidas", Toast.LENGTH_SHORT).show(); onDismiss() }
                                    .onFailure { Toast.makeText(context, "Error al unir", Toast.LENGTH_SHORT).show() }
                            }
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val ok = reemplazarTraspaso(context, p)
                                if (ok) {
                                    Toast.makeText(context, "Caja reemplazada", Toast.LENGTH_SHORT).show()
                                    (context as? Activity)?.recreate()
                                } else {
                                    Toast.makeText(context, "Error al reemplazar, se restauro el respaldo", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Reemplazar caja actual", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
    if (mostrarQrEnviar && qrTextoEnviar != null) {
        QrEmisorSheet(texto = qrTextoEnviar!!, onDismiss = { mostrarQrEnviar = false })
    }
    if (mostrarQrRecibir) {
        QrReceptorSheet(
            onResult = { texto ->
                mostrarQrRecibir = false
                scope.launch {
                    cargando = true
                    runCatching {
                        val p = leerTraspaso(context, texto, clave.ifBlank { null })
                        preview = p
                        etapa = 3
                    }.onFailure { error = it.message ?: "QR no valido" }
                    cargando = false
                }
            },
            onDismiss = { mostrarQrRecibir = false }
        )
    }
    }
}
