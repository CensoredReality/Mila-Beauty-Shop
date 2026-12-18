package com.minegociobelleza

import android.content.Context
import android.os.Bundle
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

object MoneyHelper {
    fun parse(raw: String): BigDecimal? =
        runCatching { BigDecimal(raw.trim().replace(",", ".")) }.getOrNull()

    fun roundCup(value: BigDecimal, step: Int): BigDecimal {
        if (step <= 1) return value.setScale(0, RoundingMode.HALF_UP)
        val s = BigDecimal(step)
        return value.divide(s, 0, RoundingMode.HALF_UP).multiply(s)
    }

    fun usdToCup(usd: BigDecimal, rate: BigDecimal, step: Int): BigDecimal =
        if (rate <= BigDecimal.ZERO) BigDecimal.ZERO else roundCup(usd.multiply(rate), step)

    fun cupToUsd(cup: BigDecimal, rate: BigDecimal): BigDecimal =
        if (rate <= BigDecimal.ZERO) BigDecimal.ZERO else cup.divide(rate, 2, RoundingMode.HALF_UP)
}

data class LocalReminder(
    val id: Long,
    val title: String,
    val category: String,
    val whenText: String,
    val isDone: Boolean = false
)

data class QuickTemplate(val category: String, val title: String, val body: String)

