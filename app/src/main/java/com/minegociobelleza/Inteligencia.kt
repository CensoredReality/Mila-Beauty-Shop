package com.minegociobelleza

import android.content.SharedPreferences
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Funciones inteligentes de Vendí: avisos discretos que se adelantan al usuario
 * sin bloquear el flujo de venta. Todo el cálculo es local.
 */

// ---------- 1. Desviación de la tasa USD/CUP ----------

/** Clave del umbral de aviso, en por ciento */
const val CLAVE_UMBRAL_TASA = "tasa_umbral_pct"

/** Umbral de aviso por defecto: un salto de 20 % ya pide confirmación */
const val UMBRAL_TASA_DEFECTO = 20

/** Umbral guardado, siempre dentro de un rango razonable */
fun umbralTasaPct(prefs: SharedPreferences): Int =
    prefs.getInt(CLAVE_UMBRAL_TASA, UMBRAL_TASA_DEFECTO).coerceIn(5, 100)

fun fijarUmbralTasaPct(prefs: SharedPreferences, pct: Int) {
    prefs.edit().putInt(CLAVE_UMBRAL_TASA, pct.coerceIn(5, 100)).apply()
}

/** Salto porcentual entre la tasa nueva y la última guardada. 0 si falta un dato */
fun desviacionTasa(nueva: BigDecimal?, anterior: BigDecimal?): BigDecimal {
    if (nueva == null || anterior == null) return BigDecimal.ZERO
    if (nueva.signum() <= 0 || anterior.signum() <= 0) return BigDecimal.ZERO
    return nueva.subtract(anterior)
        .multiply(BigDecimal(100))
        .divide(anterior, 1, RoundingMode.HALF_UP)
        .abs()
}

/** Verdadero cuando el salto supera el umbral configurado */
fun saltoDeTasaSuperaUmbral(
    nueva: BigDecimal?,
    anterior: BigDecimal?,
    umbralPct: Int
): Boolean {
    if (umbralPct <= 0) return false
    return desviacionTasa(nueva, anterior).compareTo(BigDecimal(umbralPct)) > 0
}

// ---------- 2. Monto fantasma / redondeo amable ----------

/** Billetes que se usan en la calle, de menor a mayor */
internal val BILLETES_CUP = listOf(50, 100, 200, 500, 1000, 2000, 5000, 10000)
internal val BILLETES_USD = listOf(1, 5, 10, 20, 50, 100)

/** Sugerencia de entrega: el billete más cómodo y el cambio que devuelve */
data class RedondeoAmable(
    val entregar: BigDecimal,
    val cambio: BigDecimal,
    val moneda: String
) {
    /** Texto corto para el chip, en una sola línea */
    val texto: String
        get() = "Entregar ${sinDecimales(entregar)} $moneda · cambio ${sinDecimales(cambio)}"
}

private fun sinDecimales(v: BigDecimal): String =
    conMiles(v.setScale(0, RoundingMode.HALF_UP).toPlainString())

/**
 * Devuelve el billete más cómodo para un monto no redondo.
 * Devuelve null si el monto ya es un billete exacto o no hay nada que sugerir.
 */
fun redondeoAmable(monto: BigDecimal?, moneda: String): RedondeoAmable? {
    if (monto == null || monto.signum() <= 0) return null
    val esCup = moneda.equals("CUP", ignoreCase = true)
    val billetes = (if (esCup) BILLETES_CUP else BILLETES_USD).map { BigDecimal(it) }
    val redondo = monto.stripTrailingZeros()
    if (redondo.scale() <= 0 && billetes.any { it.compareTo(monto) == 0 }) return null
    val mayor = billetes.last()
    val entregar = billetes.firstOrNull { it >= monto }
        ?: monto.divide(mayor, 0, RoundingMode.FLOOR).add(BigDecimal.ONE).multiply(mayor)
    val cambio = entregar.subtract(monto)
    if (cambio.signum() <= 0) return null
    return RedondeoAmable(entregar, cambio, if (esCup) "CUP" else "USD")
}

