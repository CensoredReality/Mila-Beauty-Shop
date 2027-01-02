package com.minegociobelleza

import android.content.SharedPreferences
import android.widget.Toast

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun num(s: String) = MoneyHelper.parse(s) ?: BigDecimal.ZERO
private fun plain(v: BigDecimal) = v.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

/** Monto que ve el usuario: siempre dos decimales y separador de miles */
internal fun montoVisible(v: BigDecimal): String = conMiles(v.setScale(2, RoundingMode.HALF_UP).toPlainString())

// Las ventas anteriores a este cambio no tienen paidUsd/paidCup: cuentan como USD
private fun usdOf(s: LocalSale) = if (s.paidUsd.isEmpty() && s.paidCup.isEmpty() && s.otherAmt.isEmpty()) num(s.amountUsd) else num(s.paidUsd)

/** Lo que entró de verdad en cada moneda */
internal fun cobrado(list: List<LocalSale>, abonos: List<AbonoDeuda> = emptyList()): String {
    val paid = list.filter { it.isPaid }
    val abonosValidos = abonos.filter { abono ->
        if (abono.saleId == 0L) true
        else {
            val venta = paid.firstOrNull { it.id == abono.saleId }
            // Si la venta ya pagada aporta dinero, el abono está representado por ella.
            // Si aporta 0 (saldada con parcial inicial o abono final), el abono se cuenta.
            venta == null || usdOf(venta).signum() <= 0
        }
    }
    val usd = paid.fold(BigDecimal.ZERO) { a, s -> a.add(usdOf(s)) } +
        abonosValidos.filter { it.moneda == "USD" }.fold(BigDecimal.ZERO) { a, x -> a.add(MoneyHelper.parse(x.monto) ?: BigDecimal.ZERO) }
    val cup = paid.fold(BigDecimal.ZERO) { a, s -> a.add(num(s.paidCup)).subtract(num(s.vueltoCup)) } +
        abonosValidos.filter { it.moneda == "CUP" }.fold(BigDecimal.ZERO) { a, x -> a.add(MoneyHelper.parse(x.monto) ?: BigDecimal.ZERO) }
    val others = (paid.filter { it.otherAmt.isNotEmpty() }.groupBy { it.otherCur }.map { (cur, l) ->
        " + ${montoVisible(l.fold(BigDecimal.ZERO) { a, s -> a.add(num(s.otherAmt)) })} $cur"
    } + abonosValidos.filter { it.moneda != "USD" && it.moneda != "CUP" }.groupBy { it.moneda }.map { (cur, l) ->
        " + ${montoVisible(l.fold(BigDecimal.ZERO) { a, x -> a.add(MoneyHelper.parse(x.monto) ?: BigDecimal.ZERO) })} $cur"
    }).joinToString("")
    val sign = if (cup.signum() < 0) "−" else "+"
    return "${montoVisible(usd)} USD $sign ${montoVisible(cup.abs())} CUP$others"
}

fun detalleCobro(sale: LocalSale): String =
    if (sale.isPaid) cobrado(listOf(sale)) else {
        val usd = num(sale.paidUsd)
        val cup = num(sale.paidCup)
        val otro = num(sale.otherAmt)
        val cur = sale.otherCur.trim()
        val partes = mutableListOf<String>()
        if (usd.signum() > 0) partes += "${montoVisible(usd)} USD"
        if (cup.signum() > 0) partes += "${montoVisible(cup)} CUP"
        if (otro.signum() > 0 && cur.isNotEmpty()) partes += "${montoVisible(otro)} $cur"
        if (partes.isEmpty()) "Pendiente · ${montoVisible(num(sale.amountUsd))} USD"
        else "Pendiente · ${partes.joinToString(" + ")}"
    }

/** Total en USD, con la tasa que había al hacer cada venta */
internal fun totalUsd(list: List<LocalSale>, abonos: List<AbonoDeuda> = emptyList()): BigDecimal =
    list.filter { it.isPaid }.fold(BigDecimal.ZERO) { a, s -> a.add(num(s.amountUsd)) } +
        abonos.filter { abono ->
            val paid = list.filter { it.isPaid }
            if (abono.saleId == 0L) true
            else {
                val venta = paid.firstOrNull { it.id == abono.saleId }
                venta == null || num(venta.amountUsd).signum() <= 0
            }
        }
            .fold(BigDecimal.ZERO) { a, x -> a.add(MoneyHelper.parse(x.montoUsd) ?: BigDecimal.ZERO) }

