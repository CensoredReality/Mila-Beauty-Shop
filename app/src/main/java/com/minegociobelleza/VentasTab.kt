package com.minegociobelleza

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.launch
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.withTransaction
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.*

@Entity(tableName = "sales")
data class LocalSale(
    @PrimaryKey val id: Long,
    val client: String,
    val product: String,
    val amountUsd: String,
    val dateKey: String,
    val isPaid: Boolean,
    val paidUsd: String = "",
    val paidCup: String = "",
    val otherCur: String = "",
    val otherAmt: String = "",
    val viaUsd: String = "", // "" = efectivo; si no, tarjeta o "Transferencia"
    val viaCup: String = "",
    val viaOther: String = "",
    val vueltoCup: String = "",
    @ColumnInfo(defaultValue = "0") val wholesale: Boolean = false,
    @ColumnInfo(defaultValue = "") val lines: String = ""
)

/** Filtros rápidos de la lista de ventas */
enum class FiltroVentas(val etiqueta: String) {
    TODAS("Todas"),
    COBRADAS("Cobradas"),
    POR_COBRAR("Por cobrar")
}

/**
 * Ventas que coinciden con el texto y el filtro. El texto mira cliente, producto
 * y monto; no distingue mayúsculas de minúsculas.
 */
internal fun filtrarVentas(
    ventas: List<LocalSale>,
    texto: String,
    filtro: FiltroVentas = FiltroVentas.TODAS
): List<LocalSale> {
    val q = texto.trim()
    return ventas.filter { s ->
        val pasaFiltro = when (filtro) {
            FiltroVentas.TODAS -> true
            FiltroVentas.COBRADAS -> s.isPaid
            FiltroVentas.POR_COBRAR -> !s.isPaid
        }
        pasaFiltro && (q.isEmpty() ||
            s.client.contains(q, ignoreCase = true) ||
            s.product.contains(q, ignoreCase = true) ||
            s.amountUsd.contains(q, ignoreCase = true))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VentasTab(
    sales: List<LocalSale>,
    onSave: (List<LocalSale>) -> Unit,
    onNew: () -> Unit,
    action: String? = null,
    onActionDone: () -> Unit = {}
) {
    val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    val todayLabel = remember { SimpleDateFormat("dd/MM/yyyy", Locale("es", "CU")).format(Date()) }
    val parser = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val dayFmt = remember { SimpleDateFormat("EEEE d/MM/yyyy", Locale("es", "CU")) }

    fun formatDayLabel(dateKey: String): String {
        val parsed = runCatching { parser.parse(dateKey) }.getOrNull() ?: return dateKey
        val label = dayFmt.format(parsed).replaceFirstChar { it.uppercase() }
        return if (dateKey == todayKey) "Hoy · $label" else label
    }

    var editing by remember { mutableStateOf<LocalSale?>(null) }
    var deleting by remember { mutableStateOf<LocalSale?>(null) }
    var ultimaBorrada by remember { mutableStateOf<LocalSale?>(null) }
    val prefs = androidx.compose.ui.platform.LocalContext.current
        .getSharedPreferences("belleza_prefs", android.content.Context.MODE_PRIVATE)

    editing?.let { old ->
        val rate = MoneyHelper.parse(prefs.getString("rate", "400") ?: "400") ?: BigDecimal("400")
        NuevaVenta(rate, { editing = null }, old) { new ->
            onSave(sales.map { if (it.id == new.id) new else it }); editing = null
        }
    }
    // Aviso de "Deshacer" durante 5 segundos después de borrar una venta
    ultimaBorrada?.let { borrada ->
        LaunchedEffect(borrada.id) {
            kotlinx.coroutines.delay(5000)
            ultimaBorrada = null
        }
        AlertDialog(
            onDismissRequest = { ultimaBorrada = null },
            text = { Text("Venta borrada") },
            confirmButton = {
                TextButton({ onSave(sales + borrada); ultimaBorrada = null }) { Text("Deshacer") }
            }
        )
    }
    deleting?.let { sale ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("¿Borrar esta venta?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${sale.client} · ${sale.product}", fontWeight = FontWeight.SemiBold)
                    Text(detalleCobro(sale), fontSize = 13.sp)
                    Text(
                        "La venta sale de la caja y de las métricas del día. Si fue un error, podrás deshacerlo durante unos segundos.",
                        fontSize = 13.sp
                    )
                }
            },
            confirmButton = { TextButton({ onSave(sales.filterNot { it.id == sale.id }); ultimaBorrada = sale; deleting = null }) { Text("Sí, borrar") } },
            dismissButton = { TextButton({ deleting = null }) { Text("Cancelar") } }
        )
    }

    var closing by remember { mutableStateOf(false) }
    if (closing) CierreCaja(sales, todayKey) { closing = false }
    var catalogo by remember { mutableStateOf(false) }
    if (catalogo) CatalogoDialog { catalogo = false }
    var pedidos by remember { mutableStateOf(false) }
    var cobrando by remember { mutableStateOf<Pedido?>(null) }
    val pctx = androidx.compose.ui.platform.LocalContext.current
    val db = remember { AppDatabase.get(pctx) }
    val pscope = androidx.compose.runtime.rememberCoroutineScope()
    val rateP = MoneyHelper.parse(Demo.prefs(pctx)
        .getString("rate", "400") ?: "400") ?: BigDecimal("400")
    // Acciones que llegan desde el menú lateral
    LaunchedEffect(action) {
        when (action) {
            "catalogo" -> catalogo = true
            "cierre" -> closing = true
            "pedidos" -> pedidos = true
        }
        if (action != null) onActionDone()
    }
    if (pedidos) PedidosDialog(rateP, { pedidos = false }) { cobrando = it; pedidos = false }
    cobrando?.let { pedido ->
        val draft = remember(pedido.id) { pedido.toDraft(rateP) }
        NuevaVenta(rateP, { cobrando = null }, draft) { sale ->
            pscope.launch {
                db.withTransaction {
                    db.sales().insertAll(listOf(sale))
                    db.pedidos().delete(pedido.id)
                }
                VentasWidget.actualizar(pctx)
            }
            cobrando = null
        }
    }

    val bottomSpace = vendiBottomSpace()
    var viewMode by remember { mutableIntStateOf(0) }
    var expandedDay by remember { mutableStateOf<String?>(todayKey) }
    var query by remember { mutableStateOf("") }
    var filtro by remember { mutableIntStateOf(0) }

    val filtroActual = FiltroVentas.entries[filtro.coerceIn(0, FiltroVentas.entries.lastIndex)]
    val lista = remember(sales, query, filtroActual) { filtrarVentas(sales, query, filtroActual) }

    val groupedByDay = remember(lista) {
        lista.groupBy { it.dateKey }.toSortedMap(compareByDescending { it })
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val today = remember(sales, todayKey) { sales.filter { it.dateKey == todayKey } }
        VendiCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Cobrado hoy", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                AmountText(cobrado(today), fontSize = 20)
                Text(equivalente(today), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        PrimaryActionButton("+ Nueva venta", onNew, Modifier.fillMaxWidth())
        val (btnPedidosSrc, btnPedidosMod) = pressFeedback("pedidos")
        OutlinedButton(
            onClick = { pedidos = true },
            interactionSource = btnPedidosSrc,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().then(btnPedidosMod)
        ) { Text("Pedidos pendientes") }

        if (sales.isNotEmpty()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Buscar venta") },
                placeholder = { Text("Cliente, producto o monto") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = if (query.isEmpty()) null else {
                    { IconButton({ query = "" }) { Icon(Icons.Default.Close, contentDescription = "Borrar búsqueda") } }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FiltroVentas.entries.forEachIndexed { i, f ->
                    FilterChip(
                        selected = filtro == i,
                        onClick = { filtro = i },
                        label = { Text(f.etiqueta) }
                    )
                }
            }
            if (query.isNotBlank() || filtroActual != FiltroVentas.TODAS) {
                Text(
                    "${lista.size} de ${sales.size} ventas",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (sales.isNotEmpty()) {
            SegmentedPillBar(
                options = listOf("Día a día", "Todas"),
                selectedIndex = viewMode,
                modifier = Modifier.fillMaxWidth(),
                onSelect = { viewMode = it }
            )
        }

        if (sales.isEmpty()) {
            VendiEmptyState(
                titulo = "Aún no hay ventas anotadas.",
                detalle = "Toca «+ Nueva venta» y la primera aparece aquí, con su fecha y su monto.",
                modifier = Modifier.fillMaxWidth()
            )
        } else if (lista.isEmpty()) {
            VendiEmptyState(
                titulo = "Ninguna venta coincide.",
                detalle = "Prueba con otro texto o quita el filtro.",
                modifier = Modifier.fillMaxWidth()
            )
        } else if (viewMode == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().vendiEdgeFade(bottomFadeHeight = bottomSpace + VendiScroll.BottomFadeExtra),
                contentPadding = PaddingValues(top = VendiScroll.ContentPadding, bottom = bottomSpace),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                groupedByDay.forEach { (dateKey, daySales) ->
                    item(key = dateKey) {
                        val isExpanded = expandedDay == dateKey
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { expandedDay = if (isExpanded) null else dateKey }
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(formatDayLabel(dateKey), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text(
                                            "${daySales.size} ${if (daySales.size == 1) "venta" else "ventas"}",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp
                                        )
                                    }
                                    AmountText(
                                        cobrado(daySales),
                                        fontSize = 13,
                                        maxLines = 1,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                                        modifier = Modifier.padding(end = 6.dp)
                                    )
                                    Icon(
                                        if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Ver detalle",
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                AnimatedVisibility(
                                    visible = isExpanded,
                                    enter = expandVertically(tween(VendiMotion.ENTER_MS, easing = VendiMotion.easing)) +
                                        fadeIn(tween(VendiMotion.ENTER_MS, easing = VendiMotion.easing)),
                                    exit = shrinkVertically(tween(VendiMotion.EXIT_MS, easing = VendiMotion.easing)) +
                                        fadeOut(tween(VendiMotion.EXIT_MS, easing = VendiMotion.easing))
                                ) {
                                    Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
                                        HorizontalDivider(modifier = Modifier.padding(bottom = 6.dp))
                                        daySales.forEach { sale ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("${sale.client} · ${sale.product}", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                                    Text(
                                                        detalleCobro(sale),
                                                        fontSize = 12.sp,
                                                        color = if (sale.isPaid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                    )
                                                    TransferenciaLabel(sale)
                                                }
                                                val (ipPaid1Src, ipPaid1Mod) = pressFeedback(sale.id)
                                                if (!sale.isPaid) {
                                                    IconButton(onClick = {
                                                        onSave(sales.map { if (it.id == sale.id) it.copy(isPaid = true) else it })
                                                    }, interactionSource = ipPaid1Src, modifier = ipPaid1Mod) {
                                                        Icon(Icons.Default.CheckCircle, contentDescription = "Marcar pagado", tint = MaterialTheme.colorScheme.secondary)
                                                    }
                                                }
                                                val (ipEdit1Src, ipEdit1Mod) = pressFeedback(sale.id + 1)
                                                IconButton(onClick = { editing = sale }, interactionSource = ipEdit1Src, modifier = ipEdit1Mod) {
                                                    Icon(Icons.Default.Edit, contentDescription = "Editar", tint = MaterialTheme.colorScheme.secondary)
                                                }
                                                val (ipDel1Src, ipDel1Mod) = pressFeedback(sale.id + 2)
                                                IconButton(onClick = { deleting = sale }, interactionSource = ipDel1Src, modifier = ipDel1Mod) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Borrar", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().vendiEdgeFade(bottomFadeHeight = bottomSpace + VendiScroll.BottomFadeExtra),
                contentPadding = PaddingValues(top = VendiScroll.ContentPadding, bottom = bottomSpace),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    val mayoristas = lista.count { it.wholesale }
                    Text(
                        "Regulares: ${lista.size - mayoristas} · Mayoristas: $mayoristas",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                items(lista, key = { it.id }) { sale ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (sale.wholesale) MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.surface,
                            contentColor = if (sale.wholesale) MaterialTheme.colorScheme.onSecondaryContainer
                                else MaterialTheme.colorScheme.onSurface
                        ),
                        border = BorderStroke(
                            if (sale.wholesale) 2.dp else 1.dp,
                            if (sale.wholesale) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                if (sale.wholesale) Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        "MAYORISTA", color = MaterialTheme.colorScheme.onPrimary,
                                        fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text("${sale.client} · ${sale.product}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(
                                    "${detalleCobro(sale)} · ${sale.dateKey}",
                                    fontSize = 12.sp,
                                    color = if (sale.isPaid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )
                                TransferenciaLabel(sale)
                            }
                            val (ipPaid2Src, ipPaid2Mod) = pressFeedback(sale.id)
                            if (!sale.isPaid) {
                                IconButton(
                                    onClick = {
                                        onSave(sales.map { if (it.id == sale.id) it.copy(isPaid = true) else it })
                                    },
                                    interactionSource = ipPaid2Src, modifier = ipPaid2Mod
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = "Marcar pagado", tint = MaterialTheme.colorScheme.secondary)
                                }
                            }
                            val (ipEdit2Src, ipEdit2Mod) = pressFeedback(sale.id + 1)
                            IconButton(onClick = { editing = sale }, interactionSource = ipEdit2Src, modifier = ipEdit2Mod) {
                                Icon(Icons.Default.Edit, contentDescription = "Editar", tint = MaterialTheme.colorScheme.secondary)
                            }
                            val (ipDel2Src, ipDel2Mod) = pressFeedback(sale.id + 2)
                            IconButton(onClick = { deleting = sale }, interactionSource = ipDel2Src, modifier = ipDel2Mod) {
                                Icon(Icons.Default.Delete, contentDescription = "Borrar", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun cierreTexto(sales: List<LocalSale>): String {
    val totals = linkedMapOf<String, LinkedHashMap<String, BigDecimal>>("" to linkedMapOf())
    fun add(via: String, cur: String, amount: String) {
        val v = MoneyHelper.parse(amount) ?: return
        if (v.signum() == 0) return
        val m = totals.getOrPut(via) { linkedMapOf() }
        m[cur] = (m[cur] ?: BigDecimal.ZERO).add(v)
    }
    sales.forEach { s ->
        val old = s.paidUsd.isEmpty() && s.paidCup.isEmpty() && s.otherAmt.isEmpty()
        add(s.viaUsd, "USD", if (old) s.amountUsd else s.paidUsd)
        add(s.viaCup, "CUP", s.paidCup)
        add(s.viaOther, s.otherCur, s.otherAmt)
        MoneyHelper.parse(s.vueltoCup)?.let { add("", "CUP", it.negate().toPlainString()) }
    }
    val change = sales.fold(BigDecimal.ZERO) { a, s -> a.add(MoneyHelper.parse(s.vueltoCup) ?: BigDecimal.ZERO) }
    return totals.entries.joinToString("\n\n") { (via, m) ->
        val title = when (via) { "" -> "Efectivo"; "Transferencia" -> via; else -> "Transferencia ($via)" }
        val values = if (m.isEmpty()) "0" else m.entries.joinToString(" · ") { "${it.value.stripTrailingZeros().toPlainString()} ${it.key}" }
        "$title:\n$values"
    } + (if (change.signum() > 0) "\n\nVuelto entregado: ${change.stripTrailingZeros().toPlainString()} CUP (ya restado)" else "") +
        "\n\nVentas: ${sales.size}"
}

@Composable
internal fun CierreCaja(sales: List<LocalSale>, todayKey: String, onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val days = (sales.map { it.dateKey } + todayKey).distinct().sortedDescending()
    var index by remember { mutableIntStateOf(days.indexOf(todayKey)) }
    var verDetalle by remember { mutableStateOf(false) }
    val day = days[index.coerceIn(0, days.lastIndex)]
    val label = day.split("-").reversed().joinToString("/")
    // Las ventas antiguas sin cobrar no son dinero en caja
    val text = cierreTexto(sales.filter { it.dateKey == day && it.isPaid })
    val prefs = context.getSharedPreferences("belleza_prefs", android.content.Context.MODE_PRIVATE)
    var cerrada by remember { mutableStateOf(cerradaHoy(prefs)) }

    VendiFullScreen(
        title = "Cierre de caja",
        onClose = onClose,
        bottomBar = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(android.content.Intent.EXTRA_TEXT, "Cierre de caja $label\n\n$text")
                        runCatching { context.startActivity(android.content.Intent.createChooser(send, "Compartir cierre")) }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                ) { Text("Compartir") }
                PrimaryActionButton("Detalles", { verDetalle = true }, Modifier.weight(1f))
            }
        }
    ) {
        Column(Modifier.fillMaxWidth().privacidadBlur(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                TextButton({ index++ }, enabled = index < days.lastIndex) { Text("‹") }
                Text(label, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                TextButton({ index-- }, enabled = index > 0) { Text("›") }
            }
            Text(
                text,
                color = MaterialTheme.colorScheme.onSurface,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            // Solo el día de hoy se puede cerrar: abre la caja del próximo corte
            if (day == todayKey) {
                Spacer(Modifier.height(4.dp))
                PrimaryActionButton(
                    if (cerrada) "Caja cerrada hoy" else "Cerrar caja de hoy",
                    { registrarCorte(prefs); cerrada = true },
                    Modifier.fillMaxWidth()
                )
            }
        }
    }
    if (verDetalle) DetalleCierre(sales.filter { it.dateKey == day && it.isPaid }, label) { verDetalle = false }
}

/** Texto de las transferencias de una venta; vacío si todo fue en efectivo */
internal fun transferencias(s: LocalSale): String =
    listOf("USD" to s.viaUsd, "CUP" to s.viaCup, s.otherCur to s.viaOther)
        .filter { it.second.isNotEmpty() }
        .joinToString(" · ") { (cur, via) ->
            if (via == "Transferencia") "$cur por transferencia" else "$cur a tarjeta $via"
        }

@Composable
internal fun TransferenciaLabel(s: LocalSale) {
    val t = transferencias(s)
    if (t.isNotEmpty()) Text("💳 $t", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
}

@Composable
internal fun DetalleDia(label: String, sales: List<LocalSale>, onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val cierre = cierreTexto(sales.filter { it.isPaid })
    fun linea(s: LocalSale): String = listOf(
        (if (s.wholesale) "[MAYORISTA] " else "") + "${s.client} · ${s.product}",
        cobrado(listOf(s)),
        if (s.vueltoCup.isNotEmpty()) "Vuelto: ${s.vueltoCup} CUP" else "",
        transferencias(s).ifEmpty { "Efectivo" }
    ).filter { it.isNotEmpty() }.joinToString("\n")

    VendiFullScreen(
        title = "Detalle · $label",
        onClose = onClose,
        bottomBar = {
            OutlinedButton(
                onClick = {
                    val texto = "Ventas $label\n\n" + sales.sortedBy { it.id }.joinToString("\n\n") { linea(it) } + "\n\n" + cierre
                    val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                        .setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, texto)
                    runCatching { context.startActivity(android.content.Intent.createChooser(send, "Compartir detalle")) }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) { Text("Compartir") }
        }
    ) {
        Column(Modifier.fillMaxWidth().privacidadBlur(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            sales.sortedBy { it.id }.forEach { s ->
                Column {
                    Text(
                        java.text.SimpleDateFormat("h:mm a", java.util.Locale.US).format(java.util.Date(s.id)),
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(linea(s), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            Text("Resumen del día", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text("Mayoristas: ${sales.count { it.wholesale }} · Regulares: ${sales.count { !it.wholesale }}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(cierre, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
        }
    }
}
