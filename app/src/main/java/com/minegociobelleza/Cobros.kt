package com.minegociobelleza

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun num(s: String) = MoneyHelper.parse(s) ?: BigDecimal.ZERO
private fun plain(v: BigDecimal) = v.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

// Las ventas anteriores a este cambio no tienen paidUsd/paidCup: cuentan como USD
private fun usdOf(s: LocalSale) = if (s.paidUsd.isEmpty() && s.paidCup.isEmpty() && s.otherAmt.isEmpty()) num(s.amountUsd) else num(s.paidUsd)

/** Lo que entró de verdad en cada moneda */
fun cobrado(list: List<LocalSale>): String {
    val paid = list.filter { it.isPaid }
    val usd = paid.fold(BigDecimal.ZERO) { a, s -> a.add(usdOf(s)) }
    val cup = paid.fold(BigDecimal.ZERO) { a, s -> a.add(num(s.paidCup)).subtract(num(s.vueltoCup)) }
    val others = paid.filter { it.otherAmt.isNotEmpty() }.groupBy { it.otherCur }.map { (cur, l) ->
        " + ${plain(l.fold(BigDecimal.ZERO) { a, s -> a.add(num(s.otherAmt)) })} $cur"
    }.joinToString("")
    val sign = if (cup.signum() < 0) "−" else "+"
    return "${plain(usd)} USD $sign ${plain(cup.abs())} CUP$others"
}

fun detalleCobro(sale: LocalSale): String =
    if (sale.isPaid) cobrado(listOf(sale)) else "Pendiente · ${plain(num(sale.amountUsd))} USD"

/** Total en USD, con la tasa que había al hacer cada venta */
fun equivalente(list: List<LocalSale>): String =
    "≈ ${plain(list.filter { it.isPaid }.fold(BigDecimal.ZERO) { a, s -> a.add(num(s.amountUsd)) })} USD en total"

