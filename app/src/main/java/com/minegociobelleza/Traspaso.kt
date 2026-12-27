package com.minegociobelleza

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Traspaso rápido sin conexión: paquete de caja, vista previa y fusión. */

const val PREFS_VENDI = "belleza_prefs"
const val CLAVE_ULTIMO_CORTE = "ultimo_corte_ts"
const val CLAVE_RESPALDO_TRASPASO = "traspaso_respaldo_previo"
const val CLAVE_DISPOSITIVO = "traspaso_device_id"

private const val APP_PAQUETE = "VendiTraspaso"
private const val SCHEMA_PAQUETE = 1
private const val MAX_BYTES_PAQUETE = 50_000_000

enum class AlcanceTraspaso(val etiqueta: String) {
    ULTIMO_CORTE("Desde último corte"),
    HOY("Hoy"),
    TODO("Todo")
}

enum class MetodoTraspaso(val etiqueta: String) {
    P2P("Directo P2P"),
    QR("Por código QR")
}

enum class RolTraspaso {
    ENVIAR, RECIBIR
}

/** Caja empaquetada para viajar de un teléfono a otro */
data class PaqueteTraspaso(
    val deviceId: String,
    val deviceName: String,
    val exportedAt: Long,
    val rangeFrom: String,
    val rangeTo: String,
    val rate: String,
    val sales: List<LocalSale>
)

data class ResumenDia(
    val fecha: String,
    val cantidad: Int,
    val totalUsd: BigDecimal
)

data class ResumenPago(
    val etiqueta: String,
    val cantidad: Int
)

/** Todo lo que se muestra en la etapa 3 antes de tocar Room */
data class VistaPreviaTraspaso(
    val paquete: PaqueteTraspaso,
    val nuevas: Int,
    val duplicadas: Int,
    val dias: List<ResumenDia>,
    val pagos: List<ResumenPago>,
    val totalUsd: BigDecimal
)

fun hoyKey(fecha: Date = Date()): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(fecha)

/** Ventas que entran en el alcance elegido al enviar */
fun ventasParaAlcance(
    sales: List<LocalSale>,
    alcance: AlcanceTraspaso,
    corteTs: Long = 0L,
    hoy: String = hoyKey()
): List<LocalSale> = when (alcance) {
    AlcanceTraspaso.TODO -> sales
    AlcanceTraspaso.HOY -> sales.filter { it.dateKey == hoy }
    AlcanceTraspaso.ULTIMO_CORTE ->
        if (corteTs > 0L) sales.filter { it.id > corteTs }
        else sales.filter { it.dateKey == hoy }
}

fun dispositivoId(context: Context): String {
    val prefs = context.getSharedPreferences(PREFS_VENDI, Context.MODE_PRIVATE)
    val guardado = prefs.getString(CLAVE_DISPOSITIVO, null)
    if (!guardado.isNullOrBlank()) return guardado
    val id = runCatching {
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
    prefs.edit().putString(CLAVE_DISPOSITIVO, id).apply()
    return id
}

fun nombreDispositivo(): String =
    Build.MODEL?.takeIf { it.isNotBlank() } ?: "Teléfono"

/** Lee la caja actual y la empaqueta según el alcance */
suspend fun crearPaqueteTraspaso(context: Context, alcance: AlcanceTraspaso): PaqueteTraspaso =
    withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFS_VENDI, Context.MODE_PRIVATE)
        val hoy = hoyKey()
        val corte = prefs.getLong(CLAVE_ULTIMO_CORTE, 0L)
        val todas = AppDatabase.get(context).sales().all()
        val ventas = ventasParaAlcance(todas, alcance, corte, hoy)
        val desde = when (alcance) {
            AlcanceTraspaso.TODO -> ""
            AlcanceTraspaso.HOY -> hoy
            AlcanceTraspaso.ULTIMO_CORTE ->
                if (corte > 0L) SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(corte)) else hoy
        }
        PaqueteTraspaso(
            deviceId = dispositivoId(context),
            deviceName = nombreDispositivo(),
            exportedAt = System.currentTimeMillis(),
            rangeFrom = desde,
            rangeTo = hoy,
            rate = prefs.getString("rate", "") ?: "",
            sales = ventas
        )
    }

