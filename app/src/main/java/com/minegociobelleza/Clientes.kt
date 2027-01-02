package com.minegociobelleza

import android.content.Intent
import android.content.SharedPreferences
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Clientes con memoria y fiado controlado.
 * Todo se calcula con las ventas guardadas: no hay datos fuera del teléfono.
 */

/** Forma de comparar nombres: sin espacios de más y sin distinguir mayúsculas */
fun normCliente(nombre: String): String =
    nombre.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")

/** "Cliente" y el vacío no son una persona: no se guardan ni se les cuenta deuda */
fun esClienteGenerico(nombre: String): Boolean {
    val n = nombre.trim()
    return n.isEmpty() || n.equals("Cliente", ignoreCase = true)
}

/** Lo que un cliente debe y lo que se le puede fiar */
data class FichaCliente(
    val nombre: String,
    val deudaUsd: BigDecimal,
    val pendientes: Int,
    val limiteUsd: BigDecimal?,
    val ultimoUso: Long,
    val saldoAFavorUsd: BigDecimal = BigDecimal.ZERO
) {
    val sobrepasa: Boolean
        get() = limiteUsd != null && deudaUsd > limiteUsd
}

/** Ventas sin cobrar de un cliente, por su nombre normalizado */
private fun pendientesDe(sales: List<LocalSale>, norm: String): List<LocalSale> =
    sales.filter { !it.isPaid && normCliente(it.client) == norm }

private fun sumaUsd(sales: List<LocalSale>): BigDecimal =
    sales.fold(BigDecimal.ZERO) { a, s -> a.add(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO) }

/**
 * Une los clientes guardados con los que aparecen en cualquier venta, pagada o no.
 * Así un cliente ya registrado sigue en la lista aunque no deba nada.
 * Primero los que deben, y dentro de cada grupo el más reciente.
 */
internal fun fichasDeClientes(sales: List<LocalSale>, clientes: List<Cliente>, abonos: List<AbonoDeuda> = emptyList()): List<FichaCliente> {
    val guardados = clientes.associateBy { it.nombreNorm }
    val enVentas = sales
        .filter { !esClienteGenerico(it.client) }
        .groupBy { normCliente(it.client) }

    val nombres = (guardados.keys + enVentas.keys).filter { it.isNotBlank() }
    return nombres.map { norm ->
        val c = guardados[norm]
        val delCliente = enVentas[norm].orEmpty()
        val pendientes = pendientesDe(sales, norm)
        val saldoAFavor = abonos
            .filter { normCliente(it.cliente) == norm && it.saleId == 0L }
            .fold(BigDecimal.ZERO) { a, x -> a.add(MoneyHelper.parse(x.montoUsd) ?: BigDecimal.ZERO) }
        FichaCliente(
            nombre = c?.nombre ?: delCliente.firstOrNull()?.client?.trim() ?: norm,
            deudaUsd = sumaUsd(pendientes),
            pendientes = pendientes.size,
            limiteUsd = c?.let { MoneyHelper.parse(it.limiteUsd) }?.takeIf { it.signum() > 0 },
            ultimoUso = c?.ultimoUso
                ?: (pendientes.maxOfOrNull { it.id } ?: delCliente.maxOfOrNull { it.id } ?: 0L),
            saldoAFavorUsd = saldoAFavor
        )
    }.sortedWith(
        compareByDescending<FichaCliente> { it.deudaUsd.signum() > 0 }
            .thenByDescending { it.deudaUsd }
            .thenByDescending { it.ultimoUso }
    )
}

/** Deuda total de un nombre, en USD */
fun deudaDe(sales: List<LocalSale>, nombre: String): BigDecimal =
    sumaUsd(pendientesDe(sales, normCliente(nombre)))

// ---------- Abonos a deudas ya fiadas ----------

/** Clave donde se guarda el historial de abonos */
internal const val CLAVE_ABONOS = "abonos_json"

/** Un abono registrado sobre una venta fiada */
internal data class AbonoDeuda(
    val id: Long,
    val saleId: Long,
    val cliente: String,
    val fecha: String,
    val monto: String,
    val moneda: String,
    val montoUsd: String,
    val ts: Long
)

