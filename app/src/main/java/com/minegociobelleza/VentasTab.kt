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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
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


/**
 * Feedback de pulsación: el elemento se encoge ligeramente y baja un poco de opacidad
 * mientras se mantiene presionado. Devuelve el interactionSource (para pasarlo al
 * componente) y el Modifier con la animación.
 */
@Composable
private fun pressFeedback(key: Any? = null): Pair<MutableInteractionSource, Modifier> {
    val interactionSource = remember(key) { MutableInteractionSource() }
    // Animatable + cancelación: cada Press/Release cancela la animación anterior
    // y empieza la nueva, así el feedback se ve incluso en taps de milisegundos.
    val scale = remember(key) { Animatable(1f) }
    val alpha = remember(key) { Animatable(1f) }
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    scale.stop()
                    alpha.stop()
                    launch { scale.animateTo(0.82f, tween(durationMillis = 90, easing = FastOutSlowInEasing)) }
                    launch { alpha.animateTo(0.55f, tween(durationMillis = 90, easing = FastOutSlowInEasing)) }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    scale.stop()
                    alpha.stop()
                    launch { scale.animateTo(1f, tween(durationMillis = 140, easing = FastOutSlowInEasing)) }
                    launch { alpha.animateTo(1f, tween(durationMillis = 140, easing = FastOutSlowInEasing)) }
                }
            }
        }
    }
    return interactionSource to Modifier.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        this.alpha = alpha.value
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
            text = { Text("${sale.client} · ${sale.product}\n${detalleCobro(sale)}") },
            confirmButton = { TextButton({ onSave(sales.filterNot { it.id == sale.id }); ultimaBorrada = sale; deleting = null }) { Text("Borrar") } },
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
    val rateP = MoneyHelper.parse(pctx.getSharedPreferences("belleza_prefs", android.content.Context.MODE_PRIVATE)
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

    var viewMode by remember { mutableIntStateOf(0) }
    var expandedDay by remember { mutableStateOf<String?>(todayKey) }

    val groupedByDay = remember(sales) {
        sales.groupBy { it.dateKey }.toSortedMap(compareByDescending { it })
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val today = sales.filter { it.dateKey == todayKey }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("Cobrado hoy", fontSize = 12.sp)
                Text(cobrado(today), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text(equivalente(today), fontSize = 12.sp)
            }
        }
        val (btnNuevaVentaSrc, btnNuevaVentaMod) = pressFeedback("nuevaVenta")
        Button(onClick = onNew, interactionSource = btnNuevaVentaSrc,
            modifier = Modifier.fillMaxWidth().then(btnNuevaVentaMod)) { Text("+ Nueva venta") }
        val (btnPedidosSrc, btnPedidosMod) = pressFeedback("pedidos")
        OutlinedButton(onClick = { pedidos = true }, interactionSource = btnPedidosSrc,
            modifier = Modifier.fillMaxWidth().then(btnPedidosMod)) { Text("Pedidos pendientes") }

        if (sales.isNotEmpty()) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf("Día a día", "Todas").forEachIndexed { i, label ->
                    SegmentedButton(
                        selected = viewMode == i,
                        onClick = { viewMode = i },
                        shape = SegmentedButtonDefaults.itemShape(i, 2)
                    ) { Text(label, fontSize = 12.sp) }
                }
            }
        }

        if (sales.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                Text("Aún no hay ventas anotadas.", color = MaterialTheme.colorScheme.secondary)
            }
        } else if (viewMode == 0) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                groupedByDay.forEach { (dateKey, daySales) ->
                    item(key = dateKey) {
                        val isExpanded = expandedDay == dateKey
                        Card(
                            shape = RoundedCornerShape(14.dp),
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
                                            "${daySales.size} ${if (daySales.size == 1) "venta" else "ventas"} · ${cobrado(daySales)}",
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    Icon(
                                        if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Ver detalle",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                AnimatedVisibility(visible = isExpanded) {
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
                                                        color = if (sale.isPaid) MaterialTheme.colorScheme.secondary else Color(0xFFB3261E)
                                                    )
                                                    TransferenciaLabel(sale)
                                                }
                                                val (ipPaid1Src, ipPaid1Mod) = pressFeedback(sale.id)
                                                if (!sale.isPaid) {
                                                    IconButton(onClick = {
                                                        onSave(sales.map { if (it.id == sale.id) it.copy(isPaid = true) else it })
                                                    }, interactionSource = ipPaid1Src, modifier = ipPaid1Mod) {
                                                        Icon(Icons.Default.CheckCircle, contentDescription = "Marcar pagado", tint = MaterialTheme.colorScheme.primary)
                                                    }
                                                }
                                                val (ipEdit1Src, ipEdit1Mod) = pressFeedback(sale.id + 1)
                                                IconButton(onClick = { editing = sale }, interactionSource = ipEdit1Src, modifier = ipEdit1Mod) {
                                                    Icon(Icons.Default.Edit, contentDescription = "Editar", tint = MaterialTheme.colorScheme.primary)
                                                }
                                                val (ipDel1Src, ipDel1Mod) = pressFeedback(sale.id + 2)
                                                IconButton(onClick = { deleting = sale }, interactionSource = ipDel1Src, modifier = ipDel1Mod) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Borrar", tint = MaterialTheme.colorScheme.secondary)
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
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    val mayoristas = sales.count { it.wholesale }
                    if (sales.isNotEmpty()) Text(
                        "Regulares: ${sales.size - mayoristas} · Mayoristas: $mayoristas",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                items(sales, key = { it.id }) { sale ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (sale.wholesale) MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.surface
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
                                    color = if (sale.isPaid) MaterialTheme.colorScheme.secondary else Color(0xFFB3261E)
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
                                    Icon(Icons.Default.CheckCircle, contentDescription = "Marcar pagado", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                            val (ipEdit2Src, ipEdit2Mod) = pressFeedback(sale.id + 1)
                            IconButton(onClick = { editing = sale }, interactionSource = ipEdit2Src, modifier = ipEdit2Mod) {
                                Icon(Icons.Default.Edit, contentDescription = "Editar", tint = MaterialTheme.colorScheme.primary)
                            }
                            val (ipDel2Src, ipDel2Mod) = pressFeedback(sale.id + 2)
                            IconButton(onClick = { deleting = sale }, interactionSource = ipDel2Src, modifier = ipDel2Mod) {
                                Icon(Icons.Default.Delete, contentDescription = "Borrar", tint = MaterialTheme.colorScheme.secondary)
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
private fun CierreCaja(sales: List<LocalSale>, todayKey: String, onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val days = (sales.map { it.dateKey } + todayKey).distinct().sortedDescending()
    var index by remember { mutableIntStateOf(days.indexOf(todayKey)) }
    var verDetalle by remember { mutableStateOf(false) }
    val day = days[index.coerceIn(0, days.lastIndex)]
    val label = day.split("-").reversed().joinToString("/")
    // Las ventas antiguas sin cobrar no son dinero en caja
    val text = cierreTexto(sales.filter { it.dateKey == day && it.isPaid })

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Cierre de caja") },
        text = {
            Column(Modifier.then(if (Privacidad.oculto && Privacidad.velado) Modifier.blur(24.dp) else Modifier)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    TextButton({ index++ }, enabled = index < days.lastIndex) { Text("‹") }
                    Text(label, fontWeight = FontWeight.Bold)
                    TextButton({ index-- }, enabled = index > 0) { Text("›") }
                }
                Text(text)
            }
        },
        confirmButton = {
            TextButton({
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(android.content.Intent.EXTRA_TEXT, "Cierre de caja $label\n\n$text")
                runCatching { context.startActivity(android.content.Intent.createChooser(send, "Compartir cierre")) }
            }) { Text("Compartir") }
        },
        dismissButton = {
            Row {
                TextButton(onClose) { Text("Cerrar") }
                TextButton({ verDetalle = true }) { Text("Detalles") }
            }
        }
    )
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
    if (t.isNotEmpty()) Text("💳 $t", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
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

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Detalle · $label") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).then(if (Privacidad.oculto && Privacidad.velado) Modifier.blur(24.dp) else Modifier), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                sales.sortedBy { it.id }.forEach { s ->
                    Column {
                        Text(
                            java.text.SimpleDateFormat("h:mm a", java.util.Locale.US).format(java.util.Date(s.id)),
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary
                        )
                        Text(linea(s), fontSize = 13.sp)
                    }
                    HorizontalDivider()
                }
                Text("Resumen del día", fontWeight = FontWeight.Bold)
                Text("Mayoristas: ${sales.count { it.wholesale }} · Regulares: ${sales.count { !it.wholesale }}", fontSize = 13.sp)
                Text(cierre, fontSize = 13.sp)
            }
        },
        confirmButton = { TextButton(onClose) { Text("Cerrar") } },
        dismissButton = {
            TextButton({
                val texto = "Ventas $label\n\n" + sales.sortedBy { it.id }.joinToString("\n\n") { linea(it) } + "\n\n" + cierre
                val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                    .setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, texto)
                runCatching { context.startActivity(android.content.Intent.createChooser(send, "Compartir detalle")) }
            }) { Text("Compartir") }
        }
    )
}
