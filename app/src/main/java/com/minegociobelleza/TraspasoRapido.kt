package com.minegociobelleza

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.security.MessageDigest
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

enum class TransferScope {
    DELTA_SINCE_LAST_CUT,
    TODAY,
    FULL_HISTORY
}
data class TransferManifest(
    val id: String,
    val scope: TransferScope,
    val createdAtMillis: Long,
    val fromExclusiveId: Long,
    val throughId: Long,
    val salesCount: Int
)

data class ImportPreview(
    val manifest: TransferManifest,
    val sales: List<LocalSale>,
    val newCount: Int,
    val duplicateCount: Int
)

data class ExportedTransfer(
    val manifest: TransferManifest,
    val bytes: ByteArray
)

private const val TRANSFER_APP = "MiNegocioBelleza"
private const val TRANSFER_TYPE = "vendi-transfer"
private const val TRANSFER_VERSION = 1
private const val MAX_TRANSFER_BYTES = 64 * 1024 * 1024
private const val MAX_DECOMPRESSED_BYTES = 32 * 1024 * 1024

@OptIn(ExperimentalEncodingApi::class)
fun exportarTraspaso(
    sales: List<LocalSale>,
    scope: TransferScope,
    lastCutId: Long,
    password: String,
    todayKey: String,
    nowMillis: Long = System.currentTimeMillis()
): ExportedTransfer {
    require(password.length >= 6) { "La contraseña debe tener al menos 6 caracteres." }
    require(sales.map { it.transferUuid }.distinct().size == sales.size) {
        "Hay ventas con identificadores de traspaso duplicados."
    }
    sales.forEach(::validateTransferUuid)

    val selected = when (scope) {
        TransferScope.DELTA_SINCE_LAST_CUT -> sales.filter { it.id > lastCutId }
        TransferScope.TODAY -> sales.filter { it.dateKey == todayKey }
        TransferScope.FULL_HISTORY -> sales
    }
    val throughId = sales.maxOfOrNull { it.id } ?: lastCutId
    val manifest = TransferManifest(
        id = UUID.randomUUID().toString(),
        scope = scope,
        createdAtMillis = nowMillis,
        fromExclusiveId = if (scope == TransferScope.DELTA_SINCE_LAST_CUT) lastCutId else 0L,
        throughId = throughId,
        salesCount = selected.size
    )
    val content = JSONObject()
        .put("manifest", manifest.toJson())
        .put("sales", salesToJson(selected))
        .toString()
        .toByteArray(Charsets.UTF_8)
    val compressed = ByteArrayOutputStream().use { output ->
        GZIPOutputStream(output).use { it.write(content) }
        output.toByteArray()
    }
    val encrypted = cifrarTexto(
        JSONObject()
            .put("app", TRANSFER_APP)
            .put("data", JSONObject().put("compressed", Base64.Default.encode(compressed)))
            .toString(),
        password
    )
    val checksum = sha256(encrypted.toByteArray(Charsets.UTF_8))
    val envelope = JSONObject()
        .put("app", TRANSFER_APP)
        .put("type", TRANSFER_TYPE)
        .put("version", TRANSFER_VERSION)
        .put("manifest", manifest.toJson())
        .put("checksum", checksum)
        .put("payload", encrypted)
        .toString()
        .toByteArray(Charsets.UTF_8)
    require(envelope.size <= MAX_TRANSFER_BYTES) { "El archivo de traspaso es demasiado grande." }
    return ExportedTransfer(manifest, envelope)
}

