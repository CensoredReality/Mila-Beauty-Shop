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
fun HomeTab(
    rate: BigDecimal,
    rateText: String,
    roundingStep: Int,
    pendingCount: Int,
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
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                onClick = { showRateDialog = true }
            ) {
                Row(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Tasa actual (toca para editar)", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
                        Text("1 USD = ${rate.stripTrailingZeros().toPlainString()} CUP", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                    Icon(Icons.Default.Edit, "Editar", tint = MaterialTheme.colorScheme.primary)
                }
            }
            if (tempCurrencyName == null || tempCurrencyRate == null) {
                TextButton(
                    onClick = { showTempCurrencyDialog = true },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Text("+ Otra moneda", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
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
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Temporal: 1 $cName = ${cRate.stripTrailingZeros().toPlainString()} CUP",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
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
                            OutlinedTextField(
                                value = tempCurrencyAmount,
                                onValueChange = { tempCurrencyAmount = it },
                                label = { Text(if (tempToCup) cName else "CUP") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Column(horizontalAlignment = Alignment.End) {
                                Text(res, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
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
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Conversión rápida", fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(value = quickUsd, onValueChange = { quickUsd = it }, label = { Text("Monto en USD") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    val usdVal = MoneyHelper.parse(quickUsd) ?: BigDecimal.ZERO
                    Text("${usdVal.setScale(2, RoundingMode.HALF_UP)} USD = ${MoneyHelper.usdToCup(usdVal, rate, roundingStep)} CUP", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Card(onClick = { showWeeklyDialog = true }, modifier = Modifier.weight(1f)) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Semana (7 días)", fontSize = 12.sp)
                        Text(cobrado(weekSales), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(equivalente(weekSales), fontSize = 12.sp)
                        Text("$weekCount ${if (weekCount == 1) "venta" else "ventas"}", fontSize = 12.sp)
                    }
                }
                MonthlyCard(sales, rate, roundingStep, Modifier.weight(1f))
            }
        }
        item { Accesos(pendingCount, onNavigate) }
        item {
            Spacer(Modifier.height(8.dp))
            Text(
                "Creado por J.A.P.M",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.secondary,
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
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("1 USD en CUP") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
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
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it.uppercase().take(8) },
                        label = { Text("Nombre (ej: EUR, MLC)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = rateInput,
                        onValueChange = { rateInput = it },
                        label = { Text("Valor en CUP") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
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
                                Text("${dayList.size} ${if (dayList.size == 1) "venta" else "ventas"}", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
                                if (dayList.isNotEmpty()) TextButton({ detailDay = key to label }) { Text("Detalles", fontSize = 12.sp) }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(cobrado(dayList), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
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
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showWeeklyDialog = false }) { Text("Cerrar") }
            }
        )
    }
}