internal fun abonosAJson(lista: List<AbonoDeuda>): String {
    val arr = JSONArray()
    lista.forEach { a ->
        arr.put(
            JSONObject()
                .put("id", a.id)
                .put("saleId", a.saleId)
                .put("cliente", a.cliente)
                .put("fecha", a.fecha)
                .put("monto", a.monto)
                .put("moneda", a.moneda)
                .put("montoUsd", a.montoUsd)
                .put("ts", a.ts)
        )
    }
    return arr.toString()
}

internal fun abonosDesdeJson(texto: String?): List<AbonoDeuda> {
    if (texto.isNullOrBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(texto)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val monto = o.optString("monto", "")
            if (monto.isBlank()) return@mapNotNull null
            AbonoDeuda(
                id = o.optLong("id", 0L),
                saleId = o.optLong("saleId", 0L),
                cliente = o.optString("cliente", ""),
                fecha = o.optString("fecha", ""),
                monto = monto,
                moneda = o.optString("moneda", "USD"),
                montoUsd = o.optString("montoUsd", "0"),
                ts = o.optLong("ts", 0L)
            )
        }
    }.getOrDefault(emptyList())
}

internal fun leerAbonos(prefs: SharedPreferences): List<AbonoDeuda> =
    abonosDesdeJson(prefs.getString(CLAVE_ABONOS, null))

internal data class ResultadoAbono(
    val ventas: List<LocalSale>,
    val abonos: List<AbonoDeuda>
)

private fun textoMonto(v: BigDecimal): String =
    v.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

/**
 * Aplica un abono a las ventas fiadas del cliente, de la más vieja a la más nueva.
 * El monto se expresa en USD o CUP; en CUP se convierte con la tasa dada.
 * Las ventas que quedan en cero pasan a cobradas. Devuelve las ventas nuevas y
 * el historial de abonos aplicados (lo que sobra del monto no se registra).
 */
internal fun aplicarAbono(
    ventas: List<LocalSale>,
    cliente: String,
    monto: BigDecimal,
    moneda: String,
    tasa: BigDecimal,
    ahora: Long = System.currentTimeMillis()
): ResultadoAbono {
    if (monto.signum() <= 0) return ResultadoAbono(ventas, emptyList())
    val norm = normCliente(cliente)
    if (norm.isBlank()) return ResultadoAbono(ventas, emptyList())
    val montoUsd = when (moneda) {
        "CUP" -> if (tasa.signum() > 0) monto.divide(tasa, 4, RoundingMode.HALF_UP) else BigDecimal.ZERO
        "USD" -> monto
        else -> BigDecimal.ZERO
    }
    if (montoUsd.signum() <= 0) return ResultadoAbono(ventas, emptyList())
    val fecha = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ahora))
    val pendientes = ventas
        .filter {
            !it.isPaid && normCliente(it.client) == norm &&
                (MoneyHelper.parse(it.amountUsd) ?: BigDecimal.ZERO).signum() > 0
        }
        .sortedWith(compareBy({ it.dateKey }, { it.id }))
    var restante = montoUsd
    val nuevos = mutableListOf<AbonoDeuda>()
    val cambios = mutableMapOf<Long, LocalSale>()
    for (venta in pendientes) {
        if (restante.signum() <= 0) break
        val deuda = MoneyHelper.parse(venta.amountUsd) ?: BigDecimal.ZERO
        val toma = restante.min(deuda)
        if (toma.signum() <= 0) continue
        restante = restante.subtract(toma)
        val nuevaDeuda = deuda.subtract(toma).setScale(2, RoundingMode.HALF_UP)
        val actualizada = if (nuevaDeuda.signum() <= 0) {
            venta.copy(isPaid = true)
        } else {
            val ratio = nuevaDeuda.divide(deuda, 8, RoundingMode.HALF_UP)
            fun escala(valor: String): String {
                if (valor.isBlank()) return ""
                val v = MoneyHelper.parse(valor) ?: return valor
                return v.multiply(ratio).setScale(2, RoundingMode.HALF_UP)
                    .stripTrailingZeros().toPlainString()
            }
            venta.copy(
                amountUsd = textoMonto(nuevaDeuda),
                paidUsd = escala(venta.paidUsd),
                paidCup = escala(venta.paidCup),
                otherAmt = escala(venta.otherAmt)
            )
        }
        cambios[venta.id] = actualizada
        val aplicadoMoneda = if (moneda == "CUP") {
            textoMonto(toma.multiply(tasa))
        } else {
            textoMonto(toma)
        }
        nuevos += AbonoDeuda(
            id = ahora + nuevos.size,
            saleId = venta.id,
            cliente = venta.client.trim().ifBlank { cliente.trim() },
            fecha = fecha,
            monto = aplicadoMoneda,
            moneda = moneda,
            montoUsd = textoMonto(toma),
            ts = ahora
        )
    }
    // Lo que sobra del abono no se pierde: queda como saldo a favor del cliente (saleId = 0)
    if (restante.signum() > 0) {
        val sobranteMoneda = if (moneda == "CUP") textoMonto(restante.multiply(tasa)) else textoMonto(restante)
        nuevos += AbonoDeuda(
            id = ahora + nuevos.size + 1,
            saleId = 0L,
            cliente = cliente.trim(),
            fecha = fecha,
            monto = sobranteMoneda,
            moneda = moneda,
            montoUsd = textoMonto(restante),
            ts = ahora
        )
    }
    if (nuevos.isEmpty()) return ResultadoAbono(ventas, emptyList())
    return ResultadoAbono(ventas.map { cambios[it.id] ?: it }, nuevos)
}

