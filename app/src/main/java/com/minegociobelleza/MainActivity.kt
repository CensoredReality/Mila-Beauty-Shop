package com.minegociobelleza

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
    val isDone: Boolean = false,
    val triggerAtMillis: Long = 0L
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
    var showExtrasSheet by remember { mutableStateOf(false) }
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
                list.add(
                    LocalReminder(
                        id = o.getLong("id"),
                        title = o.getString("title"),
                        category = o.getString("category"),
                        whenText = o.getString("whenText"),
                        isDone = o.optBoolean("isDone", false),
                        triggerAtMillis = o.optLong("triggerAtMillis", 0L)
                    )
                )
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
                put("id", r.id)
                put("title", r.title)
                put("category", r.category)
                put("whenText", r.whenText)
                put("isDone", r.isDone)
                put("triggerAtMillis", r.triggerAtMillis)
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
                    IconButton(onClick = { showExtrasSheet = true }) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Más herramientas",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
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

        if (showExtrasSheet) {
            ModalBottomSheet(
                onDismissRequest = { showExtrasSheet = false },
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                ExtraToolsSheet(prefs = prefs)
            }
        }
    }
}

@Composable
fun ExtraToolsSheet(prefs: android.content.SharedPreferences) {
    val context = LocalContext.current
    var tool by remember { mutableIntStateOf(0) } // 0 = Calculadora, 1 = Peso, 2 = Notas, 3 = Contador

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Más herramientas", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = tool == 0, onClick = { tool = 0 }, label = { Text("Calc", fontSize = 12.sp) })
            FilterChip(selected = tool == 1, onClick = { tool = 1 }, label = { Text("Peso", fontSize = 12.sp) })
            FilterChip(selected = tool == 2, onClick = { tool = 2 }, label = { Text("Notas", fontSize = 12.sp) })
            FilterChip(selected = tool == 3, onClick = { tool = 3 }, label = { Text("Contador", fontSize = 12.sp) })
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
                    ) { Text("Copiar", fontSize = 11.sp) }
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
            2 -> {
                var notes by remember { mutableStateOf(prefs.getString("quick_notes", "") ?: "") }
                OutlinedTextField(
                    value = notes,
                    onValueChange = {
                        notes = it
                        prefs.edit().putString("quick_notes", it).apply()
                    },
                    label = { Text("Hoja de notas (se guarda sola)") },
                    placeholder = { Text("Tallas, tonos, pedidos pendientes, recados...") },
                    minLines = 6,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = {
                        notes = ""
                        prefs.edit().putString("quick_notes", "").apply()
                    }) { Text("Limpiar") }
                }
            }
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
        }
        Spacer(Modifier.height(16.dp))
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
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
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
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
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
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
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