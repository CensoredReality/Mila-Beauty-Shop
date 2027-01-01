package com.minegociobelleza
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.content.Intent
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
import androidx.compose.material3.NavigationRailItem
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.Canvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.*
class MainActivity : ComponentActivity() {
override fun onCreate(savedInstanceState: Bundle?) {
super.onCreate(savedInstanceState)
instalarCapturaErrores(this)
Thread { limpiarCacheTemporal(applicationContext) }.start()
aplicarBloqueoCapturas(
this,
getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE)
.getBoolean("bloquear_capturas", true)
)
AccesoRapido.sincronizar(this)
// Si el modelo de voz ya está descargado, se carga mientras abre la app
if (VozModelo.listo(this)) VozModelo.precalentar(this)
Demo.limpiarAlIniciar(this)
setContent {
val prefs = remember { getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE) }
var darkMode by remember { mutableStateOf(prefs.getBoolean("dark_mode", false)) }
var mostrarSplash by rememberSaveable {
mutableStateOf(savedInstanceState == null && intent?.getStringExtra("accion") == null)
}
// Si no hay entrada animada (app restaurada, venta desde el widget), el menú
// debe verse de una vez. Antes quedaba con alfa 0 y solo se veía el fondo verde.
var revelarMenu by remember { mutableStateOf(!mostrarSplash) }
val alphaMenu = remember { Animatable(if (mostrarSplash) 0f else 1f) }
val desplazamientoMenu = remember { Animatable(if (mostrarSplash) 28f else 0f) }
LaunchedEffect(revelarMenu) {
if (revelarMenu) {
launch { alphaMenu.animateTo(1f, tween(320, easing = FastOutSlowInEasing)) }
desplazamientoMenu.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
}
}
VendiTheme(darkTheme = darkMode) {
var errorPrevio by remember { mutableStateOf<String?>(null) }
LaunchedEffect(Unit) { if (!Demo.activo) errorPrevio = leerErrorPrevio(this@MainActivity) }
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
// Al entrar o salir del modo demo se reconstruye todo: cada pantalla vuelve a
// leer su origen de datos y no queda ningún estado temporal en memoria.
key(Demo.activo) {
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
if (mostrarSplash) {
SplashVendi(
onTerminar = {
mostrarSplash = false
revelarMenu = true
}
)
}
}
errorPrevio?.let { texto ->
AlertDialog(
onDismissRequest = { descartarErrorPrevio(this@MainActivity); errorPrevio = null },
title = { Text("La app se cerró la última vez") },
text = { Text("Vendí guardó el detalle del error. Puedes compartirlo para revisarlo o descartarlo.") },
confirmButton = { TextButton(onClick = { compartirError(this@MainActivity, texto); descartarErrorPrevio(this@MainActivity); errorPrevio = null }) { Text("Compartir") } },
dismissButton = { TextButton(onClick = { descartarErrorPrevio(this@MainActivity); errorPrevio = null }) { Text("Descartar") } }
)
}
}
}
}
    // Mosaico de Ajustes rápidos o aviso: con la app ya abierta se atiende aquí
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val accion = intent.getStringExtra("accion") ?: return
        if (accion == "voz_orden") {
            VozEvento.pendiente.value = intent.getStringExtra("voz_texto") ?: ""
        } else if (accion == "cobro") {
            // Aviso de recordatorio: abre la cuenta del cliente que nombra
            accionRapida.value = "cobro|" + (intent.getStringExtra("cliente") ?: "")
        } else if (accion == "pedido") {
            accionRapida.value = "pedido|" + (intent.getStringExtra("cliente") ?: "")
        } else {
            accionRapida.value = accion
        }
    }

    // El servicio de voz se arranca siempre con la app visible (Android 14+ lo exige).
    // Al volver al frente se pausa el micrófono; al salir se reanuda la escucha.
    override fun onResume() {
        super.onResume()
        VozFondo.asegurarServicio(this)
        VozFondo.pausar(this)
    }

    override fun onPause() {
        super.onPause()
        VozFondo.reanudarSiActivo(this)
    }

    companion object {
        /** Acción pedida desde el mosaico o desde el aviso */
        val accionRapida = MutableStateFlow<String?>(null)
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BellezaMainApp(darkMode: Boolean = false, onToggleDarkMode: () -> Unit = {}) {
val context = LocalContext.current
val prefs = remember { Demo.prefs(context) }
var selectedTab by remember { mutableIntStateOf(0) }
var showExtrasSheet by remember { mutableStateOf(false) }
var showSale by remember { mutableStateOf(false) }
var showVoz by remember { mutableStateOf(false) }
var vozInicial by remember { mutableStateOf<String?>(null) }
var respuestaVoz by remember { mutableStateOf<String?>(null) }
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
                        triggerAtMillis = o.optLong("triggerAtMillis", 0L),
                        client = o.optString("client", ""),
                        saleId = o.optLong("saleId", 0L)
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
if (!prefs.getBoolean("room_migrated", false)) {
val legacy = legacySales(prefs.getString("sales_json", "[]") ?: "[]")
if (legacy.isNotEmpty()) db.sales().insertAll(legacy)
prefs.edit().putBoolean("room_migrated", true).remove("sales_json").apply()
}
// Copia automática: una por día, sin pedir permiso de almacenamiento
if (!Demo.activo) {
val hoy = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
if (tocaCopiaAuto(prefs.getString(CLAVE_ULTIMA_AUTO, null), hoy, db.sales().count())) {
guardarCopiaAuto(context)
}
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
put("client", r.client)
put("saleId", r.saleId)
})
}
prefs.edit().putString("reminders_json", arr.toString()).apply()
}
fun agregarRecordatorio(r: LocalReminder) {
// Un solo aviso de cobro activo por cliente: si ya hay uno sin hacer, no se duplica
val prefijo = r.title.substringBefore(":").trim()
val yaExiste = reminders.any { !it.isDone && it.category == r.category && it.title.substringBefore(":").trim() == prefijo }
if (yaExiste) return
AlarmHelper.schedule(context, r.id, r.title, r.category, r.triggerAtMillis, client = r.client, saleId = r.saleId)
saveReminders(listOf(r) + reminders)
}
fun saveSales(newList: List<LocalSale>) {
scope.launch { db.sales().applyChanges(sales, newList); VentasWidget.actualizar(context) }
}
fun updateRate(newRate: String) { rateText = newRate; prefs.edit().putString("rate", newRate).apply(); registrarTasa(prefs, newRate); VentasWidget.actualizar(context) }
fun updateRounding(step: Int) { roundingStep = step; prefs.edit().putInt("rounding", step).apply() }
val drawerState = rememberDrawerState(DrawerValue.Closed)
val drawerScope = rememberCoroutineScope()
var menuAction by remember { mutableStateOf<String?>(null) }
var showClientes by remember { mutableStateOf(false) }
var showBuscar by remember { mutableStateOf(false) }
var ventasBusqueda by remember { mutableStateOf<String?>(null) }
var clientesBusqueda by remember { mutableStateOf<String?>(null) }
var catalogoBusqueda by remember { mutableStateOf<String?>(null) }
var pedidosBusqueda by remember { mutableStateOf<String?>(null) }
var notasBusqueda by remember { mutableStateOf<String?>(null) }
var exitoVisible by remember { mutableStateOf(false) }
LaunchedEffect(Unit) {
val entrada = (context as? android.app.Activity)?.intent
when (entrada?.getStringExtra("accion")) {
"nueva_venta" -> showSale = true
"cierre" -> { selectedTab = 1; menuAction = "cierre" }
"pedidos" -> { selectedTab = 1; menuAction = "pedidos" }
"voz" -> { selectedTab = 0; showVoz = true }
"voz_orden" -> { VozEvento.pendiente.value = entrada.getStringExtra("voz_texto") }
"cobro" -> { showClientes = true; clientesBusqueda = entrada.getStringExtra("cliente")?.takeIf { it.isNotBlank() } }
"pedido" -> { selectedTab = 1; menuAction = "pedidos"; pedidosBusqueda = entrada.getStringExtra("cliente")?.takeIf { it.isNotBlank() } }
}
}
val accionRapida by MainActivity.accionRapida.collectAsState()
LaunchedEffect(accionRapida) {
val rapida = accionRapida ?: return@LaunchedEffect
val partes = rapida.split("|", limit = 2)
val dato = partes.getOrNull(1)?.takeIf { it.isNotBlank() }
when (partes[0]) {
"nueva_venta" -> { showSale = true; MainActivity.accionRapida.value = null }
"voz" -> { selectedTab = 0; showVoz = true; MainActivity.accionRapida.value = null }
"cierre" -> { selectedTab = 1; menuAction = "cierre"; MainActivity.accionRapida.value = null }
"pedidos" -> { selectedTab = 1; menuAction = "pedidos"; MainActivity.accionRapida.value = null }
"cobro" -> { MainActivity.accionRapida.value = null; clientesBusqueda = dato; showClientes = true }
"pedido" -> { MainActivity.accionRapida.value = null; pedidosBusqueda = dato; selectedTab = 1; menuAction = "pedidos" }
else -> MainActivity.accionRapida.value = null
}
}
var showInfo by remember { mutableStateOf(false) }
var showAjustes by remember { mutableStateOf(false) }
var showGuia by remember { mutableStateOf(false) }
var showTasa by remember { mutableStateOf(false) }
var showMetricas by remember { mutableStateOf(false) }
var showTraspaso by remember { mutableStateOf(false) }
var showInforme by remember { mutableStateOf(false) }
if (showInforme) InformeMesDialog(sales) { showInforme = false }
if (showClientes) ClientesDialog(sales, ::saveSales, queryInicial = clientesBusqueda) { showClientes = false; clientesBusqueda = null }
if (showBuscar) BuscarGlobalDialog(
sales = sales,
onClose = { showBuscar = false },
onVenta = { q -> showBuscar = false; ventasBusqueda = q; selectedTab = 1 },
onCliente = { nombre -> showBuscar = false; clientesBusqueda = nombre; showClientes = true },
onProducto = { nombre -> showBuscar = false; catalogoBusqueda = nombre; selectedTab = 1; menuAction = "catalogo" },
onPedido = { q -> showBuscar = false; pedidosBusqueda = q; selectedTab = 1; menuAction = "pedidos" },
onNota = { q -> showBuscar = false; notasBusqueda = q; showExtrasSheet = true }
)
if (showMetricas) MetricasDialog(sales) { showMetricas = false }
if (showTasa) HistorialTasaDialog(onClose = { showTasa = false }, onAplicar = { updateRate(it) })
if (showInfo) InfoNegocioDialog { showInfo = false }
if (showAjustes) AjustesDialog { showAjustes = false }
if (showGuia) GuiaUsoDialog { showGuia = false }
respuestaVoz?.let { texto -> VozRespuestaDialog(texto) { respuestaVoz = null } }
val pendienteVoz by VozEvento.pendiente.collectAsState()
LaunchedEffect(pendienteVoz) {
val texto = pendienteVoz ?: return@LaunchedEffect
VozEvento.pendiente.value = null
if (texto.isBlank()) return@LaunchedEffect
showVoz = false
scope.launch {
val res = VozOrdenes.ejecutar(context, texto)
when (res) {
is VozResultado.Venta -> { showVoz = false; vozInicial = texto; showSale = true }
is VozResultado.Respuesta -> { respuestaVoz = res.texto; VozHabla.hablar(context, res.texto) }
is VozResultado.Abrir -> {
when (res.destino) {
"clientes" -> showClientes = true
"cierre" -> { selectedTab = 1; menuAction = "cierre" }
"catalogo" -> { selectedTab = 1; menuAction = "catalogo" }
"ventas" -> { selectedTab = 1; menuAction = null }
"ajustes" -> showAjustes = true
}
VozHabla.hablar(context, res.texto)
}
}
}
}
fun goTo(tab: Int, action: String?) {
selectedTab = tab
menuAction = action
drawerScope.launch { drawerState.close() }
}
androidx.activity.compose.BackHandler(enabled = selectedTab != 0 || showSale || showExtrasSheet || showTraspaso || showVoz) {
when {
showVoz -> showVoz = false
showTraspaso -> showTraspaso = false
showSale -> showSale = false
showExtrasSheet -> showExtrasSheet = false
else -> selectedTab = 0
}
}
VendiBackground(Modifier.fillMaxSize()) {
ModalNavigationDrawer(
drawerState = drawerState,
drawerContent = {
MenuVendi(
darkMode = darkMode,
onToggleDark = onToggleDarkMode,
tasa = conMiles(rateText),
prefs = prefs,
abierto = drawerState.isOpen,
activo = when {
selectedTab == 1 && menuAction == "cierre" -> "cierre"
selectedTab == 1 && menuAction == "pedidos" -> "pedidos"
selectedTab == 1 && menuAction == "catalogo" -> "catalogo"
else -> null
}
) { clave ->
val cerrar = { drawerScope.launch { drawerState.close() } }
when (clave) {
"cierre" -> goTo(1, "cierre")
"pedidos" -> goTo(1, "pedidos")
"catalogo" -> goTo(1, "catalogo")
"metricas" -> { cerrar(); showMetricas = true }
"informe" -> { cerrar(); showInforme = true }
"tasa" -> { cerrar(); showTasa = true }
"clientes" -> { cerrar(); showClientes = true }
"herramientas" -> { cerrar(); showExtrasSheet = true }
"ajustes" -> { cerrar(); showAjustes = true }
"info" -> { cerrar(); showInfo = true }
"guia" -> { cerrar(); showGuia = true }
}
}
}
) {
Scaffold(
containerColor = Color.Transparent,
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
// Mismas duraciones y mismos valores que el botón de copia de seguridad (símbolo)
val tituloEscalaPress by animateFloatAsState(
targetValue = if (tituloPresionado) 0.86f else 1f,
animationSpec = tween(55, easing = FastOutSlowInEasing),
label = "tituloEscalaPress"
)
val tituloCaidaPress by animateFloatAsState(
targetValue = if (tituloPresionado) 2f else 0f,
animationSpec = tween(55, easing = FastOutSlowInEasing),
label = "tituloCaidaPress"
)
Row(
verticalAlignment = Alignment.CenterVertically,
horizontalArrangement = Arrangement.spacedBy(4.dp)
) {
Image(
painter = painterResource(id = R.drawable.ic_logo),
contentDescription = null,
modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))
)
Box(
modifier = Modifier
.graphicsLayer {
val s = minOf(tituloEscalaPress, tituloEscalaTap.value)
scaleX = s
scaleY = s
translationY = maxOf(tituloCaidaPress, tituloCaidaTap.value).dp.toPx()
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
launch { tituloEscalaTap.animateTo(0.85f, tween(45, easing = FastOutSlowInEasing)) }
tituloCaidaTap.animateTo(3f, tween(45, easing = FastOutSlowInEasing))
showInfo = true
launch { tituloEscalaTap.animateTo(1f, tween(90, easing = FastOutSlowInEasing)) }
tituloCaidaTap.animateTo(0f, tween(90, easing = FastOutSlowInEasing))
} finally {
abriendoInfo = false
}
}
}
}
.padding(horizontal = 6.dp, vertical = 4.dp),
contentAlignment = Alignment.CenterStart
) {
Text("Vendí", fontWeight = FontWeight.Bold)
}
}
},
actions = {
IconButton(onClick = { showBuscar = true }) {
Icon(Icons.Default.Search, contentDescription = "Buscar")
}
BackupButton(
onExportar = { exportarVentasXlsx(context, sales) },
onTraspaso = {
if (Demo.activo) Toast.makeText(context, "El Modo demo no pasa datos a otro teléfono", Toast.LENGTH_LONG).show()
else showTraspaso = true
}
)
IconButton(onClick = { showAjustes = true }) {
Icon(Icons.Default.Settings, contentDescription = "Ajustes")
}
},
colors = TopAppBarDefaults.topAppBarColors(
// Fondo opaco: la tarjeta verde nunca se ve por detrás del título
containerColor = MaterialTheme.colorScheme.surface,
titleContentColor = MaterialTheme.colorScheme.onSurface
)
)
}
) { padding ->
val layoutDir = LocalLayoutDirection.current
Box(Modifier.fillMaxSize()) {
// El contenido ocupa todo el ancho y se desvanece por detrás de la barra lateral derecha
Box(
Modifier
.fillMaxSize()
.padding(
start = padding.calculateStartPadding(layoutDir),
end = padding.calculateEndPadding(layoutDir),
bottom = padding.calculateBottomPadding()
)
) {
Crossfade(targetState = selectedTab,
animationSpec = tween(240, easing = FastOutSlowInEasing),
label = "tabContent"
) { tab ->
val topInset = if (tab == 0) 0.dp else padding.calculateTopPadding()
if (tab == 1) {
// Ventas: el bloque superior ocupa todo el ancho; la lista reserva el rail dentro de VentasTab.
Box(
Modifier
.fillMaxSize()
.padding(top = topInset)
) {
VentasTab(sales, ::saveSales, onNew = { showSale = true }, action = menuAction, onActionDone = { menuAction = null }, onRecordatorio = ::agregarRecordatorio, busquedaInicial = ventasBusqueda, onBusquedaUsada = { ventasBusqueda = null }, catalogoQuery = catalogoBusqueda, onCatalogoQueryUsada = { catalogoBusqueda = null }, pedidosBusqueda = pedidosBusqueda, onPedidosBusquedaUsada = { pedidosBusqueda = null })
}
} else {
Box(
Modifier
.fillMaxSize()
.padding(top = topInset)
) {
when (tab) {
0 -> HomeTab(rate, rateText, roundingStep, sales, ::updateRate, onNavigate = { if (it == 5) showSale = true else selectedTab = it }, onVoz = { selectedTab = 0; showVoz = true }, onCierre = { selectedTab = 1; menuAction = "cierre" })
2 -> ToolsTab(rate, roundingStep, ::updateRounding)
3 -> RemindersTab(reminders, ::saveReminders)
4 -> TarjetasTab()
}
}
}
}
}
// Barra de navegación lateral derecha: transparente a toda altura, el contenido pasa por detrás
Column(
Modifier
.align(Alignment.TopEnd)
.fillMaxHeight()
.statusBarsPadding()
.navigationBarsPadding()
.padding(end = 4.dp, bottom = if (Demo.activo) 116.dp else 80.dp)
.width(56.dp),
verticalArrangement = Arrangement.Bottom,
horizontalAlignment = Alignment.CenterHorizontally
) {
val navItems = listOf(
0 to ("Inicio" to Icons.Default.Home),
1 to ("Ventas" to Icons.Default.ReceiptLong),
2 to ("Cálculo" to Icons.Default.Calculate),
3 to ("Alarmas" to Icons.Default.Notifications),
4 to ("Tarjetas" to Icons.Default.CreditCard)
)
navItems.forEach { (idx, pair) ->
val (label, icon) = pair
val isSpecial = idx == 1
val selected = selectedTab == idx
Crossfade(targetState = isSpecial && selected, modifier = Modifier.height(64.dp).width(56.dp), animationSpec = tween(260, easing = FastOutSlowInEasing), label = "navMorph") { showPlus ->
if (showPlus) {
val vib = (context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)
var pressing by remember(idx) { mutableStateOf(false) }
var triggered by remember(idx) { mutableStateOf(false) }
val progress = remember(idx) { Animatable(0f) }
LaunchedEffect(idx, pressing) {
if (pressing) {
progress.snapTo(0f)
val animJob = launch { progress.animateTo(1f, tween(500, easing = LinearEasing)) }
delay(500)
animJob.cancel()
if (pressing && !triggered) {
triggered = true
pressing = false
if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
vib?.vibrate(VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE))
} else {
@Suppress("DEPRECATION") vib?.vibrate(50)
}
when (idx) {
1 -> showSale = true
}
}
} else {
progress.snapTo(0f)
}
}
Box(
Modifier
.size(48.dp)
.semantics {
contentDescription = "Crear venta"
onClick(label = "Crear venta") { showSale = true; true }
}
.focusable()
.onKeyEvent { e ->
if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.Spacebar || e.key == Key.DirectionCenter)) {
showSale = true
true
} else false
}
.pointerInput(idx) {
detectTapGestures(
onPress = {
triggered = false
pressing = true
tryAwaitRelease()
pressing = false
}
)
},
contentAlignment = Alignment.Center
) {
Canvas(Modifier.matchParentSize()) {
val w = size.width
val h = size.height
val r = minOf(w, h) / 2f
drawCircle(color = Color(0xFF145A43), radius = r, center = Offset(w / 2f, h / 2f))
// Progress ring (aro que se completa) mientras se mantiene pulsado
val stroke = 4.dp.toPx()
val ringRadius = r
// pista tenue
if (pressing) {
drawCircle(
color = Color.White.copy(alpha = 0.18f),
radius = ringRadius,
center = Offset(w / 2f, h / 2f),
style = Stroke(width = stroke)
)
// arco de progreso
val sweep = progress.value * 359.9f
drawArc(
color = Color(0xFF2BE07F),
startAngle = -90f,
sweepAngle = sweep,
useCenter = false,
topLeft = Offset(w / 2f - ringRadius, h / 2f - ringRadius),
size = Size(ringRadius * 2f, ringRadius * 2f),
style = Stroke(width = stroke, cap = StrokeCap.Round)
)
}
// Plus sign
val t = h * 0.09f
val cx = w / 2f
val cy = h / 2f
val arm = h * 0.30f
drawRect(Color.White, topLeft = Offset(cx - arm, cy - t), size = Size(arm * 2, t * 2))
drawRect(Color.White, topLeft = Offset(cx - t, cy - arm), size = Size(t * 2, arm * 2))
}
}
} else {
NavigationRailItem(
selected = selected,
onClick = { selectedTab = idx },
icon = { Icon(icon, contentDescription = label) },
label = { Text(label, fontSize = 12.sp) },
alwaysShowLabel = false
)
}
}
}
}
if (Demo.activo) {
Box(
Modifier
.align(Alignment.BottomCenter)
.fillMaxWidth()
.navigationBarsPadding()
) {
CintaDemo(onSalir = { Demo.salir(context) })
}
}
}
var suggestFor by remember { mutableStateOf<LocalSale?>(null) }
if (showSale) NuevaVenta(
rate,
{ showSale = false; vozInicial = null },
vozInicial = vozInicial,
onRecordatorio = ::agregarRecordatorio
) { saveSales(listOf(it) + sales); showSale = false; vozInicial = null; suggestFor = it; exitoVisible = true }
if (showVoz) VozGlobalSheet(
    onCerrar = { showVoz = false },
    onVenta = { texto -> showVoz = false; vozInicial = texto; showSale = true },
    onAbrir = { destino ->
        showVoz = false
        when (destino) {
            "clientes" -> showClientes = true
            "cierre" -> { selectedTab = 1; menuAction = "cierre" }
            "catalogo" -> { selectedTab = 1; menuAction = "catalogo" }
            "ventas" -> { selectedTab = 1; menuAction = null }
            "ajustes" -> showAjustes = true
        }
    }
)
if (showTraspaso) TraspasoRapido { showTraspaso = false }
suggestFor?.let { sale -> SugerirProductos(sale) { suggestFor = null } }
if (showExtrasSheet) {
ModalBottomSheet(
onDismissRequest = { showExtrasSheet = false; notasBusqueda = null },
sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
containerColor = MaterialTheme.colorScheme.surface
) {
ExtraToolsSheet(prefs = prefs, roundingStep = roundingStep, toolInicial = if (notasBusqueda != null) 2 else 0, notasQueryInicial = notasBusqueda)
}
}
}
}
}
if (exitoVisible) ExitoVenta { exitoVisible = false }
}

/** Cinta fina, de ancho completo, que avisa que la app está en modo demostración */
@Composable
internal fun CintaDemo(onSalir: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp)
                .heightIn(min = 30.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
"Modo demo · datos de prueba",
fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(
onClick = onSalir,
contentPadding = PaddingValues(horizontal = 10.dp)
) {
Text(
"Salir",
fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }
    }
}