/** Chip compacto: un toque y el monto queda redondo */
@Composable
fun ChipRedondeo(
    monto: String,
    moneda: String,
    onAplicar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val sugerencia = remember(monto, moneda) {
        redondeoAmable(MoneyHelper.parse(monto), moneda)
    } ?: return
    val c = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = c.surfaceContainerHigh,
        border = BorderStroke(1.dp, c.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .clickable(role = Role.Button, onClickLabel = "Redondear el monto") {
                    onAplicar(sugerencia.entregar.setScale(0).toPlainString())
                }
                .padding(horizontal = 14.dp)
                .heightIn(min = 44.dp)
                .minimumInteractiveComponentSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                sugerencia.texto,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = c.onSurfaceVariant,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Text("Usar", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.secondary)
        }
    }
}

// ---------- 3. Casi duplicado en cobros ----------

/** Ventana en la que dos cobros iguales se miran como posible toque doble */
const val VENTANA_DUPLICADO_MS = 3L * 60L * 1000L

private fun montosParecidos(a: BigDecimal, b: BigDecimal?): Boolean {
    val otro = b ?: return false
    if (otro.signum() <= 0) return false
    val tolerancia = otro.multiply(BigDecimal("0.01")).max(BigDecimal("0.01"))
    return a.subtract(otro).abs() <= tolerancia
}

private fun textoParecido(a: String, b: String): Boolean =
    a.isBlank() || b.isBlank() || a.trim().equals(b.trim(), ignoreCase = true)

/**
 * Busca una venta parecida dentro de la ventana. Devuelve la más reciente
 * o null si no hay ninguna.
 */
fun esCasiDuplicado(
    montoUsd: BigDecimal?,
    producto: String,
    previas: List<LocalSale>,
    ahoraMs: Long = System.currentTimeMillis(),
    ventanaMs: Long = VENTANA_DUPLICADO_MS
): LocalSale? {
    val monto = montoUsd ?: return null
    if (monto.signum() <= 0 || ventanaMs <= 0) return null
    val desde = ahoraMs - ventanaMs
    return previas
        .filter { it.isPaid && it.id in desde..ahoraMs }
        .filter { montosParecidos(monto, MoneyHelper.parse(it.amountUsd)) }
        .filter { textoParecido(producto, it.product) }
        .maxByOrNull { it.id }
}

// ---------- 4. Borrador invisible ----------

private const val CLAVE_BORRADOR = "borrador_venta"

/** Un borrador viejo ya no sirve: se descarta solo */
private const val VIGENCIA_BORRADOR_MS = 24L * 60L * 60L * 1000L

/** Estado de una venta a medias. Vive en las preferencias del modo activo */
data class BorradorVenta(
    val mode: String = "USD",
    val client: String = "",
    val product: String = "",
    val usd: String = "",
    val cup: String = "",
    val cur: String = "",
    val curText: String = "",
    val curRate: String = "",
    val plus: String = "",
    val viaUsd: String = "",
    val viaCup: String = "",
    val viaOther: String = "",
    val wholesale: Boolean = false,
    val lines: String = "",
    val guardadoMs: Long = System.currentTimeMillis()
) {
    /** Un borrador sin datos no se guarda: no hay nada que restaurar */
    val vacio: Boolean
        get() = product.isBlank() && client.isBlank() && usd.isBlank() && cup.isBlank() &&
            curText.isBlank() && lines.isBlank()

    fun aJson(): String = JSONObject()
        .put("mode", mode)
        .put("client", client)
        .put("product", product)
        .put("usd", usd)
        .put("cup", cup)
        .put("cur", cur)
        .put("curText", curText)
        .put("curRate", curRate)
        .put("plus", plus)
        .put("viaUsd", viaUsd)
        .put("viaCup", viaCup)
        .put("viaOther", viaOther)
        .put("wholesale", wholesale)
        .put("lines", lines)
        .put("guardadoMs", guardadoMs)
        .toString()

    companion object {
        fun desdeJson(raw: String?): BorradorVenta? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val o = JSONObject(raw)
                BorradorVenta(
                    mode = o.optString("mode", "USD"),
                    client = o.optString("client"),
                    product = o.optString("product"),
                    usd = o.optString("usd"),
                    cup = o.optString("cup"),
                    cur = o.optString("cur"),
                    curText = o.optString("curText"),
                    curRate = o.optString("curRate"),
                    plus = o.optString("plus"),
                    viaUsd = o.optString("viaUsd"),
                    viaCup = o.optString("viaCup"),
                    viaOther = o.optString("viaOther"),
                    wholesale = o.optBoolean("wholesale", false),
                    lines = o.optString("lines"),
                    guardadoMs = o.optLong("guardadoMs", 0L)
                )
            }.getOrNull()
        }
    }
}

