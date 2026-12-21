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

data class CustomCurrency(
    val id: Long,
    val name: String,
    val rateCup: String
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
                    BackupButton()
                    IconButton(onClick = { showExtrasSheet = true }) {
                        Icon(
                            imageVector = Icons.Default.Add,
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
                ExtraToolsSheet(prefs = prefs, roundingStep = roundingStep)
            }
        }
    }
}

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
            FilterChip(selected = tool == 0, onClick = { tool = 0 }, label = { Text("Calc", fontSize = 11.sp) })
            FilterChip(selected = tool == 1, onClick = { tool = 1 }, label = { Text("Peso", fontSize = 11.sp) })
            FilterChip(selected = tool == 2, onClick = { tool = 2 }, label = { Text("Notas", fontSize = 11.sp) })
            FilterChip(selected = tool == 3, onClick = { tool = 3 }, label = { Text("Cont.", fontSize = 11.sp) })
            FilterChip(selected = tool == 4, onClick = { tool = 4 }, label = { Text("Monedas", fontSize = 11.sp) })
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
                                        ) { Text("Borrar", fontSize = 11.sp, color = MaterialTheme.colorScheme.error) }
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
    var tempCurrencyName by remember { mutableStateOf<String?>(null) }
    var tempCurrencyRate by remember { mutableStateOf<BigDecimal?>(null) }
    var tempCurrencyAmount by remember { mutableStateOf("10") }
    var tempToCup by remember { mutableStateOf(true) }
    var quickUsd by remember { mutableStateOf("10") }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(10_000) } }
    val todayKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val soldToday = sales.filter { it.dateKey == todayKey }.fold(BigDecimal.ZERO) { acc, s -> acc.add(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO) }
    val totalPending = sales.filter { !it.isPaid }.fold(BigDecimal.ZERO) { acc, s -> acc.add(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO) }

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
                                    Text("⇄ Invertir", fontSize = 11.sp)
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
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                onClick = { showWeeklyDialog = true }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Resumen semanal (últimos 7 días)", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
                        Text(
                            "${weekTotalUsd.setScale(2, RoundingMode.HALF_UP)} USD · ${MoneyHelper.usdToCup(weekTotalUsd, rate, roundingStep)} CUP",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("$weekCount ${if (weekCount == 1) "venta" else "ventas"}", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
                        Icon(Icons.Default.ChevronRight, contentDescription = "Ver registro semanal", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onNavigate(3) }, modifier = Modifier.weight(1f)) {
                    Text("Alarmas ($pendingCount)")
                }
                OutlinedButton(onClick = { onNavigate(4) }, modifier = Modifier.weight(1f)) {
                    Text("Mensajes")
                }
            }
        }
        item {
            Spacer(Modifier.height(8.dp))
            Text(
                "Pensado y creado para Mila · por J.A.P.M",
                fontSize = 11.sp,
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

    if (showWeeklyDialog) {
        AlertDialog(
            onDismissRequest = { showWeeklyDialog = false },
            title = { Text("Registro semanal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    weekDays.forEach { (key, label) ->
                        val dayList = sales.filter { it.dateKey == key }
                        val dayUsd = dayList.fold(BigDecimal.ZERO) { acc, s -> acc.add(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO) }
                        val dayCup = MoneyHelper.usdToCup(dayUsd, rate, roundingStep)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text("${dayList.size} ${if (dayList.size == 1) "venta" else "ventas"}", fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("${dayUsd.setScale(2, RoundingMode.HALF_UP)} USD", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text("$dayCup CUP", fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary)
                            }
                        }
                        if (key != weekDays.last().first) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Total 7 días: ${weekTotalUsd.setScale(2, RoundingMode.HALF_UP)} USD (${MoneyHelper.usdToCup(weekTotalUsd, rate, roundingStep)} CUP)",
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsTab(
    rate: BigDecimal,
    roundingStep: Int,
    onUpdateRounding: (Int) -> Unit
) {
    var mode by remember { mutableIntStateOf(0) } // 0 = Conversor, 1 = Cobro mixto, 2 = Precio

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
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
                    }
                }
            }
        }
    }
}