/** Aviso corto de fiado para el formulario de venta; null si no hay nada que avisar */
fun avisoFiado(nombre: String, sales: List<LocalSale>, limiteUsd: String?): String? {
    if (esClienteGenerico(nombre)) return null
    val deuda = deudaDe(sales, nombre)
    if (deuda.signum() <= 0) return null
    val quien = nombre.trim()
    val limite = MoneyHelper.parse(limiteUsd ?: "")?.takeIf { it.signum() > 0 }
    return when {
        limite != null && deuda >= limite ->
            "$quien debe ${montoUsd(deuda)} USD y ya llegó a su límite de ${montoUsd(limite)} USD."
        limite != null ->
            "$quien debe ${montoUsd(deuda)} USD. Su límite es ${montoUsd(limite)} USD."
        else ->
            "$quien debe ${montoUsd(deuda)} USD de ventas anteriores."
    }
}

/**
 * Nombres que empiezan por lo escrito, primero los más usados.
 * Sirve para los chips del formulario de venta.
 */
fun sugerenciasDeClientes(
    escrito: String,
    clientes: List<Cliente>,
    sales: List<LocalSale>,
    max: Int = 6
): List<String> {
    val q = normCliente(escrito)
    val deAgenda = clientes.sortedByDescending { it.ultimoUso }.map { it.nombre }
    val deVentas = sales.sortedByDescending { it.id }.map { it.client.trim() }
    return (deAgenda + deVentas)
        .filter { !esClienteGenerico(it) }
        .distinctBy { normCliente(it) }
        .filter { q.isEmpty() || normCliente(it).startsWith(q) }
        .filter { normCliente(it) != q }
        .take(max)
}

/** Guarda el cliente en la agenda, o solo actualiza su último uso si ya existe */
suspend fun recordarCliente(db: AppDatabase, nombre: String) {
    if (esClienteGenerico(nombre)) return
    val limpio = nombre.trim()
    val norm = normCliente(limpio)
    val dao = db.clientes()
    val actual = dao.porNombre(norm)
    val ahora = System.currentTimeMillis()
    if (actual == null) dao.save(Cliente(ahora, limpio, norm, ultimoUso = ahora))
    else dao.save(actual.copy(nombre = limpio, ultimoUso = ahora))
}

/** Guarda el límite de fiado de un cliente; vacío lo quita */
suspend fun fijarLimiteFiado(db: AppDatabase, nombre: String, limite: String) {
    if (esClienteGenerico(nombre)) return
    val limpio = nombre.trim()
    val norm = normCliente(limpio)
    val dao = db.clientes()
    val actual = dao.porNombre(norm)
    val valor = if (limite.isBlank()) "" else limite.trim().replace(",", ".")
    if (actual == null) dao.save(Cliente(System.currentTimeMillis(), limpio, norm, valor, System.currentTimeMillis()))
    else dao.save(actual.copy(limiteUsd = valor, nombre = limpio))
}

/**
 * Texto del estado de cuenta de un cliente, listo para enviar por WhatsApp u otra app.
 * Lista las ventas pendientes del cliente y el total que debe.
 */