fun guardarBorrador(prefs: SharedPreferences, borrador: BorradorVenta) {
    if (borrador.vacio) {
        limpiarBorrador(prefs)
        return
    }
    prefs.edit().putString(CLAVE_BORRADOR, borrador.aJson()).apply()
}

fun leerBorrador(prefs: SharedPreferences, ahoraMs: Long = System.currentTimeMillis()): BorradorVenta? {
    val borrador = BorradorVenta.desdeJson(prefs.getString(CLAVE_BORRADOR, null)) ?: return null
    val edad = ahoraMs - borrador.guardadoMs
    if (edad > VIGENCIA_BORRADOR_MS || edad < 0L) {
        limpiarBorrador(prefs)
        return null
    }
    return borrador
}

fun limpiarBorrador(prefs: SharedPreferences) {
    if (prefs.contains(CLAVE_BORRADOR)) prefs.edit().remove(CLAVE_BORRADOR).apply()
}

// ---------- 5. QR listo para mostrar durante el cobro ----------

/**
 * QR de cobro en un diálogo: reutiliza las imágenes ya guardadas en Tarjetas.
 * La decodificación va en un hilo de entrada/salida; la pantalla no se bloquea.
 */
@Composable
fun DialogoQrCobro(prefs: SharedPreferences, onClose: () -> Unit) {
    val tarjetas = remember { tarjetasGuardadas(prefs).filter { it.qr.isNotEmpty() } }
    if (tarjetas.isEmpty()) return
    var indice by remember { mutableIntStateOf(0) }
    val actual = tarjetas[indice.coerceIn(0, tarjetas.lastIndex)]
    var imagen by remember(actual.id) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(actual.id) {
        imagen = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = android.util.Base64.decode(actual.qr, android.util.Base64.NO_WRAP)
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "QR para cobrar",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "Muestra la imagen sin salir de la venta.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (tarjetas.size > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                    ) {
                        tarjetas.forEachIndexed { i, t ->
                            FilterChip(
                                selected = i == indice,
                                onClick = { indice = i },
                                label = {
                                    Text(
                                        t.name.ifBlank { t.bank.ifBlank { "Tarjeta" } },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }
                val bmp = imagen
                if (bmp != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = bmp,
                            contentDescription = "Código QR de ${actual.name}",
                            modifier = Modifier.size(240.dp)
                        )
                    }
                } else {
                    Text(
                        "Cargando el QR…",
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp)
                    )
                }
                VendiSecondaryButton(text = "Cerrar", onClick = onClose, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

// ---------- 5. Reloj de caja: la jornada ----------

/** Partes del día. Los cortes son los mismos del saludo de Inicio */
enum class FranjaDia { MANANA, TARDE, NOCHE }

/** Franja del día para una hora de 0 a 23. Una hora rara se acota, nunca falla */
fun franjaDeJornada(hora: Int): FranjaDia = when (hora.coerceIn(0, 23)) {
    in 5..11 -> FranjaDia.MANANA
    in 12..18 -> FranjaDia.TARDE
    else -> FranjaDia.NOCHE
}

/** Una línea corta que dice en qué parte de la jornada está la caja */
fun lineaDeJornada(hora: Int, cerradaHoy: Boolean = false): String {
    if (cerradaHoy) return "Caja cerrada hoy · revisa el cierre"
    return when (franjaDeJornada(hora)) {
        FranjaDia.MANANA -> "Apertura · revisa la tasa antes de cobrar"
        FranjaDia.TARDE -> "Media jornada · la caja sigue abierta"
        FranjaDia.NOCHE -> "Cierre del día · revisa la caja al terminar"
    }
}

// ---------- 6. Meta del día ----------

/** Clave donde se guarda la meta diaria, en USD */
const val CLAVE_META_DIA = "meta_dia_usd"

/** Meta del día y lo cobrado hasta ahora */
data class MetaDia(val meta: BigDecimal, val cobrado: BigDecimal) {
    /** Lo que falta para llegar; nunca negativo */
    val falta: BigDecimal
        get() = meta.subtract(cobrado).max(BigDecimal.ZERO)

    val cumplida: Boolean
        get() = cobrado >= meta

    /** Avance de 0 a 1, para la barra */
    val avance: Float
        get() = if (meta.signum() <= 0) 0f
        else cobrado.divide(meta, 4, RoundingMode.HALF_UP).toFloat().coerceIn(0f, 1f)
}

/** Lee la meta guardada. Devuelve null si no hay meta o no es un número mayor que cero */
fun metaDelDia(metaTexto: String?, cobrado: BigDecimal): MetaDia? {
    val meta = MoneyHelper.parse(metaTexto ?: "") ?: return null
    if (meta.signum() <= 0) return null
    return MetaDia(meta, cobrado)
}

/** Clave donde se guarda el día en que ya se avisó que la meta se cumplió */
const val CLAVE_META_AVISO = "meta_avisada_dia"

/** Solo se avisa una vez al día, y solo si la meta está cumplida */
fun debeAvisarMeta(cumplida: Boolean, diaAvisado: String?, hoy: String): Boolean =
    cumplida && diaAvisado != hoy

// ---------- 7. Sugerencia de cobro: lo último usado ----------

/** Cuántas ventas pagadas hacen falta para sugerir algo */
const val MIN_VENTAS_SUGERENCIA = 3

/** Ventas que se miran hacia atrás */
private const val VENTAS_MIRADAS = 20

/** Días que el aviso queda callado después de «Ahora no» */
private const val DIAS_SILENCIO_SUGERENCIA = 14L

internal const val CLAVE_SUGERENCIA = "sugerencia_cobro_hasta"

/** Moneda y tarjeta que más se repiten en las últimas ventas */
data class SugerenciaCobro(val mode: String, val viaUsd: String, val viaCup: String) {
    val detalle: String
        get() {
            val moneda = when (mode) {
                "Mixto" -> "USD + CUP"
                "CUP" -> "CUP"
                else -> "USD"
            }
            val pago = when {
                mode == "CUP" && viaCup.isNotBlank() -> viaCup
                viaUsd.isNotBlank() -> viaUsd
                viaCup.isNotBlank() -> viaCup
                else -> "Efectivo"
            }
            return "$moneda · $pago"
        }
}

private fun positivo(t: String): Boolean = (MoneyHelper.parse(t)?.signum() ?: 0) > 0

private fun modoDeVenta(s: LocalSale): String = when {
    // Otra moneda no se repite sola: habría que volver a pedir la tasa
    positivo(s.otherAmt) -> "Otra"
    positivo(s.paidUsd) && positivo(s.paidCup) -> "Mixto"
    positivo(s.paidCup) -> "CUP"
    else -> "USD"
}

/**
 * Sugiere moneda y tarjeta mirando las últimas ventas, no al cliente: la app no
 * tiene clientes identificables. Devuelve null si hay menos de [minimo] ventas
 * pagadas o si todas fueron en otra moneda. En empate gana la más reciente.
 */
fun sugerenciaDeCobro(previas: List<LocalSale>, minimo: Int = MIN_VENTAS_SUGERENCIA): SugerenciaCobro? {
    val ultimas = previas.filter { it.isPaid }.sortedByDescending { it.id }.take(VENTAS_MIRADAS)
    if (ultimas.size < minimo) return null
    return ultimas
        .map { SugerenciaCobro(modoDeVenta(it), it.viaUsd.trim(), it.viaCup.trim()) }
        .filter { it.mode != "Otra" }
        .groupingBy { it }
        .eachCount()
        .entries
        .maxByOrNull { it.value }
        ?.key
}

/** El aviso está callado hasta esta marca, después de «Ahora no» */
fun sugerenciaSilenciada(prefs: SharedPreferences, ahoraMs: Long = System.currentTimeMillis()): Boolean =
    prefs.getLong(CLAVE_SUGERENCIA, 0L) > ahoraMs

fun silenciarSugerencia(
    prefs: SharedPreferences,
    ahoraMs: Long = System.currentTimeMillis(),
    dias: Long = DIAS_SILENCIO_SUGERENCIA
) {
    prefs.edit().putLong(CLAVE_SUGERENCIA, ahoraMs + dias * 24L * 60L * 60L * 1000L).apply()
}
