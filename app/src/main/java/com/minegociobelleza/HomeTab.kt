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
import androidx.compose.ui.platform.LocalContext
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
    val bottomSpace = vendiBottomSpace()
    val topSpace = vendiTopSpace()
    var now by remember { mutableStateOf(Date()) }
    var showRateDialog by remember { mutableStateOf(false) }
    var showRateAnomaly by remember { mutableStateOf(false) }
    var rateAnomalyMsg by remember { mutableStateOf("") }
    var pendingRate by remember { mutableStateOf("") }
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

    LazyColumn(
        modifier = Modifier.fillMaxSize().vendiEdgeFade(
            topFadeHeight = topSpace + VendiScroll.TopFadeExtra,
            bottomFadeHeight = bottomSpace + VendiScroll.BottomFadeExtra
        ),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topSpace, bottom = bottomSpace),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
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
                        fontSize = 19,
                        maxLines = 1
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
        val ctx = LocalContext.current
        var input by remember { mutableStateOf(rateText) }
        val parsed = MoneyHelper.parse(input)
        val valida = parsed != null && parsed > BigDecimal.ZERO
        VendiSheet(
            title = "Editar tasa USD → CUP",
            onDismiss = { showRateDialog = false },
            primaryAction = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { showRateDialog = false }, modifier = Modifier.weight(1f)) { Text("Cancelar") }
                    PrimaryActionButton(
                        text = "Guardar",
                        enabled = valida,
                        modifier = Modifier.weight(1.5f),
                        onClick = {
                            val parsedRate = MoneyHelper.parse(input)
                            val prefs = ctx.getSharedPreferences("belleza_prefs", android.content.Context.MODE_PRIVATE)
                            if (parsedRate != null && esAnomaloTasa(parsedRate, tasasRecientes(prefs, 30), MoneyHelper.parse(rateText))) {
                                pendingRate = input.trim().replace(",", ".")
                                rateAnomalyMsg = "¿Seguro que son ${catalogMoney(parsedRate)} CUP por 1 USD?"
                                showRateDialog = false
                                showRateAnomaly = true
                            } else {
                                onUpdateRate(input.trim().replace(",", "."))
                                showRateDialog = false
                            }
                        }
                    )
                }
            }
        ) {
            AmountField(
                value = input,
                onValueChange = { input = it },
                label = "1 USD en CUP",
                error = if (input.isNotBlank() && !valida) "Escribe una tasa mayor que cero" else null
            )
        }
    }

    if (showTempCurrencyDialog) {
        var nameInput by remember { mutableStateOf(tempCurrencyName ?: "") }
        var rateInput by remember { mutableStateOf(tempCurrencyRate?.stripTrailingZeros()?.toPlainString() ?: "") }
        val parsedRate = MoneyHelper.parse(rateInput)
        val valida = nameInput.trim().isNotEmpty() && parsedRate != null && parsedRate > BigDecimal.ZERO
        VendiSheet(
            title = "Otra moneda (temporal)",
            onDismiss = { showTempCurrencyDialog = false },
            primaryAction = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { showTempCurrencyDialog = false }, modifier = Modifier.weight(1f)) { Text("Cancelar") }
                    PrimaryActionButton(
                        text = "Usar",
                        enabled = valida,
                        modifier = Modifier.weight(1.5f),
                        onClick = {
                            tempCurrencyName = nameInput.trim()
                            tempCurrencyRate = parsedRate
                            tempCurrencyAmount = "10"
                            tempToCup = true
                            showTempCurrencyDialog = false
                        }
                    )
                }
            }
        ) {
            AmountField(
                value = nameInput,
                onValueChange = { nameInput = it.uppercase().take(8) },
                label = "Nombre (ej: EUR, MLC)",
                keyboardType = KeyboardType.Text,
                error = if (nameInput.isNotBlank() && nameInput.trim().isEmpty()) "Escribe un nombre" else null
            )
            AmountField(
                value = rateInput,
                onValueChange = { rateInput = it },
                label = "Valor en CUP",
                error = if (rateInput.isNotBlank() && !(parsedRate != null && parsedRate > BigDecimal.ZERO)) "Escribe un valor mayor que cero" else null
            )
        }
    }

    if (showRateAnomaly) {
        AlertDialog(
            onDismissRequest = { showRateAnomaly = false },
            title = { Text("Posible error") },
            text = { Text(rateAnomalyMsg) },
            confirmButton = { TextButton(onClick = { onUpdateRate(pendingRate); showRateAnomaly = false }) { Text("Sí, guardar") } },
            dismissButton = { TextButton(onClick = { showRateAnomaly = false }) { Text("No") } }
        )
    }

    detailDay?.let { (key, label) ->
        DetalleDia(label, sales.filter { it.dateKey == key }) { detailDay = null }
    }

    if (showWeeklyDialog && detailDay == null) {
        VendiFullScreen(title = "Registro semanal", onClose = { showWeeklyDialog = false }) {
            weekDays.forEach { (key, label) ->
                val dayList = sales.filter { it.dateKey == key }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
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
    }
}
