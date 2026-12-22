package com.minegociobelleza

import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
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
    val usd = list.fold(BigDecimal.ZERO) { a, s -> a.add(usdOf(s)) }
    val cup = list.fold(BigDecimal.ZERO) { a, s -> a.add(num(s.paidCup)) }
    val others = list.filter { it.otherAmt.isNotEmpty() }.groupBy { it.otherCur }.map { (cur, l) ->
        " + ${plain(l.fold(BigDecimal.ZERO) { a, s -> a.add(num(s.otherAmt)) })} $cur"
    }.joinToString("")
    return "${plain(usd)} USD + ${plain(cup)} CUP$others"
}

/** Total en USD, con la tasa que había al hacer cada venta */
fun equivalente(list: List<LocalSale>): String =
    "≈ ${plain(list.fold(BigDecimal.ZERO) { a, s -> a.add(num(s.amountUsd)) })} USD en total"

@Composable
fun NuevaVenta(rate: BigDecimal, onDismiss: () -> Unit, onSave: (LocalSale) -> Unit) {
    var mode by remember { mutableStateOf("USD") }
    var client by remember { mutableStateOf("") }
    var product by remember { mutableStateOf("") }
    var usdText by remember { mutableStateOf("") }
    var cupText by remember { mutableStateOf("") }
    val prefs = LocalContext.current.getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE)
    var cur by remember { mutableStateOf(prefs.getString("otra_nombre", "EUR") ?: "EUR") }
    var curText by remember { mutableStateOf("") }
    var curRate by remember { mutableStateOf(prefs.getString("otra_tasa", "") ?: "") }
    var plus by remember { mutableStateOf("") } // "", "USD" o "CUP"
    val otra = mode == "Otra"
    val usd = if (mode == "USD" || mode == "Mixto" || (otra && plus == "USD")) num(usdText) else BigDecimal.ZERO
    val cup = if (mode == "CUP" || mode == "Mixto" || (otra && plus == "CUP")) num(cupText) else BigDecimal.ZERO
    val other = if (otra) num(curText) else BigDecimal.ZERO
    val valid = when (mode) {
        "USD" -> usd.signum() > 0
        "CUP" -> cup.signum() > 0
        "Mixto" -> usd.signum() > 0 && cup.signum() > 0
        else -> cur.isNotBlank() && other.signum() > 0 && num(curRate).signum() > 0 &&
            (plus != "USD" || usd.signum() > 0) && (plus != "CUP" || cup.signum() > 0)
    }

    @Composable
    fun monto(value: String, label: String, onChange: (String) -> Unit) = OutlinedTextField(
        value, onChange, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nueva venta") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    listOf("USD", "CUP", "Mixto", "Otra").forEach { m ->
                        FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m) })
                    }
                }
                if (otra) {
                    OutlinedTextField(cur, { cur = it.uppercase().take(8) }, label = { Text("Moneda (EUR, MLC...)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    monto(curText, "Cantidad en $cur") { curText = it }
                    monto(curRate, "Tasa: 1 $cur = ¿cuántos CUP?") { curRate = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("" to "Solo", "USD" to "+ USD", "CUP" to "+ CUP").forEach { (v, t) ->
                            FilterChip(selected = plus == v, onClick = { plus = v }, label = { Text(t) })
                        }
                    }
                }
                if (mode == "USD" || mode == "Mixto" || (otra && plus == "USD")) monto(usdText, "Cantidad en USD") { usdText = it }
                if (mode == "CUP" || mode == "Mixto" || (otra && plus == "CUP")) monto(cupText, "Cantidad en CUP") { cupText = it }
                if (otra && !valid) Text("Completa todos los datos para guardar.")
                if (mode == "Mixto" && !valid) Text("Escribe las dos cantidades para guardar.")
                OutlinedTextField(client, { client = it }, label = { Text("Cliente (opcional)") }, singleLine = true)
                OutlinedTextField(product, { product = it }, label = { Text("Producto (opcional)") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(enabled = valid, onClick = {
                val otherCup = if (otra) other.multiply(num(curRate)) else BigDecimal.ZERO
                val total = usd.add(cup.add(otherCup).divide(rate, 2, RoundingMode.HALF_UP))
                if (otra) prefs.edit().putString("otra_nombre", cur.trim()).putString("otra_tasa", curRate).apply()
                onSave(LocalSale(
                    id = System.currentTimeMillis(),
                    client = client.trim().ifBlank { "Cliente" },
                    product = product.trim().ifBlank { "Venta" },
                    amountUsd = total.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                    dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
                    isPaid = true,
                    paidUsd = plain(usd),
                    paidCup = plain(cup),
                    otherCur = if (otra) cur.trim() else "",
                    otherAmt = if (otra) plain(other) else ""
                ))
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } }
    )
}
