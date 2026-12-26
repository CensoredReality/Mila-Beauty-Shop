package com.minegociobelleza

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun HomeTab(
    rate: BigDecimal,
    rateText: String,
    roundingStep: Int,
    sales: List<LocalSale>,
    onUpdateRate: (String) -> Unit,
    onNavigate: (Int) -> Unit
) {
    var now by remember { mutableStateOf(Date()) }
    var showRateDialog by remember { mutableStateOf(false) }
    var showTempCurrencyDialog by remember { mutableStateOf(false) }
    var showWeeklyDialog by remember { mutableStateOf(false) }
    var detailDay by remember { mutableStateOf<Pair<String, String>?>(null) }
    var tempCurrencyName by remember { mutableStateOf<String?>(null) }
    var tempCurrencyRate by remember { mutableStateOf<BigDecimal?>(null) }
    var tempCurrencyAmount by remember { mutableStateOf("10") }
    var tempToCup by remember { mutableStateOf(true) }
    var quickUsd by remember { mutableStateOf("10") }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(10_000) } }
    val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    val weekDays = remember {
        val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val labelFmt = SimpleDateFormat("EEE d/MM", Locale("es", "CU"))
        val cal = Calendar.getInstance()
        (0..6).map { offset ->
            val c = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -offset) }
            val key = keyFmt.format(c.time)
            val label = if (offset == 0) "Hoy" else labelFmt.format(c.time).replaceFirstChar { it.uppercase() }
            key to label
        }
    }
    val weekKeys = remember(weekDays) { weekDays.map { it.first }.toSet() }
    val weekSales = sales.filter { it.dateKey in weekKeys }
    val weekTotalUsd = weekSales.fold(BigDecimal.ZERO) { acc, s -> acc.add(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO) }
    val weekCount = weekSales.size

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Cabecera(now, sales.filter { it.dateKey == todayKey }) }
        item {
            VendiCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { showRateDialog = true }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Tasa actual (toca para editar)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        AmountText(
                            "1 USD = ${rate.stripTrailingZeros().toPlainString()} CUP",
                            fontSize = 22,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    Icon(Icons.Default.Edit, "Editar", tint = MaterialTheme.colorScheme.tertiary)
                }
                if (tempCurrencyName == null || tempCurrencyRate == null) {
                    HorizontalDivider(
                        Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    TextButton(
                        onClick = { showTempCurrencyDialog = true },
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        modifier = Modifier.align(Alignment.Start)
                    ) {
                        Text("+ Otra moneda", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (tempCurrencyName != null && tempCurrencyRate != null) {
            item {
                val cName = tempCurrencyName!!
                val cRate = tempCurrencyRate!!
                val amt = MoneyHelper.parse(tempCurrencyAmount) ?: BigDecimal.ZERO
                val res = if (tempToCup) {
                    "${MoneyHelper.usdToCup(amt, cRate, roundingStep)} CUP"
                } else {
                    "${MoneyHelper.cupToUsd(amt, cRate)} $cName"
                }
                VendiCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Temporal: 1 $cName = ${cRate.stripTrailingZeros().toPlainString()} CUP",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            IconButton(
                                onClick = {
                                    tempCurrencyName = null
                                    tempCurrencyRate = null
                                    tempCurrencyAmount = "10"
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Quitar moneda temporal", modifier = Modifier.size(18.dp))
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AmountInput(
                                value = tempCurrencyAmount,
                                onValueChange = { tempCurrencyAmount = it },
                                label = if (tempToCup) cName else "CUP",
                                modifier = Modifier.weight(1f)
                            )
                            Column(horizontalAlignment = Alignment.End) {
                                AmountText(res, fontSize = 17, maxLines = 1)
                                TextButton(
                                    onClick = { tempToCup = !tempToCup },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                ) {
                                    Text("⇄ Invertir", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            VendiCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Conversión rápida", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    AmountInput(value = quickUsd, onValueChange = { quickUsd = it }, label = "Monto en USD", modifier = Modifier.fillMaxWidth())
                    val usdVal = MoneyHelper.parse(quickUsd) ?: BigDecimal.ZERO
                    AmountText(
                        "${usdVal.setScale(2, RoundingMode.HALF_UP)} USD = ${MoneyHelper.usdToCup(usdVal, rate, roundingStep)} CUP",
                        fontSize = 19
                    )
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                VendiCard(modifier = Modifier.fillMaxWidth(), onClick = { showWeeklyDialog = true }, shape = RoundedCornerShape(16.dp)) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Semana (7 días)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("$weekCount ${if (weekCount == 1) "venta" else "ventas"}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            AmountText(cobrado(weekSales), fontSize = 15, maxLines = 1, textAlign = TextAlign.End)
                            Text(equivalente(weekSales), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
                MonthlyCard(sales, rate, roundingStep, Modifier.fillMaxWidth())
            }
        }
        item { Accesos(onNavigate) }
        item {
            Spacer(Modifier.height(8.dp))
            Text(
                "Creado por J.A.P.M",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showRateDialog) {
        var input by remember { mutableStateOf(rateText) }
        AlertDialog(
            onDismissRequest = { showRateDialog = false },
            title = { Text("Editar tasa USD → CUP") },
            text = {
                AmountInput(
                    value = input,
                    onValueChange = { input = it },
                    label = "1 USD en CUP",
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val parsed = MoneyHelper.parse(input)
                    if (parsed != null && parsed > BigDecimal.ZERO) {
                        onUpdateRate(input.trim().replace(",", "."))
                        showRateDialog = false
                    }
                }) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { showRateDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (showTempCurrencyDialog) {
        var nameInput by remember { mutableStateOf(tempCurrencyName ?: "") }
        var rateInput by remember { mutableStateOf(tempCurrencyRate?.stripTrailingZeros()?.toPlainString() ?: "") }
        AlertDialog(
            onDismissRequest = { showTempCurrencyDialog = false },
            title = { Text("Otra moneda (temporal)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AmountInput(
                        value = nameInput,
                        onValueChange = { nameInput = it.uppercase().take(8) },
                        label = "Nombre (ej: EUR, MLC)",
                        keyboardType = KeyboardType.Text,
                        modifier = Modifier.fillMaxWidth()
                    )
                    AmountInput(
                        value = rateInput,
                        onValueChange = { rateInput = it },
                        label = "Valor en CUP",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val clean = nameInput.trim()
                    val parsed = MoneyHelper.parse(rateInput)
                    if (clean.isNotEmpty() && parsed != null && parsed > BigDecimal.ZERO) {
                        tempCurrencyName = clean
                        tempCurrencyRate = parsed
                        tempCurrencyAmount = "10"
                        tempToCup = true
                        showTempCurrencyDialog = false
                    }
                }) { Text("Usar") }
            },
            dismissButton = { TextButton(onClick = { showTempCurrencyDialog = false }) { Text("Cancelar") } }
        )
    }

    detailDay?.let { (key, label) ->
        DetalleDia(label, sales.filter { it.dateKey == key }) { detailDay = null }
    }

    if (showWeeklyDialog && detailDay == null) {
        AlertDialog(
            onDismissRequest = { showWeeklyDialog = false },
            title = { Text("Registro semanal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    weekDays.forEach { (key, label) ->
                        val dayList = sales.filter { it.dateKey == key }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text("${dayList.size} ${if (dayList.size == 1) "venta" else "ventas"}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (dayList.isNotEmpty()) TextButton({ detailDay = key to label }) { Text("Detalles", fontSize = 12.sp) }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                AmountText(cobrado(dayList), fontSize = 12, maxLines = 1, textAlign = TextAlign.End)
                            }
                        }
                        if (key != weekDays.last().first) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Total 7 días: ${cobrado(weekSales)}\n${equivalente(weekSales)}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showWeeklyDialog = false }) { Text("Cerrar") }
            }
        )
    }
}
