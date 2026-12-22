package com.minegociobelleza

import androidx.compose.foundation.layout.*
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
private fun usdOf(s: LocalSale) = if (s.paidUsd.isEmpty() && s.paidCup.isEmpty()) num(s.amountUsd) else num(s.paidUsd)

/** Lo que entró de verdad en cada moneda */
fun cobrado(list: List<LocalSale>): String {
    val usd = list.fold(BigDecimal.ZERO) { a, s -> a.add(usdOf(s)) }
    val cup = list.fold(BigDecimal.ZERO) { a, s -> a.add(num(s.paidCup)) }
    return "${plain(usd)} USD + ${plain(cup)} CUP"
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
    val usd = if (mode == "CUP") BigDecimal.ZERO else num(usdText)
    val cup = if (mode == "USD") BigDecimal.ZERO else num(cupText)
    val valid = when (mode) {
        "USD" -> usd.signum() > 0
        "CUP" -> cup.signum() > 0
        else -> usd.signum() > 0 && cup.signum() > 0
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("USD", "CUP", "Mixto").forEach { m ->
                        FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m) })
                    }
                }
                if (mode != "CUP") monto(usdText, "Cantidad en USD") { usdText = it }
                if (mode != "USD") monto(cupText, "Cantidad en CUP") { cupText = it }
                if (mode == "Mixto" && !valid) Text("Escribe las dos cantidades para guardar.")
                OutlinedTextField(client, { client = it }, label = { Text("Cliente (opcional)") }, singleLine = true)
                OutlinedTextField(product, { product = it }, label = { Text("Producto (opcional)") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(enabled = valid, onClick = {
                val total = usd.add(cup.divide(rate, 2, RoundingMode.HALF_UP))
                onSave(LocalSale(
                    id = System.currentTimeMillis(),
                    client = client.trim().ifBlank { "Cliente" },
                    product = product.trim().ifBlank { "Venta" },
                    amountUsd = total.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                    dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
                    isPaid = true,
                    paidUsd = plain(usd),
                    paidCup = plain(cup)
                ))
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } }
    )
}
