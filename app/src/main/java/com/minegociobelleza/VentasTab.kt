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
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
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
    onActionDone: () -> Unit = {},
    onRecordatorio: ((LocalReminder) -> Unit)? = null,
    busquedaInicial: String? = null,
    onBusquedaUsada: () -> Unit = {},
    catalogoQuery: String? = null,
    onCatalogoQueryUsada: () -> Unit = {},
    pedidosBusqueda: String? = null,
    onPedidosBusquedaUsada: () -> Unit = {}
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
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current

    editing?.let { old ->
        val rate = MoneyHelper.parse(prefs.getString("rate", "400") ?: "400") ?: BigDecimal("400")
        NuevaVenta(rate, { editing = null }, old, onRecordatorio = onRecordatorio) { new ->
            onSave(sales.map { if (it.id == new.id) new else it }); editing = null
        }
    }
    // Aviso de "Deshacer" durante 5 segundos después de borrar una venta
    ultimaBorrada?.let { borrada ->
        val ctx = androidx.compose.ui.platform.LocalContext.current
        LaunchedEffect(borrada.id) {
            kotlinx.coroutines.delay(5000)
            ultimaBorrada = null
        }
        AlertDialog(
            onDismissRequest = { focusManager.clearFocus(); ultimaBorrada = null },
            text = { Text("Venta borrada") },
            confirmButton = {
                TextButton({ focusManager.clearFocus(); vibrarOk(ctx); sonidoDeshacer(ctx); onSave(sales + borrada); ultimaBorrada = null }) { Text("Deshacer") }
            }
        )
    }
    deleting?.let { sale ->
        val ctx = androidx.compose.ui.platform.LocalContext.current
        AlertDialog(
            onDismissRequest = { focusManager.clearFocus(); deleting = null },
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
            confirmButton = { TextButton({ focusManager.clearFocus(); vibrarOk(ctx); onSave(sales.filterNot { it.id == sale.id }); ultimaBorrada = sale; deleting = null }) { Text("Borrar venta") } },
            dismissButton = { TextButton({ focusManager.clearFocus(); deleting = null }) { Text("Cancelar") } }
        )
    }

    var closing by remember { mutableStateOf(false) }
    if (closing) CierreCaja(sales, todayKey) { closing = false }
    var catalogo by remember { mutableStateOf(false) }
    if (catalogo) CatalogoDialog(queryInicial = catalogoQuery) { catalogo = false; onCatalogoQueryUsada() }
    var pedidos by remember { mutableStateOf(false) }
    var cobrando by remember { mutableStateOf<Pedido?>(null) }
    val pctx = androidx.compose.ui.platform.LocalContext.current
    val db = remember { AppDatabase.get(pctx) }
    val pedidosPendientes by db.pedidos().observeAll().collectAsState(initial = emptyList())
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
    if (pedidos) PedidosDialog(rateP, { pedidos = false }, { cobrando = it; pedidos = false }, queryInicial = pedidosBusqueda, onRecordatorio = onRecordatorio, onPedidosBusquedaUsada = onPedidosBusquedaUsada)
    cobrando?.let { pedido ->
        val draft = remember(pedido.id) { pedido.toDraft(rateP) }
        NuevaVenta(rateP, { cobrando = null }, draft, onRecordatorio = onRecordatorio) { sale ->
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

    val context = androidx.compose.ui.platform.LocalContext.current
    val bottomSpace = vendiBottomSpace()
    var viewMode by rememberSaveable { mutableIntStateOf(0) }
    var exportarAbierto by remember { mutableStateOf(false) }
    var expandedDay by rememberSaveable { mutableStateOf<String?>(todayKey) }
    var query by rememberSaveable { mutableStateOf("") }
    var filtro by rememberSaveable { mutableIntStateOf(0) }
    // Búsqueda que llega desde la búsqueda global del menú superior
    LaunchedEffect(busquedaInicial) {
        if (!busquedaInicial.isNullOrBlank()) {
            query = busquedaInicial
            filtro = 0
            onBusquedaUsada()
        }
    }

    val filtroActual = FiltroVentas.entries[filtro.coerceIn(0, FiltroVentas.entries.lastIndex)]
    val lista = remember(sales, query, filtroActual) { filtrarVentas(sales, query, filtroActual) }

    val groupedByDay = remember(lista) {
        lista.groupBy { it.dateKey }.toSortedMap(compareByDescending { it })
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(start = 16.dp + margenLectura(), end = 16.dp + margenLectura(), top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PrimaryActionButton("+ Nueva venta", onNew, Modifier.fillMaxWidth())
        val (btnPedidosSrc, btnPedidosMod) = pressFeedback("pedidos")
        OutlinedButton(
            onClick = { pedidos = true },
            interactionSource = btnPedidosSrc,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant),
            modifier = Modifier.fillMaxWidth().then(btnPedidosMod)
        ) {
            Text(
                when (pedidosPendientes.size) {
                    0 -> "Pedidos pendientes · ninguno"
                    1 -> "Pedidos pendientes · 1"
                    else -> "Pedidos pendientes · ${pedidosPendientes.size}"
                }
            )
        }

        if (sales.isNotEmpty()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Buscar venta", fontSize = 14.sp) },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(20.dp))
                },
                trailingIcon = if (query.isEmpty()) null else {
                    {
                        IconButton({ query = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Borrar búsqueda", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(fontSize = 14.sp),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.secondary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
            ) {
                FiltroVentas.entries.forEachIndexed { i, f ->
                    FilterChip(
                        selected = filtro == i,
                        onClick = { filtro = i },
                        shape = RoundedCornerShape(16.dp),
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
            val exportables = if (lista.isEmpty()) sales else lista
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                OutlinedButton(onClick = { exportarAbierto = true }, shape = RoundedCornerShape(16.dp)) { Text("Exportar", fontSize = 13.sp) }
                DropdownMenu(expanded = exportarAbierto, onDismissRequest = { exportarAbierto = false }) {
                    DropdownMenuItem(text = { Text("Excel (.xlsx)") }, onClick = { exportarAbierto = false; exportarVentasXlsx(context, exportables) })
                    DropdownMenuItem(text = { Text("CSV") }, onClick = { exportarAbierto = false; exportarVentasCsv(context, exportables) })
                    DropdownMenuItem(text = { Text("PDF") }, onClick = { exportarAbierto = false; exportarVentasPdf(context, exportables) })
                }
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

        // Solo la lista reserva el ancho del rail lateral; el bloque superior usa todo el ancho.
        Row(Modifier.fillMaxWidth().weight(1f)) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                val estadoLista = when {
                    sales.isEmpty() -> 0
                    lista.isEmpty() -> 1
                    else -> 2
                }
                Crossfade(
                    targetState = estadoLista,
                    animationSpec = tween(VendiMotion.TAB_MS, easing = VendiMotion.easing),
                    label = "ventasEstado"
                ) { estado ->
                    when (estado) {
                        0 -> VendiEmptyState(
                            titulo = "Aún no hay ventas anotadas.",
                            detalle = "Toca «+ Nueva venta» y la primera aparece aquí, con su fecha y su monto.",
                            modifier = Modifier.fillMaxWidth()
                        )
                        1 -> VendiEmptyState(
                            titulo = "Ninguna venta coincide.",
                            detalle = "Prueba con otro texto o quita el filtro.",
                            accion = {
                                TextButton({ query = ""; filtro = 0 }) { Text("Quitar filtro") }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        else -> {
                            if (viewMode == 0) {
                                LazyColumn(
                                    modifier = Modifier.fillMaxWidth().vendiEdgeFade(bottomFadeHeight = 0.dp),
                                    contentPadding = PaddingValues(top = VendiScroll.ContentPadding, bottom = bottomSpace),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                                    CabeceraDiaVenta(
                                                        fecha = formatDayLabel(dateKey),
                                                        conteo = "${daySales.size} ${if (daySales.size == 1) "venta" else "ventas"}",
                                                        total = conMiles(cobrado(daySales)),
                                                        expandido = isExpanded,
                                                        onClick = { expandedDay = if (isExpanded) null else dateKey }
                                                    )
                                                    AnimatedVisibility(
                                                        visible = isExpanded,
                                                        enter = expandVertically(tween(VendiMotion.ENTER_MS, easing = VendiMotion.easing)) +
                                                            fadeIn(tween(VendiMotion.ENTER_MS, easing = VendiMotion.easing)),
                                                        exit = shrinkVertically(tween(VendiMotion.EXIT_MS, easing = VendiMotion.easing)) +
                                                            fadeOut(tween(VendiMotion.EXIT_MS, easing = VendiMotion.easing))
                                                    ) {
                                                        Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                            HorizontalDivider(modifier = Modifier.padding(bottom = 6.dp))
                                                            daySales.forEach { sale ->
                                                                TarjetaVentaTicket(
                                                                    sale = sale,
                                                                    onMarkPaid = { onSave(sales.map { if (it.id == sale.id) it.copy(isPaid = true) else it }) },
                                                                    onEdit = { editing = sale },
                                                                    onDelete = { deleting = sale }
                                                                )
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
                                    modifier = Modifier.fillMaxWidth().vendiEdgeFade(bottomFadeHeight = 0.dp),
                                    contentPadding = PaddingValues(top = VendiScroll.ContentPadding, bottom = bottomSpace),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                        Box(
                                            Modifier.animateItem(
                                                fadeInSpec = tween(VendiMotion.FAST_MS, easing = VendiMotion.easing),
                                                fadeOutSpec = tween(VendiMotion.EXIT_MS, easing = VendiMotion.easing),
                                                placementSpec = tween(VendiMotion.ENTER_MS, easing = VendiMotion.easing)
                                            )
                                        ) {
                                            TarjetaVentaTicket(
                                                sale = sale,
                                                onMarkPaid = { onSave(sales.map { if (it.id == sale.id) it.copy(isPaid = true) else it }) },
                                                onEdit = { editing = sale },
                                                onDelete = { deleting = sale }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.width(60.dp))
        }
    }
}

/**
 * Cabecera de un día: fecha y conteo a la izquierda, total en tnum con miles y
 * chevron a la derecha. En ancho estrecho el total baja debajo del título para
 * que la fecha no se comprima ni se parta por letras.
 */
@Composable
internal fun CabeceraDiaVenta(
    fecha: String,
    conteo: String,
    total: String,
    expandido: Boolean,
    onClick: () -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = if (expandido) "Ocultar detalle" else "Ver detalle",
                role = Role.Button,
                onClick = onClick
            )
    ) {
        val estrecho = maxWidth < 420.dp
        val titulo: @Composable (Modifier) -> Unit = { m ->
            Column(modifier = m, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    fecha,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    conteo,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        val monto: @Composable () -> Unit = {
            AmountText(
                total,
                fontSize = 13,
                maxLines = if (estrecho) 2 else 1,
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier.wrapContentWidth()
            )
        }
        val chevron: @Composable () -> Unit = {
            Icon(
                if (expandido) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary
            )
        }
        if (estrecho) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    titulo(Modifier.weight(1f, fill = true))
                    chevron()
                }
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    monto()
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                titulo(Modifier.weight(1f, fill = true))
                monto()
                chevron()
            }
        }
    }
}

/**
 * Tarjeta-ticket de una venta: cabecera de cotejo, cuerpo con ítems limpios
 * y pie con el medio de pago y las acciones. Opaca, sin blur.
 */
@Composable
internal fun TarjetaVentaTicket(
    sale: LocalSale,
    onMarkPaid: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val c = MaterialTheme.colorScheme
    val oscuro = c.background.luminance() < 0.5f
    // En claro el verde de marca cumple 8.16:1 sobre blanco; en oscuro el acento claro
    val emerald = if (oscuro) c.secondary else c.primary
    val gold = MarcaOro
    val tinta = MarcaTinta

    val totalTexto = remember(sale) {
        val usd = MoneyHelper.parse(sale.paidUsd) ?: BigDecimal.ZERO
        val cup = MoneyHelper.parse(sale.paidCup) ?: BigDecimal.ZERO
        val otro = MoneyHelper.parse(sale.otherAmt) ?: BigDecimal.ZERO
        val cur = sale.otherCur.trim()
        val partes = mutableListOf<String>()
        if (usd.signum() > 0) partes += conMiles(usd.setScale(2, RoundingMode.HALF_UP).toPlainString()) + " USD"
        if (cup.signum() > 0) partes += conMiles(cup.setScale(2, RoundingMode.HALF_UP).toPlainString()) + " CUP"
        if (otro.signum() > 0 && cur.isNotEmpty()) partes += conMiles(otro.setScale(2, RoundingMode.HALF_UP).toPlainString()) + " $cur"
        if (partes.isEmpty()) montoUsd(MoneyHelper.parse(sale.amountUsd) ?: BigDecimal.ZERO) + " USD"
        else partes.joinToString(" + ")
    }
    val hora = remember(sale.id) {
        SimpleDateFormat("h:mm a", Locale.US).format(Date(sale.id))
    }
    val folio = remember(sale.id) { "#${sale.id.toString().takeLast(4)}" }
    val pagoLinea = remember(sale) {
        if (!sale.isPaid) detalleCobro(sale)
        else {
            val base = transferencias(sale).ifEmpty { "Efectivo" }
            if (sale.vueltoCup.isNotBlank() && sale.vueltoCup != "0" && sale.vueltoCup != "0.0" && sale.vueltoCup != "0.00")
                "$base · Vuelto ${sale.vueltoCup} CUP" else base
        }
    }
    val lineas = remember(sale.lines) { parseLineas(sale.lines) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val estrecho = maxWidth < 420.dp
                val bloqueIzq: @Composable (Modifier, Int) -> Unit = { m, lineasNombre ->
                    Column(modifier = m, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            sale.client.ifBlank { "Cliente" },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.onSurface,
                            maxLines = lineasNombre,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "$hora · $folio",
                                fontSize = 12.sp,
                                color = c.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                            if (sale.wholesale) Surface(
                                color = emerald.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.wrapContentWidth()
                            ) {
                                Text(
                                    "MAYORISTA",
                                    color = emerald,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
                val badge: @Composable () -> Unit = {
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = if (sale.isPaid) emerald else gold,
                        modifier = Modifier.wrapContentWidth()
                    ) {
                        Text(
                            if (sale.isPaid) "Cobrada" else "Por cobrar",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (sale.isPaid) (if (oscuro) c.onSecondary else Color.White) else tinta,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.wrapContentWidth().padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                val monto: @Composable () -> Unit = {
                    Text(
                        totalTexto,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = emerald,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                        modifier = Modifier.wrapContentWidth(),
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                }
                if (estrecho) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            bloqueIzq(Modifier.weight(1f), 2)
                            badge()
                        }
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                            monto()
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        bloqueIzq(Modifier.weight(1f), 1)
                        badge()
                        monto()
                    }
                }
            }

            if (lineas.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    lineas.forEach { l ->
                        Text(
                            "${l.cant} × ${l.nombre}",
                            fontSize = 13.sp,
                            color = c.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else if (sale.product.isNotBlank()) {
                Text(
                    sale.product,
                    fontSize = 13.sp,
                    color = c.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            HorizontalDivider(color = c.outlineVariant.copy(alpha = 0.6f))

            // El medio de pago va en su propia línea: con 3 botones no cabe a 320 dp
            Text(
                conMiles(pagoLinea),
                fontSize = 12.sp,
                color = c.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (!sale.isPaid) {
                        val (ipPaidSrc, ipPaidMod) = pressFeedback(sale.id)
                        IconButton(
                            onClick = onMarkPaid,
                            interactionSource = ipPaidSrc,
                            modifier = ipPaidMod
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Cobrar venta", tint = emerald)
                        }
                    }
                    val (ipEditSrc, ipEditMod) = pressFeedback(sale.id + 1)
                    IconButton(onClick = onEdit, interactionSource = ipEditSrc, modifier = ipEditMod) {
                        Icon(Icons.Default.Edit, contentDescription = "Editar", tint = c.secondary)
                    }
                    val (ipDelSrc, ipDelMod) = pressFeedback(sale.id + 2)
                    IconButton(onClick = onDelete, interactionSource = ipDelSrc, modifier = ipDelMod) {
                        Icon(Icons.Default.Delete, contentDescription = "Borrar", tint = c.onSurfaceVariant)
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

/** Monto con dos decimales y separadores de miles; nunca deja un cero suelto */
private fun montoCierre(v: BigDecimal): String =
    conMiles(v.setScale(2, RoundingMode.HALF_UP).toPlainString())

/** Clave donde se guarda el historial de cierres de caja */
internal const val CLAVE_CIERRES_HISTORIAL = "cierres_historial"
internal const val MAX_CIERRES_HISTORIAL = 30

/** Un cierre de caja guardado: un registro por día */
internal data class CierreGuardado(
    val day: String,
    val ts: Long,
    val totalUsd: String,
    val ventas: Int,
    val efectivo: Map<String, String> = emptyMap(),
    val porVia: Map<String, Map<String, String>> = emptyMap()
)

internal fun cierresAJson(lista: List<CierreGuardado>): String {
    val arr = org.json.JSONArray()
    lista.forEach { c ->
        val o = org.json.JSONObject()
        o.put("day", c.day)
        o.put("ts", c.ts)
        o.put("totalUsd", c.totalUsd)
        o.put("ventas", c.ventas)
        val ef = org.json.JSONObject()
        c.efectivo.forEach { (k, v) -> ef.put(k, v) }
        o.put("efectivo", ef)
        val pv = org.json.JSONObject()
        c.porVia.forEach { (via, montos) ->
            val m = org.json.JSONObject()
            montos.forEach { (k, v) -> m.put(k, v) }
            pv.put(via, m)
        }
        o.put("porVia", pv)
        arr.put(o)
    }
    return arr.toString()
}

internal fun cierresDesdeJson(texto: String?): List<CierreGuardado> {
    if (texto.isNullOrBlank()) return emptyList()
    return runCatching {
        val arr = org.json.JSONArray(texto)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val day = o.optString("day", "")
            if (day.isBlank()) return@mapNotNull null
            val efectivo = linkedMapOf<String, String>()
            o.optJSONObject("efectivo")?.let { ef ->
                ef.keys().forEach { k -> efectivo[k] = ef.optString(k, "0") }
            }
            val porVia = linkedMapOf<String, Map<String, String>>()
            o.optJSONObject("porVia")?.let { pv ->
                pv.keys().forEach { via ->
                    val m = pv.optJSONObject(via) ?: return@forEach
                    val montos = linkedMapOf<String, String>()
                    m.keys().forEach { k -> montos[k] = m.optString(k, "0") }
                    porVia[via] = montos
                }
            }
            CierreGuardado(
                day = day,
                ts = o.optLong("ts", 0L),
                totalUsd = o.optString("totalUsd", "0"),
                ventas = o.optInt("ventas", 0),
                efectivo = efectivo,
                porVia = porVia
            )
        }
    }.getOrDefault(emptyList())
}

/** Agrega o reemplaza el cierre del día; guarda los últimos 30, del más reciente al más viejo */
internal fun agregarCierreHistorial(texto: String?, nuevo: CierreGuardado): String {
    val lista = cierresDesdeJson(texto).filterNot { it.day == nuevo.day } + nuevo
    return cierresAJson(lista.sortedByDescending { it.day }.take(MAX_CIERRES_HISTORIAL))
}

internal fun leerCierresHistorial(prefs: android.content.SharedPreferences): List<CierreGuardado> =
    cierresDesdeJson(prefs.getString(CLAVE_CIERRES_HISTORIAL, null))

/** Desglose del día: efectivo por divisa y cobros con transferencia o tarjeta por emisor */
private class DesgloseCierre(
    val totalUsd: BigDecimal,
    val ventas: Int,
    val efectivo: Map<String, BigDecimal>,
    val porVia: Map<String, Map<String, BigDecimal>>
)

private fun desglosarCierre(delDia: List<LocalSale>): DesgloseCierre {
    val efectivo = linkedMapOf<String, BigDecimal>()
    val porVia = linkedMapOf<String, LinkedHashMap<String, BigDecimal>>()
    fun add(destino: MutableMap<String, BigDecimal>, cur: String, valor: String) {
        val v = MoneyHelper.parse(valor) ?: return
        if (v.signum() == 0) return
        destino[cur] = (destino[cur] ?: BigDecimal.ZERO).add(v)
    }
    delDia.forEach { s ->
        val antigua = s.paidUsd.isEmpty() && s.paidCup.isEmpty() && s.otherAmt.isEmpty()
        fun via(via: String, cur: String, monto: String) {
            if (cur.isBlank()) return
            if (via.isBlank()) add(efectivo, cur, monto)
            else add(porVia.getOrPut(via.trim()) { linkedMapOf() }, cur, monto)
        }
        via(s.viaUsd, "USD", if (antigua) s.amountUsd else s.paidUsd)
        via(s.viaCup, "CUP", s.paidCup)
        via(s.viaOther, s.otherCur.trim(), s.otherAmt)
        // El vuelto sale del efectivo en CUP
        MoneyHelper.parse(s.vueltoCup)?.takeIf { it.signum() > 0 }?.let {
            efectivo["CUP"] = (efectivo["CUP"] ?: BigDecimal.ZERO).subtract(it)
        }
    }
    return DesgloseCierre(
        totalUsd = delDia.fold(BigDecimal.ZERO) { a, s -> a.add(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO) },
        ventas = delDia.size,
        efectivo = efectivo.filterValues { it.signum() != 0 },
        porVia = porVia.filterValues { m -> m.values.any { it.signum() != 0 } }
    )
}

/**
 * Cierre de caja: corte contable con cabecera y acciones fijas, tarjeta héroe
 * del día y desglose en tarjetas opacas. Sin blur ni animación infinita.
 */
@Composable
internal fun CierreCaja(sales: List<LocalSale>, todayKey: String, onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("belleza_prefs", android.content.Context.MODE_PRIVATE) }
    val days = remember(sales, todayKey) { (sales.map { it.dateKey } + todayKey).distinct().sortedDescending() }
    var index by remember { mutableIntStateOf(days.indexOf(todayKey)) }
    var verDetalle by remember { mutableStateOf(false) }
    val day = days[index.coerceIn(0, days.lastIndex)]
    val label = day.split("-").reversed().joinToString("/")
    // Las ventas antiguas sin cobrar no son dinero en caja
    val pagos = remember(sales, day) { sales.filter { it.dateKey == day && it.isPaid } }
    val desglose = remember(pagos) { desglosarCierre(pagos) }
    val texto = remember(pagos) { cierreTexto(pagos) }
    var cerrada by remember { mutableStateOf(cerradaHoy(prefs)) }
    var historial by remember { mutableStateOf(leerCierresHistorial(prefs)) }
    var verHistorial by remember { mutableStateOf(false) }
    val tasa = remember(prefs) { prefs.getString("rate", "") ?: "" }
    val tarjetas = remember(prefs) { tarjetasGuardadas(prefs) }
    val catalogo = remember { runCatching { loadCatalog(context) }.getOrNull() }
    val c = MaterialTheme.colorScheme

    fun compartir() {
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
            .putExtra(android.content.Intent.EXTRA_TEXT, "Cierre de caja $label\n\n$texto")
        runCatching { context.startActivity(android.content.Intent.createChooser(send, "Compartir cierre")) }
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(Modifier.fillMaxSize(), color = c.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                // Cabecera opaca y fija: título, cierre y selector de fecha
                Surface(color = c.surface, tonalElevation = 0.dp) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 6.dp, top = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Cierre de caja",
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold,
                                color = c.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onClose) {
                                Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = c.onSurfaceVariant)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { index++ }, enabled = index < days.lastIndex) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Día anterior", tint = c.onSurfaceVariant)
                            }
                            Text(
                                label,
                                modifier = Modifier.weight(1f),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                fontWeight = FontWeight.SemiBold,
                                color = c.onSurface,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                            IconButton(onClick = { index-- }, enabled = index > 0) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Día siguiente", tint = c.onSurfaceVariant)
                            }
                        }
                        HorizontalDivider(color = c.outlineVariant)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp)
                        .privacidadBlur(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Tarjeta héroe: total consolidado del día
                    Surface(shape = RoundedCornerShape(18.dp), color = c.primary) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Total cobrado del día",
                                    fontSize = 12.sp,
                                    color = c.onPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                if (Demo.activo) {
                                    Surface(color = c.tertiary, shape = RoundedCornerShape(50.dp)) {
                                        Text(
                                            "DEMO",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = c.onTertiary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                "≈ ${montoCierre(desglose.totalUsd)} USD",
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                color = c.onPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                            Text(
                                buildString {
                                    append(if (desglose.ventas == 1) "1 venta" else "${desglose.ventas} ventas")
                                    if (tasa.isNotBlank()) append(" · 1 USD = ${conMiles(tasa)} CUP")
                                },
                                fontSize = 12.sp,
                                color = c.onPrimary.copy(alpha = 0.94f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                        }
                    }

                    if (desglose.ventas == 0) {
                        TarjetaCierre(titulo = "Sin cobros") {
                            Text(
                                "No hay ventas cobradas en este día. Las ventas fiadas no entran en la caja.",
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                color = c.onSurfaceVariant
                            )
                        }
                    } else {
                        TarjetaCierre(titulo = "Efectivo") {
                            if (desglose.efectivo.isEmpty()) {
                                Text("Sin cobros en efectivo.", fontSize = 13.sp, color = c.onSurfaceVariant)
                            } else {
                                desglose.efectivo.forEach { (cur, v) ->
                                    FilaCierre(nombre = cur, valor = montoCierre(v))
                                }
                            }
                        }

                        TarjetaCierre(titulo = "Transferencia y tarjetas") {
                            if (desglose.porVia.isEmpty()) {
                                Text("Sin transferencias ni tarjetas.", fontSize = 13.sp, color = c.onSurfaceVariant)
                            } else {
                                desglose.porVia.entries.forEachIndexed { i, (via, montos) ->
                                    if (i > 0) HorizontalDivider(color = c.outlineVariant.copy(alpha = 0.6f))
                                    val tema = tarjetas.firstOrNull { it.name.equals(via, ignoreCase = true) }
                                        ?.let { t -> catalogo?.themes?.get(t.themeId) }
                                    val punto = when {
                                        via == "Transferencia" -> c.tertiary
                                        tema != null -> tema.color(tema.accent)
                                        else -> c.secondary
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(8.dp).clip(CircleShape).background(punto))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            if (via == "Transferencia") via else "Tarjeta $via",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = c.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            montos.entries.joinToString(" · ") { "${montoCierre(it.value)} ${it.key}" },
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = c.onSurface,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Solo el día de hoy se puede cerrar: abre la caja del próximo corte
                    if (day == todayKey) {
                        PrimaryActionButton(
                            if (cerrada) "Caja cerrada hoy" else "Cerrar caja de hoy",
                            {
                                registrarCorte(prefs)
                                CierreAviso.cancelarNotificacion(context)
                                val cierre = CierreGuardado(
                                    day = todayKey,
                                    ts = System.currentTimeMillis(),
                                    totalUsd = desglose.totalUsd.toPlainString(),
                                    ventas = desglose.ventas,
                                    efectivo = desglose.efectivo.mapValues { it.value.toPlainString() },
                                    porVia = desglose.porVia.mapValues { m -> m.value.mapValues { it.value.toPlainString() } }
                                )
                                val textoHistorial = agregarCierreHistorial(
                                    prefs.getString(CLAVE_CIERRES_HISTORIAL, null), cierre
                                )
                                prefs.edit().putString(CLAVE_CIERRES_HISTORIAL, textoHistorial).apply()
                                historial = leerCierresHistorial(prefs)
                                cerrada = true
                            },
                            Modifier.fillMaxWidth(),
                            enabled = !cerrada
                        )
                        if (historial.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { verHistorial = true },
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, c.onSurfaceVariant),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text(
                                    if (historial.size == 1) "Ver cierre guardado"
                                    else "Ver cierres guardados (${historial.size})"
                                )
                            }
                        }
                    }
                }

                // Acciones ancladas abajo, sin huecos
                Surface(color = c.surface, tonalElevation = 0.dp) {
                    Column {
                        HorizontalDivider(color = c.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { compartir() },
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, c.onSurfaceVariant),
                                modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                            ) { Text("Compartir") }
                            PrimaryActionButton("Detalles", { verDetalle = true }, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
    if (verDetalle) DetalleCierre(sales.filter { it.dateKey == day && it.isPaid }, label) { verDetalle = false }
    if (verHistorial) HistorialCierres(historial) { verHistorial = false }
}

/** Lista de cierres guardados: fecha, total, ventas, efectivo y transferencia/tarjetas */
@Composable
private fun HistorialCierres(lista: List<CierreGuardado>, onClose: () -> Unit) {
    val c = MaterialTheme.colorScheme
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose) {
        Surface(shape = RoundedCornerShape(18.dp), color = c.surface) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Cierres guardados", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.onSurface)
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    lista.forEach { item ->
                        val fecha = item.day.split("-").reversed().joinToString("/")
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    fecha,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "${montoCierre(MoneyHelper.parse(item.totalUsd) ?: BigDecimal.ZERO)} USD",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = c.onSurface,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )
                            }
                            Text(
                                if (item.ventas == 1) "1 venta" else "${item.ventas} ventas",
                                fontSize = 12.sp,
                                color = c.onSurfaceVariant
                            )
                            if (item.efectivo.isNotEmpty()) {
                                Text(
                                    "Efectivo: " + item.efectivo.entries.joinToString(" · ") {
                                        "${montoCierre(MoneyHelper.parse(it.value) ?: BigDecimal.ZERO)} ${it.key}"
                                    },
                                    fontSize = 12.sp,
                                    color = c.onSurface
                                )
                            }
                            if (item.porVia.isNotEmpty()) {
                                Text(
                                    "Transferencia y tarjetas: " + item.porVia.entries.joinToString(" · ") { (via, montos) ->
                                        val nombre = if (via == "Transferencia") via else "Tarjeta $via"
                                        nombre + " " + montos.entries.joinToString("/") {
                                            "${montoCierre(MoneyHelper.parse(it.value) ?: BigDecimal.ZERO)} ${it.key}"
                                        }
                                    },
                                    fontSize = 12.sp,
                                    color = c.onSurface
                                )
                            }
                        }
                        HorizontalDivider(color = c.outlineVariant)
                    }
                }
                PrimaryActionButton("Cerrar", onClose, Modifier.fillMaxWidth())
            }
        }
    }
}

/** Tarjeta opaca del cierre con su título y un separador fino */
@Composable
private fun TarjetaCierre(titulo: String, contenido: @Composable ColumnScope.() -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(titulo, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.onSurfaceVariant)
            HorizontalDivider(color = c.outlineVariant.copy(alpha = 0.7f))
            contenido()
        }
    }
}

/** Fila de monto: nombre a la izquierda, cifra con tnum a la derecha */
@Composable
private fun FilaCierre(nombre: String, valor: String) {
    val c = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            nombre,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = c.onSurface,
            modifier = Modifier.weight(1f)
        )
        Text(
            valor,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = c.onSurface,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
    }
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
