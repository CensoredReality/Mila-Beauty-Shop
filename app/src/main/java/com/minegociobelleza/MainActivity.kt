package com.minegociobelleza

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Las capturas y grabaciones quedan bloqueadas salvo que se apaguen en Ajustes
        aplicarBloqueoCapturas(
            this,
            getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE)
                .getBoolean("bloquear_capturas", true)
        )
        setContent {
            val prefs = remember { getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE) }
            var darkMode by remember { mutableStateOf(prefs.getBoolean("dark_mode", false)) }

            // La entrada animada sale solo al abrir la app en frío y completa.
            // Si se abre desde un atajo o el widget, va directo a la acción pedida.
            var mostrarSplash by rememberSaveable {
                mutableStateOf(savedInstanceState == null && intent?.getStringExtra("accion") == null)
            }
            var revelarMenu by remember { mutableStateOf(false) }
            val alphaMenu = remember { Animatable(0f) }
            val desplazamientoMenu = remember { Animatable(28f) }
            LaunchedEffect(revelarMenu) {
                if (revelarMenu) {
                    launch { alphaMenu.animateTo(1f, tween(320, easing = FastOutSlowInEasing)) }
                    desplazamientoMenu.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
                }
            }

            VendiTheme(darkTheme = darkMode) {
                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = alphaMenu.value
                                translationY = desplazamientoMenu.value.dp.toPx()
                            }
                    ) {
                        Puerta(splashActivo = mostrarSplash) {
                            BellezaMainApp(
                                darkMode = darkMode,
                                onToggleDarkMode = {
                                    darkMode = !darkMode
                                    prefs.edit().putBoolean("dark_mode", darkMode).apply()
                                }
                            )
                        }
                    }
                    if (mostrarSplash) {
                        SplashVendi(
                            onTerminar = {
                                mostrarSplash = false
                                revelarMenu = true
                            }
                        )
                    }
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
        scope.launch { db.sales().applyChanges(sales, newList); VentasWidget.actualizar(context) }
    }

    fun updateRate(newRate: String) { rateText = newRate; prefs.edit().putString("rate", newRate).apply(); registrarTasa(prefs, newRate) }
    fun updateRounding(step: Int) { roundingStep = step; prefs.edit().putInt("rounding", step).apply() }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val drawerScope = rememberCoroutineScope()
    var menuAction by remember { mutableStateOf<String?>(null) }
    // Acceso directo o widget: abre directamente la acción pedida
    LaunchedEffect(Unit) {
        when ((context as? android.app.Activity)?.intent?.getStringExtra("accion")) {
            "nueva_venta" -> showSale = true
            "cierre" -> { registrarCorte(prefs); selectedTab = 2; menuAction = "cierre" }
            "pedidos" -> { selectedTab = 2; menuAction = "pedidos" }
        }
    }
    var showInfo by remember { mutableStateOf(false) }
    var showAjustes by remember { mutableStateOf(false) }
    var showTasa by remember { mutableStateOf(false) }
    var showMetricas by remember { mutableStateOf(false) }
    var showTraspaso by remember { mutableStateOf(false) }
    var exitoVisible by remember { mutableStateOf(false) }
    if (showMetricas) MetricasDialog(sales) { showMetricas = false }
    if (showTasa) HistorialTasaDialog { showTasa = false }
    if (showInfo) InfoNegocioDialog { showInfo = false }
    if (showAjustes) AjustesDialog { showAjustes = false }
    fun goTo(tab: Int, action: String?) {
        if (action == "cierre") registrarCorte(prefs)
        selectedTab = tab
        menuAction = action
        drawerScope.launch { drawerState.close() }
    }

    // "Atrás": primero cierra subpantallas; si no hay, vuelve a Inicio antes de salir
    androidx.activity.compose.BackHandler(enabled = selectedTab != 0 || showSale || showExtrasSheet || showTraspaso) {
        when {
            showTraspaso -> showTraspaso = false
            showSale -> showSale = false
            showExtrasSheet -> showExtrasSheet = false
            else -> selectedTab = 0
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                Text("Menú", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 28.dp, top = 24.dp, bottom = 12.dp))
                NavigationDrawerItem(label = { Text("Catálogo de productos") }, selected = false,
                    icon = { Icon(Icons.Default.Category, null) }, onClick = { goTo(2, "catalogo") })
                NavigationDrawerItem(label = { Text("Cierre de caja") }, selected = false,
                    icon = { Icon(Icons.Default.ReceiptLong, null) }, onClick = { goTo(2, "cierre") })
                NavigationDrawerItem(label = { Text("Pedidos pendientes") }, selected = false,
                    icon = { Icon(Icons.Default.ShoppingCart, null) }, onClick = { goTo(2, "pedidos") })
                NavigationDrawerItem(label = { Text("Exportar ventas (Excel)") }, selected = false,
                    icon = { Icon(Icons.Default.Share, null) },
                    onClick = { drawerScope.launch { drawerState.close() }; exportarVentasCsv(context, sales) })
                NavigationDrawerItem(label = { Text("Traspaso rápido (sin conexión)") }, selected = false,
                    icon = { Icon(Icons.Default.SwapHoriz, null) },
                    onClick = { drawerScope.launch { drawerState.close() }; showTraspaso = true })
                NavigationDrawerItem(label = { Text("Historial de la tasa") }, selected = false,
                    icon = { Icon(Icons.Default.Info, null) },
                    onClick = { drawerScope.launch { drawerState.close() }; showTasa = true })
                NavigationDrawerItem(label = { Text("Métricas") }, selected = false,
                    icon = { Icon(Icons.Default.Star, null) },
                    onClick = { drawerScope.launch { drawerState.close() }; showMetricas = true })
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                NavigationDrawerItem(label = { Text("Herramientas") }, selected = false,
                    icon = { Icon(Icons.Default.Calculate, null) },
                    onClick = { drawerScope.launch { drawerState.close() }; showExtrasSheet = true })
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
                        Icon(Icons.Default.Menu, contentDescription = "Abrir menú", tint = MaterialTheme.colorScheme.secondary)
                    }
                },
                title = {
                    val tituloInteraction = remember { MutableInteractionSource() }
                    val tituloPresionado by tituloInteraction.collectIsPressedAsState()
                    val tituloEscalaTap = remember { Animatable(1f) }
                    val tituloCaidaTap = remember { Animatable(0f) }
                    var abriendoInfo by remember { mutableStateOf(false) }
                    val tituloEscalaPress by animateFloatAsState(
                        targetValue = if (tituloPresionado) 0.94f else 1f,
                        animationSpec = tween(VendiMotion.PRESS_MS, easing = VendiMotion.easing),
                        label = "tituloEscalaPress"
                    )
                    val tituloCaidaPress by animateFloatAsState(
                        targetValue = if (tituloPresionado) 2f else 0f,
                        animationSpec = tween(VendiMotion.PRESS_MS, easing = VendiMotion.easing),
                        label = "tituloCaidaPress"
                    )
                    val tituloAlpha by animateFloatAsState(
                        targetValue = if (tituloPresionado) 0.8f else 1f,
                        animationSpec = tween(VendiMotion.PRESS_MS, easing = VendiMotion.easing),
                        label = "tituloAlpha"
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_logo),
                            contentDescription = "Logo",
                            modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))
                        )
                        Box(
                            modifier = Modifier
                                .graphicsLayer {
                                    val s = minOf(tituloEscalaPress, tituloEscalaTap.value)
                                    scaleX = s
                                    scaleY = s
                                    translationY = maxOf(tituloCaidaPress, tituloCaidaTap.value).dp.toPx()
                                    alpha = tituloAlpha
                                }
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(
                                    interactionSource = tituloInteraction,
                                    indication = null,
                                    onClickLabel = "Abrir Info del negocio"
                                ) {
                                    if (!abriendoInfo) {
                                        abriendoInfo = true
                                        scope.launch {
                                            try {
                                                launch { tituloEscalaTap.animateTo(0.92f, tween(80, easing = FastOutSlowInEasing)) }
                                                tituloCaidaTap.animateTo(3f, tween(80, easing = FastOutSlowInEasing))
                                                showInfo = true
                                                launch { tituloEscalaTap.animateTo(1f, tween(VendiMotion.FAST_MS, easing = FastOutSlowInEasing)) }
                                                tituloCaidaTap.animateTo(0f, tween(VendiMotion.FAST_MS, easing = FastOutSlowInEasing))
                                            } finally {
                                                abriendoInfo = false
                                            }
                                        }
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text("Mi Negocio", fontWeight = FontWeight.Bold)
                        }
                    }
                },
                actions = {
                    BackupButton()
                    IconButton(onClick = { showAjustes = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Ajustes")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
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
            Crossfade(
                targetState = selectedTab,
                animationSpec = tween(VendiMotion.TAB_MS, easing = VendiMotion.easing),
                label = "tabContent"
            ) { tab ->
                when (tab) {
                    0 -> HomeTab(rate, rateText, roundingStep, sales, ::updateRate) { if (it == 5) showSale = true else selectedTab = it }
                    1 -> ToolsTab(rate, roundingStep, ::updateRounding)
                    2 -> VentasTab(sales, ::saveSales, onNew = { showSale = true }, action = menuAction, onActionDone = { menuAction = null })
                    3 -> RemindersTab(reminders, ::saveReminders)
                    4 -> TarjetasTab()
                }
            }
        }

        var suggestFor by remember { mutableStateOf<LocalSale?>(null) }
        if (showSale) NuevaVenta(rate, { showSale = false }) { saveSales(listOf(it) + sales); showSale = false; suggestFor = it; exitoVisible = true }
        if (showTraspaso) TraspasoRapido { showTraspaso = false }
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

    // La animación de venta exitosa va encima de toda la pantalla
    if (exitoVisible) ExitoVenta { exitoVisible = false }
}
