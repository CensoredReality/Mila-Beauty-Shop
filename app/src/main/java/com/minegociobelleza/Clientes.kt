package com.minegociobelleza

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
    val ultimoUso: Long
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
fun fichasDeClientes(sales: List<LocalSale>, clientes: List<Cliente>): List<FichaCliente> {
    val guardados = clientes.associateBy { it.nombreNorm }
    val enVentas = sales
        .filter { !esClienteGenerico(it.client) }
        .groupBy { normCliente(it.client) }

    val nombres = (guardados.keys + enVentas.keys).filter { it.isNotBlank() }
    return nombres.map { norm ->
        val c = guardados[norm]
        val delCliente = enVentas[norm].orEmpty()
        val pendientes = pendientesDe(sales, norm)
        FichaCliente(
            nombre = c?.nombre ?: delCliente.firstOrNull()?.client?.trim() ?: norm,
            deudaUsd = sumaUsd(pendientes),
            pendientes = pendientes.size,
            limiteUsd = c?.let { MoneyHelper.parse(it.limiteUsd) }?.takeIf { it.signum() > 0 },
            ultimoUso = c?.ultimoUso
                ?: (pendientes.maxOfOrNull { it.id } ?: delCliente.maxOfOrNull { it.id } ?: 0L)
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
    fechaTexto: String = ""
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

    val fichas = remember(sales, clientes) { fichasDeClientes(sales, clientes) }
    val visibles = remember(fichas, query) {
        val q = normCliente(query)
        if (q.isEmpty()) fichas else fichas.filter { normCliente(it.nombre).contains(q) }
    }
    val totalDeuda = remember(fichas) { fichas.fold(BigDecimal.ZERO) { a, f -> a.add(f.deudaUsd) } }
    val deudores = remember(fichas) { fichas.count { it.deudaUsd.signum() > 0 } }

    fun cobrarTodo(f: FichaCliente) {
        val norm = normCliente(f.nombre)
        onSave(sales.map { if (!it.isPaid && normCliente(it.client) == norm) it.copy(isPaid = true) else it })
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
                                if (f.limiteUsd != null) {
                                    Text(
                                        if (f.sobrepasa) "Pasó su límite de ${montoUsd(f.limiteUsd)} USD"
                                        else "Límite de fiado: ${montoUsd(f.limiteUsd)} USD",
                                        fontSize = 12.sp,
                                        color = if (f.sobrepasa) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TextButton(onClick = { limiteDe = f }, modifier = Modifier.heightIn(min = 44.dp)) { Text("Límite de fiado") }
                                    if (f.pendientes > 0) TextButton(onClick = { cobrandoTodo = f }, modifier = Modifier.heightIn(min = 44.dp)) {
                                        Text("Cobrar todo")
                                    }
                                    if (f.pendientes > 0) TextButton(modifier = Modifier.heightIn(min = 44.dp), onClick = {
                                        val texto = textoEstadoCuenta(
                                            f.nombre, sales,
                                            negocio = prefs.getString("biz_name", "") ?: "",
                                            fechaTexto = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date())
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
