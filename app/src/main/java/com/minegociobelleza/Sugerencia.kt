package com.minegociobelleza

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Nombres escritos en una venta, sin cantidades ("2× ") ni totales especiales */
internal fun nombresDeProductos(texto: String): List<String> =
    texto.replace(Regex("""\s*\(total [^)]*\)"""), "")
        .split(Regex("[,\\n]"))
        .map { it.trim().replace(Regex("""^\d+×\s*"""), "") }
        .filter { it.isNotBlank() && !it.equals("Venta", true) }
        .distinctBy { it.lowercase() }

internal fun productosNoRegistrados(sale: LocalSale, products: List<Product>): List<String> {
    if (sale.lines.isNotBlank()) return emptyList()
    val known = products.map { it.name.trim().lowercase() }.toSet()
    val productName = sale.product.trim()
    if (productName.lowercase() in known) return emptyList()
    return nombresDeProductos(productName).filter { it.lowercase() !in known }
}

/** Después de guardar una venta, ofrece añadir al catálogo lo que no esté registrado */
@Composable
fun SugerirProductos(sale: LocalSale, onDone: () -> Unit) {
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context) }
    val scope = rememberCoroutineScope()
    var products by remember { mutableStateOf<List<Product>>(emptyList()) }
    var missing by remember(sale.id) { mutableStateOf<List<String>?>(null) }

    LaunchedEffect(sale.id) {
        products = db.products().all()
        val list = productosNoRegistrados(sale, products)
        if (list.isEmpty()) onDone() else missing = list
    }

    val name = missing?.firstOrNull() ?: return

    fun siguiente() {
        val rest = missing.orEmpty().drop(1)
        if (rest.isEmpty()) onDone() else missing = rest
    }

    // El precio solo se propone si la venta fue de un único producto y sin vuelto
    val single = nombresDeProductos(sale.product).size == 1 && sale.vueltoCup.isEmpty() &&
        !sale.product.contains("×")
    var category by remember(name) { mutableStateOf("") }
    var usd by remember(name) { mutableStateOf(if (single && sale.paidCup.let { it.isEmpty() || it == "0" }) sale.paidUsd.takeIf { it != "0" } ?: "" else "") }
    var cup by remember(name) { mutableStateOf(if (single && sale.paidUsd.let { it.isEmpty() || it == "0" }) sale.paidCup.takeIf { it != "0" } ?: "" else "") }
    val categories = products.map { it.category }.filter { it.isNotBlank() }.distinct()
    val hasPrice = (MoneyHelper.parse(usd)?.signum() ?: 0) > 0 || (MoneyHelper.parse(cup)?.signum() ?: 0) > 0

    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Producto no registrado") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("«$name» no está en el catálogo. ¿Quieres agregarlo?")
                if (categories.isNotEmpty()) Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                ) {
                    categories.forEach { c ->
                        FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c) })
                    }
                }
                OutlinedTextField(category, { category = it }, label = { Text("Categoría") }, singleLine = true)
                OutlinedTextField(usd, { usd = it }, label = { Text("Precio en USD") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(cup, { cup = it }, label = { Text("Precio en CUP") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val p = Product(System.currentTimeMillis(), category.trim(), name, usd.trim(), cup.trim())
                    scope.launch {
                        db.products().save(p)
                        siguiente()
                    }
                },
                enabled = hasPrice
            ) { Text("Agregar") }
        },
        dismissButton = { TextButton({ siguiente() }) { Text("Ahora no") } }
    )
}