fun equivalente(list: List<LocalSale>): String = "≈ ${montoVisible(totalUsd(list))} USD en total"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NuevaVenta(
    rate: BigDecimal,
    onDismiss: () -> Unit,
    existing: LocalSale? = null,
    onRecordatorio: ((LocalReminder) -> Unit)? = null,
    onSave: (LocalSale) -> Unit
) {
    val ctx0 = LocalContext.current
    val prefs = remember { Demo.prefs(ctx0) }
    val focusManager = LocalFocusManager.current
    // Borrador invisible: solo al crear una venta nueva, nunca al editar una guardada
    val borrador = remember(existing?.id) { if (existing == null) leerBorrador(prefs) else null }
    val oldUsd = existing?.let { plain(usdOf(it)) }?.takeIf { it != "0" } ?: ""
    val oldCup = existing?.paidCup?.takeIf { it != "0" } ?: ""
    val oldOther = existing?.otherAmt ?: ""
    var mode by remember { mutableStateOf(borrador?.mode ?: when {
        oldOther.isNotEmpty() -> "Otra"
        oldUsd.isNotEmpty() && oldCup.isNotEmpty() -> "Mixto"
        oldCup.isNotEmpty() -> "CUP"
        else -> "USD"
    }) }
    var client by remember { mutableStateOf(borrador?.client ?: existing?.client?.takeIf { it != "Cliente" } ?: "") }
    var product by remember { mutableStateOf(borrador?.product ?: existing?.product?.takeIf { it != "Venta" } ?: "") }
    var productExpanded by remember { mutableStateOf(false) }
    var usdText by remember { mutableStateOf(borrador?.usd ?: oldUsd) }
    var cupText by remember { mutableStateOf(borrador?.cup ?: oldCup) }
    var catalogOpen by remember { mutableStateOf(false) }
    var borradorRestaurado by remember { mutableStateOf(borrador != null) }
    var showQr by remember { mutableStateOf(false) }
    // Firma del aviso de cobro repetido que el usuario ya dio por bueno
    var duplicadoIgnorado by remember { mutableStateOf("") }
    // La sugerencia se oculta en esta hoja cuando se usa o se dice «Ahora no»
    var sugerenciaOculta by remember { mutableStateOf(false) }
    // El producto habitual se calla por sesión al decir «Ahora no»; al cambiar de cliente vuelve a mirar
    var habitoOculto by remember(client) { mutableStateOf(false) }
    val products by AppDatabase.get(ctx0).products().observeAll().collectAsState(initial = emptyList())
    val sales by AppDatabase.get(ctx0).sales().observeAll().collectAsState(initial = emptyList())
    val clientesAgenda by AppDatabase.get(ctx0).clientes().observeAll().collectAsState(initial = emptyList())
    val scopeCliente = rememberCoroutineScope()
    var impresionPendiente by remember { mutableStateOf<String?>(null) }
    var mostrarSelectorImpresora by remember { mutableStateOf(false) }
    val btPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { concedido ->
        val texto = impresionPendiente
        impresionPendiente = null
        if (concedido && texto != null) {
            scopeCliente.launch {
                val r = imprimirTicketBluetooth(ctx0, texto)
                android.widget.Toast.makeText(
                    ctx0,
                    if (r.isSuccess) "Impreso ✓" else "No se pudo imprimir: ${r.exceptionOrNull()?.message}",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        } else if (!concedido) {
            android.widget.Toast.makeText(ctx0, "Permiso de Bluetooth denegado", android.widget.Toast.LENGTH_LONG).show()
        }
    }
    var lineasJson by remember { mutableStateOf(borrador?.lines ?: existing?.lines ?: "") }
    var catalogAmountsLocked by remember {
        mutableStateOf((borrador?.lines ?: existing?.lines)?.isNotBlank() == true)
    }
    var showAnomaly by remember { mutableStateOf(false) }
    var anomalyMessage by remember { mutableStateOf("") }
    var cestaLista by remember(existing?.id) { mutableStateOf(false) }
    LaunchedEffect(existing?.id, products) {
        if (!cestaLista) {
            CestaVenta.limpiar()
            if (existing == null || existing.lines.isBlank() || products.isNotEmpty()) {
                if (existing != null) CestaVenta.cargar(parseLineas(existing.lines), products)
                cestaLista = true
            }
        }
    }
    DisposableEffect(existing?.id) { onDispose { CestaVenta.limpiar() } }
    var wholesale by remember { mutableStateOf(borrador?.wholesale ?: existing?.wholesale ?: false) }
    var cur by remember { mutableStateOf(
        borrador?.cur?.takeIf { it.isNotBlank() }
            ?: existing?.otherCur?.takeIf { it.isNotEmpty() }
            ?: prefs.getString("otra_nombre", "EUR") ?: "EUR"
    ) }
    var curText by remember { mutableStateOf(borrador?.curText ?: oldOther) }
    var curRate by remember { mutableStateOf(borrador?.curRate ?: prefs.getString("otra_tasa", "") ?: "") }
    var plus by remember { mutableStateOf(borrador?.plus ?: if (oldOther.isEmpty()) "" else if (oldUsd.isNotEmpty()) "USD" else if (oldCup.isNotEmpty()) "CUP" else "") } // "", "USD" o "CUP"
    val otra = mode == "Otra"
    var viaUsd by remember { mutableStateOf(borrador?.viaUsd ?: existing?.viaUsd ?: "") }
    var viaCup by remember { mutableStateOf(borrador?.viaCup ?: existing?.viaCup ?: "") }
    var viaOther by remember { mutableStateOf(borrador?.viaOther ?: existing?.viaOther ?: "") }
    // Fiado: la venta queda como no cobrada y se suma a la deuda del cliente
    var fiado by remember(existing?.id) { mutableStateOf(existing?.let { !it.isPaid } ?: false) }
    // Pago parcial del cliente cuando la venta queda fiada: se resta del total para saber la deuda real
    var abonoText by remember(existing?.id) { mutableStateOf("") }
    // Moneda del pago parcial: USD, CUP u otra
    var abonoMoneda by remember(existing?.id) { mutableStateOf("USD") }
    // Recordatorio de cobro: al guardar una venta fiada nueva se crea en Alarmas
    var recordatorioTipo by remember(existing?.id) { mutableStateOf("manana") } // manana, 3dias, otra, ninguno
    var recordatorioCal by remember(existing?.id) {
        mutableStateOf(Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
        })
    }
    val recordatorioFmt = remember { SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale("es", "CU")) }
    fun elegirFechaRecordatorio() {
        val ahora = Calendar.getInstance()
        DatePickerDialog(ctx0, { _, y, m, d ->
            val c = Calendar.getInstance().apply {
                set(Calendar.YEAR, y); set(Calendar.MONTH, m); set(Calendar.DAY_OF_MONTH, d)
                set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
            }
            TimePickerDialog(ctx0, { _, h, min ->
                c.set(Calendar.HOUR_OF_DAY, h); c.set(Calendar.MINUTE, min); c.set(Calendar.SECOND, 0)
                recordatorioCal = c
                recordatorioTipo = "otra"
            }, 9, 0, false).show()
        }, ahora.get(Calendar.YEAR), ahora.get(Calendar.MONTH), ahora.get(Calendar.DAY_OF_MONTH)).show()
    }
    fun recordatorioCuando(tipo: String, otra: Calendar): Calendar? = when (tipo) {
        "manana" -> Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        "3dias" -> Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 3)
            set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        "otra" -> otra
        else -> null
    }

    // El borrador se guarda solo, con una pausa corta para no escribir en cada tecla
    LaunchedEffect(
        mode, client, product, usdText, cupText, cur, curText, curRate, plus,
        viaUsd, viaCup, viaOther, wholesale, lineasJson
    ) {
        if (existing != null) return@LaunchedEffect
        delay(400)
        guardarBorrador(
            prefs,
            BorradorVenta(
                mode = mode, client = client, product = product, usd = usdText, cup = cupText,
                cur = cur, curText = curText, curRate = curRate, plus = plus,
                viaUsd = viaUsd, viaCup = viaCup, viaOther = viaOther,
                wholesale = wholesale, lines = lineasJson
            )
        )
    }
    val cards = remember {
        tarjetasGuardadas(prefs).map { it.name }
    }
    val usd = if (mode == "USD" || mode == "Mixto" || (otra && plus == "USD")) num(usdText) else BigDecimal.ZERO
    val cup = if (mode == "CUP" || mode == "Mixto" || (otra && plus == "CUP")) num(cupText) else BigDecimal.ZERO
    val other = if (otra) num(curText) else BigDecimal.ZERO
    var intentoGuardar by remember { mutableStateOf(false) }
    val valid = when (mode) {
        "USD" -> usd.signum() > 0
        "CUP" -> cup.signum() > 0
        "Mixto" -> usd.signum() > 0 && cup.signum() > 0
        else -> cur.isNotBlank() && other.signum() > 0 && num(curRate).signum() > 0 &&
            (plus != "USD" || usd.signum() > 0) && (plus != "CUP" || cup.signum() > 0)
    } && (!fiado || !esClienteGenerico(client))

    @Composable
    fun monto(
        value: String,
        label: String,
        readOnly: Boolean = false,
        onChange: (String) -> Unit
    ) = AmountInput(
        value, onChange, label = label,
        modifier = Modifier.fillMaxWidth(),
        readOnly = readOnly
    )

    @Composable
    fun pago(selected: String, onChange: (String) -> Unit) {
        val options = (listOf("") + cards.ifEmpty { listOf("Transferencia") } + selected).distinct()
        LazyRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            items(options) { o ->
                FilterChip(selected = selected == o, onClick = { onChange(o) },
                    label = { Text(if (o == "") "Efectivo" else if (o == "Transferencia") o else "💳 $o") })
            }
        }
    }

    val ctx = LocalContext.current
    fun datosTicket(): List<String> {
        val pagos = listOfNotNull(
            usd.takeIf { it.signum() > 0 }?.let { "${catalogMoney(it)} USD · ${pagoTexto(viaUsd)}" },
            cup.takeIf { it.signum() > 0 }?.let { "${catalogMoney(it)} CUP · ${pagoTexto(viaCup)}" },
            other.takeIf { it.signum() > 0 }?.let { "${catalogMoney(it)} $cur · ${pagoTexto(viaOther)}" }
        )
        return ticketLineas(
            ctx, client, product, parseLineas(lineasJson), pagos,
            "",
            if (usd.signum() > 0) catalogMoney(usd) else "",
            if (cup.signum() > 0) catalogMoney(cup) else ""
        )
    }

    if (catalogOpen) SelectorCatalogo(rate, wholesale, { catalogOpen = false }) { names, usdAmt, cupAmt, _, lj ->
        product = names
        lineasJson = lj
        if (mode == "Mixto") {
            usdText = ""
            cupText = ""
            catalogAmountsLocked = false
        } else {
            if (usdAmt.isNotEmpty()) usdText = usdAmt
            if (cupAmt.isNotEmpty()) cupText = cupAmt
            catalogAmountsLocked = usdAmt.isNotEmpty() || cupAmt.isNotEmpty()
        }
        catalogOpen = false
    }

    val roundingStep = prefs.getInt("rounding", 10)
    val otherCupPreview = if (otra) other.multiply(num(curRate)) else BigDecimal.ZERO
    val totalUsdPreview = if (rate.signum() > 0) usd.add(cup.add(otherCupPreview).divide(rate, 2, RoundingMode.HALF_UP)) else BigDecimal.ZERO
    val hayMontos = usd.signum() > 0 || cup.signum() > 0 || other.signum() > 0

    // Aviso de cobro repetido: se calcula mientras escribes y nunca bloquea el guardado.
    // Al editar una venta guardada no se muestra: la propia venta aparecería como repetida.
    val firmaDuplicado = "$product\u0000$usdText\u0000$cupText\u0000$curText"
    val casiDuplicado = remember(firmaDuplicado, totalUsdPreview, valid, existing?.id, duplicadoIgnorado, sales) {
        if (!valid || existing != null || duplicadoIgnorado == firmaDuplicado) null
        else esCasiDuplicado(totalUsdPreview, product, sales)
    }

    // Clientes con memoria: chips con los nombres que empiezan por lo escrito
    val sugerenciasCliente = remember(client, clientesAgenda, sales) {
        sugerenciasDeClientes(client, clientesAgenda, sales)
    }

    // Fiado: avisa cuánto debe el cliente, sin bloquear la venta
    val limiteCliente = remember(client, clientesAgenda) {
        clientesAgenda.firstOrNull { it.nombreNorm == normCliente(client) }?.limiteUsd
    }
    val avisoDeFiado = remember(client, sales, limiteCliente, existing?.id) {
        if (existing != null) null else avisoFiado(client, sales, limiteCliente)
    }

    // Sugerencias inteligentes: se apagan en Ajustes y se callan 14 días tras «Ahora no»
    var sugerenciasActivas by remember { mutableStateOf(habitosActivos(prefs)) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == CLAVE_HABITOS || key == null) sugerenciasActivas = habitosActivos(prefs)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val sugerencia = remember(sales, sugerenciaOculta, existing?.id, sugerenciasActivas) {
        if (!sugerenciasActivas || existing != null || sugerenciaOculta || sugerenciaSilenciada(prefs)) null
        else sugerenciaDeCobro(sales)
    }
    // Producto habitual del cliente: solo con el cliente escrito y el producto vacío
    val sugerenciaProducto = remember(
        client, product, lineasJson, sales, habitoOculto, existing?.id, sugerenciasActivas, wholesale
    ) {
        if (!sugerenciasActivas || existing != null || habitoOculto || wholesale) null
        else if (product.isNotBlank() || lineasJson.isNotBlank()) null
        else if (habitoSilenciado(prefs, TIPO_HABITO_PRODUCTO)) null
        else productoHabitualDeCliente(client, sales)
    }

    val doSave: () -> Unit = doSave@{
        if (rate.signum() <= 0) {
            Toast.makeText(ctx, "Configura una tasa de cambio mayor que cero para guardar la venta.", Toast.LENGTH_LONG).show()
            vibrarError(ctx)
            return@doSave
        }
        vibrarOk(ctx)
        limpiarBorrador(prefs)
        borradorRestaurado = false
        val otherCup = if (otra) other.multiply(num(curRate)) else BigDecimal.ZERO
        val totalUsdVenta = if (rate.signum() > 0) usd.add(cup.add(otherCup).divide(rate, 2, RoundingMode.HALF_UP)) else BigDecimal.ZERO
        if (otra) prefs.edit().putString("otra_nombre", cur.trim()).putString("otra_tasa", curRate).apply()
        val abono = if (fiado) (MoneyHelper.parse(abonoText) ?: BigDecimal.ZERO) else BigDecimal.ZERO
        // Conversión del parcial a USD con la tasa real; si no se puede convertir, no se guarda
        val abonoUsd = if (fiado && abono.signum() > 0) {
            when (abonoMoneda) {
                "CUP" -> if (rate.signum() > 0) abono.divide(rate, 4, RoundingMode.HALF_UP) else BigDecimal.ZERO
                "USD" -> abono
                else -> if (num(curRate).signum() > 0 && rate.signum() > 0)
                    abono.multiply(num(curRate)).divide(rate, 4, RoundingMode.HALF_UP) else BigDecimal.ZERO
            }
        } else BigDecimal.ZERO
        // El pago parcial se resta del monto en la moneda elegida (sin clamp silencioso)
        var paidUsdVal = usd
        var paidCupVal = cup
        var otherAmtVal = other
        if (fiado && abono.signum() > 0) {
            when (abonoMoneda) {
                "CUP" -> paidCupVal = cup.subtract(abono)
                "USD" -> paidUsdVal = usd.subtract(abono)
                else -> otherAmtVal = other.subtract(abono)
            }
            if (paidUsdVal.signum() < 0) paidUsdVal = BigDecimal.ZERO
            if (paidCupVal.signum() < 0) paidCupVal = BigDecimal.ZERO
            if (otherAmtVal.signum() < 0) otherAmtVal = BigDecimal.ZERO
        }
        // Lo que queda por cobrar en USD equivalente
        val otherCupVal = if (otra) otherAmtVal.multiply(num(curRate)) else BigDecimal.ZERO
        val remainingUsd = if (rate.signum() > 0)
            paidUsdVal.add(paidCupVal.add(otherCupVal).divide(rate, 2, RoundingMode.HALF_UP))
        else BigDecimal.ZERO
        val remainingFinal = if (remainingUsd.signum() < 0) BigDecimal.ZERO else remainingUsd
        val same = existing != null && plain(usd) == plain(num(oldUsd)) && plain(cup) == plain(num(oldCup)) &&
            plain(other) == plain(num(oldOther))
        val ventaId = existing?.id ?: System.currentTimeMillis()
        onSave(LocalSale(
            id = ventaId,
            client = client.trim().ifBlank { "Cliente" },
            product = product.trim().ifBlank { "Venta" },
            wholesale = wholesale,
            lines = lineasJson,
            amountUsd = if (same) existing!!.amountUsd else remainingFinal.setScale(2, RoundingMode.HALF_UP).toPlainString(),
            dateKey = existing?.dateKey ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
            isPaid = !fiado || remainingFinal.signum() <= 0,
            vueltoCup = if (same) (existing?.vueltoCup ?: "") else "",
            paidUsd = plain(paidUsdVal),
            paidCup = plain(paidCupVal),
            otherCur = if (otra) cur.trim() else "",
            otherAmt = if (otra) plain(otherAmtVal) else "",
            viaUsd = if (usd.signum() > 0) viaUsd else "",
            viaCup = if (cup.signum() > 0) viaCup else "",
            viaOther = if (otra) viaOther else ""
        ))
        // Abono inicial de una venta fiada: se registra como dinero recibido hoy
        if (fiado && abono.signum() > 0 && abonoUsd.signum() > 0) {
            val monedaAbono = if (abonoMoneda == "USD" || abonoMoneda == "CUP") abonoMoneda
                else cur.trim().ifBlank { abonoMoneda }
            val abonoObj = AbonoDeuda(
                id = System.currentTimeMillis(),
                saleId = ventaId,
                cliente = client.trim().ifBlank { "Cliente" },
                fecha = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
                monto = plain(abono),
                moneda = monedaAbono,
                montoUsd = plain(abonoUsd),
                ts = System.currentTimeMillis()
            )
            val listaAbonos = leerAbonos(prefs) + abonoObj
            prefs.edit().putString(CLAVE_ABONOS, abonosAJson(listaAbonos)).apply()
        }
        // Deuda nueva: se crea el recordatorio de cobro para la pestaña Alarmas
        val esVentaNueva = existing == null || sales.none { it.id == existing.id }
        if (fiado && esVentaNueva && !esClienteGenerico(client) && onRecordatorio != null) {
            val cuando = recordatorioCuando(recordatorioTipo, recordatorioCal)
            if (cuando != null && cuando.timeInMillis > System.currentTimeMillis()) {
                onRecordatorio(
                    recordatorioCobro(
                        id = System.currentTimeMillis(),
                        cliente = client,
                        montoUsd = montoUsd(remainingFinal.setScale(2, RoundingMode.HALF_UP)),
                        cuando = cuando,
                        saleId = ventaId
                    )
                )
            }
        }
        // La agenda recuerda al cliente para la próxima venta
        if (!esClienteGenerico(client)) {
            val nombre = client.trim()
            scopeCliente.launch { runCatching { recordarCliente(AppDatabase.get(ctx0), nombre) } }
        }
    }

    // Guarda con los mismos avisos de siempre. El cobro repetido solo informa:
    // ya se ve en el banner y no frena la venta.
    fun intentarGuardar() {
        val hist = montosRecientes(sales, 30)
        val totalUsd = if (rate.signum() > 0) usd.add(cup.add(if (otra) other.multiply(num(curRate)) else BigDecimal.ZERO).divide(rate, 2, RoundingMode.HALF_UP)) else BigDecimal.ZERO
        var anomalo = false
        var msg = ""
        if (totalUsd.signum() > 0 && esAnomaloMonto(totalUsd, hist)) {
            anomalo = true
            msg = "¿Seguro que son ${catalogMoney(totalUsd)} USD?"
        }
        if (!anomalo && otra && curRate.isNotBlank()) {
            val tasa = MoneyHelper.parse(curRate)
            if (tasa != null) {
                val histT = tasasRecientes(prefs, 30)
                if (esAnomaloTasa(tasa, histT, MoneyHelper.parse(prefs.getString("rate", "") ?: ""))) {
                    anomalo = true
                    msg = "¿Seguro que son ${catalogMoney(tasa)} CUP por $cur?"
                }
            }
        }
        if (anomalo) {
            anomalyMessage = msg
            showAnomaly = true
        } else {
            doSave()
        }
    }

    VendiSheet(
        title = if (existing == null) "Nueva venta" else "Editar venta",
        onDismiss = onDismiss,
        primaryAction = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { focusManager.clearFocus(); limpiarBorrador(prefs); onDismiss() },
                    modifier = Modifier.weight(1f)
                ) { Text("Cancelar") }
                PrimaryActionButton(
                    text = "Guardar",
                    modifier = Modifier.weight(1.5f),
                    onClick = { focusManager.clearFocus(); intentoGuardar = true; if (valid) intentarGuardar() else vibrarError(ctx) }
                )
            }
        }
    ) {
        Column(Modifier.fillMaxWidth().privacidadBlur(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Solo con el formulario vacío: nunca cambia lo que ya escribiste
                val formularioVacio = product.isBlank() && !hayMontos && lineasJson.isBlank()
                val sug = sugerencia
                AvisoAnimado(visible = sug != null && casiDuplicado == null && formularioVacio) {
                    val s = sug ?: return@AvisoAnimado
                    AvisoSugerencia(
                        detalle = "Como tus últimas ventas · ${s.detalle} · según tus últimos cobros",
                        onUsar = {
                            mode = s.mode
                            if (s.viaUsd.isNotBlank()) viaUsd = s.viaUsd
                            if (s.viaCup.isNotBlank()) viaCup = s.viaCup
                            sugerenciaOculta = true
                        },
                        onAhoraNo = {
                            silenciarSugerencia(prefs)
                            sugerenciaOculta = true
                        }
                    )
                }
                AvisoAnimado(visible = casiDuplicado != null) {
                    val montoTexto = catalogMoney(totalUsdPreview)
                    AvisoDuplicado(
                        detalle = if (product.isBlank())
                            "Ya hay un cobro de $montoTexto USD hace menos de 3 minutos."
                        else
                            "Ya hay un cobro de $montoTexto USD por «${product.trim()}» hace menos de 3 minutos.",
                        onOtroCliente = {
                            duplicadoIgnorado = firmaDuplicado
                            intentarGuardar()
                        },
                        onSeguirRevisando = { duplicadoIgnorado = firmaDuplicado }
                    )
                }
                SeccionVenta("Cobro") {
                    // Si no caben en una línea, bajan a la siguiente en vez de cortarse
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("USD", "CUP", "Mixto", "Otra").forEach { m ->
                            FilterChip(selected = mode == m, onClick = {
                                if (m == "Mixto" && mode != "Mixto") {
                                    usdText = ""
                                    cupText = ""
                                    catalogAmountsLocked = false
                                }
                                mode = m
                            }, label = { Text(m) })
                        }
                    }
                    if (mode == "Mixto") {
                        Text(
                            "En modo mixto, introduce cuánto se paga en cada moneda; los precios del catálogo no se copian automáticamente.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (borradorRestaurado) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Continuaste tu borrador",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                limpiarBorrador(prefs)
                                borradorRestaurado = false
                                mode = "USD"
                                client = ""
                                product = ""
                                usdText = ""
                                cupText = ""
                                curText = ""
                                lineasJson = ""
                                wholesale = false
                                catalogAmountsLocked = false
                                abonoText = ""
                                abonoMoneda = "USD"
                            }) { Text("Empezar de cero", fontSize = 12.sp) }
                        }
                    }
                    if (otra) {
                        AmountInput(cur, { cur = it.uppercase().take(8) }, label = "Moneda (EUR, MLC…)", keyboardType = KeyboardType.Text, modifier = Modifier.fillMaxWidth())
                        monto(curText, "Cantidad en $cur") { curText = it }
                        monto(curRate, "Tasa: 1 $cur = ¿cuántos CUP?") { curRate = it }
                        pago(viaOther) { viaOther = it }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("" to "Solo", "USD" to "+ USD", "CUP" to "+ CUP").forEach { (v, t) ->
                                FilterChip(selected = plus == v, onClick = { plus = v }, label = { Text(t) })
                            }
                        }
                    }
                    if (mode == "USD" || mode == "Mixto" || (otra && plus == "USD")) {
                        monto(usdText, "Cantidad en USD", readOnly = catalogAmountsLocked) { usdText = it }
                        if (!catalogAmountsLocked) ChipRedondeo(usdText, "USD", onAplicar = { usdText = it })
                        pago(viaUsd) { viaUsd = it }
                    }
                    if (mode == "CUP" || mode == "Mixto" || (otra && plus == "CUP")) {
                        monto(cupText, "Cantidad en CUP", readOnly = catalogAmountsLocked) { cupText = it }
                        if (!catalogAmountsLocked) ChipRedondeo(cupText, "CUP", onAplicar = { cupText = it })
                        pago(viaCup) { viaCup = it }
                    }
                    val tieneQr = remember(prefs) { tarjetasGuardadas(prefs).any { it.qr.isNotEmpty() } }
                    if (tieneQr) {
                        OutlinedButton(
                            onClick = { showQr = true },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Mostrar QR para cobrar") }
                    }
                    if (hayMontos) {
                        Text(
                            "Tasa 1 USD = ${rate.stripTrailingZeros().toPlainString()} CUP · Redondeo: ${if (roundingStep <= 1) "Exacto" else "$roundingStep CUP"} · Total\u00A0≈\u00A0${totalUsdPreview.setScale(2, RoundingMode.HALF_UP).toPlainString()} USD",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                    }
                    if (intentoGuardar && !valid) Text(
                        when (mode) {
                            "Mixto" -> "Escribe las dos cantidades para guardar."
                            "Otra" -> "Completa moneda, cantidad y tasa para guardar."
                            "USD" -> "Escribe la cantidad en USD para guardar."
                            else -> "Escribe la cantidad en CUP para guardar."
                        },
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
                SeccionVenta("Productos") {
                    val sugProducto = sugerenciaProducto
                    AvisoAnimado(visible = sugProducto != null) {
                        val sp = sugProducto ?: return@AvisoAnimado
                        AvisoSugerencia(
                            detalle = "Suele llevar ${sp.producto} · ${sp.detalle} · según tus últimos cobros",
                            onUsar = { product = sp.producto },
                            onAhoraNo = {
                                silenciarHabito(prefs, TIPO_HABITO_PRODUCTO)
                                habitoOculto = true
                            }
                        )
                    }
                    OutlinedButton(
                        onClick = { catalogOpen = true },
                        enabled = cestaLista,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Catálogo de productos") }
                    AmountInput(
                        value = product,
                        onValueChange = { if (!wholesale) product = it },
                        label = "Producto (opcional)",
                        keyboardType = KeyboardType.Text,
                        singleLine = false,
                        minLines = 1,
                        maxLines = if (productExpanded) Int.MAX_VALUE else 3,
                        readOnly = wholesale,
                        trailingIcon = {
                            if (product.isNotBlank()) {
                                IconButton(onClick = { productExpanded = !productExpanded }) {
                                    Icon(
                                        if (productExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                        contentDescription = if (productExpanded) "Contraer productos" else "Expandir productos"
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                SeccionVenta("Cliente y condiciones") {
                    AmountInput(
                        client, { client = it },
                        label = "Cliente (opcional)",
                        keyboardType = KeyboardType.Text,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (sugerenciasCliente.isNotEmpty()) {
                        LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                            items(sugerenciasCliente) { nombre ->
                                FilterChip(
                                    selected = false,
                                    onClick = { client = nombre },
                                    label = { Text(nombre, maxLines = 1) }
                                )
                            }
                        }
                    }
                    FiadoToggle(
                        checked = fiado,
                        onCheckedChange = { fiado = it },
                        faltaNombre = fiado && esClienteGenerico(client)
                    )
                    if (fiado) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("USD", "CUP").plus(if (otra) listOf(cur.trim().ifBlank { "Otra" }) else emptyList()).forEach { c ->
                                FilterChip(selected = abonoMoneda == c, onClick = { abonoMoneda = c }, label = { Text(c) })
                            }
                        }
                        monto(abonoText, "Pago parcial (cuánto pagó en parte)") { abonoText = it }
                        Text(
                            "Si el cliente pagó algo, escríbelo y la deuda será el total menos ese monto. Si lo dejas en blanco, la deuda es el total del monto. La moneda del pago parcial puede ser USD, CUP u otra.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        // Solo en ventas fiadas nuevas: el aviso queda en la lista de Alarmas
                        if (existing == null || sales.none { it.id == existing.id }) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Recordatorio de cobro", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    FilterChip(selected = recordatorioTipo == "manana", onClick = { recordatorioTipo = "manana" }, label = { Text("Mañana 9:00") })
                                    FilterChip(selected = recordatorioTipo == "3dias", onClick = { recordatorioTipo = "3dias" }, label = { Text("En 3 días") })
                                    FilterChip(selected = recordatorioTipo == "otra", onClick = { elegirFechaRecordatorio() }, label = { Text("Otra fecha…") })
                                    FilterChip(selected = recordatorioTipo == "ninguno", onClick = { recordatorioTipo = "ninguno" }, label = { Text("Sin recordatorio") })
                                }
                                recordatorioCuando(recordatorioTipo, recordatorioCal)?.let { cuando ->
                                    Text(
                                        "Aviso: ${sinCortarHora(recordatorioFmt.format(cuando.time))} · se guarda en Alarmas",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    AvisoAnimado(visible = avisoDeFiado != null) {
                        val aviso = avisoDeFiado ?: return@AvisoAnimado
                        AvisoFiado(aviso)
                    }
                    MayoristaToggle(checked = wholesale, onCheckedChange = { wholesale = it })
                }
                // Bloque secundario compacto: compartir el ticket sin quitar la función
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Compartir ticket",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { compartirTicketTexto(ctx, datosTicket()) },
                            enabled = product.isNotBlank() || usd.signum() > 0 || cup.signum() > 0,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Compartir ticket como texto", fontSize = 13.sp) }
                        OutlinedButton(
                            onClick = { compartirTicketImagen(ctx, datosTicket()) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Compartir imagen del ticket", fontSize = 13.sp) }
                        OutlinedButton(
                            onClick = {
                                val tienePermiso = tienePermisoBluetooth(ctx)
                                val texto = datosTicket().joinToString("\n")
                                if (!tienePermiso) {
                                    impresionPendiente = texto
                                    btPermissionLauncher.launch(android.Manifest.permission.BLUETOOTH_CONNECT)
                                } else {
                                    scopeCliente.launch {
                                        val r = imprimirTicketBluetooth(ctx, texto)
                                        android.widget.Toast.makeText(
                                            ctx,
                                            if (r.isSuccess) "Impreso ✓" else "No se pudo imprimir: ${r.exceptionOrNull()?.message}",
                                            android.widget.Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            },
                            enabled = product.isNotBlank() || usd.signum() > 0 || cup.signum() > 0,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.fillMaxWidth().semantics {
                                stateDescription = if (product.isNotBlank() || usd.signum() > 0 || cup.signum() > 0) "Disponible" else "Completa producto o monto"
                            }
                        ) { Text("Imprimir ticket por Bluetooth", fontSize = 13.sp) }
                        OutlinedButton(
                            onClick = { mostrarSelectorImpresora = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Seleccionar impresora Bluetooth", fontSize = 13.sp) }
                        OutlinedButton(
                            onClick = {
                                val tienePermiso = tienePermisoBluetooth(ctx)
                                val texto = textoTicketPrueba()
                                if (!tienePermiso) {
                                    impresionPendiente = texto
                                    btPermissionLauncher.launch(android.Manifest.permission.BLUETOOTH_CONNECT)
                                } else {
                                    scopeCliente.launch {
                                        val r = imprimirTicketBluetooth(ctx, texto)
                                        android.widget.Toast.makeText(
                                            ctx,
                                            if (r.isSuccess) "Prueba impresa ✓" else "No se pudo imprimir: ${r.exceptionOrNull()?.message}",
                                            android.widget.Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            },
                            enabled = printerMacGuardada(ctx) != null,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.fillMaxWidth().semantics {
                                stateDescription = if (printerMacGuardada(ctx) != null) "Disponible" else "Selecciona una impresora primero"
                            }
                        ) { Text("Ticket de prueba", fontSize = 13.sp) }
                    }
                }
        }
    }
    if (showQr) DialogoQrCobro(prefs) { showQr = false }
    if (mostrarSelectorImpresora) {
        val dispositivos = if (tienePermisoBluetooth(ctx)) impresorasVinculadas(ctx) else emptyList()
        AlertDialog(
            onDismissRequest = { mostrarSelectorImpresora = false },
            title = { Text("Seleccionar impresora") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!tienePermisoBluetooth(ctx)) {
                        Text("Concede el permiso de Bluetooth para listar las impresoras.", fontSize = 13.sp)
                    } else if (dispositivos.isEmpty()) {
                        Text("No hay impresoras Bluetooth vinculadas.", fontSize = 13.sp)
                    } else {
                        dispositivos.forEach { d ->
                            val nombre = runCatching { d.name }.getOrNull().orEmpty().ifBlank { "Sin nombre" }
                            OutlinedButton(
                                onClick = {
                                    guardarPrinterMac(ctx, d.address)
                                    mostrarSelectorImpresora = false
                                    android.widget.Toast.makeText(ctx, "Impresora guardada", android.widget.Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.fillMaxWidth()) {
                                    Text(nombre, fontSize = 13.sp)
                                    Text(d.address, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    if (printerMacGuardada(ctx) != null) {
                        TextButton(onClick = { olvidarPrinterMac(ctx); mostrarSelectorImpresora = false }) {
                            Text("Olvidar impresora guardada", fontSize = 12.sp)
                        }
                    }
                }
            },
            confirmButton = {
                if (!tienePermisoBluetooth(ctx)) {
                    TextButton(onClick = {
                        impresionPendiente = null
                        btPermissionLauncher.launch(android.Manifest.permission.BLUETOOTH_CONNECT)
                    }) { Text("Conceder permiso") }
                }
            },
            dismissButton = { TextButton(onClick = { mostrarSelectorImpresora = false }) { Text("Cerrar") } }
        )
    }
    if (showAnomaly) {
        AlertDialog(
            onDismissRequest = { showAnomaly = false },
            title = { Text("Posible error") },
            text = { Text(anomalyMessage) },
            confirmButton = { TextButton(onClick = { focusManager.clearFocus(); showAnomaly = false; doSave() }) { Text("Guardar igual") } },
            dismissButton = { TextButton(onClick = { showAnomaly = false }) { Text("Volver a revisar") } }
        )
    }
}

/** Tarjeta opaca de sección para el formulario de venta */
@Composable
private fun SeccionVenta(titulo: String, content: @Composable ColumnScope.() -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = c.surfaceContainerLow,
        border = BorderStroke(1.dp, c.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                titulo,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.primary
            )
            content()
        }
    }
}

/**
 * Aviso de cobro repetido. Borde dorado, sin diálogo: informa y deja seguir.
 */
/**
 * Aparición y salida suave de los avisos del formulario de cobro.
 * Solo opacidad: no mueve el contenido mientras se escribe.
 */
@Composable
private fun AvisoAnimado(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(VendiMotion.ENTER_MS, easing = VendiMotion.easing)),
        exit = fadeOut(tween(VendiMotion.EXIT_MS, easing = VendiMotion.easing))
    ) { content() }
}

@Composable
private fun AvisoDuplicado(
    detalle: String,
    onOtroCliente: () -> Unit,
    onSeguirRevisando: () -> Unit
) {
    val c = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = c.surfaceVariant,
        border = BorderStroke(1.5.dp, c.tertiary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Info,
                    contentDescription = null,
                    tint = c.tertiary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Puede ser un cobro repetido",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.onSurface
                )
            }
            Text(detalle, fontSize = 12.sp, lineHeight = 17.sp, color = c.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onSeguirRevisando) {
                    Text("Seguir revisando", fontSize = 13.sp, color = c.onSurfaceVariant)
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onOtroCliente) {
                    Text("Es otro cliente", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c.primary)
                }
            }
        }
    }
}

/**
 * Sugerencia de lo que ya se usó en las últimas ventas. Se aplica en un toque
 * o se calla por un tiempo.
 */
@Composable
private fun AvisoSugerencia(
    detalle: String,
    onUsar: () -> Unit,
    onAhoraNo: () -> Unit
) {
    val c = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = c.surfaceVariant,
        border = BorderStroke(1.dp, c.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.History,
                    contentDescription = null,
                    tint = c.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(detalle, fontSize = 12.sp, lineHeight = 17.sp, color = c.onSurface)
            }
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onAhoraNo) {
                    Text("Ahora no", fontSize = 13.sp, color = c.onSurfaceVariant)
                }
                TextButton(onClick = onUsar) {
                    Text("Usar", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Interruptor de fiado: la venta se guarda sin cobrar y se suma a la deuda
 * del cliente. Pide el nombre porque una deuda sin nombre no se puede cobrar.
 */
@Composable
private fun FiadoToggle(checked: Boolean, onCheckedChange: (Boolean) -> Unit, faltaNombre: Boolean) {
    val c = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (checked) c.tertiaryContainer.copy(alpha = 0.6f) else c.surfaceContainerHigh,
        border = BorderStroke(
            1.dp,
            if (checked) c.tertiary.copy(alpha = 0.55f) else c.outlineVariant.copy(alpha = 0.6f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
                .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Fiado · queda debiendo",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (checked) c.onTertiaryContainer else c.onSurface,
                    maxLines = 1
                )
                Text(
                    if (faltaNombre) "Escribe el nombre del cliente para guardar la deuda."
                    else if (checked) "No entra en la caja de hoy. Se suma a la deuda del cliente."
                    else "Apágalo si el cliente paga ahora y la venta entra en la caja.",
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = if (faltaNombre) c.error
                    else if (checked) c.onTertiaryContainer.copy(alpha = 0.85f) else c.onSurfaceVariant,
                    maxLines = 3
                )
            }
            Switch(checked = checked, onCheckedChange = null)
        }
    }
}

/**
 * Aviso de fiado: dice cuánto debe el cliente y si llegó a su límite.
 * Solo informa; la venta se guarda igual.
 */
@Composable
private fun AvisoFiado(texto: String) {
    val c = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = c.surfaceVariant,
        border = BorderStroke(1.5.dp, c.tertiary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.Info,
                contentDescription = null,
                tint = c.tertiary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(texto, fontSize = 12.sp, lineHeight = 17.sp, color = c.onSurface)
        }
    }
}