@OptIn(ExperimentalEncodingApi::class)
fun leerTraspaso(
    bytes: ByteArray,
    password: String,
    existingSales: List<LocalSale>
): ImportPreview {
    require(bytes.isNotEmpty() && bytes.size <= MAX_TRANSFER_BYTES) { "El archivo está vacío o es demasiado grande." }
    val envelope = JSONObject(bytes.toString(Charsets.UTF_8))
    require(envelope.optString("app") == TRANSFER_APP && envelope.optString("type") == TRANSFER_TYPE) {
        "El archivo no es un traspaso de Vendí."
    }
    require(envelope.optInt("version") == TRANSFER_VERSION) { "La versión del archivo no es compatible." }
    val encrypted = envelope.getString("payload")
    require(sha256(encrypted.toByteArray(Charsets.UTF_8)) == envelope.getString("checksum")) {
        "El archivo está dañado o fue modificado."
    }

    val encryptedData = abrirCopia(encrypted, password)
    val compressed = Base64.Default.decode(encryptedData.getString("compressed"))
    val raw = ByteArrayOutputStream().use { output ->
        GZIPInputStream(ByteArrayInputStream(compressed)).use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                require(total <= MAX_DECOMPRESSED_BYTES) { "El contenido del archivo es demasiado grande." }
                output.write(buffer, 0, count)
            }
        }
        output.toByteArray()
    }
    val content = JSONObject(raw.toString(Charsets.UTF_8))
    val manifest = parseTransferManifest(envelope.getJSONObject("manifest"))
    require(manifest == parseTransferManifest(content.getJSONObject("manifest"))) {
        "Los datos del manifiesto no coinciden."
    }
    val sales = salesFromJson(content.getJSONArray("sales"))
    require(sales.size == manifest.salesCount) { "El número de ventas del archivo no coincide." }
    require(sales.map { it.transferUuid }.distinct().size == sales.size) {
        "El archivo contiene ventas duplicadas."
    }
    sales.forEach(::validateTransferUuid)

    val currentUuids = existingSales.mapTo(hashSetOf()) { it.transferUuid }
    val newCount = sales.count { it.transferUuid !in currentUuids }
    return ImportPreview(manifest, sales, newCount, sales.size - newCount)
}

internal fun mergeTransferSales(current: List<LocalSale>, incoming: List<LocalSale>): List<LocalSale> {
    val merged = current.associateByTo(linkedMapOf()) { it.transferUuid }
    val usedIds = current.mapTo(hashSetOf()) { it.id }
    val maxId = usedIds.maxOrNull() ?: 0L
    var replacementId = maxOf(
        System.currentTimeMillis(),
        if (maxId == Long.MAX_VALUE) Long.MAX_VALUE else maxId + 1L
    )

    incoming.distinctBy { it.transferUuid }.forEach { sale ->
        validateTransferUuid(sale)
        val existing = merged[sale.transferUuid]
        if (existing != null) {
            merged[sale.transferUuid] = sale.copy(id = existing.id)
        } else {
            var id = sale.id
            if (id in usedIds) {
                while (replacementId in usedIds) {
                    check(replacementId < Long.MAX_VALUE) { "No quedan identificadores locales disponibles." }
                    replacementId++
                }
                id = replacementId
                if (replacementId < Long.MAX_VALUE) replacementId++
            }
            usedIds += id
            merged[sale.transferUuid] = sale.copy(id = id)
        }
    }
    return merged.values.toList()
}

suspend fun unirTraspaso(context: Context, preview: ImportPreview) = withContext(Dispatchers.IO) {
    AppDatabase.get(context).sales().upsertByTransferUuid(preview.sales)
    VentasWidget.actualizar(context)
}

suspend fun reemplazarTraspaso(context: Context, preview: ImportPreview, password: String) =
    withContext(Dispatchers.IO) {
        val db = AppDatabase.get(context)
        val previous = db.sales().all()
        val rollbackDir = File(context.filesDir, "traspaso-rollback").apply {
            check(isDirectory || mkdirs()) { "No se pudo crear el directorio de respaldo." }
        }
        val rollback = File(rollbackDir, "ventas-${System.currentTimeMillis()}-${UUID.randomUUID()}.vendi")
        val temporaryBackup = File(rollbackDir, "pending-${UUID.randomUUID()}.tmp")
        val backup = exportarTraspaso(
            previous, TransferScope.FULL_HISTORY, 0L, password, todayKey = ""
        )
        try {
            FileOutputStream(temporaryBackup).use {
                it.write(backup.bytes)
                it.fd.sync()
            }
            check(temporaryBackup.renameTo(rollback)) { "No se pudo guardar el respaldo automático." }
        } catch (failure: Exception) {
            temporaryBackup.delete()
            throw failure
        }

        try {
            db.sales().replaceAll(mergeTransferSales(emptyList(), preview.sales))
        } catch (failure: Exception) {
            try {
                db.sales().replaceAll(previous)
            } catch (rollbackFailure: Exception) {
                failure.addSuppressed(rollbackFailure)
            }
            throw failure
        }
        VentasWidget.actualizar(context)
    }

