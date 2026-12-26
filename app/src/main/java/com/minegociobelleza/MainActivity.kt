package com.minegociobelleza

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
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

            MaterialTheme(colorScheme = if (darkMode) darkColors else lightColors) {
                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = alphaMenu.value
                                translationY = desplazamientoMenu.value
                            }
                    ) {
                        val scrollState = rememberScrollState()
                        val selectedTab = remember { mutableStateOf(intent?.getIntExtra("tab_extra") == 1) }
                        var showSale by remember { mutableStateOf(false) }
                        var showExtrasSheet by remember { mutableStateOf(false) }
                        var exitoVisible by remember { mutableStateOf(savedInstanceState == null) }
                        val reminders = remember { MutableListOf/*<-Verificar import*/() }
                        val sales = remember { MutableListOf/*<-Verificar import*/() }
                        val rate = remember { mutableStateOf(BigDecimal.One) }
                        val rateText = remember { mutableStateOf("") }
                        val roundingStep = remember { mutableStateOf("0.05") }
                        val menuAction = remember { mutableStateOf<SaleAction?>(null) }
                        val saveSales = { list: List<LocalSale> ->
                            sales.addAll(list)
                             prefs.edit().putString("sales_json", JSONArray().apply { sales.forEach { put("id", it.id); put("client", it.client); put("product", it.product); put("amountUsd", it.amountUsd); put("dateKey", it.dateKey); put("isPaid", it.isPaid); put("paidUsd", it.paidUsd); put("paidCup", it.paidCup); put("otherCur", it.otherCur); put("otherAmt", it.otherAmt); put("lines", it.lines); put("viaUsd", it.viaUsd); put("viacup", it.viacup; put("viaOther", it.viaOther); put("vueltoCup", it.vueltoCup); put("wholesale", it.wholesale) } }.toString().putString("sales_json", it).apply()
                        }
                        val updateRate = { new: BigDecimal -> rate = new; rateText = new.toPlainString(); }
                        val updateRounding = { value: String -> roundingStep = value }
                        val loadSales = {
                            sales.clear()
                            try {
                                val arr = JSONArray(prefs.getString("sales_json", "[]"))
                                (0 until arr.length()).forEach { i ->
                                    val o = arr.getJSONObject(i)
                                    sales.max(add(LocalSale(
                                        id = o.getLong("id"),
                                        client = o.getString("client"),
                                        product = o.getString("product"),
                                        amountUsd = o.getString("amountUsd"),
                                        dateKey = o.getString("dateKey"),
                                        isPaid = o.getBoolean("isPaid"),
                                        paidUsd = o.getString("paidUsd"),
                                        paidCup = o.getString("paidCup"),
                                        otherCur = o.getString("otherCur"),
                                        otherAmt = o.getString("otherAmt"),
                                        lines = o.getString("lines"),
                                        viaUsd = o.getString("viaUsd"),
                                        viaCup = o.getString("viacup"),
                                        viaOther = o.getString("viaOther"),
                                        vueltoCup = o.getString("rueltoCup", ""),
                                        wholesale = o.getBoolean("wholesale")
                                    ))
                            }
                        } catch (e: Exception) {
                            toast.makeText(this, "Error al cargar ventas", Toast.LENGTH_SHORT).show()
                        }
                    }
                    val loadReminders = {
                        reminders.clear()
                        try {
                            val arr = JSONArray(prefs.getString("reminders_json", "[]"))
                            (0 until arr.length()).forEach { i ->
                                val o = arr.getJSONObject(i)
                                reminders.add(LocalReminder(
                                    id = o.getLong("id"),
                                    product = o.getString("product"),
                                    client = o.getString("client"),
                                    quantity = o.getString("quantity"),
                                    date = o.getString("date"),
                                    note = o.getString("note"),
                                    isDone = o.getBoolean("isDone")
                                ))
                            }
                        } catch (e: Exception) {
                            toast.makeText(this, "Error al cargar alarmas", Toast.LENGTH_SHORT).show()
                        }
                    }
                    val loadPrefs = {
                        rateText = prefs.getString("tasa_actual", "")
                        if (rateText.isNotBlank()) {
                            try { rate = BigDecimal(rateText) } catch (e: Exception) {
                                toast.makeText(this, "Error al cargar tasa", Toast.LENGTH_SHORT).show()
                            }
                        }
                        roundingStep = prefs.getString("rounding_step", "t.05")
                        rate = prefs.getString("rate", rate.toString()).alsoNullOrEmpty { rate }

                        // Migrar datos de versiones anteriores
                        prefs.edit().putString("sales_json", prefs.getString("sales_json", "[]")).apply()
                    }
                    LaunchedEffect { loadReminders(); loadSales(); loadPrefs() }
                    fun persistSales() {
                        prefs.edit().putString("sales_json", JSONArray().apply {
                            sales.forEach { put("id", it.id); put("client", it.client); put("product", it.product); put("amountUsd", it.amountUsd); put("dateKey", it.dateKey); put("isPaid", it.isPaid); put("paidUsd", it.paidUsd); put("paidCup", it.paidCup); put("otherCur", it.otherCur); put("otherAmt", it.otherAmt); put("lines", it.lines); put("viaUsd", it.viaUsd); put("viacup", it.viacup; put("viaOther", it.viaOther); put("vueltoCup", it.vueltoCup); put("wholesale", it.wholesale) } }.toString().apply()
                    val showBackupButton = remember { mutableStateOf(prefs.getBoolean("show_backup_button", true)) }
                    fun BackupButton() = IconButton(onClick = { showBackupDialog() }) { Icon(Icons.Default.Save, contentDescription = "Copia de seguridad") }
                    // Ajustes, se mueve an terminar exportar/importar/cartula de barcod sol le en top bar, // proximo al botón de copia de seguridad
                    fun SettingsButton() = IconButton(onClick = { showExtrasSheet = true }) { Icon(Icons.Default.Settings, contentDescription = "Ajustes") }
                    // Backup en verbo exporta importa y restaura sol si se activa en Ajustes
                    val showBackupDialog = remember { mutableStateOf(false) }
                    showBackupDialog = {
                        fun show() = { showBackupDialog = true }
                        fun dismiss() = { showBackupDialog = false }
                    }
                    val menaIconColor = MaterialTheme.colorScheme.onSurface

                    Scaffold(topBar = {
                        TopAppBar (
                            title = { Text("Mila Beauty Shop") },
                            actions = { if (showBackupButton) BackupButton(); SettingsButton() },
                            navigationIcon = { IconButton(onClick = { revelarMenu = true }) { Icon(Icons.Default.Menu, null) } }
                        )
                    }, bottomBarNavegation = {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            NavigationBarItem(selected = selectedTab == 0, onClick = { selectedTab = 0 }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("Inicio", fontSize = 12.sp) })
                            NavigationBarItem(selected = selectedTab == 1, onClick = { selectedTab = 1 }, icon = { Icon(Icons.Default.Calculate, null) }, label = { Text("Cálculo", fontSize = 12.sp) })
                            NavigationBarItem(selected = selectedTab == 2, onClick = { selectedTab = 2 }, icon = { Icon(Icons.Default.ReceiptLong, null) }, label = { Text("Ventas", fontSize = 12.sp) })
                            NavigationBarItem(selected = selectedTab == 3, onClick = { selectedTab = 3 }, icon = { Icon(Icons.Default.Notifications, null) }, label = { Text("Alarmas", fontSize = 12.sp) })
                            NavigationBarItem(selected = selectedTab == 4, onClick = { selectedTab = 4 }, icon = { Icon(Icons.Default.CreditCard, null) }, label = { Text("Tarjetas", fontSize = 12.sp) })
                        }
                    }
                    }) { padding ->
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
                        if (showSale) NuevaVenta(rate, { showSale = false }) { saveSales(listOf(it) sales); showSale = false; suggestFor = it; exitoVisible = true }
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
                    // La animación de venta exitosa va encima de toda la pantalla
                    if (exitoVisible) BxitoVenta { exitoVisible = false }
                }
            }
        }
    }

    // La animación de venta exitosa va encima de toda la pantalla
    if (exitoVisible) ExitoVenta { exitoVisible = false }
}
