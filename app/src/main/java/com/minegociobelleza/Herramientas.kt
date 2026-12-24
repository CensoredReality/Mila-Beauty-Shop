package com.minegociobelleza

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun ExtraToolsSheet(prefs: android.content.SharedPreferences, roundingStep: Int = 10) {
    val context = LocalContext.current
    var tool by remember { mutableIntStateOf(0) } // 0 = Calculadora, 1 = Peso, 2 = Notas, 3 = Contador, 4 = Monedas

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Más herramientas", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = tool == 0, onClick = { tool = 0 }, label = { Text("Calc", fontSize = 12.sp) })
            FilterChip(selected = tool == 1, onClick = { tool = 1 }, label = { Text("Peso", fontSize = 12.sp) })
            FilterChip(selected = tool == 2, onClick = { tool = 2 }, label = { Text("Notas", fontSize = 12.sp) })
            FilterChip(selected = tool == 3, onClick = { tool = 3 }, label = { Text("Cont.", fontSize = 12.sp) })
        }

        when (tool) {
            0 -> {
                var display by remember { mutableStateOf("0") }
                var operand by remember { mutableStateOf<BigDecimal?>(null) }
                var pendingOp by remember { mutableStateOf<String?>(null) }
                var resetNext by remember { mutableStateOf(false) }

                fun pressDigit(d: String) {
                    if (resetNext || display == "0") {
                        display = if (d == ".") "0." else d
                        resetNext = false
                    } else if (!(d == "." && display.contains("."))) {
                        display += d
                    }
                }

                fun applyOp(nextOp: String?) {
                    val current = MoneyHelper.parse(display) ?: BigDecimal.ZERO
                    val result = if (operand != null && pendingOp != null) {
                        when (pendingOp) {
                            "+" -> operand!!.add(current)
                            "-" -> operand!!.subtract(current)
                            "×" -> operand!!.multiply(current)
                            "÷" -> if (current.compareTo(BigDecimal.ZERO) != 0) operand!!.divide(current, 4, RoundingMode.HALF_UP).stripTrailingZeros() else BigDecimal.ZERO
                            else -> current
                        }
                    } else current
                    operand = if (nextOp == null) null else result
                    pendingOp = nextOp
                    display = result.stripTrailingZeros().toPlainString()
                    resetNext = true
                }

                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.End) {
                        if (operand != null && pendingOp != null) {
                            Text("${operand!!.stripTrailingZeros().toPlainString()} $pendingOp", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
                        }
                        Text(display, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }

                val rows = listOf(
                    listOf("C", "⌫", "÷", "×"),
                    listOf("7", "8", "9", "-"),
                    listOf("4", "5", "6", "+"),
                    listOf("1", "2", "3", "=")
                )
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEach { key ->
                            val isAction = key in listOf("C", "⌫", "÷", "×", "-", "+", "=")
                            Button(
                                onClick = {
                                    when (key) {
                                        "C" -> { display = "0"; operand = null; pendingOp = null; resetNext = false }
                                        "⌫" -> display = if (display.length > 1) display.dropLast(1) else "0"
                                        "=" -> applyOp(null)
                                        "+", "-", "×", "÷" -> applyOp(key)
                                        else -> pressDigit(key)
                                    }
                                },
                                colors = if (key == "=") ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                                else if (isAction) ButtonDefaults.filledTonalButtonColors()
                                else ButtonDefaults.outlinedButtonColors(),
                                modifier = Modifier.weight(1f).height(46.dp),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text(key, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { pressDigit("0") }, modifier = Modifier.weight(2f)) { Text("0") }
                    OutlinedButton(onClick = { pressDigit(".") }, modifier = Modifier.weight(1f)) { Text(".") }
                    FilledTonalButton(
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText("calc", display))
                            Toast.makeText(context, "Copiado ✓", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Copiar", fontSize = 12.sp) }
                }
            }
            1 -> {
                val units = listOf("g", "kg", "lb", "oz")
                val toGrams = mapOf(
                    "g" to BigDecimal.ONE,
                    "kg" to BigDecimal("1000"),
                    "lb" to BigDecimal("453.59237"),
                    "oz" to BigDecimal("28.349523125")
                )
                var fromUnit by remember { mutableStateOf("kg") }
                var toUnit by remember { mutableStateOf("lb") }
                var weightInput by remember { mutableStateOf("") }

                val valIn = MoneyHelper.parse(weightInput) ?: BigDecimal.ZERO
                val grams = valIn.multiply(toGrams[fromUnit] ?: BigDecimal.ONE)
                val converted = grams.divide(toGrams[toUnit] ?: BigDecimal.ONE, 2, RoundingMode.HALF_UP)

                OutlinedTextField(
                    value = weightInput,
                    onValueChange = { weightInput = it },
                    label = { Text("Peso en $fromUnit") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    units.forEach { u ->
                        FilterChip(selected = fromUnit == u, onClick = { fromUnit = u }, label = { Text(u) })
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${converted.stripTrailingZeros().toPlainString()} $toUnit", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    FilledTonalButton(onClick = {
                        val tmp = fromUnit
                        fromUnit = toUnit
                        toUnit = tmp
                    }) { Text("⇄ Invertir") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("A:", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
                    units.forEach { u ->
                        FilterChip(selected = toUnit == u, onClick = { toUnit = u }, label = { Text(u) })
                    }
                }
            }
            2 -> NotasPanel()
            3 -> {
                var count by remember { mutableIntStateOf(prefs.getInt("quick_counter", 0)) }
                fun updateCount(v: Int) {
                    count = v.coerceAtLeast(0)
                    prefs.edit().putInt("quick_counter", count).apply()
                }
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Conteo rápido (piezas / cajas)", fontSize = 13.sp, color = MaterialTheme.colorScheme.secondary)
                        Text("$count", fontSize = 42.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(onClick = { updateCount(count - 1) }) { Text("-1", fontSize = 16.sp) }
                            Button(onClick = { updateCount(count + 1) }) { Text("+1", fontSize = 16.sp) }
                            TextButton(onClick = { updateCount(0) }) { Text("Reiniciar") }
                        }
                    }
                }
            }
            4 -> {
                var currencies by remember {
                    val raw = prefs.getString("custom_currencies_json", "[]") ?: "[]"
                    val list = mutableListOf<CustomCurrency>()
                    runCatching {
                        val arr = JSONArray(raw)
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            list.add(CustomCurrency(o.getLong("id"), o.getString("name"), o.getString("rateCup")))
                        }
                    }
                    mutableStateOf(list.toList())
                }
                fun saveCurrencies(newList: List<CustomCurrency>) {
                    currencies = newList
                    val arr = JSONArray()
                    newList.forEach { c ->
                        arr.put(JSONObject().apply {
                            put("id", c.id)
                            put("name", c.name)
                            put("rateCup", c.rateCup)
                        })
                    }
                    prefs.edit().putString("custom_currencies_json", arr.toString()).apply()
                }

                var newName by remember { mutableStateOf("") }
                var newRate by remember { mutableStateOf("") }
                var selectedId by remember { mutableStateOf(currencies.firstOrNull()?.id) }
                var amountInput by remember { mutableStateOf("10") }
                var toCup by remember { mutableStateOf(true) }

                val selectedCurrency = currencies.firstOrNull { it.id == selectedId } ?: currencies.firstOrNull()

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newName,
                            onValueChange = { newName = it.uppercase().take(8) },
                            label = { Text("Moneda (ej: EUR)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = newRate,
                            onValueChange = { newRate = it },
                            label = { Text("Valor CUP") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(0.9f)
                        )
                        Button(
                            onClick = {
                                val cleanName = newName.trim()
                                val parsedRate = MoneyHelper.parse(newRate)
                                if (cleanName.isNotEmpty() && parsedRate != null && parsedRate > BigDecimal.ZERO) {
                                    val existing = currencies.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
                                    val updated = if (existing != null) {
                                        currencies.map {
                                            if (it.id == existing.id) it.copy(rateCup = newRate.trim().replace(",", ".")) else it
                                        }
                                    } else {
                                        listOf(CustomCurrency(System.currentTimeMillis(), cleanName, newRate.trim().replace(",", "."))) + currencies
                                    }
                                    saveCurrencies(updated)
                                    selectedId = updated.first().id
                                    newName = ""
                                    newRate = ""
                                    Toast.makeText(context, "Moneda guardada ✓", Toast.LENGTH_SHORT).show()
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp)
                        ) { Text("+") }
                    }

                    if (currencies.isEmpty()) {
                        Text(
                            "Aún no has creado monedas extra. Agrega una arriba (ej: EUR, MLC, MXN) con su valor en CUP.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            currencies.forEach { c ->
                                FilterChip(
                                    selected = selectedCurrency?.id == c.id,
                                    onClick = { selectedId = c.id },
                                    label = { Text("${c.name} (${c.rateCup})", fontSize = 12.sp) }
                                )
                            }
                        }

                        if (selectedCurrency != null) {
                            val cRate = MoneyHelper.parse(selectedCurrency.rateCup) ?: BigDecimal.ONE
                            val amt = MoneyHelper.parse(amountInput) ?: BigDecimal.ZERO
                            val res = if (toCup) {
                                "${MoneyHelper.usdToCup(amt, cRate, roundingStep)} CUP"
                            } else {
                                "${MoneyHelper.cupToUsd(amt, cRate)} ${selectedCurrency.name}"
                            }

                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "1 ${selectedCurrency.name} = ${selectedCurrency.rateCup} CUP",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                        TextButton(
                                            onClick = {
                                                val updated = currencies.filterNot { it.id == selectedCurrency.id }
                                                saveCurrencies(updated)
                                                selectedId = updated.firstOrNull()?.id
                                            }
                                        ) { Text("Borrar", fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
                                    }
                                    OutlinedTextField(
                                        value = amountInput,
                                        onValueChange = { amountInput = it },
                                        label = { Text(if (toCup) "Monto en ${selectedCurrency.name}" else "Monto en CUP") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(res, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        FilledTonalButton(onClick = { toCup = !toCup }) { Text("⇄ Invertir") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsTab(
    rate: BigDecimal,
    roundingStep: Int,
    onUpdateRounding: (Int) -> Unit
) {
    var mode by remember { mutableIntStateOf(0) } // 0 = Conversor, 1 = Cobro mixto, 2 = Precio

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            listOf("Conversor", "Cobro mixto", "Precio").forEachIndexed { i, label ->
                SegmentedButton(
                    selected = mode == i,
                    onClick = { mode = i },
                    shape = SegmentedButtonDefaults.itemShape(i, 3)
                ) { Text(label, fontSize = 12.sp) }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (mode) {
                    0 -> {
                        var input by remember { mutableStateOf("") }
                        var usdToCup by remember { mutableStateOf(true) }
                        val valIn = MoneyHelper.parse(input) ?: BigDecimal.ZERO
                        val result = if (usdToCup) {
                            "${MoneyHelper.usdToCup(valIn, rate, roundingStep)} CUP"
                        } else {
                            "${MoneyHelper.cupToUsd(valIn, rate)} USD"
                        }

                        Text(if (usdToCup) "De USD a CUP" else "De CUP a USD", fontSize = 13.sp, color = MaterialTheme.colorScheme.secondary)
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            label = { Text(if (usdToCup) "Cantidad en USD" else "Cantidad en CUP") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(result, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            FilledTonalButton(onClick = { usdToCup = !usdToCup }) { Text("⇄ Invertir") }
                        }
                        Text("Redondeo CUP:", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(1 to "Exacto", 5 to "5", 10 to "10", 50 to "50").forEach { (step, label) ->
                                FilterChip(
                                    selected = roundingStep == step,
                                    onClick = { onUpdateRounding(step) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                    1 -> {
                        var totalUsd by remember { mutableStateOf("") }
                        var paidUsd by remember { mutableStateOf("") }
                        var paidCup by remember { mutableStateOf("") }
                        val total = MoneyHelper.parse(totalUsd) ?: BigDecimal.ZERO
                        val pUsd = MoneyHelper.parse(paidUsd) ?: BigDecimal.ZERO
                        val pCup = MoneyHelper.parse(paidCup) ?: BigDecimal.ZERO
                        val paidCupInUsd = if (rate > BigDecimal.ZERO) pCup.divide(rate, 4, RoundingMode.HALF_UP) else BigDecimal.ZERO
                        val diffUsd = pUsd.add(paidCupInUsd).subtract(total).setScale(2, RoundingMode.HALF_UP)
                        val diffCup = MoneyHelper.usdToCup(diffUsd.abs(), rate, roundingStep)

                        OutlinedTextField(
                            value = totalUsd,
                            onValueChange = { totalUsd = it },
                            label = { Text("Total a cobrar (USD)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = paidUsd,
                                onValueChange = { paidUsd = it },
                                label = { Text("Paga USD") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = paidCup,
                                onValueChange = { paidCup = it },
                                label = { Text("Paga CUP") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (total > BigDecimal.ZERO) {
                            val msg = if (diffUsd >= BigDecimal.ZERO) {
                                "Vuelto: $diffUsd USD ($diffCup CUP)"
                            } else {
                                "Falta: ${diffUsd.abs()} USD ($diffCup CUP)"
                            }
                            Text(
                                msg,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (diffUsd >= BigDecimal.ZERO) MaterialTheme.colorScheme.primary else Color(0xFFB3261E)
                            )
                        }
                    }
                    2 -> {
                        var costUsd by remember { mutableStateOf("") }
                        var extraUsd by remember { mutableStateOf("") }
                        var marginPct by remember { mutableStateOf("30") }
                        val cost = MoneyHelper.parse(costUsd) ?: BigDecimal.ZERO
                        val extra = MoneyHelper.parse(extraUsd) ?: BigDecimal.ZERO
                        val margin = MoneyHelper.parse(marginPct) ?: BigDecimal.ZERO
                        val totalCost = cost.add(extra)
                        val factor = BigDecimal.ONE.subtract(margin.divide(BigDecimal(100), 6, RoundingMode.HALF_UP))
                        val suggestedUsd = if (factor > BigDecimal.ZERO) totalCost.divide(factor, 2, RoundingMode.HALF_UP) else totalCost
                        val suggestedCup = MoneyHelper.usdToCup(suggestedUsd, rate, roundingStep)
                        val profit = suggestedUsd.subtract(totalCost).setScale(2, RoundingMode.HALF_UP)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = costUsd,
                                onValueChange = { costUsd = it },
                                label = { Text("Costo USD") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = extraUsd,
                                onValueChange = { extraUsd = it },
                                label = { Text("Gastos USD") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = marginPct,
                            onValueChange = { marginPct = it },
                            label = { Text("Ganancia deseada (%)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (totalCost > BigDecimal.ZERO) {
                            Text("Precio sugerido: $suggestedUsd USD ($suggestedCup CUP)", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text("Ganancia neta: $profit USD", fontSize = 13.sp, color = MaterialTheme.colorScheme.secondary)
                        }

                        HorizontalDivider()
                        Text("En CUP", fontWeight = FontWeight.Bold)
                        var costCup by remember { mutableStateOf("") }
                        var extraCup by remember { mutableStateOf("") }
                        val totalCup = (MoneyHelper.parse(costCup) ?: BigDecimal.ZERO)
                            .add(MoneyHelper.parse(extraCup) ?: BigDecimal.ZERO)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = costCup,
                                onValueChange = { costCup = it },
                                label = { Text("Costo CUP") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = extraCup,
                                onValueChange = { extraCup = it },
                                label = { Text("Gastos CUP") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (totalCup > BigDecimal.ZERO) {
                            val suggested = if (factor > BigDecimal.ZERO) totalCup.divide(factor, 0, RoundingMode.HALF_UP) else totalCup
                            val inUsd = if (rate > BigDecimal.ZERO) suggested.divide(rate, 2, RoundingMode.HALF_UP) else BigDecimal.ZERO
                            Text("Precio sugerido: ${suggested.toPlainString()} CUP (${inUsd.toPlainString()} USD)", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text("Ganancia neta: ${suggested.subtract(totalCup).toPlainString()} CUP", fontSize = 13.sp, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
            }
        }
    }
}
