package com.minegociobelleza

import android.widget.Toast
import org.json.JSONObject
import org.json.JSONArray
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode

fun catalogMoney(v: BigDecimal): String = v.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

private fun Product.hasPrice(): Boolean =
    (MoneyHelper.parse(priceUsd)?.signum() ?: 0) > 0 || (MoneyHelper.parse(priceCup)?.signum() ?: 0) > 0

private fun priceLine(p: Product): String {
    val usd = MoneyHelper.parse(p.priceUsd)?.takeIf { it.signum() > 0 }?.let { "${catalogMoney(it)} USD" }
    val cup = MoneyHelper.parse(p.priceCup)?.takeIf { it.signum() > 0 }?.let { "${catalogMoney(it)} CUP" }
    return listOfNotNull(usd, cup).joinToString(" · ").ifEmpty { "Sin precio" }
}

private fun groups(list: List<Product>) = list.groupBy { it.category.ifBlank { "Sin categoría" } }

private const val CATEGORY_ORDER_KEY = "category_order"

private fun loadCategoryOrder(prefs: android.content.SharedPreferences): List<String> =
    runCatching {
        val raw = prefs.getString(CATEGORY_ORDER_KEY, "[]") ?: "[]"
        val arr = org.json.JSONArray(raw)
        (0 until arr.length()).map { arr.getString(it) }
    }.getOrDefault(emptyList())

private fun saveCategoryOrder(prefs: android.content.SharedPreferences, order: List<String>) {
    val arr = org.json.JSONArray()
    order.forEach { arr.put(it) }
    prefs.edit().putString(CATEGORY_ORDER_KEY, arr.toString()).apply()
}

private fun orderedCategories(prefs: android.content.SharedPreferences, cats: List<String>): List<String> {
    val saved = loadCategoryOrder(prefs)
    val result = mutableListOf<String>()
    saved.forEach { if (it in cats && it !in result) result.add(it) }
    cats.forEach { if (it !in result) result.add(it) }
    return result
}

private fun filtered(list: List<Product>, q: String) =
    if (q.isBlank()) list else list.filter {
        it.name.contains(q, true) || it.category.contains(q, true) || it.subcategory.contains(q, true)
    }

/** Nombres de categoría tal como los ve el usuario; "Sin categoría" se guarda como texto vacío */
private fun categoriaGuardada(nombre: String) = if (nombre == "Sin categoría") "" else nombre