@Composable
fun NuevaVenta(rate: BigDecimal, onDismiss: () -> Unit, existing: LocalSale? = null, onSave: (LocalSale) -> Unit) {
    val oldUsd = existing?.let { plain(usdOf(it)) }?.takeIf { it != "0" } ?: ""
    val oldCup = existing?.paidCup?.takeIf { it != "0" } ?: ""
    val oldOther = existing?.otherAmt ?: ""
    var mode by remember { mutableStateOf(when {
        oldOther.isNotEmpty() -> "Otra"
        oldUsd.isNotEmpty() && oldCup.isNotEmpty() -> "Mixto"
        oldCup.isNotEmpty() -> "CUP"
        else -> "USD"
    }) }
    var client by remember { mutableStateOf(existing?.client?.takeIf { it != "Cliente" } ?: "") }
    var product by remember { mutableStateOf(existing?.product?.takeIf { it != "Venta" } ?: "") }
    var productExpanded by remember { mutableStateOf(false) }
    var usdText by remember { mutableStateOf(oldUsd) }
    var cupText by remember { mutableStateOf(oldCup) }
    var catalogOpen by remember { mutableStateOf(false) }
    var lineasJson by remember { mutableStateOf(existing?.lines ?: "") }
    var catalogAmountsLocked by remember { mutableStateOf(existing?.lines?.isNotBlank() == true) }
    remember { CestaVenta.limpiar() }
    var wholesale by remember { mutableStateOf(existing?.wholesale ?: false) }
    val prefs = LocalContext.current.getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE)
    var cur by remember { mutableStateOf(existing?.otherCur?.takeIf { it.isNotEmpty() } ?: prefs.getString("otra_nombre", "EUR") ?: "EUR") }
    var curText by remember { mutableStateOf(oldOther) }
    var curRate by remember { mutableStateOf(prefs.getString("otra_tasa", "") ?: "") }
    var plus by remember { mutableStateOf(if (oldOther.isEmpty()) "" else if (oldUsd.isNotEmpty()) "USD" else if (oldCup.isNotEmpty()) "CUP" else "") } // "", "USD" o "CUP"
    val otra = mode == "Otra"
    var viaUsd by remember { mutableStateOf(existing?.viaUsd ?: "") }
    var viaCup by remember { mutableStateOf(existing?.viaCup ?: "") }
    var viaOther by remember { mutableStateOf(existing?.viaOther ?: "") }
    var change by remember { mutableStateOf(existing?.vueltoCup ?: "") }
    val vuelto = if (mode == "CUP") BigDecimal.ZERO else num(change).max(BigDecimal.ZERO)
    val cards = remember {
        runCatching {
            val a = org.json.JSONArray(prefs.getString("cards_json", "[]"))
            (0 until a.length()).map { a.getJSONObject(it).getString("name") }
        }.getOrDefault(emptyList())
    }
    val usd = if (mode == "USD" || mode == "Mixto" || (otra && plus == "USD")) num(usdText) else BigDecimal.ZERO
    val cup = if (mode == "CUP" || mode == "Mixto" || (otra && plus == "CUP")) num(cupText) else BigDecimal.ZERO
    val other = if (otra) num(curText) else BigDecimal.ZERO
    // El vuelto no puede llegar a lo que entregó el cliente
    val paidInCup = usd.multiply(rate).add(cup).add(if (otra) other.multiply(num(curRate)) else BigDecimal.ZERO)
    val changeOk = vuelto.signum() == 0 || vuelto < paidInCup
    val valid = changeOk && when (mode) {
        "USD" -> usd.signum() > 0
        "CUP" -> cup.signum() > 0
        "Mixto" -> usd.signum() > 0 && cup.signum() > 0
        else -> cur.isNotBlank() && other.signum() > 0 && num(curRate).signum() > 0 &&
            (plus != "USD" || usd.signum() > 0) && (plus != "CUP" || cup.signum() > 0)
    }

    @Composable
    fun monto(value: String, label: String, onChange: (String) -> Unit, readOnly: Boolean = false) = OutlinedTextField(
        value, onChange, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        readOnly = readOnly, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))

    @Composable
    fun pago(selected: String, onChange: (String) -> Unit) {
        val options = (listOf("") + cards.ifEmpty { listOf("Transferencia") } + selected).distinct()
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { o ->
                FilterChip(selected = selected == o, onClick = { onChange(o) },
                    label = { Text(if (o == "") "Efectivo" else if (o == "Transferencia") o else "💳 $o") })
            }
        }
    }

    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    fun datosTicket(): List<String> {
        val pagos = listOfNotNull(
            usd.takeIf { it.signum() > 0 }?.let { "${catalogMoney(it)} USD · ${pagoTexto(viaUsd)}" },
            cup.takeIf { it.signum() > 0 }?.let { "${catalogMoney(it)} CUP · ${pagoTexto(viaCup)}" },
            other.takeIf { it.signum() > 0 }?.let { "${catalogMoney(it)} $cur · ${pagoTexto(viaOther)}" }
        )
        return ticketLineas(
            ctx, client, product, parseLineas(lineasJson), pagos,
            "",
            if (usd.signum() > 0) catalogMoney(usd) else "",
            if (cup.signum() > 0) catalogMoney(cup) else ""
        )
    }

    if (catalogOpen) SelectorCatalogo(rate, wholesale, { catalogOpen = false }) { names, usdAmt, cupAmt, _, lj ->
        product = names
        lineasJson = lj
        if (mode == "Mixto") {
            usdText = ""
            cupText = ""
            catalogAmountsLocked = false
        } else {
            if (usdAmt.isNotEmpty()) usdText = usdAmt
            if (cupAmt.isNotEmpty()) cupText = cupAmt
            catalogAmountsLocked = usdAmt.isNotEmpty() || cupAmt.isNotEmpty()
        }
        catalogOpen = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nueva venta" else "Editar venta") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    listOf("USD", "CUP", "Mixto", "Otra").forEach { m ->
                        FilterChip(selected = mode == m, onClick = {
                            if (m == "Mixto" && mode != "Mixto") {
                                usdText = ""
                                cupText = ""
                                catalogAmountsLocked = false
                            }
                            mode = m
                        }, label = { Text(m) })
                    }
                }
                if (mode == "Mixto") {
                    Text("En modo mixto, introduce cuánto se paga en cada moneda; los precios del catálogo no se copian automáticamente.")
                }
                if (otra) {
                    OutlinedTextField(cur, { cur = it.uppercase().take(8) }, label = { Text("Moneda (EUR, MLC...)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    monto(curText, "Cantidad en $cur") { curText = it }
                    monto(curRate, "Tasa: 1 $cur = ¿cuántos CUP?") { curRate = it }
                    pago(viaOther) { viaOther = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("" to "Solo", "USD" to "+ USD", "CUP" to "+ CUP").forEach { (v, t) ->
                            FilterChip(selected = plus == v, onClick = { plus = v }, label = { Text(t) })
                        }
                    }
                }
                                OutlinedButton(onClick = { catalogOpen = true }, modifier = Modifier.fillMaxWidth()) { Text("Catálogo de productos") }
                if (mode == "USD" || mode == "Mixto" || (otra && plus == "USD")) {
                    monto(usdText, "Cantidad en USD", { usdText = it }, readOnly = catalogAmountsLocked)
                    pago(viaUsd) { viaUsd = it }
                }
                if (mode == "CUP" || mode == "Mixto" || (otra && plus == "CUP")) {
                    monto(cupText, "Cantidad en CUP", { cupText = it }, readOnly = catalogAmountsLocked)
                    pago(viaCup) { viaCup = it }
                }
                if (otra && !valid) Text("Completa todos los datos para guardar.")
                if (mode == "Mixto" && !valid) Text("Escribe las dos cantidades para guardar.")
                if (mode != "CUP") {
                    if (!changeOk) Text("El vuelto es mayor que el pago.")
                }
                OutlinedTextField(client, { client = it }, label = { Text("Cliente (opcional)") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = wholesale, onClick = { wholesale = !wholesale }, label = { Text("Mayorista") })
                    Text("Activa esta opción para precios por línea. Al elegir productos del catálogo podrás poner un total especial a cada uno.",
                        fontSize = 12.sp, modifier = Modifier.weight(1f).padding(start = 8.dp))
                }
                OutlinedTextField(
                    value = product,
                    onValueChange = { if (!wholesale) product = it },
                    label = { Text("Producto (opcional)") },
                    singleLine = false,
                    minLines = 1,
                    maxLines = if (productExpanded) Int.MAX_VALUE else 3,
                    readOnly = wholesale,
                    trailingIcon = {
                        if (product.isNotBlank()) {
                            IconButton(onClick = { productExpanded = !productExpanded }) {
                                Icon(
                                    if (productExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                    contentDescription = if (productExpanded) "Contraer productos" else "Expandir productos"
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { compartirTicketTexto(ctx, datosTicket()) },
                    enabled = product.isNotBlank() || usd.signum() > 0 || cup.signum() > 0,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Enviar ticket por WhatsApp") }
                OutlinedButton(onClick = { compartirTicketImagen(ctx, datosTicket()) }, modifier = Modifier.fillMaxWidth()) { Text("Compartir imagen del ticket") }
            }
        },
        confirmButton = {
            Button(enabled = valid, onClick = {
                vibrarOk(ctx)
                val otherCup = if (otra) other.multiply(num(curRate)) else BigDecimal.ZERO
                val total = usd.add(cup.add(otherCup).subtract(vuelto).divide(rate, 2, RoundingMode.HALF_UP))
                if (otra) prefs.edit().putString("otra_nombre", cur.trim()).putString("otra_tasa", curRate).apply()
                // Si no cambian las cantidades, se respeta el equivalente del día de la venta
                val same = existing != null && plain(vuelto) == plain(num(existing.vueltoCup)) && plain(usd) == plain(num(oldUsd)) && plain(cup) == plain(num(oldCup)) &&
                    plain(other) == plain(num(oldOther))
                onSave(LocalSale(
                    id = existing?.id ?: System.currentTimeMillis(),
                    client = client.trim().ifBlank { "Cliente" },
                    product = product.trim().ifBlank { "Venta" },
                    wholesale = wholesale,
                    lines = lineasJson,
                    amountUsd = if (same) existing!!.amountUsd else total.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                    dateKey = existing?.dateKey ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
                    isPaid = existing?.isPaid ?: true,
                    paidUsd = plain(usd),
                    paidCup = plain(cup),
                    otherCur = if (otra) cur.trim() else "",
                    otherAmt = if (otra) plain(other) else "",
                    viaUsd = if (usd.signum() > 0) viaUsd else "",
                    viaCup = if (cup.signum() > 0) viaCup else "",
                    viaOther = if (otra) viaOther else "",
                    vueltoCup = if (vuelto.signum() > 0) plain(vuelto) else ""
                ))
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } }
    )
}