fun sha256Texto(texto: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(texto.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
}

private fun huellaPaquete(deviceId: String, exportedAt: Long, salesJson: String): String =
    sha256Texto("$deviceId|$exportedAt|$salesJson")

fun paqueteAJson(paquete: PaqueteTraspaso): String {
    val salesJson = salesToJson(paquete.sales)
    return JSONObject().apply {
        put("app", APP_PAQUETE)
        put("schema", SCHEMA_PAQUETE)
        put("deviceId", paquete.deviceId)
        put("deviceName", paquete.deviceName)
        put("exportedAt", paquete.exportedAt)
        put("rangeFrom", paquete.rangeFrom)
        put("rangeTo", paquete.rangeTo)
        put("rate", paquete.rate)
        put("sales", salesJson)
        put("checksum", huellaPaquete(paquete.deviceId, paquete.exportedAt, salesJson.toString()))
    }.toString()
}

/** Abre un paquete y comprueba que llegó completo y sin daños */
fun leerPaqueteJson(texto: String): PaqueteTraspaso {
    val o = JSONObject(texto)
    require(o.optString("app") == APP_PAQUETE) { "El paquete no es de Vendí" }
    val salesJson = o.getJSONArray("sales")
    val deviceId = o.optString("deviceId")
    val exportedAt = o.optLong("exportedAt")
    require(huellaPaquete(deviceId, exportedAt, salesJson.toString()) == o.optString("checksum")) {
        "El paquete llegó dañado"
    }
    return PaqueteTraspaso(
        deviceId = deviceId,
        deviceName = o.optString("deviceName").ifBlank { "Teléfono" },
        exportedAt = exportedAt,
        rangeFrom = o.optString("rangeFrom"),
        rangeTo = o.optString("rangeTo"),
        rate = o.optString("rate"),
        sales = salesFromJson(salesJson)
    )
}

fun comprimirTexto(texto: String): ByteArray {
    val bos = ByteArrayOutputStream()
    GZIPOutputStream(bos).use { it.write(texto.toByteArray(Charsets.UTF_8)) }
    return bos.toByteArray()
}

fun descomprimirTexto(bytes: ByteArray): String {
    require(bytes.size in 1..MAX_BYTES_PAQUETE) { "Paquete fuera de rango" }
    return GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes().toString(Charsets.UTF_8) }
}

/** Etiqueta corta del método de cobro o tarjeta usada en la venta */
fun etiquetaPago(s: LocalSale): String {
    val vias = listOf(s.viaUsd, s.viaCup, s.viaOther).filter { it.isNotBlank() }
    val tarjetas = vias.filter { it != "Transferencia" }.distinct()
    if (tarjetas.isNotEmpty()) return "Tarjeta " + tarjetas.joinToString(" / ")
    if (vias.any { it == "Transferencia" }) return "Transferencia"
    return "Efectivo"
}

/** Calcula nuevas/duplicadas, días y métodos sin modificar la base de datos */
fun calcularVistaPrevia(
    paquete: PaqueteTraspaso,
    idsExistentes: Set<Long>
): VistaPreviaTraspaso {
    val nuevas = paquete.sales.count { it.id !in idsExistentes }
    val duplicadas = paquete.sales.size - nuevas
    val dias = paquete.sales
        .groupBy { it.dateKey }
        .toSortedMap(compareByDescending { it })
        .map { (fecha, lista) ->
            val total = lista.fold(BigDecimal.ZERO) { acc, s ->
                acc.add(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO)
            }
            ResumenDia(fecha, lista.size, total.setScale(2, RoundingMode.HALF_UP))
        }
    val pagos = paquete.sales
        .groupingBy { etiquetaPago(it) }
        .eachCount()
        .map { (etiqueta, cantidad) -> ResumenPago(etiqueta, cantidad) }
        .sortedWith(compareByDescending<ResumenPago> { it.cantidad }.thenBy { it.etiqueta })
    val totalUsd = dias.fold(BigDecimal.ZERO) { acc, d -> acc.add(d.totalUsd) }
    return VistaPreviaTraspaso(paquete, nuevas, duplicadas, dias, pagos, totalUsd)
}

/**
 * Une el paquete con la caja actual: upsert por identificador único.
 * Lo que ya existe se actualiza y lo nuevo se inserta; no se borra nada más.
 */
suspend fun unirPaqueteEnCaja(context: Context, paquete: PaqueteTraspaso): Int =
    withContext(Dispatchers.IO) {
        val db = AppDatabase.get(context)
        db.sales().insertAll(paquete.sales)
        VentasWidget.actualizar(context)
        paquete.sales.size
    }

/**
 * Reemplaza la caja actual. Antes guarda un respaldo de las ventas actuales;
 * si la escritura falla, restaura ese respaldo.
 */
suspend fun reemplazarCajaConPaquete(context: Context, paquete: PaqueteTraspaso): Boolean =
    withContext(Dispatchers.IO) {
        val db = AppDatabase.get(context)
        val prefs = context.getSharedPreferences(PREFS_VENDI, Context.MODE_PRIVATE)
        val actuales = db.sales().all()
        val respaldo = JSONObject()
            .put("creado", System.currentTimeMillis())
            .put("sales", salesToJson(actuales))
            .toString()
        prefs.edit().putString(CLAVE_RESPALDO_TRASPASO, respaldo).commit()
        try {
            db.sales().replaceAll(paquete.sales)
            VentasWidget.actualizar(context)
            true
        } catch (e: Exception) {
            runCatching { db.sales().replaceAll(actuales) }
            false
        }
    }

/** El cierre de caja marca el momento desde el cual se cuenta el próximo traspaso */
fun registrarCorte(prefs: SharedPreferences) {
    prefs.edit().putLong(CLAVE_ULTIMO_CORTE, System.currentTimeMillis()).apply()
}