fun textoEstadoCuenta(
    nombre: String,
    sales: List<LocalSale>,
    negocio: String = "",
    fechaTexto: String = "",
    saldoAFavorUsd: BigDecimal = BigDecimal.ZERO
): String {
    val pendientes = pendientesDe(sales, normCliente(nombre)).sortedWith(compareBy({ it.dateKey }, { it.id }))
    val total = sumaUsd(pendientes)
    val entradaFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val salidaFmt = SimpleDateFormat("dd/MM/yyyy", Locale.US)
    val lineas = mutableListOf<String>()
    lineas.add("Estado de cuenta")
    if (negocio.isNotBlank()) lineas.add(negocio.trim())
    lineas.add("Cliente: ${nombre.trim()}")
    if (fechaTexto.isNotBlank()) lineas.add("Fecha: $fechaTexto")
    lineas.add("")
    pendientes.forEach { s ->
        val fecha = runCatching { salidaFmt.format(entradaFmt.parse(s.dateKey)!!) }.getOrDefault(s.dateKey)
        val monto = montoUsd(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO)
        lineas.add("• $fecha · ${s.product.trim().ifBlank { "Venta" }} · $monto USD")
    }
    lineas.add("")
    val cuantas = if (pendientes.size == 1) "1 venta" else "${pendientes.size} ventas"
    lineas.add("Total pendiente: ${montoUsd(total)} USD ($cuantas)")
    if (saldoAFavorUsd.signum() > 0) lineas.add("Saldo a favor: ${montoUsd(saldoAFavorUsd)} USD")
    return lineas.joinToString("\n")
}