private fun validateTransferUuid(sale: LocalSale) {
    val parsed = runCatching { UUID.fromString(sale.transferUuid) }.getOrNull()
    require(parsed != null && parsed.toString() == sale.transferUuid) {
        "Una venta tiene un identificador de traspaso inválido."
    }
}

private fun TransferManifest.toJson() = JSONObject()
    .put("id", id)
    .put("scope", scope.name)
    .put("createdAtMillis", createdAtMillis)
    .put("fromExclusiveId", fromExclusiveId)
    .put("throughId", throughId)
    .put("salesCount", salesCount)

private fun parseTransferManifest(json: JSONObject): TransferManifest {
    val id = json.getString("id")
    require(runCatching { UUID.fromString(id).toString() == id }.getOrDefault(false)) {
        "El manifiesto tiene un identificador inválido."
    }
    return TransferManifest(
        id = id,
        scope = TransferScope.valueOf(json.getString("scope")),
        createdAtMillis = json.getLong("createdAtMillis"),
        fromExclusiveId = json.getLong("fromExclusiveId"),
        throughId = json.getLong("throughId"),
        salesCount = json.getInt("salesCount")
    )
}

private fun sha256(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

private enum class TransferMode { SEND, RECEIVE }

@Composable
fun TraspasoRapidoSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE) }
    var mode by remember { mutableStateOf<TransferMode?>(null) }
    var transferScope by remember { mutableStateOf(TransferScope.DELTA_SINCE_LAST_CUT) }
    var exportPassword by remember { mutableStateOf("") }
    var exportPasswordConfirmation by remember { mutableStateOf("") }
    var importPassword by remember { mutableStateOf("") }
    var phase by remember { mutableStateOf("choose") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var pendingExport by remember { mutableStateOf<ExportedTransfer?>(null) }
    var pendingCutId by remember { mutableStateOf<Long?>(null) }
    var importBytes by remember { mutableStateOf<ByteArray?>(null) }
    var preview by remember { mutableStateOf<ImportPreview?>(null) }
    var confirmReplace by remember { mutableStateOf(false) }

    val savePackage = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.vendi")
    ) { uri: Uri? ->
        val exported = pendingExport
        if (uri != null && exported != null) {
            scope.launch {
                busy = true
                error = null
                try {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(exported.bytes) }
                            ?: kotlin.error("No se pudo crear el archivo.")
                    }
                    pendingCutId = exported.manifest.throughId.takeIf {
                        exported.manifest.scope == TransferScope.DELTA_SINCE_LAST_CUT
                    }
                    phase = "ready"
                    status = if (pendingCutId != null) {
                        "Archivo guardado. Después de transferirlo al otro teléfono, confirma el corte."
                    } else {
                        "Archivo de traspaso guardado."
                    }
                } catch (failure: Exception) {
                    error = failure.message ?: "No se pudo guardar el archivo."
                } finally {
                    busy = false
                    pendingExport = null
                }
            }
        } else {
            pendingExport = null
        }
    }
    val openPackage = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                busy = true
                error = null
                try {
                    importBytes = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            val output = ByteArrayOutputStream()
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            var total = 0
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                total += count
                                require(total <= MAX_TRANSFER_BYTES) { "El archivo es demasiado grande." }
                                output.write(buffer, 0, count)
                            }
                            output.toByteArray()
                        } ?: kotlin.error("No se pudo abrir el archivo.")
                    }
                    phase = "password"
                    importPassword = ""
                    status = "Escribe la contraseña que se usó al crear el archivo."
                } catch (failure: Exception) {
                    error = failure.message ?: "No se pudo leer el archivo."
                } finally {
                    busy = false
                }
            }
        }
    }

    fun createTransfer() {
        scope.launch {
            busy = true
            error = null
            status = "Preparando y cifrando las ventas…"
            try {
                val sales = withContext(Dispatchers.IO) { AppDatabase.get(context).sales().all() }
                val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                val lastCut = prefs.getLong("transfer_last_cut_id", 0L)
                val exported = withContext(Dispatchers.Default) {
                    exportarTraspaso(sales, transferScope, lastCut, exportPassword, today)
                }
                pendingExport = exported
                busy = false
                savePackage.launch("Vendi-traspaso-${today}.vendi")
            } catch (failure: Exception) {
                error = failure.message ?: "No se pudo preparar el archivo."
                busy = false
            }
        }
    }

    fun readTransfer() {
        val bytes = importBytes ?: return
        scope.launch {
            busy = true
            error = null
            status = "Comprobando, descifrando y leyendo el archivo…"
            try {
                val existing = withContext(Dispatchers.IO) { AppDatabase.get(context).sales().all() }
                preview = withContext(Dispatchers.Default) { leerTraspaso(bytes, importPassword, existing) }
                phase = "preview"
                status = null
            } catch (failure: Exception) {
                error = failure.message ?: "No se pudo verificar el archivo o la contraseña."
            } finally {
                busy = false
            }
        }
    }

    VendiSheet(
        title = "Traspaso rápido",
        onDismiss = { if (!busy) onDismiss() },
        primaryAction = {
            when {
                busy -> Unit
                phase == "choose" -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(onClick = { mode = TransferMode.SEND; phase = "send" }, modifier = Modifier.weight(1f)) {
                        Text("Enviar")
                    }
                    PrimaryActionButton(
                        text = "Recibir",
                        modifier = Modifier.weight(1.5f),
                        onClick = { mode = TransferMode.RECEIVE; phase = "receive" }
                    )
                }
                phase == "send" -> PrimaryActionButton(
                    text = "Crear archivo .vendi",
                    enabled = exportPassword.length >= 6 && exportPassword == exportPasswordConfirmation,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = ::createTransfer
                )
                phase == "receive" -> PrimaryActionButton(
                    text = "Elegir archivo .vendi",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { error = null; openPackage.launch(arrayOf("*/*")) }
                )
                phase == "password" -> PrimaryActionButton(
                    text = "Verificar y mostrar ventas",
                    enabled = importPassword.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = ::readTransfer
                )
                phase == "preview" && preview != null -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PrimaryActionButton(
                        text = "Unir ventas",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            preview?.let { current ->
                                scope.launch {
                                    busy = true
                                    error = null
                                    try {
                                        unirTraspaso(context, current)
                                        status = "Traspaso unido correctamente."
                                        phase = "done"
                                    } catch (failure: Exception) {
                                        error = failure.message ?: "No se pudo unir el traspaso."
                                    } finally {
                                        busy = false
                                    }
                                }
                            }
                        }
                    )
                    TextButton(onClick = { confirmReplace = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Reemplazar todas las ventas")
                    }
                }
                phase == "ready" -> PrimaryActionButton(
                    text = if (pendingCutId != null) "Confirmar corte" else "Terminar",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        pendingCutId?.let { prefs.edit().putLong("transfer_last_cut_id", it).apply() }
                        onDismiss()
                    }
                )
                phase == "done" -> PrimaryActionButton(
                    text = "Cerrar",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onDismiss
                )
            }
        }
    ) {
        when {
            busy -> {
                Spacer(Modifier.height(12.dp))
                CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                Text(status ?: "Procesando archivo…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            phase == "choose" -> {
                Text("Intercambia tus ventas entre teléfonos mediante un archivo cifrado, sin conexión.")
                Text("El archivo nunca contiene productos, ajustes ni números de tarjetas.")
            }
            phase == "send" -> {
                Text("Solo se exportan ventas. Elige qué parte enviar:")
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TransferScope.entries.forEach { option ->
                        FilterChip(
                            selected = transferScope == option,
                            onClick = { transferScope = option },
                            label = {
                                Text(
                                    when (option) {
                                        TransferScope.DELTA_SINCE_LAST_CUT -> "Desde el último corte confirmado"
                                        TransferScope.TODAY -> "Ventas de hoy"
                                        TransferScope.FULL_HISTORY -> "Todo el historial"
                                    }
                                )
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = exportPassword,
                    onValueChange = { exportPassword = it },
                    label = { Text("Contraseña del archivo (mínimo 6)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = exportPasswordConfirmation,
                    onValueChange = { exportPasswordConfirmation = it },
                    label = { Text("Repite la contraseña") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    isError = exportPasswordConfirmation.isNotEmpty() && exportPassword != exportPasswordConfirmation,
                    modifier = Modifier.fillMaxWidth()
                )
                if (exportPasswordConfirmation.isNotEmpty() && exportPassword != exportPasswordConfirmation) {
                    Text("Las contraseñas no coinciden.", color = MaterialTheme.colorScheme.error)
                }
                Text("Recuerda la contraseña y compártela por un canal distinto al archivo.")
                if (transferScope == TransferScope.DELTA_SINCE_LAST_CUT) {
                    Text(
                        "El delta incluye ventas nuevas desde el último corte; no sincroniza ediciones ni eliminaciones.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            phase == "receive" -> {
                Text("Elige un archivo .vendi recibido de otro teléfono.")
                Text("No se cambiarán los datos hasta que verifiques el contenido y confirmes la unión o el reemplazo.")
            }
            phase == "password" -> {
                Text(status ?: "Escribe la contraseña del archivo.")
                OutlinedTextField(
                    value = importPassword,
                    onValueChange = { importPassword = it },
                    label = { Text("Contraseña") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            phase == "preview" && preview != null -> {
                val current = preview!!
                Text("Archivo verificado ✓", fontWeight = FontWeight.Bold)
                Text("Tipo: ${scopeLabel(current.manifest.scope)} · ${SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(current.manifest.createdAtMillis))}")
                Text("Ventas incluidas: ${current.sales.size}")
                Text("Nuevas: ${current.newCount} · Ya existentes: ${current.duplicateCount}")
                Text(
                    "UNIR agrega las nuevas ventas y actualiza las repetidas usando su UUID. " +
                        "REEMPLAZAR elimina las ventas actuales y las sustituye por las del archivo; " +
                        "antes guarda un respaldo cifrado local.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            private fun scopeLabel(scope: TransferScope): String = when (scope) {
                TransferScope.DELTA_SINCE_LAST_CUT -> "Desde el último corte"
                TransferScope.TODAY -> "Hoy"
                TransferScope.FULL_HISTORY -> "Historial completo"
            }
            phase == "ready" -> {
                Text(status ?: "Archivo listo.")
                if (pendingCutId != null) Text("El corte no avanzará hasta que confirmes.", color = MaterialTheme.colorScheme.primary)
            }
            phase == "done" -> Text(status ?: "Traspaso completado.")
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (phase != "choose" && phase != "ready" && phase != "done") {
            TextButton(
                onClick = {
                    error = null
                    status = null
                    preview = null
                    importBytes = null
                    pendingExport = null
                    phase = if (mode == null) "choose" else if (mode == TransferMode.SEND) "send" else "receive"
                }
            ) { Text("Volver") }
        }
    }

    if (confirmReplace && preview != null) {
        AlertDialog(
            onDismissRequest = { confirmReplace = false },
            title = { Text("¿Reemplazar todas las ventas?") },
            text = { Text("Se eliminarán las ventas de este teléfono y se pondrán las del archivo. Se guardará antes un respaldo cifrado local.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReplace = false
                    val current = preview ?: return@TextButton
                    scope.launch {
                        busy = true
                        error = null
                        try {
                            reemplazarTraspaso(context, current, importPassword)
                            status = "Ventas reemplazadas. El respaldo cifrado quedó guardado en el almacenamiento interno."
                            phase = "done"
                        } catch (failure: Exception) {
                            error = failure.message ?: "No se pudo reemplazar las ventas."
                        } finally {
                            busy = false
                        }
                    }
                }) { Text("Reemplazar") }
            },
            dismissButton = { TextButton(onClick = { confirmReplace = false }) { Text("Cancelar") } }
        )
    }
}
