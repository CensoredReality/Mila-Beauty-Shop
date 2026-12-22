package com.minegociobelleza

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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

@Composable
fun CatalogoDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context) }
    val scope = rememberCoroutineScope()
    val products by db.products().observeAll().collectAsState(initial = emptyList())
    var editing by remember { mutableStateOf<Product?>(null) }
    var deleting by remember { mutableStateOf<Product?>(null) }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text("Catálogo", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClose) { Text("Cerrar") }
                }
                Button(
                    onClick = { editing = Product(System.currentTimeMillis(), "", "", "", "") },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("+ Agregar producto") }
                Spacer(Modifier.height(8.dp))
                if (products.isEmpty()) {
                    Text("Aún no hay productos. Con el catálogo, una venta se anota con un toque.")
                }
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    groups(products).forEach { (category, list) ->
                        Text(category, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                        list.forEach { p ->
                            Card(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                                        Text(p.name, fontWeight = FontWeight.SemiBold)
                                        Text(priceLine(p), fontSize = 13.sp)
                                    }
                                    IconButton({ editing = p }) { Icon(Icons.Default.Edit, "Editar ${p.name}") }
                                    IconButton({ deleting = p }) { Icon(Icons.Default.Delete, "Borrar ${p.name}") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { start ->
        var p by remember(start.id) { mutableStateOf(start) }
        val exists = products.any { it.id == start.id }
        val categories = products.map { it.category }.filter { it.isNotBlank() }.distinct()
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (exists) "Editar producto" else "Nuevo producto") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(p.category, { p = p.copy(category = it) }, label = { Text("Categoría") }, singleLine = true)
                    if (categories.isNotEmpty()) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            categories.forEach { c ->
                                FilterChip(selected = p.category == c, onClick = { p = p.copy(category = c) }, label = { Text(c) })
                            }
                        }
                    }
                    OutlinedTextField(p.name, { p = p.copy(name = it) }, label = { Text("Nombre") }, singleLine = true)
                    OutlinedTextField(p.priceUsd, { p = p.copy(priceUsd = it) }, label = { Text("Precio en USD") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(p.priceCup, { p = p.copy(priceCup = it) }, label = { Text("Precio en CUP") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    Text("Pon al menos un precio. Si solo pones uno, la otra moneda se calcula con la tasa.", fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val clean = p.copy(category = p.category.trim(), name = p.name.trim(),
                            priceUsd = p.priceUsd.trim(), priceCup = p.priceCup.trim())
                        scope.launch { db.products().save(clean) }
                        editing = null
                    },
                    enabled = p.name.isNotBlank() && p.hasPrice()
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
                TextButton({ scope.launch { db.products().delete(item.id) }; deleting = null }) { Text("Borrar") }
            },
            dismissButton = { TextButton({ deleting = null }) { Text("Cancelar") } }
        )
    }
}

/**
 * Selector para una venta: el usuario marca productos con + y −.
 * Devuelve el texto de los productos y los totales en USD y CUP (vacío si es cero).
 * Si un producto tiene solo un precio, el otro se calcula con la tasa.
 */
@Composable
fun SelectorCatalogo(rate: BigDecimal, onDismiss: () -> Unit, onUse: (String, String, String) -> Unit) {
    val context = LocalContext.current
    val products by AppDatabase.get(context).products().observeAll().collectAsState(initial = emptyList())
    val cart = remember { mutableStateMapOf<Long, Int>() }
    val chosen = products.filter { (cart[it.id] ?: 0) > 0 }

    fun usdOf(p: Product): BigDecimal =
        MoneyHelper.parse(p.priceUsd)?.takeIf { it.signum() > 0 }
            ?: MoneyHelper.parse(p.priceCup)?.takeIf { it.signum() > 0 && rate.signum() > 0 }
                ?.divide(rate, 2, RoundingMode.HALF_UP)
            ?: BigDecimal.ZERO

    fun cupOf(p: Product): BigDecimal =
        MoneyHelper.parse(p.priceCup)?.takeIf { it.signum() > 0 }
            ?: MoneyHelper.parse(p.priceUsd)?.takeIf { it.signum() > 0 }?.multiply(rate)
            ?: BigDecimal.ZERO

    val usdTotal = chosen.fold(BigDecimal.ZERO) { a, p -> a + usdOf(p) * BigDecimal(cart[p.id] ?: 0) }
    val cupTotal = chosen.fold(BigDecimal.ZERO) { a, p -> a + cupOf(p) * BigDecimal(cart[p.id] ?: 0) }
    val names = chosen.joinToString(", ") { p ->
        val q = cart[p.id] ?: 0
        if (q > 1) "$q× ${p.name}" else p.name
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.padding(16.dp)) {
                Text("Elegir productos", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                if (products.isEmpty()) Text("El catálogo está vacío. Agrega productos desde Ventas › Catálogo.")
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    groups(products).forEach { (category, list) ->
                        Text(category, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                        list.forEach { p ->
                            val q = cart[p.id] ?: 0
                            Card(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                                        Text(p.name, fontWeight = FontWeight.SemiBold)
                                        Text(priceLine(p), fontSize = 13.sp)
                                    }
                                    IconButton(onClick = { if (q > 0) cart[p.id] = q - 1 }, enabled = q > 0) {
                                        Icon(Icons.Default.Remove, "Quitar uno de ${p.name}")
                                    }
                                    Text("$q", fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
                                    IconButton(onClick = { cart[p.id] = q + 1 }) {
                                        Icon(Icons.Default.Add, "Agregar uno de ${p.name}")
                                    }
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text("Total: ${catalogMoney(usdTotal)} USD · ${catalogMoney(cupTotal)} CUP", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        onUse(
                            names,
                            if (usdTotal.signum() > 0) catalogMoney(usdTotal) else "",
                            if (cupTotal.signum() > 0) catalogMoney(cupTotal) else ""
                        )
                    },
                    enabled = chosen.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Usar en la venta") }
                TextButton(onDismiss, Modifier.fillMaxWidth()) { Text("Cancelar") }
            }
        }
    }
}