/** Pantalla de clientes: deudas, límites y cobro rápido del fiado */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClientesDialog(
    sales: List<LocalSale>,
    onSave: (List<LocalSale>) -> Unit,
    queryInicial: String? = null,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { Demo.prefs(context) }
    val db = remember { AppDatabase.get(context) }
    val clientes by db.clientes().observeAll().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf(queryInicial ?: "") }
    var limiteDe by remember { mutableStateOf<FichaCliente?>(null) }
    var cobrandoTodo by remember { mutableStateOf<FichaCliente?>(null) }
    var abonando by remember { mutableStateOf<FichaCliente?>(null) }
    var viendoAbonos by remember { mutableStateOf<FichaCliente?>(null) }
    var abonos by remember { mutableStateOf(leerAbonos(prefs)) }
    val tasaActual = remember(prefs) {
        MoneyHelper.parse(prefs.getString("rate", "400") ?: "400") ?: BigDecimal("400")
    }

    val fichas = remember(sales, clientes, abonos) { fichasDeClientes(sales, clientes, abonos) }
    val visibles = remember(fichas, query) {
        val q = normCliente(query)
        if (q.isEmpty()) fichas else fichas.filter { normCliente(it.nombre).contains(q) }
    }
    val totalDeuda = remember(fichas) { fichas.fold(BigDecimal.ZERO) { a, f -> a.add(f.deudaUsd) } }
    val deudores = remember(fichas) { fichas.count { it.deudaUsd.signum() > 0 } }

    fun cobrarTodo(f: FichaCliente) {
        val norm = normCliente(f.nombre)
        val pendientes = sales.filter { !it.isPaid && normCliente(it.client) == norm }
        val ahora = System.currentTimeMillis()
        val fecha = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ahora))
        val nuevosAbonos = pendientes.map { s ->
            AbonoDeuda(
                id = ahora + s.id,
                saleId = s.id,
                cliente = s.client.trim().ifBlank { f.nombre },
                fecha = fecha,
                monto = s.amountUsd,
                moneda = "USD",
                montoUsd = s.amountUsd,
                ts = ahora
            )
        }
        onSave(sales.map { if (!it.isPaid && normCliente(it.client) == norm) it.copy(isPaid = true) else it })
        if (nuevosAbonos.isNotEmpty()) {
            val lista = abonos + nuevosAbonos
            abonos = lista
            prefs.edit().putString(CLAVE_ABONOS, abonosAJson(lista)).apply()
        }
    }

    VendiFullScreen(title = "Clientes y fiado", onClose = onClose) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            VendiCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Te deben", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "${montoUsd(totalDeuda)} USD",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (totalDeuda.signum() > 0) MaterialTheme.colorScheme.tertiary
                        else MaterialTheme.colorScheme.onSurface,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                    Text(
                        if (deudores == 0) "Nadie te debe nada."
                        else "$deudores ${if (deudores == 1) "cliente" else "clientes"} con ventas por cobrar",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Buscar cliente") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            if (visibles.isEmpty()) {
                VendiEmptyState(
                    titulo = if (fichas.isEmpty()) "Aún no hay clientes." else "Ningún cliente coincide.",
                    detalle = if (fichas.isEmpty())
                        "Escribe el nombre al anotar una venta y queda guardado aquí, con lo que deba."
                    else "Prueba con otro nombre.",
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                // Sin LazyColumn: la pantalla completa ya tiene scroll vertical.
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    visibles.forEach { f ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(
                                1.dp,
                                if (f.sobrepasa) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.Person,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        f.nombre,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Text(
                                    when {
                                        f.pendientes == 0 -> "Sin deudas."
                                        f.pendientes == 1 -> "Debe ${montoUsd(f.deudaUsd)} USD · 1 venta por cobrar"
                                        else -> "Debe ${montoUsd(f.deudaUsd)} USD · ${f.pendientes} ventas por cobrar"
                                    },
                                    fontSize = 13.sp,
                                    color = if (f.deudaUsd.signum() > 0) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )
                                if (f.saldoAFavorUsd.signum() > 0) {
                                    Text(
                                        "Saldo a favor: ${montoUsd(f.saldoAFavorUsd)} USD",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                                if (f.limiteUsd != null) {
                                    Text(
                                        if (f.sobrepasa) "Pasó su límite de ${montoUsd(f.limiteUsd)} USD"
                                        else "Límite de fiado: ${montoUsd(f.limiteUsd)} USD",
                                        fontSize = 12.sp,
                                        color = if (f.sobrepasa) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                val tieneAbonos = abonos.any { normCliente(it.cliente) == normCliente(f.nombre) }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (f.pendientes > 0) TextButton(onClick = { abonando = f }, modifier = Modifier.heightIn(min = 44.dp)) {
                                        Text("Abonar")
                                    }
                                    if (tieneAbonos) TextButton(onClick = { viendoAbonos = f }, modifier = Modifier.heightIn(min = 44.dp)) {
                                        Text("Abonos")
                                    }
                                    TextButton(onClick = { limiteDe = f }, modifier = Modifier.heightIn(min = 44.dp)) { Text("Límite de fiado") }
                                    if (f.pendientes > 0) TextButton(onClick = { cobrandoTodo = f }, modifier = Modifier.heightIn(min = 44.dp)) {
                                        Text("Cobrar todo")
                                    }
                                    if (f.pendientes > 0) TextButton(modifier = Modifier.heightIn(min = 44.dp), onClick = {
                                        val texto = textoEstadoCuenta(
                                            f.nombre, sales,
                                            negocio = prefs.getString("biz_name", "") ?: "",
                                            fechaTexto = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date()),
                                            saldoAFavorUsd = f.saldoAFavorUsd
                                        )
                                        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                                            .putExtra(Intent.EXTRA_TEXT, texto)
                                        runCatching { context.startActivity(Intent.createChooser(send, "Compartir estado de cuenta")) }
                                    }) { Text("Estado de cuenta") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    cobrandoTodo?.let { f ->
        AlertDialog(
            onDismissRequest = { cobrandoTodo = null },
            title = { Text("¿Cobrar todo lo de ${f.nombre}?") },
            text = {
                Text(
                    if (f.pendientes == 1) "Se marcará 1 venta como cobrada y dejará de contar como deuda."
                    else "Se marcarán ${f.pendientes} ventas como cobradas (${montoUsd(f.deudaUsd)} USD) y dejarán de contar como deuda."
                )
            },
            confirmButton = {
                TextButton({
                    cobrarTodo(f)
                    cobrandoTodo = null
                }) { Text("Cobrar todo") }
            },
            dismissButton = { TextButton({ cobrandoTodo = null }) { Text("Cancelar") } }
        )
    }

    abonando?.let { f ->
        var monto by remember(f.nombre) { mutableStateOf("") }
        var moneda by remember(f.nombre) { mutableStateOf("USD") }
        var intento by remember(f.nombre) { mutableStateOf(false) }
        val valor = MoneyHelper.parse(monto) ?: BigDecimal.ZERO
        val valorUsd = when (moneda) {
            "CUP" -> if (tasaActual.signum() > 0) valor.divide(tasaActual, 2, RoundingMode.HALF_UP) else BigDecimal.ZERO
            else -> valor
        }
        val invalido = valor.signum() <= 0 || valorUsd.signum() <= 0
        val excede = valorUsd > f.deudaUsd
        AlertDialog(
            onDismissRequest = { abonando = null },
            title = { Text("Abonar a ${f.nombre}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Debe ${montoUsd(f.deudaUsd)} USD.", fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("USD", "CUP").forEach { c ->
                            FilterChip(selected = moneda == c, onClick = { moneda = c }, label = { Text(c) })
                        }
                    }
                    AmountInput(
                        value = monto,
                        onValueChange = { monto = it; if (it.isNotBlank()) intento = false },
                        label = if (moneda == "CUP") "Monto del abono en CUP" else "Monto del abono en USD"
                    )
                    if (moneda == "CUP" && valor.signum() > 0) {
                        Text("≈ ${montoUsd(valorUsd)} USD", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (intento && invalido) Text(
                        "Escribe un monto mayor que cero.", fontSize = 12.sp, color = MaterialTheme.colorScheme.error
                    )
                    if (intento && !invalido && excede) Text(
                        "El excedente quedará como saldo a favor del cliente.", fontSize = 12.sp, color = MaterialTheme.colorScheme.tertiary
                    )
                }
            },
            confirmButton = {
                TextButton({
                    intento = true
                    if (!invalido) {
                        val res = aplicarAbono(sales, f.nombre, valor, moneda, tasaActual)
                        if (res.abonos.isNotEmpty()) {
                            onSave(res.ventas)
                            val lista = abonos + res.abonos
                            abonos = lista
                            prefs.edit().putString(CLAVE_ABONOS, abonosAJson(lista)).apply()
                            Toast.makeText(context, "Abono registrado", Toast.LENGTH_SHORT).show()
                        }
                        abonando = null
                    }
                }) { Text("Abonar") }
            },
            dismissButton = { TextButton({ abonando = null }) { Text("Cancelar") } }
        )
    }

    viendoAbonos?.let { f ->
        val lista = abonos
            .filter { normCliente(it.cliente) == normCliente(f.nombre) }
            .sortedByDescending { it.ts }
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val fmtSalida = SimpleDateFormat("dd/MM/yyyy", Locale.US)
        AlertDialog(
            onDismissRequest = { viendoAbonos = null },
            title = { Text("Abonos de ${f.nombre}") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (lista.isEmpty()) Text("Sin abonos registrados.", fontSize = 13.sp)
                    lista.forEach { a ->
                        val fecha = runCatching {
                            fmtSalida.format(fmt.parse(a.fecha)!!)
                        }.getOrDefault(a.fecha)
                        val monto = MoneyHelper.parse(a.monto) ?: BigDecimal.ZERO
                        Text(
                            "$fecha · ${montoUsd(monto)} ${a.moneda}",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            },
            confirmButton = { TextButton({ viendoAbonos = null }) { Text("Cerrar") } }
        )
    }

    limiteDe?.let { f ->
        var entrada by remember(f.nombre) {
            mutableStateOf(f.limiteUsd?.stripTrailingZeros()?.toPlainString() ?: "")
        }
        AlertDialog(
            onDismissRequest = { limiteDe = null },
            title = { Text("Límite de fiado") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "¿Cuánto puedes fiarle a ${f.nombre}? Se avisa cuando la deuda llegue a esa cifra. Deja el campo vacío para no poner límite.",
                        fontSize = 13.sp
                    )
                    AmountInput(
                        value = entrada,
                        onValueChange = { entrada = it },
                        label = "Límite en USD"
                    )
                }
            },
            confirmButton = {
                TextButton({
                    val texto = entrada.trim()
                    scope.launch {
                        fijarLimiteFiado(db, f.nombre, texto)
                        limiteDe = null
                    }
                }) { Text("Guardar") }
            },
            dismissButton = {
                Row {
                    if (f.limiteUsd != null) TextButton({
                        scope.launch {
                            fijarLimiteFiado(db, f.nombre, "")
                            limiteDe = null
                        }
                    }) { Text("Quitar") }
                    TextButton({ limiteDe = null }) { Text("Cancelar") }
                }
            }
        )
    }
}

/** Texto corto de la deuda total, para otras pantallas */
internal fun deudaTotalTexto(sales: List<LocalSale>): String {
    val total = sales.filter { !it.isPaid && !esClienteGenerico(it.client) }
        .fold(BigDecimal.ZERO) { a, s -> a.add(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO) }
        .setScale(2, RoundingMode.HALF_UP)
    return if (total.signum() <= 0) "Sin fiado pendiente" else "${montoUsd(total)} USD por cobrar"
}