val defaultTemplates = listOf(
    QuickTemplate("Saludo", "Bienvenida cálida", "¡Hola {nombre}! 😊 Gracias por escribirme. ¿En qué producto de belleza estás interesada hoy?"),
    QuickTemplate("Precios y tasa", "Precio disponible", "¡Hola {nombre}! 😊 El {producto} está disponible: {precio_usd} USD ({precio_cup} CUP a tasa {tasa}). ¿Te lo reservo?"),
    QuickTemplate("Confirmar pedido", "Reserva lista", "¡Listo {nombre}! 💖 Ya te aparté: {producto}. Total: {precio_usd} USD ({precio_cup} CUP). ¿Cómo prefieres pagarlo?"),
    QuickTemplate("Formas de pago", "Opciones de pago", "Aceptamos efectivo en USD, efectivo en CUP y transferencia en CUP (a tasa {tasa}). ¡Tú me dices qué te queda más cómodo!"),
    QuickTemplate("Entrega", "Coordinar entrega", "¡Hola {nombre}! Ya tengo tu pedido listo para entrega. ¿A qué hora y por qué zona nos queda mejor vernos?"),
    QuickTemplate("Cobro amable", "Recordatorio de pago", "¡Hola {nombre}! Espero que estés súper bien 🌸. Solo te escribo para recordarte el saldo pendiente de {precio_usd} USD ({precio_cup} CUP). ¡Gracias!"),
    QuickTemplate("Agradecimiento", "Post-venta", "¡Muchísimas gracias por tu compra, {nombre}! 💕 Cualquier duda con el {producto} me escribes sin pena.")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val prefs = remember { getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE) }
            var darkMode by remember { mutableStateOf(prefs.getBoolean("dark_mode", false)) }

            val lightColors = lightColorScheme(
                primary = Color(0xFFB35A7E),
                onPrimary = Color.White,
                secondary = Color(0xFF8C6274),
                background = Color(0xFFFFF8FA),
                surface = Color.White,
                surfaceVariant = Color(0xFFF7EBF0),
                outlineVariant = Color(0xFFECDCE2)
            )
            val darkColors = darkColorScheme(
                primary = Color(0xFFE58FB0),
                onPrimary = Color(0xFF3B0C20),
                secondary = Color(0xFFCBB1BC),
                background = Color(0xFF141113),
                surface = Color(0xFF1F1A1D),
                surfaceVariant = Color(0xFF2E252A),
                outlineVariant = Color(0xFF3D3238)
            )

            MaterialTheme(colorScheme = if (darkMode) darkColors else lightColors) {
                BellezaMainApp(
                    darkMode = darkMode,
                    onToggleDarkMode = {
                        darkMode = !darkMode
                        prefs.edit().putBoolean("dark_mode", darkMode).apply()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BellezaMainApp(darkMode: Boolean = false, onToggleDarkMode: () -> Unit = {}) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var rateText by remember { mutableStateOf(prefs.getString("rate", "400") ?: "400") }
    var roundingStep by remember { mutableIntStateOf(prefs.getInt("rounding", 10)) }
    val rate = MoneyHelper.parse(rateText) ?: BigDecimal("400")

    var reminders by remember {
        val raw = prefs.getString("reminders_json", "[]") ?: "[]"
        val list = mutableListOf<LocalReminder>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(LocalReminder(o.getLong("id"), o.getString("title"), o.getString("category"), o.getString("whenText"), o.optBoolean("isDone", false)))
            }
        }
        mutableStateOf(list.toList())
    }

    var sales by remember {
        val raw = prefs.getString("sales_json", "[]") ?: "[]"
        val list = mutableListOf<LocalSale>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(LocalSale(o.getLong("id"), o.getString("client"), o.getString("product"), o.getString("amountUsd"), o.getString("dateKey"), o.optBoolean("isPaid", true)))
            }
        }
        mutableStateOf(list.toList())
    }

    fun saveReminders(newList: List<LocalReminder>) {
        reminders = newList
        val arr = JSONArray()
        newList.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id); put("title", r.title); put("category", r.category); put("whenText", r.whenText); put("isDone", r.isDone)
            })
        }
        prefs.edit().putString("reminders_json", arr.toString()).apply()
    }

    fun saveSales(newList: List<LocalSale>) {
        sales = newList
        val arr = JSONArray()
        newList.forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id); put("client", s.client); put("product", s.product); put("amountUsd", s.amountUsd); put("dateKey", s.dateKey); put("isPaid", s.isPaid)
            })
        }
        prefs.edit().putString("sales_json", arr.toString()).apply()
    }

    fun updateRate(newRate: String) { rateText = newRate; prefs.edit().putString("rate", newRate).apply() }
    fun updateRounding(step: Int) { roundingStep = step; prefs.edit().putInt("rounding", step).apply() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_logo),
                            contentDescription = "Logo",
                            modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))
                        )
                        Text("Mi Negocio", fontWeight = FontWeight.Bold)
                    }
                },
                actions = {
                    IconButton(onClick = onToggleDarkMode) {
                        Icon(
                            imageVector = if (darkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "Cambiar tema",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.primary
                )
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavigationBarItem(selected = selectedTab == 0, onClick = { selectedTab = 0 }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("Inicio", fontSize = 10.sp) })
                NavigationBarItem(selected = selectedTab == 1, onClick = { selectedTab = 1 }, icon = { Icon(Icons.Default.Calculate, null) }, label = { Text("Cálculo", fontSize = 10.sp) })
                NavigationBarItem(selected = selectedTab == 2, onClick = { selectedTab = 2 }, icon = { Icon(Icons.Default.ReceiptLong, null) }, label = { Text("Ventas", fontSize = 10.sp) })
                NavigationBarItem(selected = selectedTab == 3, onClick = { selectedTab = 3 }, icon = { Icon(Icons.Default.Notifications, null) }, label = { Text("Alarmas", fontSize = 10.sp) })
                NavigationBarItem(selected = selectedTab == 4, onClick = { selectedTab = 4 }, icon = { Icon(Icons.Default.Chat, null) }, label = { Text("Mensajes", fontSize = 10.sp) })
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (selectedTab) {
                0 -> HomeTab(rate, rateText, roundingStep, reminders.count { !it.isDone }, sales, ::updateRate) { selectedTab = it }
                1 -> ToolsTab(rate, roundingStep, ::updateRounding)
                2 -> VentasTab(sales, rate, roundingStep, ::saveSales)
                3 -> RemindersTab(reminders, ::saveReminders)
                4 -> MessagesTab(rate, roundingStep)
            }
        }
    }
}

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
    var quickUsd by remember { mutableStateOf("10") }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(10_000) } }
    val timeFormat = remember { SimpleDateFormat("hh:mm a", Locale("es", "CU")) }
    val dateFormat = remember { SimpleDateFormat("EEEE, d 'de' MMMM", Locale("es", "CU")) }
    val todayKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val soldToday = sales.filter { it.dateKey == todayKey }.fold(BigDecimal.ZERO) { acc, s -> acc.add(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO) }
    val totalPending = sales.filter { !it.isPaid }.fold(BigDecimal.ZERO) { acc, s -> acc.add(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO) }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                onClick = { onNavigate(2) }
            ) {
                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Vendido hoy", fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary)
                        Text("${soldToday.setScale(2, RoundingMode.HALF_UP)} USD", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Total por cobrar", fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary)
                        Text("${totalPending.setScale(2, RoundingMode.HALF_UP)} USD", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = if (totalPending > BigDecimal.ZERO) Color(0xFFB3261E) else MaterialTheme.colorScheme.primary)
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
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { onNavigate(3) }, modifier = Modifier.weight(1f)) { Text("Alarmas ($pendingCount)") }
                OutlinedButton(onClick = { onNavigate(4) }, modifier = Modifier.weight(1f)) { Text("Mensajes") }
            }
        }
        item {
            Text(
                "Pensado y creado para Mila · por J.A.P.M",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            )
        }
    }
    if (showRateDialog) {
        var temp by remember { mutableStateOf(rateText) }
        AlertDialog(
            onDismissRequest = { showRateDialog = false },
            title = { Text("Actualizar tasa USD → CUP") },
            text = { OutlinedTextField(value = temp, onValueChange = { temp = it }, label = { Text("1 USD equivale a (CUP)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true) },
            confirmButton = { Button(onClick = { if ((MoneyHelper.parse(temp) ?: BigDecimal.ZERO) > BigDecimal.ZERO) onUpdateRate(temp.replace(",", ".")); showRateDialog = false }) { Text("Guardar") } },
            dismissButton = { TextButton(onClick = { showRateDialog = false }) { Text("Cancelar") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsTab(rate: BigDecimal, roundingStep: Int, onChangeRounding: (Int) -> Unit) {
    var mode by remember { mutableIntStateOf(0) }
    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            listOf("Conversor", "Cobro mixto", "Precio").forEachIndexed { i, label ->
                SegmentedButton(selected = mode == i, onClick = { mode = i }, shape = SegmentedButtonDefaults.itemShape(i, 3)) { Text(label, fontSize = 12.sp) }
            }
        }
        when (mode) {
            0 -> {
                var usdToCupMode by remember { mutableStateOf(true) }
                var input by remember { mutableStateOf("") }
                val num = MoneyHelper.parse(input) ?: BigDecimal.ZERO
                val result = if (usdToCupMode) "${MoneyHelper.usdToCup(num, rate, roundingStep)} CUP" else "${MoneyHelper.cupToUsd(num, rate)} USD"
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(if (usdToCupMode) "De USD a CUP" else "De CUP a USD", fontWeight = FontWeight.Bold)
                        OutlinedTextField(value = input, onValueChange = { input = it }, label = { Text(if (usdToCupMode) "Cantidad en USD" else "Cantidad en CUP") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(result, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            FilledTonalButton(onClick = { usdToCupMode = !usdToCupMode }) { Text("⇄ Invertir") }
                        }
                        Text("Redondeo CUP:", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(1 to "Exacto", 5 to "5", 10 to "10", 50 to "50").forEach { (step, label) ->
                                FilterChip(selected = roundingStep == step, onClick = { onChangeRounding(step) }, label = { Text(label) })
                            }
                        }
                    }
                }
            }
            1 -> {
                var totalUsd by remember { mutableStateOf("10") }
                var paidUsd by remember { mutableStateOf("5") }
                var paidCup by remember { mutableStateOf("2000") }
                val diffUsd = (MoneyHelper.parse(paidUsd) ?: BigDecimal.ZERO).add(MoneyHelper.cupToUsd(MoneyHelper.parse(paidCup) ?: BigDecimal.ZERO, rate)).subtract(MoneyHelper.parse(totalUsd) ?: BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP)
                val diffCup = MoneyHelper.usdToCup(diffUsd.abs(), rate, roundingStep)
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Calculadora de cobro mixto", fontWeight = FontWeight.Bold)
                        OutlinedTextField(value = totalUsd, onValueChange = { totalUsd = it }, label = { Text("Total a cobrar (USD)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = paidUsd, onValueChange = { paidUsd = it }, label = { Text("Paga en USD") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = paidCup, onValueChange = { paidCup = it }, label = { Text("Paga en CUP") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                        HorizontalDivider()
                        val msg = when { diffUsd > BigDecimal.ZERO -> "Vuelto: $diffUsd USD ($diffCup CUP)"; diffUsd < BigDecimal.ZERO -> "Falta: ${diffUsd.abs()} USD ($diffCup CUP)"; else -> "¡Pago exacto! ✓" }
                        Text(msg, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = if (diffUsd < BigDecimal.ZERO) Color(0xFFB3261E) else MaterialTheme.colorScheme.primary)
                    }
                }
            }
            2 -> {
                var cost by remember { mutableStateOf("5") }
                var extra by remember { mutableStateOf("1") }
                var margin by remember { mutableStateOf("30") }
                val totalCost = (MoneyHelper.parse(cost) ?: BigDecimal.ZERO).add(MoneyHelper.parse(extra) ?: BigDecimal.ZERO)
                val factor = BigDecimal.ONE.subtract((MoneyHelper.parse(margin) ?: BigDecimal.ZERO).divide(BigDecimal(100), 4, RoundingMode.HALF_UP))
                val suggestedUsd = if (factor > BigDecimal.ZERO) totalCost.divide(factor, 2, RoundingMode.HALF_UP) else totalCost
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Precio de venta sugerido", fontWeight = FontWeight.Bold)
                        OutlinedTextField(value = cost, onValueChange = { cost = it }, label = { Text("Costo producto (USD)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = extra, onValueChange = { extra = it }, label = { Text("Gastos extra") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = margin, onValueChange = { margin = it }, label = { Text("Margen deseado (%)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                        HorizontalDivider()
                        Text("Sugerido: $suggestedUsd USD", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text("En CUP: ${MoneyHelper.usdToCup(suggestedUsd, rate, roundingStep)} CUP", fontSize = 16.sp, color = MaterialTheme.colorScheme.secondary)
                        Text("Ganancia: ${suggestedUsd.subtract(totalCost)} USD", fontSize = 14.sp)
                    }
                }
            }
        }
    }
}
