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


class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val prefs = remember { getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE) }
            var darkMode by remember { mutableStateOf(prefs.getBoolean("dark_mode", false)) }

            val lightColors = lightColorScheme(
                secondaryContainer = Color(0xFFCDEBE3),
                onSecondaryContainer = Color(0xFF0B3B31),
                primary = Color(0xFF146B5C),
                onPrimary = Color.White,
                secondary = Color(0xFF4F6661),
                background = Color(0xFFF5FAF8),
                surface = Color.White,
                surfaceContainerHigh = Color(0xFFEDF6F3),
                surfaceVariant = Color(0xFFE6F2EE),
                outlineVariant = Color(0xFFD3E4DF)
            )
            val darkColors = darkColorScheme(
                secondaryContainer = Color(0xFF1F4D45),
                onSecondaryContainer = Color(0xFFCFF7EC),
                primary = Color(0xFF7EF0D4),
                onPrimary = Color(0xFF00382D),
                secondary = Color(0xFFA7B4B1),
                background = Color(0xFF0E1514),
                surface = Color(0xFF16201F),
                surfaceContainerHigh = Color(0xFF1C2A28),
                surfaceVariant = Color(0xFF1C2A28),
                outlineVariant = Color(0xFF2A3A37)
            )

            MaterialTheme(colorScheme = if (darkMode) darkColors else lightColors) {
                Puerta {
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BellezaMainApp(darkMode: Boolean = false, onToggleDarkMode: () -> Unit = {}) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showExtrasSheet by remember { mutableStateOf(false) }
    var showSale by remember { mutableStateOf(false) }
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

    val db = remember { AppDatabase.get(context) }
    val scope = rememberCoroutineScope()
    val sales by db.sales().observeAll().collectAsState(initial = emptyList())
    LaunchedEffect(Unit) {
        // Migración única: pasa las ventas del sistema anterior a la base de datos
        if (!prefs.getBoolean("room_migrated", false)) {
            val legacy = legacySales(prefs.getString("sales_json", "[]") ?: "[]")
            if (legacy.isNotEmpty()) db.sales().insertAll(legacy)
            // Las ventas ya están en la base de datos: se borra la copia antigua
            prefs.edit().putBoolean("room_migrated", true).remove("sales_json").apply()
        }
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
        scope.launch { db.sales().replaceAll(newList); VentasWidget.actualizar(context) }
    }

    fun updateRate(newRate: String) { rateText = newRate; prefs.edit().putString("rate", newRate).apply() }
    fun updateRounding(step: Int) { roundingStep = step; prefs.edit().putInt("rounding", step).apply() }

    // "Atrás" vuelve a Inicio antes de salir
    androidx.activity.compose.BackHandler(enabled = selectedTab != 0) { selectedTab = 0 }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val drawerScope = rememberCoroutineScope()
    var menuAction by remember { mutableStateOf<String?>(null) }
    // Acceso directo o widget: abre directamente la acción pedida
    LaunchedEffect(Unit) {
        when ((context as? android.app.Activity)?.intent?.getStringExtra("accion")) {
            "nueva_venta" -> showSale = true
            "cierre" -> { selectedTab = 2; menuAction = "cierre" }
            "pedidos" -> { selectedTab = 2; menuAction = "pedidos" }
        }
    }
    var showInfo by remember { mutableStateOf(false) }
    var showAjustes by remember { mutableStateOf(false) }
    if (showInfo) InfoNegocioDialog { showInfo = false }
    if (showAjustes) AjustesDialog { showAjustes = false }
    fun goTo(tab: Int, action: String?) {
        selectedTab = tab
        menuAction = action
        drawerScope.launch { drawerState.close() }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Text("Menú", fontWeight = FontWeight.Bold, fontSize = 20.sp,
                    modifier = Modifier.padding(start = 28.dp, top = 24.dp, bottom = 12.dp))
                NavigationDrawerItem(label = { Text("Catálogo de productos") }, selected = false,
                    icon = { Icon(Icons.Default.Category, null) }, onClick = { goTo(2, "catalogo") })
                NavigationDrawerItem(label = { Text("Cierre de caja") }, selected = false,
                    icon = { Icon(Icons.Default.ReceiptLong, null) }, onClick = { goTo(2, "cierre") })
                NavigationDrawerItem(label = { Text("Pedidos pendientes") }, selected = false,
                    icon = { Icon(Icons.Default.ShoppingCart, null) }, onClick = { goTo(2, "pedidos") })
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                NavigationDrawerItem(label = { Text("Herramientas") }, selected = false,
                    icon = { Icon(Icons.Default.Calculate, null) },
                    onClick = { drawerScope.launch { drawerState.close() }; showExtrasSheet = true })
                NavigationDrawerItem(label = { Text("Info del negocio") }, selected = false,
                    icon = { Icon(Icons.Default.Store, null) },
                    onClick = { drawerScope.launch { drawerState.close() }; showInfo = true })
                NavigationDrawerItem(label = { Text("Ajustes y seguridad") }, selected = false,
                    icon = { Icon(Icons.Default.Settings, null) },
                    onClick = { drawerScope.launch { drawerState.close() }; showAjustes = true })
                NavigationDrawerItem(label = { Text(if (darkMode) "Modo claro" else "Modo oscuro") }, selected = false,
                    icon = { Icon(if (darkMode) Icons.Default.LightMode else Icons.Default.DarkMode, null) },
                    onClick = { onToggleDarkMode() })
            }
        }
    ) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { drawerScope.launch { drawerState.open() } }) {
                        Icon(Icons.Default.Menu, contentDescription = "Abrir menú", tint = MaterialTheme.colorScheme.primary)
                    }
                },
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
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.primary
                )
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavigationBarItem(selected = selectedTab == 0, onClick = { selectedTab = 0 }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("Inicio", fontSize = 12.sp) })
                NavigationBarItem(selected = selectedTab == 1, onClick = { selectedTab = 1 }, icon = { Icon(Icons.Default.Calculate, null) }, label = { Text("Cálculo", fontSize = 12.sp) })
                NavigationBarItem(selected = selectedTab == 2, onClick = { selectedTab = 2 }, icon = { Icon(Icons.Default.ReceiptLong, null) }, label = { Text("Ventas", fontSize = 12.sp) })
                NavigationBarItem(selected = selectedTab == 3, onClick = { selectedTab = 3 }, icon = { Icon(Icons.Default.Notifications, null) }, label = { Text("Alarmas", fontSize = 12.sp) })
                NavigationBarItem(selected = selectedTab == 4, onClick = { selectedTab = 4 }, icon = { Icon(Icons.Default.CreditCard, null) }, label = { Text("Tarjetas", fontSize = 12.sp) })
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (selectedTab) {
                0 -> HomeTab(rate, rateText, roundingStep, reminders.count { !it.isDone }, sales, ::updateRate) { if (it == 5) showSale = true else selectedTab = it }
                1 -> ToolsTab(rate, roundingStep, ::updateRounding)
                2 -> VentasTab(sales, ::saveSales, onNew = { showSale = true }, action = menuAction, onActionDone = { menuAction = null })
                3 -> RemindersTab(reminders, ::saveReminders)
                4 -> TarjetasTab()
            }
        }

        var suggestFor by remember { mutableStateOf<LocalSale?>(null) }
        if (showSale) NuevaVenta(rate, { showSale = false }) { saveSales(listOf(it) + sales); showSale = false; suggestFor = it }
        suggestFor?.let { sale -> SugerirProductos(sale) { suggestFor = null } }

        if (showExtrasSheet) {
            ModalBottomSheet(
                onDismissRequest = { showExtrasSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                ExtraToolsSheet(prefs = prefs, roundingStep = roundingStep)
            }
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

@OptIn(ExperimentalMaterial3Api::class)
