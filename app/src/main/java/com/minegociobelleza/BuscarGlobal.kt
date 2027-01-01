package com.minegociobelleza

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal

/** Pedidos pendientes que coinciden con el texto: cliente, producto o nota */
internal fun filtrarPedidos(pedidos: List<Pedido>, texto: String): List<Pedido> {
    val q = texto.trim()
    if (q.isEmpty()) return emptyList()
    return pedidos.filter {
        it.client.contains(q, true) || it.product.contains(q, true) || it.note.contains(q, true)
    }
}

/** Notas que coinciden con el texto: título o cuerpo */
internal fun filtrarNotas(notas: List<Nota>, texto: String): List<Nota> {
    val q = texto.trim()
    if (q.isEmpty()) return emptyList()
    return notas.filter { it.title.contains(q, true) || it.body.contains(q, true) }
}

/**
 * Búsqueda global: un solo campo busca en ventas, clientes, productos,
 * pedidos pendientes y notas. Tocar un resultado abre la pantalla que corresponde.
 */
@Composable
fun BuscarGlobalDialog(
    sales: List<LocalSale>,
    onClose: () -> Unit,
    onVenta: (String) -> Unit,
    onCliente: (String) -> Unit,
    onProducto: (String) -> Unit,
    onPedido: (String) -> Unit = {},
    onNota: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context) }
    val clientes by db.clientes().observeAll().collectAsState(initial = emptyList())
    val productos by db.products().observeAll().collectAsState(initial = emptyList())
    val pedidos by db.pedidos().observeAll().collectAsState(initial = emptyList())
    val notas by db.notas().observeAll().collectAsState(initial = emptyList())
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    val q = query.trim()
    val fichas = remember(sales, clientes) { fichasDeClientes(sales, clientes) }
    val ventasTodas = remember(sales, q) {
        if (q.isEmpty()) emptyList() else filtrarVentas(sales, q).sortedByDescending { it.id }
    }
    val clientesTodos = remember(fichas, q) {
        val nq = normCliente(q)
        if (nq.isEmpty()) emptyList() else fichas.filter { normCliente(it.nombre).contains(nq) }
    }
    val productosTodos = remember(productos, q) {
        if (q.isEmpty()) emptyList() else productos.filter {
            it.name.contains(q, true) || it.category.contains(q, true) || it.subcategory.contains(q, true)
        }
    }
    val pedidosTodos = remember(pedidos, q) { filtrarPedidos(pedidos, q).sortedByDescending { it.id } }
    val notasTodas = remember(notas, q) { filtrarNotas(notas, q) }
    val ventas = ventasTodas.take(8)
    val clientesVisibles = clientesTodos.take(8)
    val productosVisibles = productosTodos.take(8)
    val pedidosVisibles = pedidosTodos.take(8)
    val notasVisibles = notasTodas.take(8)

    VendiFullScreen(title = "Buscar", onClose = onClose) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Cliente, producto, monto, pedido o nota") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
            trailingIcon = if (query.isEmpty()) null else {
                {
                    IconButton({ query = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Borrar búsqueda", modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().focusRequester(focus)
        )
        if (q.isEmpty()) {
            Text(
                "Escribe para buscar en ventas, clientes, productos, pedidos y notas.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (ventasTodas.isEmpty() && clientesTodos.isEmpty() && productosTodos.isEmpty() &&
            pedidosTodos.isEmpty() && notasTodas.isEmpty()
        ) {
            Text(
                "Sin resultados para «$q».",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            if (ventas.isNotEmpty()) {
                Text("Ventas (${ventasTodas.size})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ventas.forEach { s ->
                    val monto = montoUsd(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO)
                    FilaBusqueda(
                        titulo = "${s.product.trim().ifBlank { "Venta" }} · ${s.client.trim().ifBlank { "Cliente" }}",
                        detalle = "${fechaCorta(s.dateKey)} · $monto USD · ${if (s.isPaid) "Cobrada" else "Por cobrar"}",
                        onClick = { onVenta(q) }
                    )
                }
            }
            if (clientesVisibles.isNotEmpty()) {
                Text("Clientes (${clientesTodos.size})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                clientesVisibles.forEach { f ->
                    FilaBusqueda(
                        titulo = f.nombre,
                        detalle = if (f.deudaUsd.signum() > 0)
                            "Debe ${montoUsd(f.deudaUsd)} USD · ${f.pendientes} ${if (f.pendientes == 1) "venta por cobrar" else "ventas por cobrar"}"
                        else "Sin deudas",
                        onClick = { onCliente(f.nombre) }
                    )
                }
            }
            if (productosVisibles.isNotEmpty()) {
                Text("Productos (${productosTodos.size})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                productosVisibles.forEach { p ->
                    val categoria = listOf(p.category, p.subcategory).filter { it.isNotBlank() }.joinToString(" · ")
                    val precios = listOf(
                        p.priceUsd.takeIf { it.isNotBlank() }?.let { "$it USD" },
                        p.priceCup.takeIf { it.isNotBlank() }?.let { "$it CUP" }
                    ).filterNotNull().joinToString(" · ")
                    FilaBusqueda(
                        titulo = p.name.ifBlank { "Producto" },
                        detalle = listOf(categoria, precios).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Sin precio" },
                        onClick = { onProducto(p.name) }
                    )
                }
            }
            if (pedidosVisibles.isNotEmpty()) {
                Text("Pedidos pendientes (${pedidosTodos.size})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                pedidosVisibles.forEach { p ->
                    val montos = listOfNotNull(
                        p.usd.takeIf { it.isNotBlank() }?.let { "$it USD" },
                        p.cup.takeIf { it.isNotBlank() }?.let { "$it CUP" }
                    ).joinToString(" + ")
                    val producto = p.product.lineSequence().firstOrNull()?.trim().orEmpty()
                    FilaBusqueda(
                        titulo = "${p.client.trim().ifBlank { "Cliente" }}" + (if (producto.isNotBlank()) " · $producto" else ""),
                        detalle = listOf(fechaCorta(p.createdKey), montos, "Pendiente", p.note.trim())
                            .filter { it.isNotBlank() }.joinToString(" · "),
                        onClick = { onPedido(q) }
                    )
                }
            }
            if (notasVisibles.isNotEmpty()) {
                Text("Notas (${notasTodas.size})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                notasVisibles.forEach { n ->
                    FilaBusqueda(
                        titulo = (if (n.pinned) "📌 " else "") + n.title.ifBlank { "Sin título" },
                        detalle = n.body.lineSequence().firstOrNull()?.trim().orEmpty().take(90).ifBlank { "Nota" },
                        onClick = { onNota(q) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FilaBusqueda(titulo: String, detalle: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(titulo, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
            Text(detalle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun fechaCorta(dateKey: String): String =
    runCatching {
        java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.US)
            .format(java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(dateKey)!!)
    }.getOrDefault(dateKey)
