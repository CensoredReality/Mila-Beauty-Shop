package com.minegociobelleza

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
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
fun PedidosDialog(rate: BigDecimal, onClose: () -> Unit, onCobrar: (Pedido) -> Unit) {
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context) }
    val scope = rememberCoroutineScope()
    val pedidos by db.pedidos().observeAll().collectAsState(initial = emptyList())
    var nuevo by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Pedido?>(null) }
    var suggestFor by remember { mutableStateOf<Pedido?>(null) }
    var borrando by remember { mutableStateOf<Pedido?>(null) }
    var query by remember { mutableStateOf("") }
    val visible = remember(pedidos, query) {
        val q = query.trim()
        if (q.isBlank()) pedidos else pedidos.filter {
            it.client.contains(q, true) || it.product.contains(q, true) || it.note.contains(q, true)
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text("Pedidos pendientes", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClose) { Text("Cerrar") }
                }
                Button(onClick = { nuevo = true }, modifier = Modifier.fillMaxWidth()) { Text("+ Nuevo pedido") }
                OutlinedButton(
                    onClick = {
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(android.content.Intent.EXTRA_TEXT, pedidosCompartirTexto(pedidos))
                        runCatching { context.startActivity(android.content.Intent.createChooser(send, "Compartir pedidos")) }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Compartir pedidos") }
                OutlinedTextField(
                    query, { query = it },
                    label = { Text("Buscar pedido") },
                    placeholder = { Text("Cliente, producto o nota") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                )
                Spacer(Modifier.height(8.dp))
                if (pedidos.isEmpty()) Text("No hay pedidos pendientes.")
                if (pedidos.isNotEmpty() && visible.isEmpty()) Text(
                    "Ningún pedido coincide con la búsqueda.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).privacidadBlur()) {
                    visible.forEach { p ->
                        Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Column(Modifier.padding(12.dp)) {
                                Text(
                                    (if (p.wholesale) "MAYORISTA · " else "") + p.client.ifBlank { "Cliente" },
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (p.product.isNotBlank()) Text(p.product, fontSize = 13.sp)
                                Text(
                                    listOfNotNull(
                                        p.usd.takeIf { it.isNotBlank() }?.let { "$it USD" },
                                        p.cup.takeIf { it.isNotBlank() }?.let { "$it CUP" }
                                    ).joinToString(" + "),
                                    fontSize = 13.sp
                                )
                                if (p.note.isNotBlank()) Text(
                                    "📝 ${p.note}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                    IconButton(onClick = {
                                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                                            .putExtra(android.content.Intent.EXTRA_TEXT, pedidoTexto(p))
                                        runCatching { context.startActivity(android.content.Intent.createChooser(send, "Compartir pedido")) }
                                    }) {
                                        Icon(Icons.Default.Share, contentDescription = "Compartir ${p.client}")
                                    }
                                    IconButton(onClick = { editing = p }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Editar ${p.client}")
                                    }
                                    TextButton({ borrando = p }) { Text("Borrar") }
                                    Button({ onCobrar(p) }) { Text("Cobrar") }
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
                        "Este pedido todavía no se ha cobrado. Si lo borras, se pierde la información y no se puede recuperar.",
                        fontSize = 13.sp
                    )
                }
            },
            confirmButton = {
                TextButton({
                    scope.launch {
                        db.pedidos().delete(p.id)
                        VentasWidget.actualizar(context)
                    }
                    borrando = null
                }) { Text("Sí, borrar") }
            },
            dismissButton = { TextButton({ borrando = null }) { Text("Cancelar") } }
        )
    }

    if (nuevo) PedidoForm(rate, onDismiss = { nuevo = false }) { pedido ->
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

@Composable
private fun PedidoForm(rate: BigDecimal, onDismiss: () -> Unit, existing: Pedido? = null, onSave: (Pedido) -> Unit) {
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
    val hayMonto = (MoneyHelper.parse(usd)?.signum() ?: 0) > 0 || (MoneyHelper.parse(cup)?.signum() ?: 0) > 0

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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = wholesale, onClick = { wholesale = !wholesale }, label = { Text("Mayorista") })
                    Text("Activa esta opción para precios por línea. Al elegir productos del catálogo podrás poner un total especial a cada uno.",
                        fontSize = 12.sp, modifier = Modifier.weight(1f).padding(start = 8.dp))
                }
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
                OutlinedTextField(
                    note, { note = it },
                    label = { Text("Nota (opcional)") },
                    placeholder = { Text("Color, talla, entrega, hora…") },
                    minLines = 2
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(Pedido(
                        id = existing?.id ?: System.currentTimeMillis(),
                        client = client.trim(),
                        product = product.trim(),
                        usd = usd.trim(),
                        cup = cup.trim(),
                        wholesale = wholesale,
                        createdKey = existing?.createdKey ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
                        lines = lineasJson,
                        note = note.trim()
                    ))
                },
                enabled = hayMonto
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } }
    )
}
