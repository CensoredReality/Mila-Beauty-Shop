package com.minegociobelleza

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.*

data class LocalSale(
    val id: Long,
    val client: String,
    val product: String,
    val amountUsd: String,
    val dateKey: String,
    val isPaid: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VentasTab(
    sales: List<LocalSale>,
    rate: BigDecimal,
    roundingStep: Int,
    onSave: (List<LocalSale>) -> Unit
) {
    val todayKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val todayLabel = remember { SimpleDateFormat("dd/MM/yyyy", Locale("es", "CU")).format(Date()) }
    val parser = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val dayFmt = remember { SimpleDateFormat("EEEE d/MM/yyyy", Locale("es", "CU")) }

    fun formatDayLabel(dateKey: String): String {
        val parsed = runCatching { parser.parse(dateKey) }.getOrNull() ?: return dateKey
        val label = dayFmt.format(parsed).replaceFirstChar { it.uppercase() }
        return if (dateKey == todayKey) "Hoy · $label" else label
    }

    var client by remember { mutableStateOf("") }
    var product by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var isPaid by remember { mutableStateOf(true) }
    var viewMode by remember { mutableIntStateOf(0) }
    var expandedDay by remember { mutableStateOf<String?>(todayKey) }

    val soldToday = sales.filter { it.dateKey == todayKey }
        .fold(BigDecimal.ZERO) { acc, s -> acc.add(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO) }
    val pendingToday = sales.filter { it.dateKey == todayKey && !it.isPaid }
        .fold(BigDecimal.ZERO) { acc, s -> acc.add(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO) }
    val totalPendingAllDays = sales.filter { !it.isPaid }
        .fold(BigDecimal.ZERO) { acc, s -> acc.add(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO) }

    val groupedByDay = remember(sales) {
        sales.groupBy { it.dateKey }.toSortedMap(compareByDescending { it })
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Card(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Vendido hoy", fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary)
                    Text(
                        "${soldToday.setScale(2, RoundingMode.HALF_UP)} USD",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "${MoneyHelper.usdToCup(soldToday, rate, roundingStep)} CUP",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
            Card(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Por cobrar hoy", fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary)
                    Text(
                        "${pendingToday.setScale(2, RoundingMode.HALF_UP)} USD",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (pendingToday > BigDecimal.ZERO) Color(0xFFB3261E) else MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "Acumulado: ${totalPendingAllDays.setScale(2, RoundingMode.HALF_UP)} USD",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (totalPendingAllDays > BigDecimal.ZERO) Color(0xFFB3261E) else MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Anotar venta ($todayLabel)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = client,
                        onValueChange = { client = it },
                        label = { Text("Clienta") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("USD") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(0.55f)
                    )
                }
                OutlinedTextField(
                    value = product,
                    onValueChange = { product = it },
                    label = { Text("Producto (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = isPaid, onClick = { isPaid = true }, label = { Text("Pagado") })
                    FilterChip(selected = !isPaid, onClick = { isPaid = false }, label = { Text("Por cobrar") })
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = {
                            val amt = MoneyHelper.parse(amount)
                            if (amt != null && amt > BigDecimal.ZERO) {
                                val newSale = LocalSale(
                                    id = System.currentTimeMillis(),
                                    client = client.trim().ifBlank { "Clienta" },
                                    product = product.trim().ifBlank { "Venta" },
                                    amountUsd = amt.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                                    dateKey = todayKey,
                                    isPaid = isPaid
                                )
                                onSave(listOf(newSale) + sales)
                                expandedDay = todayKey
                                client = ""
                                product = ""
                                amount = ""
                            }
                        }
                    ) { Text("+ Guardar") }
                }
            }
        }

        if (sales.isNotEmpty()) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf("Día a día", "Todas").forEachIndexed { i, label ->
                    SegmentedButton(
                        selected = viewMode == i,
                        onClick = { viewMode = i },
                        shape = SegmentedButtonDefaults.itemShape(i, 2)
                    ) { Text(label, fontSize = 12.sp) }
                }
            }
        }

        if (sales.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                Text("Aún no hay ventas anotadas.", color = MaterialTheme.colorScheme.secondary)
            }
        } else if (viewMode == 0) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                groupedByDay.forEach { (dateKey, daySales) ->
                    item(key = dateKey) {
                        val dayTotal = daySales.fold(BigDecimal.ZERO) { acc, s ->
                            acc.add(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO)
                        }
                        val dayPending = daySales.filter { !it.isPaid }.fold(BigDecimal.ZERO) { acc, s ->
                            acc.add(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO)
                        }
                        val isExpanded = expandedDay == dateKey
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { expandedDay = if (isExpanded) null else dateKey }
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(formatDayLabel(dateKey), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text(
                                            "${daySales.size} ${if (daySales.size == 1) "venta" else "ventas"} · ${dayTotal.setScale(2, RoundingMode.HALF_UP)} USD" +
                                                if (dayPending > BigDecimal.ZERO) " · Por cobrar: ${dayPending.setScale(2, RoundingMode.HALF_UP)}" else "",
                                            fontSize = 12.sp,
                                            color = if (dayPending > BigDecimal.ZERO) Color(0xFFB3261E) else MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    Icon(
                                        if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Ver detalle",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                AnimatedVisibility(visible = isExpanded) {
                                    Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
                                        HorizontalDivider(modifier = Modifier.padding(bottom = 6.dp))
                                        daySales.forEach { sale ->
                                            val usd = MoneyHelper.parse(sale.amountUsd) ?: BigDecimal.ZERO
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("${sale.client} · ${sale.product}", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                                    Text(
                                                        "${sale.amountUsd} USD (${MoneyHelper.usdToCup(usd, rate, roundingStep)} CUP)",
                                                        fontSize = 11.sp,
                                                        color = if (sale.isPaid) MaterialTheme.colorScheme.secondary else Color(0xFFB3261E)
                                                    )
                                                }
                                                if (!sale.isPaid) {
                                                    IconButton(onClick = {
                                                        onSave(sales.map { if (it.id == sale.id) it.copy(isPaid = true) else it })
                                                    }) {
                                                        Icon(Icons.Default.CheckCircle, contentDescription = "Marcar pagado", tint = MaterialTheme.colorScheme.primary)
                                                    }
                                                } else {
                                                    Text("Pagado", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 6.dp))
                                                }
                                                IconButton(onClick = { onSave(sales.filterNot { it.id == sale.id }) }) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Borrar", tint = MaterialTheme.colorScheme.secondary)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(sales, key = { it.id }) { sale ->
                    val usd = MoneyHelper.parse(sale.amountUsd) ?: BigDecimal.ZERO
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${sale.client} · ${sale.product}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(
                                    "${sale.amountUsd} USD (${MoneyHelper.usdToCup(usd, rate, roundingStep)} CUP) · ${sale.dateKey}",
                                    fontSize = 12.sp,
                                    color = if (sale.isPaid) MaterialTheme.colorScheme.secondary else Color(0xFFB3261E)
                                )
                            }
                            if (!sale.isPaid) {
                                IconButton(
                                    onClick = {
                                        onSave(sales.map { if (it.id == sale.id) it.copy(isPaid = true) else it })
                                    }
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = "Marcar pagado", tint = MaterialTheme.colorScheme.primary)
                                }
                            } else {
                                Text("Pagado", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 6.dp))
                            }
                            IconButton(onClick = { onSave(sales.filterNot { it.id == sale.id }) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Borrar", tint = MaterialTheme.colorScheme.secondary)
                            }
                        }
                    }
                }
            }
        }
    }
}
