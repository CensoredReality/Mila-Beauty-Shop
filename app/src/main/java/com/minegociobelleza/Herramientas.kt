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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
fun ExtraToolsSheet(
    prefs: android.content.SharedPreferences,
    roundingStep: Int = 10,
    toolInicial: Int = 0,
    notasQueryInicial: String? = null
) {
    val context = LocalContext.current
    var tool by remember { mutableIntStateOf(toolInicial.coerceIn(0, 3)) } // 0 = Calculadora, 1 = Peso, 2 = Notas, 3 = Contador

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Más herramientas", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
        SegmentedPillBar(
            options = listOf("Calc", "Peso", "Notas", "Cont."),
            selectedIndex = tool,
            modifier = Modifier.fillMaxWidth(),
            onSelect = { tool = it }
        )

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

                VendiCard(
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (operand != null && pendingOp != null) {
                            Text("${operand!!.stripTrailingZeros().toPlainString()} $pendingOp", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cb.setPrimaryClip(ClipData.newPlainText("calc", display))
                                    Toast.makeText(context, "Copiado ✓", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) { Text("Copiar", fontSize = 12.sp) }
                            Text(display, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1f).padding(start = 8.dp))
                        }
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

                AmountInput(
                    value = weightInput,
                    onValueChange = { weightInput = it },
                    label = "Peso en $fromUnit",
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
                    AmountText("${converted.stripTrailingZeros().toPlainString()} $toUnit", fontSize = 22, maxLines = 1)
                    FilledTonalButton(onClick = {
                        val tmp = fromUnit
                        fromUnit = toUnit
                        toUnit = tmp
                    }) { Text("⇄ Invertir") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("A:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    units.forEach { u ->
                        FilterChip(selected = toUnit == u, onClick = { toUnit = u }, label = { Text(u) })
                    }
                }
            }
            2 -> NotasPanel(queryInicial = notasQueryInicial)
            3 -> {
                var count by remember { mutableIntStateOf(prefs.getInt("quick_counter", 0)) }
                fun updateCount(v: Int) {
                    count = v.coerceAtLeast(0)
                    prefs.edit().putInt("quick_counter", count).apply()
                }
                VendiCard(
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Conteo rápido (piezas / cajas)", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        AmountText("$count", fontSize = 42)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(onClick = { updateCount(count - 1) }) { Text("-1", fontSize = 16.sp) }
                            Button(onClick = { updateCount(count + 1) }) { Text("+1", fontSize = 16.sp) }
                            TextButton(onClick = { updateCount(0) }) { Text("Reiniciar") }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ToolsTab(
    rate: BigDecimal,
    roundingStep: Int,
    onUpdateRounding: (Int) -> Unit
) {
    var mode by rememberSaveable { mutableIntStateOf(0) } // 0 = Conversor, 1 = Cobro mixto, 2 = Precio
    val bottomSpace = vendiBottomSpace()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .vendiEdgeFade(bottomFadeHeight = bottomSpace + VendiScroll.BottomFadeExtra)
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = VendiScroll.ContentPadding, bottom = bottomSpace),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SegmentedPillBar(
            options = listOf("Conversor", "Cobro mixto", "Precio"),
            selectedIndex = mode,
            modifier = Modifier.fillMaxWidth(),
            onSelect = { mode = it }
        )

        VendiCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (mode) {
                    0 -> {
                        var input by rememberSaveable { mutableStateOf("") }
                        var usdToCup by rememberSaveable { mutableStateOf(true) }
                        val valIn = MoneyHelper.parse(input) ?: BigDecimal.ZERO
                        val result = if (usdToCup) {
                            "${MoneyHelper.usdToCup(valIn, rate, roundingStep)} CUP"
                        } else {
                            "${MoneyHelper.cupToUsd(valIn, rate)} USD"
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (usdToCup) "De USD a CUP" else "De CUP a USD",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            FilledTonalButton(onClick = { usdToCup = !usdToCup }, shape = RoundedCornerShape(16.dp)) {
                                Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Invertir")
                            }
                        }
                        AmountInput(
                            value = input,
                            onValueChange = { input = it },
                            label = if (usdToCup) "Cantidad en USD" else "Cantidad en CUP",
                            modifier = Modifier.fillMaxWidth()
                        )
                        // El resultado usa todo el ancho: nunca se corta en pantallas estrechas
                        AmountText(result, fontSize = 24, maxLines = 2, modifier = Modifier.fillMaxWidth())
                        Text("Redondeo CUP:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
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
                        var totalUsd by rememberSaveable { mutableStateOf("") }
                        var paidUsd by rememberSaveable { mutableStateOf("") }
                        var paidCup by rememberSaveable { mutableStateOf("") }
                        val total = MoneyHelper.parse(totalUsd) ?: BigDecimal.ZERO
                        val pUsd = MoneyHelper.parse(paidUsd) ?: BigDecimal.ZERO
                        val pCup = MoneyHelper.parse(paidCup) ?: BigDecimal.ZERO
                        val paidCupInUsd = if (rate > BigDecimal.ZERO) pCup.divide(rate, 4, RoundingMode.HALF_UP) else BigDecimal.ZERO
                        val diffUsd = pUsd.add(paidCupInUsd).subtract(total).setScale(2, RoundingMode.HALF_UP)
                        val diffCup = MoneyHelper.usdToCup(diffUsd.abs(), rate, roundingStep)

                        AmountInput(
                            value = totalUsd,
                            onValueChange = { totalUsd = it },
                            label = "Total a cobrar (USD)",
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AmountInput(
                                value = paidUsd,
                                onValueChange = { paidUsd = it },
                                label = "Paga USD",
                                modifier = Modifier.weight(1f)
                            )
                            AmountInput(
                                value = paidCup,
                                onValueChange = { paidCup = it },
                                label = "Paga CUP",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        // El balance queda siempre en el mismo lugar: el contenido de abajo no salta
                        val hayTotal = total > BigDecimal.ZERO
                        val esVuelto = diffUsd >= BigDecimal.ZERO
                        val msg = when {
                            !hayTotal -> "Falta / Vuelto: —"
                            esVuelto -> "Vuelto: $diffUsd USD ($diffCup CUP)"
                            else -> "Falta: ${diffUsd.abs()} USD ($diffCup CUP)"
                        }
                        Text(
                            msg,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                !hayTotal -> MaterialTheme.colorScheme.onSurfaceVariant
                                esVuelto -> MaterialTheme.vendi.success
                                else -> MaterialTheme.colorScheme.error
                            },
                            maxLines = 2,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                    }
                    2 -> {
                        var costUsd by rememberSaveable { mutableStateOf("") }
                        var extraUsd by rememberSaveable { mutableStateOf("") }
                        var marginPct by rememberSaveable { mutableStateOf("30") }
                        val cost = MoneyHelper.parse(costUsd) ?: BigDecimal.ZERO
                        val extra = MoneyHelper.parse(extraUsd) ?: BigDecimal.ZERO
                        val margin = MoneyHelper.parse(marginPct) ?: BigDecimal.ZERO
                        val totalCost = cost.add(extra)
                        val factor = BigDecimal.ONE.subtract(margin.divide(BigDecimal(100), 6, RoundingMode.HALF_UP))
                        val suggestedUsd = if (factor > BigDecimal.ZERO) totalCost.divide(factor, 2, RoundingMode.HALF_UP) else totalCost
                        val suggestedCup = MoneyHelper.usdToCup(suggestedUsd, rate, roundingStep)
                        val profit = suggestedUsd.subtract(totalCost).setScale(2, RoundingMode.HALF_UP)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AmountInput(
                                value = costUsd,
                                onValueChange = { costUsd = it },
                                label = "Costo USD",
                                modifier = Modifier.weight(1f)
                            )
                            AmountInput(
                                value = extraUsd,
                                onValueChange = { extraUsd = it },
                                label = "Gastos USD",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        AmountInput(
                            value = marginPct,
                            onValueChange = { marginPct = it },
                            label = "Ganancia deseada (%)",
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (totalCost > BigDecimal.ZERO) {
                            Text("Precio sugerido: $suggestedUsd USD ($suggestedCup CUP)", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                            Text("Ganancia neta: $profit USD", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                        }

                        HorizontalDivider()
                        Text("En CUP", fontWeight = FontWeight.Bold)
                        var costCup by rememberSaveable { mutableStateOf("") }
                        var extraCup by rememberSaveable { mutableStateOf("") }
                        val totalCup = (MoneyHelper.parse(costCup) ?: BigDecimal.ZERO)
                            .add(MoneyHelper.parse(extraCup) ?: BigDecimal.ZERO)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AmountInput(
                                value = costCup,
                                onValueChange = { costCup = it },
                                label = "Costo CUP",
                                modifier = Modifier.weight(1f)
                            )
                            AmountInput(
                                value = extraCup,
                                onValueChange = { extraCup = it },
                                label = "Gastos CUP",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (totalCup > BigDecimal.ZERO) {
                            val suggested = if (factor > BigDecimal.ZERO) totalCup.divide(factor, 0, RoundingMode.HALF_UP) else totalCup
                            val inUsd = if (rate > BigDecimal.ZERO) suggested.divide(rate, 2, RoundingMode.HALF_UP) else BigDecimal.ZERO
                            Text("Precio sugerido: ${suggested.toPlainString()} CUP (${inUsd.toPlainString()} USD)", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                            Text("Ganancia neta: ${suggested.subtract(totalCup).toPlainString()} CUP", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                        }
                    }
                }
            }
        }
    }
}
