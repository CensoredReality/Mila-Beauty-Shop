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