@Composable
fun CatalogoDialog(queryInicial: String? = null, onClose: () -> Unit) {
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context) }
    val scope = rememberCoroutineScope()
    val prefs = remember { Demo.prefs(context) }
    val products by db.products().observeAll().collectAsState(initial = emptyList())
    var editing by remember { mutableStateOf<Product?>(null) }
    var deleting by remember { mutableStateOf<Product?>(null) }
    var query by remember { mutableStateOf(queryInicial ?: "") }
    var open by remember { mutableStateOf<String?>(null) }
    var showReorder by remember { mutableStateOf(false) }
    var importando by remember { mutableStateOf(false) }
    val importador = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            importando = true
            val texto = runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { leerTextoConLimite(it) }
                        ?: error("No se pudo abrir el archivo")
                }
            }.getOrNull()
            if (texto == null) {
                importando = false
                Toast.makeText(context, "No se pudo leer el archivo", Toast.LENGTH_LONG).show()
                return@launch
            }
            val resultado = productosDesdeCsv(texto, db.products().all(), System.currentTimeMillis())
            resultado.guardar.forEach { db.products().save(it) }
            importando = false
            Toast.makeText(
                context,
                if (resultado.guardar.isEmpty()) "El archivo no tiene productos válidos"
                else "Catálogo importado: ${resumenImportacion(resultado)}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text("Catálogo", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClose) { Text("Cerrar") }
                }
                Button(
                    onClick = { editing = Product(System.currentTimeMillis(), "", "", "", "") },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                ) { Text("+ Agregar producto") }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                ) {
                    OutlinedButton(
                        onClick = { exportarCatalogoCsv(context, products) },
                        enabled = products.isNotEmpty(),
                        shape = RoundedCornerShape(16.dp)
                    ) { Text("Exportar CSV", fontSize = 13.sp) }
                    OutlinedButton(
                        onClick = { importador.launch(arrayOf("text/*", "text/csv", "text/comma-separated-values", "application/csv", "*/*")) },
                        enabled = !importando,
                        shape = RoundedCornerShape(16.dp)
                    ) { Text(if (importando) "Importando…" else "Importar CSV", fontSize = 13.sp) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        query, { query = it },
                        label = { Text("Buscar producto") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalIconButton(
                        onClick = { showReorder = true },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.size(56.dp)
                    ) {
                        Icon(Icons.Default.SwapVert, contentDescription = "Categorías: renombrar y ordenar")
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (products.isEmpty()) {
                    Text("Aún no hay productos. Con el catálogo, una venta se anota con un toque.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val grouped = groups(filtered(products, query))
                val categorias = orderedCategories(prefs, grouped.keys.toList())
                if (products.isNotEmpty() && grouped.isEmpty()) {
                    Text("Ningún producto coincide con la búsqueda.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categorias.forEach { category ->
                        val list = grouped[category] ?: return@forEach
                        val abierta = query.isNotBlank() || open == category
                        item(key = "categoria|$category", contentType = "categoria") {
                            CategoriaRow(
                                nombre = category,
                                cantidad = list.size,
                                abierta = abierta,
                                onToggle = { open = if (open == category) null else category }
                            )
                        }
                        if (abierta) {
                            val porSubcategoria = list.groupBy { it.subcategory.trim() }
                            lazyItems(porSubcategoria[""] ?: emptyList(),
                                key = { "producto|${it.id}" }, contentType = { "producto" }) { p ->
                                ProductoRow(
                                    producto = p,
                                    onEdit = { editing = p },
                                    onDelete = { deleting = p }
                                )
                            }
                            porSubcategoria.filterKeys { it.isNotBlank() }.forEach { (sub, suyos) ->
                                item(key = "sub|$category|$sub", contentType = "sub") {
                                    SubcategoriaRow(nombre = sub, cantidad = suyos.size)
                                }
                                lazyItems(suyos, key = { "producto|${it.id}" }, contentType = { "producto" }) { p ->
                                    ProductoRow(
                                        producto = p,
                                        onEdit = { editing = p },
                                        onDelete = { deleting = p }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showReorder) {
        val cats = products.map { it.category.ifBlank { "Sin categoría" } }.distinct()
        val subs = products.groupBy { it.category.ifBlank { "Sin categoría" } }.mapValues { (_, lista) ->
            lista.map { it.subcategory.trim() }.filter { it.isNotBlank() }.distinct()
        }
        ReorderCategoriesDialog(
            categories = orderedCategories(prefs, cats),
            subcategories = subs,
            onRenameCategory = { viejo, nuevo ->
                scope.launch { db.products().renameCategory(categoriaGuardada(viejo), nuevo) }
                saveCategoryOrder(prefs, loadCategoryOrder(prefs).map { if (it == viejo) nuevo else it })
            },
            onRenameSubcategory = { categoria, viejo, nuevo ->
                scope.launch { db.products().renameSubcategory(categoriaGuardada(categoria), viejo, nuevo) }
            },
            onClose = { showReorder = false },
            onSave = { order ->
                saveCategoryOrder(prefs, order)
                showReorder = false
            }
        )
    }

    editing?.let { start ->
        var p by remember(start.id) { mutableStateOf(start) }
        var intentoGuardar by remember(start.id) { mutableStateOf(false) }
        val exists = products.any { it.id == start.id }
        val categories = products.map { it.category }.filter { it.isNotBlank() }.distinct()
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (exists) "Editar producto" else "Nuevo producto") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(p.category, { p = p.copy(category = it) }, label = { Text("Categoría") }, singleLine = true)
                    if (categories.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                            categories.forEach { c ->
                                FilterChip(selected = p.category == c, onClick = { p = p.copy(category = c) }, label = { Text(c) })
                            }
                        }
                    }
                    OutlinedTextField(p.subcategory, { p = p.copy(subcategory = it) },
                        label = { Text("Subcategoría (opcional)") }, singleLine = true)
                    val subs = products
                        .filter { it.category.trim() == p.category.trim() }
                        .map { it.subcategory.trim() }.filter { it.isNotBlank() }.distinct()
                    if (subs.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                            subs.forEach { s ->
                                FilterChip(selected = p.subcategory.trim() == s,
                                    onClick = { p = p.copy(subcategory = s) }, label = { Text(s) })
                            }
                        }
                    }
                    OutlinedTextField(p.name, { p = p.copy(name = it) }, label = { Text("Nombre") }, singleLine = true)
                    OutlinedTextField(p.priceUsd, { p = p.copy(priceUsd = it) }, label = { Text("Precio en USD") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(p.priceCup, { p = p.copy(priceCup = it) }, label = { Text("Precio en CUP") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    Text("Pon al menos un precio. Si solo pones uno, la otra moneda se calcula con la tasa.", fontSize = 12.sp)
                    if (intentoGuardar && !(p.name.isNotBlank() && p.hasPrice())) Text(
                        "Escribe el nombre y al menos un precio para guardar.",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.error
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (!(p.name.isNotBlank() && p.hasPrice())) { intentoGuardar = true; return@TextButton }
                        val clean = p.copy(category = p.category.trim(), name = p.name.trim(),
                            priceUsd = p.priceUsd.trim(), priceCup = p.priceCup.trim(),
                            subcategory = p.subcategory.trim())
                        scope.launch { db.products().save(clean) }
                        editing = null
                    }
                ) { Text("Guardar") }
            },
            dismissButton = { TextButton({ editing = null }) { Text("Cancelar") } }
        )
    }

    deleting?.let { item ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("¿Borrar este producto?") },
            text = { Text(item.name) },
            confirmButton = {
                TextButton({ scope.launch { db.products().delete(item.id) }; deleting = null }) {
                    Text("Borrar producto", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton({ deleting = null }) { Text("Cancelar") } }
        )
    }
}

/**
 * Fila de categoría del catálogo: icono en un contenedor suave, el nombre tal cual
 * está guardado (una línea, con puntos suspensivos) y una píldora con el número de
 * productos. Solo dibujo: sin sombras ni animaciones por ítem.
 */
@Composable
private fun CategoriaRow(
    nombre: String,
    cantidad: Int,
    abierta: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onToggle)
            .semantics { stateDescription = if (abierta) "Abierta" else "Cerrada" },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Category,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = nombre,
                modifier = Modifier.weight(1f),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            ) {
                Text(
                    text = "$cantidad",
                    modifier = Modifier
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                        .semantics { contentDescription = if (cantidad == 1) "1 producto" else "$cantidad productos" },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
            Icon(
                if (abierta) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = if (abierta) "Contraer $nombre" else "Desplegar $nombre",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** Fila de producto dentro de una categoría abierta */
@Composable
private fun ProductoRow(
    producto: Product,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                Text(producto.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(priceLine(producto), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onEdit) { Icon(Icons.Default.Edit, "Editar ${producto.name}") }
            IconButton(onDelete) { Icon(Icons.Default.Delete, "Borrar ${producto.name}") }
        }
    }
}

/** Encabezado de subcategoría dentro de una categoría abierta */
@Composable
private fun SubcategoriaRow(nombre: String, cantidad: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = nombre,
            modifier = Modifier.weight(1f),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "$cantidad",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
    }
}

/** Cesta de la venta en curso: se conserva al cerrar y reabrir el selector */
object CestaVenta {
    val cart = mutableStateMapOf<Long, Int>()
    val especialUsd = mutableStateMapOf<Long, String>()
    val especialCup = mutableStateMapOf<Long, String>()

    fun limpiar() {
        cart.clear()
        especialUsd.clear()
        especialCup.clear()
    }

    fun cargar(lineas: List<TicketLinea>, products: List<Product>) {
        limpiar()
        lineas.forEach { linea ->
            val product = products.firstOrNull {
                it.name.trim().equals(linea.nombre.trim(), ignoreCase = true)
            } ?: return@forEach
            if (linea.cant <= 0) return@forEach
            cart[product.id] = (cart[product.id] ?: 0) + linea.cant
            if (linea.especial) {
                if (linea.usd.isNotBlank() && linea.usd != "0") especialUsd[product.id] = linea.usd
                if (linea.cup.isNotBlank() && linea.cup != "0") especialCup[product.id] = linea.cup
            }
        }
    }
}

private class Linea(val name: String, val qty: Int, val text: String, val usd: BigDecimal, val cup: BigDecimal,
                    val especial: Boolean, val uUsd: BigDecimal, val uCup: BigDecimal)

/**
 * Selector para una venta. La cesta se guarda aparte (CestaVenta), así que cerrar y volver a abrir
 * no borra nada. Devuelve el texto de las líneas, los totales, si hubo precios especiales
 * y el detalle de cada línea en JSON (para el ticket).
 */
@Composable
fun SelectorCatalogo(rate: BigDecimal, mayorista: Boolean, onDismiss: () -> Unit,
                     onUse: (String, String, String, Boolean, String) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { Demo.prefs(context) }
    val products by AppDatabase.get(context).products().observeAll().collectAsState(initial = emptyList())
    val cart = CestaVenta.cart
    val especialUsd = CestaVenta.especialUsd
    val especialCup = CestaVenta.especialCup
    var query by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<String?>(null) }
    val chosen = products.filter { (cart[it.id] ?: 0) > 0 }

    fun pos(s: String?): BigDecimal? = s?.let { MoneyHelper.parse(it) }?.takeIf { it.signum() > 0 }

    fun unitUsd(p: Product): BigDecimal =
        pos(p.priceUsd) ?: pos(p.priceCup)?.takeIf { rate.signum() > 0 }?.divide(rate, 2, RoundingMode.HALF_UP) ?: BigDecimal.ZERO

    fun unitCup(p: Product): BigDecimal =
        pos(p.priceCup) ?: pos(p.priceUsd)?.multiply(rate) ?: BigDecimal.ZERO

    fun linea(p: Product): Linea {
        val q = cart[p.id] ?: 0
        val sUsd = if (mayorista) pos(especialUsd[p.id]) else null
        val sCup = if (mayorista) pos(especialCup[p.id]) else null
        val usd = sUsd
            ?: sCup?.takeIf { rate.signum() > 0 }?.divide(rate, 2, RoundingMode.HALF_UP)
            ?: unitUsd(p).multiply(BigDecimal(q))
        val cup = sCup ?: sUsd?.multiply(rate) ?: unitCup(p).multiply(BigDecimal(q))
        val base = "$q× ${p.name}"
        val especial: String? = when {
            sUsd != null -> "${catalogMoney(usd)} USD"
            sCup != null -> "${catalogMoney(cup)} CUP"
            else -> null
        }
        // Total de la línea con la moneda del precio del producto (2xLabial · Total: 800 CUP)
        val totalTexto = especial ?: when {
            pos(p.priceUsd) != null -> "${catalogMoney(usd)} USD"
            pos(p.priceCup) != null -> "${catalogMoney(cup)} CUP"
            else -> null
        }
        val texto = if (totalTexto != null) "$base · Total: $totalTexto" else base
        return Linea(p.name, q, texto, usd, cup, especial != null, unitUsd(p), unitCup(p))
    }

    val lineas = chosen.map { linea(it) }
    val usdAll = lineas.fold(BigDecimal.ZERO) { a, l -> a + l.usd }
    val cupAll = lineas.fold(BigDecimal.ZERO) { a, l -> a + l.cup }
    val linesJson = JSONArray().apply {
        lineas.forEach { l ->
            put(JSONObject().put("name", l.name).put("qty", l.qty)
                .put("usd", catalogMoney(l.usd)).put("cup", catalogMoney(l.cup)).put("especial", l.especial)
                .put("uUsd", catalogMoney(l.uUsd)).put("uCup", catalogMoney(l.uCup)))
        }
    }.toString()

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Elegir productos", fontSize = 22.sp, fontWeight = FontWeight.Bold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "Tu cesta se conserva: puedes cerrar y volver a sumar o quitar productos.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2, overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onDismiss,
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) { Text("Cerrar") }
                }
                OutlinedTextField(
                    query, { query = it },
                    label = { Text("Buscar producto") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                )
                Spacer(Modifier.height(10.dp))
                val groupedSel = groups(filtered(products, query))
                val categoriasSel = orderedCategories(prefs, groupedSel.keys.toList())
                val estadoCatalogo = when {
                    products.isEmpty() -> 0
                    groupedSel.isEmpty() -> 1
                    else -> 2
                }
                Crossfade(
                    targetState = estadoCatalogo,
                    animationSpec = tween(VendiMotion.TAB_MS, easing = VendiMotion.easing),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    label = "catalogoEstado"
                ) { estado ->
                    when (estado) {
                        0 -> Text(
                            "El catálogo está vacío. Agrega productos desde Ventas › Catálogo.",
                            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        1 -> Text(
                            "Ningún producto coincide con la búsqueda.",
                            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        else -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            categoriasSel.forEach { category ->
                                val list = groupedSel[category] ?: return@forEach
                                val abierta = query.isNotBlank() || open == category
                                item(key = "categoria|$category", contentType = "categoria") {
                                    CategoriaRow(
                                        nombre = category,
                                        cantidad = list.size,
                                        abierta = abierta,
                                        onToggle = { open = if (open == category) null else category }
                                    )
                                }
                                if (abierta) {
                                    val porSubcategoria = list.groupBy { it.subcategory.trim() }
                                    lazyItems(porSubcategoria[""] ?: emptyList(),
                                        key = { "producto|${it.id}" }, contentType = { "producto" }) { p ->
                                        Box(
                                            Modifier.animateItem(
                                                fadeInSpec = tween(VendiMotion.FAST_MS, easing = VendiMotion.easing),
                                                fadeOutSpec = tween(VendiMotion.EXIT_MS, easing = VendiMotion.easing),
                                                placementSpec = tween(VendiMotion.ENTER_MS, easing = VendiMotion.easing)
                                            )
                                        ) {
                                            ProductoSelectorRow(
                                                producto = p,
                                                cantidad = cart[p.id] ?: 0,
                                                mayorista = mayorista,
                                                especialUsd = especialUsd[p.id] ?: "",
                                                especialCup = especialCup[p.id] ?: "",
                                                onEspecialUsd = { especialUsd[p.id] = it },
                                                onEspecialCup = { especialCup[p.id] = it },
                                                onMenos = { if ((cart[p.id] ?: 0) > 0) cart[p.id] = (cart[p.id] ?: 0) - 1 },
                                                onMas = { cart[p.id] = (cart[p.id] ?: 0) + 1 }
                                            )
                                        }
                                    }
                                    porSubcategoria.filterKeys { it.isNotBlank() }.forEach { (sub, suyos) ->
                                        item(key = "sub|$category|$sub", contentType = "sub") {
                                            SubcategoriaRow(nombre = sub, cantidad = suyos.size)
                                        }
                                        lazyItems(suyos, key = { "producto|${it.id}" }, contentType = { "producto" }) { p ->
                                        Box(
                                            Modifier.animateItem(
                                                fadeInSpec = tween(VendiMotion.FAST_MS, easing = VendiMotion.easing),
                                                fadeOutSpec = tween(VendiMotion.EXIT_MS, easing = VendiMotion.easing),
                                                placementSpec = tween(VendiMotion.ENTER_MS, easing = VendiMotion.easing)
                                            )
                                        ) {
                                            ProductoSelectorRow(
                                                producto = p,
                                                cantidad = cart[p.id] ?: 0,
                                                mayorista = mayorista,
                                                especialUsd = especialUsd[p.id] ?: "",
                                                especialCup = especialCup[p.id] ?: "",
                                                onEspecialUsd = { especialUsd[p.id] = it },
                                                onEspecialCup = { especialCup[p.id] = it },
                                                onMenos = { if ((cart[p.id] ?: 0) > 0) cart[p.id] = (cart[p.id] ?: 0) - 1 },
                                                onMas = { cart[p.id] = (cart[p.id] ?: 0) + 1 }
                                            )
                                        }
                                    }
                                    }
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "Cesta",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        Text(
                            "${catalogMoney(usdAll)} USD · ${catalogMoney(cupAll)} CUP",
                            modifier = Modifier.weight(1f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        onUse(
                            lineas.joinToString("\n") { it.text },
                            if (usdAll.signum() > 0) catalogMoney(usdAll) else "",
                            if (cupAll.signum() > 0) catalogMoney(cupAll) else "",
                            lineas.any { it.especial },
                            linesJson
                        )
                    },
                    enabled = chosen.isNotEmpty(),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("Usar en la venta", fontWeight = FontWeight.SemiBold) }
                TextButton(onDismiss, Modifier.fillMaxWidth()) { Text("Volver a la venta") }
            }
        }
    }
}

/** Fila de producto del selector de venta: misma estética que el catálogo, con la cesta */
@Composable
private fun ProductoSelectorRow(
    producto: Product,
    cantidad: Int,
    mayorista: Boolean,
    especialUsd: String,
    especialCup: String,
    onEspecialUsd: (String) -> Unit,
    onEspecialCup: (String) -> Unit,
    onMenos: () -> Unit,
    onMas: () -> Unit
) {
    val enCesta = cantidad > 0
    Surface(
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp),
        shape = RoundedCornerShape(16.dp),
        color = if (enCesta) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (enCesta) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(
                    producto.name,
                    fontWeight = FontWeight.SemiBold,
                    color = if (enCesta) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    priceLine(producto),
                    fontSize = 13.sp,
                    color = if (enCesta) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (enCesta && mayorista) {
                    Row(
                        modifier = Modifier.padding(top = 6.dp, end = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            especialUsd, onEspecialUsd,
                            label = { Text("Total USD ($cantidad u.)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                        OutlinedTextField(
                            especialCup, onEspecialCup,
                            label = { Text("Total CUP ($cantidad u.)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                    }
                }
            }
            IconButton(onClick = onMenos, enabled = enCesta) {
                Icon(Icons.Default.Remove, "Quitar uno de ${producto.name}", modifier = Modifier.size(18.dp))
            }
            Text(
                text = "$cantidad",
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp),
                color = if (enCesta) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            IconButton(onClick = onMas) {
                Icon(Icons.Default.Add, "Agregar uno de ${producto.name}", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun ReorderCategoriesDialog(
    categories: List<String>,
    subcategories: Map<String, List<String>> = emptyMap(),
    onRenameCategory: (String, String) -> Unit = { _, _ -> },
    onRenameSubcategory: (String, String, String) -> Unit = { _, _, _ -> },
    onClose: () -> Unit,
    onSave: (List<String>) -> Unit
) {
    val items = remember { mutableStateListOf(*categories.toTypedArray()) }
    val subs = remember { mutableStateMapOf<String, List<String>>().apply { putAll(subcategories) } }
    var renombrando by remember { mutableStateOf<Pair<String, String?>?>(null) }
    var draggingName by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }
    var itemHeight by remember { mutableStateOf(0f) }
    val density = LocalDensity.current

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Categorías") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Toca el lápiz para cambiar un nombre. Mantén presionada una categoría y arrástrala para cambiar el orden.", fontSize = 12.sp)
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    lazyItems(items, key = { it }) { name ->
                        val isDragging = draggingName == name
                        Column {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .offset { IntOffset(0, if (isDragging) dragOffset.roundToInt() else 0) }
                                .zIndex(if (isDragging) 1f else 0f)
                                .pointerInput(name) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            draggingName = name
                                            dragOffset = 0f
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragOffset += dragAmount.y
                                            val curIndex = items.indexOf(name)
                                            val threshold = if (itemHeight > 0f) itemHeight else with(density) { 56.dp.toPx() }
                                            val targetIndex = (curIndex + (dragOffset / threshold).roundToInt())
                                                .coerceIn(0, items.lastIndex)
                                            if (targetIndex != curIndex) {
                                                items.removeAt(curIndex)
                                                items.add(targetIndex, name)
                                                dragOffset -= (targetIndex - curIndex) * threshold
                                            }
                                        },
                                        onDragEnd = {
                                            draggingName = null
                                            dragOffset = 0f
                                        },
                                        onDragCancel = {
                                            draggingName = null
                                            dragOffset = 0f
                                        }
                                    )
                                },
                            shape = RoundedCornerShape(12.dp),
                            tonalElevation = if (isDragging) 6.dp else 0.dp,
                            color = if (isDragging) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.DragHandle, contentDescription = "Arrastrar",
                                    tint = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(name, modifier = Modifier.weight(1f).padding(start = 8.dp),
                                    fontWeight = if (isDragging) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val idx = items.indexOf(name)
                                IconButton(
                                    onClick = {
                                        items.removeAt(idx)
                                        items.add(idx - 1, name)
                                    },
                                    enabled = idx > 0
                                ) {
                                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Subir $name",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = {
                                        items.removeAt(idx)
                                        items.add(idx + 1, name)
                                    },
                                    enabled = idx < items.lastIndex
                                ) {
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Bajar $name",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp))
                                }
                                IconButton({ renombrando = name to null }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Renombrar $name",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        subs[name]?.forEach { sub ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 28.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.SubdirectoryArrowRight, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                Text(sub, modifier = Modifier.weight(1f).padding(start = 8.dp),
                                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                IconButton({ renombrando = name to sub }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Renombrar $sub",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(items.toList()) }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancelar") } }
    )

    renombrando?.let { (categoria, sub) ->
        var texto by remember(categoria, sub) { mutableStateOf(sub ?: categoria) }
        AlertDialog(
            onDismissRequest = { renombrando = null },
            title = { Text(if (sub == null) "Renombrar categoría" else "Renombrar subcategoría") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(texto, { texto = it }, label = { Text("Nombre") }, singleLine = true)
                    Text("El nombre nuevo se aplica a todos sus productos. Los cambios se guardan al confirmar.", fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton({
                    val nuevo = texto.trim()
                    val viejo = sub ?: categoria
                    if (nuevo.isNotEmpty() && nuevo != viejo) {
                        if (sub == null) {
                            val idx = items.indexOf(categoria)
                            onRenameCategory(categoria, nuevo)
                            if (idx >= 0) items[idx] = nuevo
                            subs[nuevo] = subs.remove(categoria) ?: emptyList()
                        } else {
                            onRenameSubcategory(categoria, sub, nuevo)
                            subs[categoria] = (subs[categoria] ?: emptyList())
                                .map { if (it == sub) nuevo else it }.distinct()
                        }
                    }
                    renombrando = null
                }) { Text("Guardar") }
            },
            dismissButton = { TextButton({ renombrando = null }) { Text("Cancelar") } }
        )
    }
}
