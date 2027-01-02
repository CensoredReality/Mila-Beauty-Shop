package com.minegociobelleza

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Pedido pendiente: no es dinero cobrado, no entra en caja hasta que se cobra */
@Entity(tableName = "pedidos")
data class Pedido(
    @PrimaryKey val id: Long,
    val client: String,
    val product: String,
    val usd: String,
    val cup: String,
    val wholesale: Boolean,
    val createdKey: String,
    @ColumnInfo(defaultValue = "") val lines: String = "",
    /** Nota libre del pedido: aclaraciones de entrega, color, talla, etc. */
    @ColumnInfo(defaultValue = "") val note: String = ""
)

@Dao
abstract class PedidoDao {
    @Query("SELECT * FROM pedidos ORDER BY id DESC")
    abstract fun observeAll(): Flow<List<Pedido>>

    @Query("SELECT * FROM pedidos ORDER BY id DESC")
    abstract suspend fun all(): List<Pedido>

    @Query("SELECT COUNT(*) FROM pedidos")
    abstract fun countSync(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun save(p: Pedido)

    @Query("DELETE FROM pedidos WHERE id = :id")
    abstract suspend fun delete(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertAll(list: List<Pedido>)

    @Query("DELETE FROM pedidos")
    abstract suspend fun clear()

    @Transaction
    open suspend fun replaceAll(list: List<Pedido>) {
        clear()
        insertAll(list)
    }
}

fun pedidosToJson(list: List<Pedido>): JSONArray {
    val arr = JSONArray()
    list.forEach { p ->
        arr.put(JSONObject().put("id", p.id).put("client", p.client).put("product", p.product)
            .put("usd", p.usd).put("cup", p.cup).put("wholesale", p.wholesale).put("createdKey", p.createdKey)
            .put("lines", p.lines).put("note", p.note))
    }
    return arr
}

fun pedidosFromJson(arr: JSONArray): List<Pedido> {
    val list = mutableListOf<Pedido>()
    for (i in 0 until arr.length()) runCatching {
        val o = arr.getJSONObject(i)
        list.add(Pedido(o.getLong("id"), o.optString("client"), o.optString("product"),
            o.optString("usd"), o.optString("cup"), o.optBoolean("wholesale", false), o.optString("createdKey"),
            o.optString("lines"), o.optString("note")))
    }
    return list
}

/** Convierte un pedido en un borrador de venta, con la fecha de hoy, para cobrarlo */
fun Pedido.toDraft(rate: BigDecimal): LocalSale {
    val u = MoneyHelper.parse(usd) ?: BigDecimal.ZERO
    val c = MoneyHelper.parse(cup) ?: BigDecimal.ZERO
    val total = if (rate.signum() > 0) u + c.divide(rate, 2, RoundingMode.HALF_UP) else u
    return LocalSale(
        id = System.currentTimeMillis(),
        client = client,
        product = product,
        amountUsd = total.setScale(2, RoundingMode.HALF_UP).toPlainString(),
        dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
        isPaid = true,
        paidUsd = usd,
        paidCup = cup,
        wholesale = wholesale,
        lines = lines
    )
}

private fun pedidoTexto(p: Pedido): String = buildString {
    appendLine((if (p.wholesale) "MAYORISTA · " else "") + p.client.ifBlank { "Cliente" })
    if (p.product.isNotBlank()) appendLine("Producto: ${p.product}")
    val montos = listOfNotNull(
        p.usd.takeIf { it.isNotBlank() }?.let { "$it USD" },
        p.cup.takeIf { it.isNotBlank() }?.let { "$it CUP" }
    ).joinToString(" + ")
    if (montos.isNotBlank()) appendLine("Monto: $montos")
    if (p.note.isNotBlank()) appendLine("Nota: ${p.note}")
    if (p.createdKey.isNotBlank()) appendLine("Fecha: ${p.createdKey}")
    append("Estado: Pendiente")
}.trim()

private fun pedidosCompartirTexto(list: List<Pedido>): String =
    "Pedidos pendientes\n\n" + list.joinToString("\n\n") { pedidoTexto(it) }

@Composable
fun PedidosDialog(
    rate: BigDecimal,
    onClose: () -> Unit,
    onCobrar: (Pedido) -> Unit,
    queryInicial: String? = null,
    onRecordatorio: ((LocalReminder) -> Unit)? = null,
    onPedidosBusquedaUsada: () -> Unit = {}
) {
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context) }
    val scope = rememberCoroutineScope()
    val pedidos by db.pedidos().observeAll().collectAsState(initial = emptyList())
    var nuevo by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Pedido?>(null) }
    var suggestFor by remember { mutableStateOf<Pedido?>(null) }
    var borrando by remember { mutableStateOf<Pedido?>(null) }
    var ultimoBorrado by remember { mutableStateOf<Pedido?>(null) }
    var query by remember { mutableStateOf(queryInicial ?: "") }
    var exportarAbierto by remember { mutableStateOf(false) }
    // Búsqueda que llega desde la búsqueda global
    LaunchedEffect(queryInicial) {
        if (!queryInicial.isNullOrBlank()) {
            query = queryInicial
            onPedidosBusquedaUsada()
        }
    }
    val visible = remember(pedidos, query) {
        val q = query.trim()
        if (q.isBlank()) pedidos else pedidos.filter {
            it.client.contains(q, true) || it.product.contains(q, true) || it.note.contains(q, true)
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Pedidos pendientes", fontSize = 22.sp, fontWeight = FontWeight.Bold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (pedidos.isEmpty()) "No cuentan como venta hasta que se cobran"
                            else "${pedidos.size} ${if (pedidos.size == 1) "pedido" else "pedidos"} · no cuentan como venta hasta cobrarse",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2, overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClose, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Cerrar") }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { nuevo = true },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text("Nuevo pedido", maxLines = 1) }
                    OutlinedButton(
                        onClick = {
                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(android.content.Intent.EXTRA_TEXT, pedidosCompartirTexto(pedidos))
                            runCatching { context.startActivity(android.content.Intent.createChooser(send, "Compartir pedidos")) }
                        },
                        shape = RoundedCornerShape(16.dp),
                        enabled = pedidos.isNotEmpty(),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text("Compartir", maxLines = 1) }
                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { exportarAbierto = true },
                            shape = RoundedCornerShape(16.dp),
                            enabled = pedidos.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) { Text("Exportar", maxLines = 1) }
                        DropdownMenu(expanded = exportarAbierto, onDismissRequest = { exportarAbierto = false }) {
                            DropdownMenuItem(text = { Text("Excel (.xlsx)") }, onClick = { exportarAbierto = false; exportarPedidosXlsx(context, pedidos) })
                            DropdownMenuItem(text = { Text("CSV") }, onClick = { exportarAbierto = false; exportarPedidosCsv(context, pedidos) })
                        }
                    }
                }
                if (pedidos.isNotEmpty()) OutlinedTextField(
                    query, { query = it },
                    label = { Text("Buscar pedido") },
                    placeholder = { Text("Ej.: María, esmalte rojo") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                )
                Spacer(Modifier.height(8.dp))
                val vacio = pedidos.isEmpty()
                val estadoPedidos = when {
                    vacio -> 0
                    visible.isEmpty() -> 1
                    else -> 2
                }
                Crossfade(
                    targetState = estadoPedidos,
                    animationSpec = tween(VendiMotion.TAB_MS, easing = VendiMotion.easing),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    label = "pedidosEstado"
                ) { estado ->
                    when (estado) {
                        0 -> Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                "Aún no hay pedidos pendientes. Crea uno para apartar el producto y cobrarlo después.",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                        1 -> Text(
                            "Ningún pedido coincide con la búsqueda.",
                            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        else -> LazyColumn(
                            modifier = Modifier.fillMaxSize().privacidadBlur(),
                            contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            lazyItems(visible, key = { it.id }, contentType = { "pedido" }) { p ->
                                Box(
                                    Modifier.animateItem(
                                        fadeInSpec = tween(VendiMotion.FAST_MS, easing = VendiMotion.easing),
                                        fadeOutSpec = tween(VendiMotion.EXIT_MS, easing = VendiMotion.easing),
                                        placementSpec = tween(VendiMotion.ENTER_MS, easing = VendiMotion.easing)
                                    )
                                ) {
                                    PedidoCard(
                                        pedido = p,
                                        onShare = {
                                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                                                .putExtra(android.content.Intent.EXTRA_TEXT, pedidoTexto(p))
                                            runCatching { context.startActivity(android.content.Intent.createChooser(send, "Compartir pedido")) }
                                        },
                                        onEdit = { editing = p },
                                        onDelete = { borrando = p },
                                        onCobrar = { onCobrar(p) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    borrando?.let { p ->
        val montos = listOfNotNull(
            p.usd.takeIf { it.isNotBlank() }?.let { "$it USD" },
            p.cup.takeIf { it.isNotBlank() }?.let { "$it CUP" }
        ).joinToString(" + ")
        AlertDialog(
            onDismissRequest = { borrando = null },
            title = { Text("¿Borrar este pedido?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(p.client.ifBlank { "Cliente" }, fontWeight = FontWeight.SemiBold)
                    if (p.product.isNotBlank()) Text(p.product, fontSize = 13.sp)
                    if (montos.isNotBlank()) Text(montos, fontSize = 13.sp)
                    Text(
                        "Este pedido todavía no se ha cobrado. Si lo borras, se pierde la información. Si fue un error, podrás deshacerlo durante unos segundos.",
                        fontSize = 13.sp
                    )
                }
            },
            confirmButton = {
                TextButton({
                    vibrarOk(context)
                    scope.launch {
                        db.pedidos().delete(p.id)
                        VentasWidget.actualizar(context)
                    }
                    borrando = null
                    ultimoBorrado = p
                }) { Text("Borrar pedido", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton({ borrando = null }) { Text("Cancelar") } }
        )
    }

    // Aviso de "Deshacer" durante 5 segundos después de borrar un pedido
    ultimoBorrado?.let { borrado ->
        LaunchedEffect(borrado.id) {
            delay(5000)
            ultimoBorrado = null
        }
        AlertDialog(
            onDismissRequest = { ultimoBorrado = null },
            text = { Text("Pedido borrado") },
            confirmButton = {
                TextButton({
                    vibrarOk(context)
                    sonidoDeshacer(context)
                    scope.launch {
                        db.pedidos().save(borrado)
                        VentasWidget.actualizar(context)
                    }
                    ultimoBorrado = null
                }) { Text("Deshacer") }
            }
        )
    }

    if (nuevo) PedidoForm(rate, onDismiss = { nuevo = false }, onRecordatorio = onRecordatorio) { pedido ->
        CestaVenta.limpiar()
        scope.launch {
            db.pedidos().save(pedido)
            VentasWidget.actualizar(context)
        }
        nuevo = false
        suggestFor = pedido
    }

    editing?.let { old ->
        PedidoForm(rate, onDismiss = { editing = null }, existing = old) { pedido ->
            CestaVenta.limpiar()
            scope.launch {
                db.pedidos().save(pedido)
                VentasWidget.actualizar(context)
            }
            editing = null
        }
    }

    suggestFor?.let { pedido ->
        val pseudo = LocalSale(
            id = pedido.id,
            client = pedido.client,
            product = pedido.product,
            amountUsd = (MoneyHelper.parse(pedido.usd) ?: BigDecimal.ZERO).add(
                (MoneyHelper.parse(pedido.cup) ?: BigDecimal.ZERO)
            ).setScale(2, RoundingMode.HALF_UP).toPlainString(),
            dateKey = pedido.createdKey,
            isPaid = false,
            paidUsd = pedido.usd,
            paidCup = pedido.cup,
            wholesale = pedido.wholesale
        )
        SugerirProductos(pseudo) { suggestFor = null }
    }
}

/** Montos del pedido tal como están guardados: "X USD + Y CUP" */
private fun montosPedido(p: Pedido): String = listOfNotNull(
    p.usd.takeIf { it.isNotBlank() }?.let { "$it USD" },
    p.cup.takeIf { it.isNotBlank() }?.let { "$it CUP" }
).joinToString(" + ")

private const val PEDIDO_ITEMS_VISIBLES = 4

/**
 * Tarjeta de un pedido pendiente. Solo dibujo: sin sombras, sin animaciones por ítem.
 * Cabecera (cliente + contador), cuerpo de ítems, franja de total y fila de acciones.
 */
@Composable
private fun PedidoCard(
    pedido: Pedido,
    onShare: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onCobrar: () -> Unit
) {
    // Ítems guardados: nombre y cantidad se muestran tal cual, sin tocarlos
    val items = remember(pedido.lines, pedido.product) {
        val guardadas = parseLineas(pedido.lines)
        if (guardadas.isNotEmpty()) guardadas.map { l -> l.cant to l.nombre }
        else pedido.product.split("\n").map { it.trim() }.filter { it.isNotBlank() }.map { null to it }
    }
    var abierto by remember(pedido.id) { mutableStateOf(false) }
    val plegable = items.size > PEDIDO_ITEMS_VISIBLES
    val mostrados = if (plegable && !abierto) items.take(PEDIDO_ITEMS_VISIBLES) else items
    val montos = montosPedido(pedido)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(Modifier.fillMaxWidth()) {
            // Cabecera: cliente a la izquierda, contador de productos a la derecha
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        pedido.client.ifBlank { "Cliente" },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (pedido.wholesale) Text(
                        "Mayorista",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.tertiary,
                        maxLines = 1
                    )
                }
                if (items.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = if (items.size == 1) "1 producto" else "${items.size} productos",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            style = LocalTextStyle.current.tnum
                        )
                    }
                }
            }

            // Cuerpo: nombres y cantidades guardados, con sangría y divisor sutil
            if (mostrados.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp)) {
                    mostrados.forEachIndexed { index, (cant, nombre) ->
                        if (index > 0) HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (cant != null) Text(
                                "${cant}×",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = LocalTextStyle.current.tnum
                            )
                            Text(
                                nombre,
                                modifier = Modifier.weight(1f),
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (plegable) TextButton(
                        onClick = { abierto = !abierto },
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp)
                    ) {
                        Text(
                            if (abierto) "Ver menos" else "Ver los ${items.size} productos",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (pedido.note.isNotBlank()) Text(
                "📝 ${pedido.note}",
                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 4.dp),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Total: franja con cifras tabulares, una sola línea
            if (montos.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 6.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "Total",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        Text(
                            montos,
                            modifier = Modifier.weight(1f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                            style = LocalTextStyle.current.tnum
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Acciones: secundarias a la izquierda, el cobro a la derecha
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalIconButton(
                    onClick = onShare,
                    shape = RoundedCornerShape(12.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) { Icon(Icons.Default.Share, "Compartir pedido", Modifier.size(18.dp)) }
                FilledTonalIconButton(
                    onClick = onEdit,
                    shape = RoundedCornerShape(12.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) { Icon(Icons.Default.Edit, "Editar pedido", Modifier.size(18.dp)) }
                FilledTonalIconButton(
                    onClick = onDelete,
                    shape = RoundedCornerShape(12.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                ) { Icon(Icons.Default.Delete, "Borrar pedido", Modifier.size(18.dp)) }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = onCobrar,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Cobrar", fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PedidoForm(
    rate: BigDecimal,
    onDismiss: () -> Unit,
    existing: Pedido? = null,
    onRecordatorio: ((LocalReminder) -> Unit)? = null,
    onSave: (Pedido) -> Unit
) {
    val context = LocalContext.current
    val products by AppDatabase.get(context).products().observeAll().collectAsState(initial = emptyList())
    // Limpia la cesta para que no se mezclen productos del pedido anterior ni del siguiente,
    // y reconstruye las cantidades base guardadas para poder quitar/agregar desde ellas.
    var cestaLista by remember { mutableStateOf(false) }
    LaunchedEffect(existing?.id) {
        CestaVenta.limpiar()
        cestaLista = false
    }
    LaunchedEffect(existing?.id, products) {
        if (existing != null && !cestaLista && products.isNotEmpty()) {
            parseLineas(existing.lines).forEach { l ->
                val p = products.firstOrNull { it.name == l.nombre } ?: return@forEach
                CestaVenta.cart[p.id] = l.cant
                if (l.especial) {
                    if (l.usd.isNotBlank() && l.usd != "0") CestaVenta.especialUsd[p.id] = l.usd
                    if (l.cup.isNotBlank() && l.cup != "0") CestaVenta.especialCup[p.id] = l.cup
                }
            }
            cestaLista = true
        }
        if (existing == null) cestaLista = true
    }
    DisposableEffect(Unit) { onDispose { CestaVenta.limpiar() } }
    var client by remember { mutableStateOf(existing?.client ?: "") }
    var product by remember { mutableStateOf(existing?.product ?: "") }
    var usd by remember { mutableStateOf(existing?.usd ?: "") }
    var cup by remember { mutableStateOf(existing?.cup ?: "") }
    var wholesale by remember { mutableStateOf(existing?.wholesale ?: false) }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var catalogOpen by remember { mutableStateOf(false) }
    var lineasJson by remember { mutableStateOf(existing?.lines ?: "") }
    var catalogAmountsLocked by remember { mutableStateOf(existing?.lines?.isNotBlank() == true) }
    // Recordatorio de cobro del pedido nuevo: se guarda en Alarmas al guardar
    var recordatorioTipo by remember(existing?.id) { mutableStateOf("manana") }
    var recordatorioCal by remember(existing?.id) {
        mutableStateOf(Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
        })
    }
    fun elegirFechaRecordatorio() {
        val ahora = Calendar.getInstance()
        android.app.DatePickerDialog(context, { _, y, m, d ->
            val c = Calendar.getInstance().apply {
                set(Calendar.YEAR, y); set(Calendar.MONTH, m); set(Calendar.DAY_OF_MONTH, d)
                set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
            }
            android.app.TimePickerDialog(context, { _, h, min ->
                c.set(Calendar.HOUR_OF_DAY, h); c.set(Calendar.MINUTE, min); c.set(Calendar.SECOND, 0)
                recordatorioCal = c
                recordatorioTipo = "otra"
            }, 9, 0, false).show()
        }, ahora.get(Calendar.YEAR), ahora.get(Calendar.MONTH), ahora.get(Calendar.DAY_OF_MONTH)).show()
    }
    val hayMonto = (MoneyHelper.parse(usd)?.signum() ?: 0) > 0 || (MoneyHelper.parse(cup)?.signum() ?: 0) > 0
    var intentoGuardar by remember { mutableStateOf(false) }

    if (catalogOpen) SelectorCatalogo(rate, wholesale, { catalogOpen = false }) { names, usdAmt, cupAmt, _, lj ->
        product = names
        lineasJson = lj
        if (usdAmt.isNotEmpty()) usd = usdAmt
        if (cupAmt.isNotEmpty()) cup = cupAmt
        catalogAmountsLocked = usdAmt.isNotEmpty() || cupAmt.isNotEmpty()
        catalogOpen = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nuevo pedido" else "Editar pedido") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).privacidadBlur(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MayoristaToggle(checked = wholesale, onCheckedChange = { wholesale = it })
                OutlinedTextField(client, { client = it }, label = { Text("Cliente") }, singleLine = true)
                OutlinedTextField(
                    value = product,
                    onValueChange = { if (!wholesale) product = it },
                    label = { Text("Producto") },
                    readOnly = wholesale
                )
                OutlinedButton(onClick = { catalogOpen = true }, modifier = Modifier.fillMaxWidth()) { Text("Elegir del catálogo") }
                OutlinedTextField(
                    usd,
                    { if (!catalogAmountsLocked) usd = it },
                    label = { Text("Monto en USD (opcional)") },
                    singleLine = true,
                    readOnly = catalogAmountsLocked,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                OutlinedTextField(
                    cup,
                    { if (!catalogAmountsLocked) cup = it },
                    label = { Text("Monto en CUP (opcional)") },
                    singleLine = true,
                    readOnly = catalogAmountsLocked,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                Text("Pon al menos un monto. El pedido no cuenta como venta hasta que se cobre.", fontSize = 12.sp)
                if (intentoGuardar && !hayMonto) Text(
                    "Escribe al menos un monto para guardar.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.error
                )
                OutlinedTextField(
                    note, { note = it },
                    label = { Text("Nota (opcional)") },
                    placeholder = { Text("Color, talla, entrega, hora…") },
                    minLines = 2
                )
                if (existing == null) {
                    Text("Recordatorio de cobro", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(selected = recordatorioTipo == "manana", onClick = { recordatorioTipo = "manana" }, label = { Text("Mañana 9:00") })
                        FilterChip(selected = recordatorioTipo == "3dias", onClick = { recordatorioTipo = "3dias" }, label = { Text("En 3 días") })
                        FilterChip(selected = recordatorioTipo == "otra", onClick = { elegirFechaRecordatorio() }, label = { Text("Otra fecha…") })
                        FilterChip(selected = recordatorioTipo == "ninguno", onClick = { recordatorioTipo = "ninguno" }, label = { Text("Sin recordatorio") })
                    }
                    cuandoRecordatorio(recordatorioTipo, recordatorioCal)?.let { cuando ->
                        Text(
                            "Aviso: ${sinCortarHora(formatoRecordatorio.format(cuando.time))} · se guarda en Alarmas",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (!hayMonto) { intentoGuardar = true; return@TextButton }
                    val pedidoNuevo = Pedido(
                        id = existing?.id ?: System.currentTimeMillis(),
                        client = client.trim(),
                        product = product.trim(),
                        usd = usd.trim(),
                        cup = cup.trim(),
                        wholesale = wholesale,
                        createdKey = existing?.createdKey ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
                        lines = lineasJson,
                        note = note.trim()
                    )
                    // Pedido nuevo con cliente real: aviso de cobro opcional en Alarmas
                    val cuando = cuandoRecordatorio(recordatorioTipo, recordatorioCal)
                    if (existing == null && !esClienteGenerico(client) && cuando != null &&
                        cuando.timeInMillis > System.currentTimeMillis() && onRecordatorio != null
                    ) {
                        val montos = listOfNotNull(
                            usd.trim().takeIf { it.isNotBlank() }?.let { "$it USD" },
                            cup.trim().takeIf { it.isNotBlank() }?.let { "$it CUP" }
                        ).joinToString(" + ")
                        onRecordatorio(recordatorioPedido(System.currentTimeMillis(), client, montos, cuando))
                        android.widget.Toast.makeText(context, "Aviso de cobro guardado en Alarmas", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    onSave(pedidoNuevo)
                }
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } }
    )
}
