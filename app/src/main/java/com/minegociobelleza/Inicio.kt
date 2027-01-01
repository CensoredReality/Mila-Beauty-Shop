package com.minegociobelleza

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Agrupa los miles de un número tal como lo muestra la app:
 * "1234.5" pasa a "1,234.5". No cambia los decimales.
 */
internal fun agruparMiles(numero: String): String {
    val punto = numero.indexOf('.')
    val entero = if (punto >= 0) numero.substring(0, punto) else numero
    val decimales = if (punto >= 0) numero.substring(punto) else ""
    val negativo = entero.startsWith("-")
    val digitos = entero.removePrefix("-")
    if (digitos.length <= 3) return (if (negativo) "-" else "") + digitos + decimales
    val salida = StringBuilder()
    digitos.forEachIndexed { i, ch ->
        if (i > 0 && (digitos.length - i) % 3 == 0) salida.append(',')
        salida.append(ch)
    }
    return (if (negativo) "-" else "") + salida + decimales
}

/** Agrupa los miles de todos los números de un texto, sin tocar el resto */
internal fun conMiles(texto: String): String =
    Regex("""\d+(?:\.\d+)?""").replace(texto) { encontrado -> agruparMiles(encontrado.value) }

/** Monto en USD con dos decimales y separadores de miles */
internal fun montoUsd(valor: BigDecimal): String =
    conMiles(valor.setScale(2, RoundingMode.HALF_UP).toPlainString())

/** Cabecera de Inicio: saludo, nombre del negocio, botón de voz y tarjeta héroe de hoy */
@Composable
fun Cabecera(hoy: List<LocalSale>, onVoz: () -> Unit = {}, onCierre: () -> Unit = {}) {
    val context = LocalContext.current
    val prefs = remember { Demo.prefs(context) }
    var name by remember { mutableStateOf(prefs.getString("biz_name", "") ?: "") }
    var draft by remember { mutableStateOf<String?>(null) }
    var ahora by remember { mutableStateOf(Date()) }
    // El saludo se actualiza cada minuto: la lista de Inicio no se recomputa por el reloj
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            ahora = Date()
        }
    }
    // La hora se lee una vez por minuto: el saludo y la jornada usan el mismo valor
    val hora = remember(ahora) { Calendar.getInstance().apply { time = ahora }.get(Calendar.HOUR_OF_DAY) }
    val saludo = remember(hora) {
        when {
            hora in 5..11 -> "Buenos días"
            hora in 12..18 -> "Buenas tardes"
            else -> "Buenas noches"
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    saludo,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    name.ifBlank { "Tu negocio" },
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            // Botón pequeño de voz, al estilo Vendí: contorno fino y color del tema
            Surface(
                onClick = onVoz,
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.height(32.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Mic,
                        contentDescription = "Hablar con Vendí",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "Voz",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1
                    )
                }
            }
            IconButton({ draft = name }) {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = "Cambiar nombre del negocio",
                    tint = MaterialTheme.colorScheme.secondary
                )
            }
        }
        HeroCobradoHoy(hoy, hora, onCierre)
    }

    draft?.let { d ->
        AlertDialog(
            onDismissRequest = { draft = null },
            title = { Text("Nombre del negocio") },
            text = {
                AmountInput(
                    d, { draft = it },
                    label = "Nombre",
                    keyboardType = KeyboardType.Text
                )
            },
            confirmButton = {
                TextButton({
                    name = d.trim()
                    prefs.edit().putString("biz_name", name).apply()
                    draft = null
                }) { Text("Guardar") }
            },
            dismissButton = { TextButton({ draft = null }) { Text("Cancelar") } }
        )
    }
}

/** Tarjeta héroe: el total cobrado hoy, el detalle y la franja de la jornada */
@Composable
private fun HeroCobradoHoy(hoy: List<LocalSale>, hora: Int, onCierre: () -> Unit = {}) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val prefs = remember { Demo.prefs(context) }
    var metaTexto by remember { mutableStateOf(prefs.getString(CLAVE_META_DIA, "") ?: "") }
    var editandoMeta by remember { mutableStateOf(false) }
    val total = remember(hoy) { totalUsd(hoy) }
    val meta = remember(metaTexto, total) { metaDelDia(metaTexto, total) }
    val cobradoHoy = remember(hoy) { cobrado(hoy) }
    val ventas = remember(hoy) { hoy.count { it.isPaid } }
    val micro = if (ventas == 0) "Sin ventas todavía"
    else "${ventas} ${if (ventas == 1) "venta" else "ventas"} · ${conMiles(cobradoHoy)}"
    val hoyKey = remember(hora) { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    // Aviso breve una sola vez al día cuando se cumple la meta
    LaunchedEffect(meta?.cumplida, meta?.meta, total, hoyKey) {
        if (debeAvisarMeta(meta?.cumplida == true, prefs.getString(CLAVE_META_AVISO, null), hoyKey)) {
            prefs.edit().putString(CLAVE_META_AVISO, hoyKey).apply()
            Toast.makeText(context, "¡Meta del día cumplida!", Toast.LENGTH_LONG).show()
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = c.primary,
            contentColor = c.onPrimary
        )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Cobrado hoy",
                    fontSize = 12.sp,
                    color = c.onPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    Icons.Default.AccountBalanceWallet,
                    contentDescription = null,
                    tint = c.onPrimary.copy(alpha = 0.9f),
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                "≈ ${montoUsd(total)} USD",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = c.onPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Text(
                micro,
                fontSize = 12.sp,
                color = c.onPrimary.copy(alpha = 0.96f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            TextButton(
                onClick = onCierre,
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                modifier = Modifier.heightIn(min = 44.dp)
            ) {
                Text(
                    lineaDeJornada(hora, cerradaHoy(prefs)),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.onPrimary.copy(alpha = 0.94f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = c.onPrimary.copy(alpha = 0.94f),
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.height(2.dp))
            if (meta == null) {
                TextButton(
                    onClick = { editandoMeta = true },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, c.onPrimary.copy(alpha = 0.7f)),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Text(
                        "Poner la meta del día",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.onPrimary
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            if (meta.cumplida)
                                "Meta cumplida · ${montoUsd(meta.meta)} USD"
                            else
                                "Meta: ${montoUsd(meta.meta)} · faltan ${montoUsd(meta.falta)} USD",
                            fontSize = 12.sp,
                            color = c.onPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                        LinearProgressIndicator(
                            progress = { meta.avance },
                            modifier = Modifier.fillMaxWidth().height(5.dp),
                            color = c.secondary,
                            trackColor = c.onPrimary.copy(alpha = 0.22f)
                        )
                    }
                    IconButton(
                        onClick = { editandoMeta = true }
                    ) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Cambiar la meta del día",
                            tint = c.onPrimary.copy(alpha = 0.8f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }

    if (editandoMeta) {
        var entrada by remember { mutableStateOf(metaTexto) }
        val valida = (MoneyHelper.parse(entrada)?.signum() ?: 0) > 0
        AlertDialog(
            onDismissRequest = { editandoMeta = false },
            title = { Text("Meta del día") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "¿Cuánto quieres cobrar hoy? La meta se muestra en la tarjeta de Inicio, en USD.",
                        fontSize = 13.sp
                    )
                    AmountInput(
                        entrada,
                        { entrada = it },
                        label = "Meta en USD",
                        isError = entrada.isNotBlank() && !valida
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = valida,
                    onClick = {
                        val texto = entrada.trim().replace(",", ".")
                        prefs.edit().putString(CLAVE_META_DIA, texto).remove(CLAVE_META_AVISO).apply()
                        metaTexto = texto
                        editandoMeta = false
                    }
                ) { Text("Guardar") }
            },
            dismissButton = {
                Row {
                    if (metaTexto.isNotBlank()) TextButton({
                        prefs.edit().remove(CLAVE_META_DIA).remove(CLAVE_META_AVISO).apply()
                        metaTexto = ""
                        editandoMeta = false
                    }) { Text("Quitar") }
                    TextButton({ editandoMeta = false }) { Text("Cancelar") }
                }
            }
        )
    }
}

/**
 * Bloque compacto de cambio: tasa editable, conversión rápida y una moneda
 * temporal opcional. El estado vive aquí, así escribir no recomputa la pantalla.
 */
@Composable
fun BloqueCambio(
    rate: BigDecimal,
    rateText: String,
    roundingStep: Int,
    onUpdateRate: (String) -> Unit
) {
    val c = MaterialTheme.colorScheme
    var showRateDialog by remember { mutableStateOf(false) }
    var showTempDialog by remember { mutableStateOf(false) }
    var avisoDesviacion by remember { mutableStateOf<String?>(null) }
    var quickUsd by remember { mutableStateOf("10") }
    var tempName by remember { mutableStateOf<String?>(null) }
    var tempRate by remember { mutableStateOf<BigDecimal?>(null) }
    var tempAmount by remember { mutableStateOf("10") }
    var tempToCup by remember { mutableStateOf(true) }

    val tasaTexto = remember(rate) { rate.stripTrailingZeros().toPlainString() }
    val usdRapido = remember(quickUsd, rate, roundingStep) {
        val monto = MoneyHelper.parse(quickUsd) ?: BigDecimal.ZERO
        conMiles(MoneyHelper.usdToCup(monto, rate, roundingStep).toPlainString()) + " CUP"
    }

    VendiCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Tasa actual",
                        fontSize = 12.sp,
                        color = c.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            "1 USD =",
                            fontSize = 13.sp,
                            color = c.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 3.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            conMiles(tasaTexto) + " CUP",
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.tertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                    }
                }
                IconButton(onClick = { showRateDialog = true }) {
                    Icon(Icons.Default.Edit, contentDescription = "Editar tasa de cambio", tint = c.tertiary)
                }
            }

            HorizontalDivider(color = c.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AmountInput(
                    value = quickUsd,
                    onValueChange = { quickUsd = it },
                    label = "USD",
                    modifier = Modifier.weight(1f)
                )
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f)) {
                    Text(
                        "Convierte a",
                        fontSize = 12.sp,
                        color = c.onSurfaceVariant,
                        maxLines = 1
                    )
                    Text(
                        usdRapido,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                }
            }

            // Monto fantasma: un toque y el monto queda redondo
            ChipRedondeo(monto = quickUsd, moneda = "USD", onAplicar = { quickUsd = it })

            HorizontalDivider(color = c.outlineVariant)

            val nombre = tempName
            val valor = tempRate
            if (nombre == null || valor == null) {
                TextButton(
                    onClick = { showTempDialog = true },
                    contentPadding = PaddingValues(horizontal = 0.dp),
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Text("+ Otra moneda temporal", fontSize = 13.sp, color = c.secondary)
                }
            } else {
                val monto = MoneyHelper.parse(tempAmount) ?: BigDecimal.ZERO
                val resultado = remember(tempAmount, valor, tempToCup, roundingStep) {
                    if (tempToCup) conMiles(MoneyHelper.usdToCup(monto, valor, roundingStep).toPlainString()) + " CUP"
                    else conMiles(MoneyHelper.cupToUsd(monto, valor).toPlainString()) + " $nombre"
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Temporal: 1 $nombre = ${conMiles(valor.stripTrailingZeros().toPlainString())} CUP",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.tertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                tempName = null
                                tempRate = null
                                tempAmount = "10"
                            }
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Quitar moneda temporal",
                                modifier = Modifier.size(18.dp),
                                tint = c.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AmountInput(
                            value = tempAmount,
                            onValueChange = { tempAmount = it },
                            label = if (tempToCup) nombre else "CUP",
                            modifier = Modifier.weight(1f)
                        )
                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f)) {
                            Text(
                                resultado,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = c.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                            TextButton(
                                onClick = { tempToCup = !tempToCup },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) {
                                Text("⇄ Invertir", fontSize = 12.sp, color = c.secondary)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRateDialog) {
        val context = LocalContext.current
        var input by remember { mutableStateOf(rateText) }
        val parsed = MoneyHelper.parse(input)
        val valida = parsed != null && parsed > BigDecimal.ZERO
        VendiSheet(
            title = "Editar tasa USD → CUP",
            onDismiss = { showRateDialog = false },
            primaryAction = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { showRateDialog = false }, modifier = Modifier.weight(1f)) { Text("Cancelar") }
                    PrimaryActionButton(
                        text = if (avisoDesviacion != null) "Guardar igual" else "Guardar",
                        enabled = valida,
                        modifier = Modifier.weight(1.5f),
                        onClick = {
                            val parsedRate = MoneyHelper.parse(input)
                            val prefs = Demo.prefs(context)
                            if (parsedRate != null && avisoDesviacion == null &&
                                saltoDeTasaSuperaUmbral(parsedRate, MoneyHelper.parse(rateText), umbralTasaPct(prefs))
                            ) {
                                val pct = desviacionTasa(parsedRate, MoneyHelper.parse(rateText))
                                    .stripTrailingZeros().toPlainString()
                                avisoDesviacion = "La tasa cambia un $pct %. Pulsa otra vez para guardarla, o corrígela."
                            } else {
                                onUpdateRate(input.trim().replace(",", "."))
                                avisoDesviacion = null
                                showRateDialog = false
                            }
                        }
                    )
                }
            }
        ) {
            AmountField(
                value = input,
                onValueChange = { input = it; avisoDesviacion = null },
                label = "1 USD en CUP",
                error = if (input.isNotBlank() && !valida) "Escribe una tasa mayor que cero" else null
            )
            avisoDesviacion?.let { texto ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "Revisa la tasa",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            texto,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }
        }
    }

    if (showTempDialog) {
        var nameInput by remember { mutableStateOf(tempName ?: "") }
        var rateInput by remember { mutableStateOf(tempRate?.stripTrailingZeros()?.toPlainString() ?: "") }
        val parsedRate = MoneyHelper.parse(rateInput)
        val valida = nameInput.trim().isNotEmpty() && parsedRate != null && parsedRate > BigDecimal.ZERO
        VendiSheet(
            title = "Otra moneda (temporal)",
            onDismiss = { showTempDialog = false },
            primaryAction = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { showTempDialog = false }, modifier = Modifier.weight(1f)) { Text("Cancelar") }
                    PrimaryActionButton(
                        text = "Usar",
                        enabled = valida,
                        modifier = Modifier.weight(1.5f),
                        onClick = {
                            tempName = nameInput.trim()
                            tempRate = parsedRate
                            tempAmount = "10"
                            tempToCup = true
                            showTempDialog = false
                        }
                    )
                }
            }
        ) {
            AmountField(
                value = nameInput,
                onValueChange = { nameInput = it.uppercase().take(8) },
                label = "Nombre (ej: EUR, MLC)",
                keyboardType = KeyboardType.Text,
                error = if (nameInput.isNotBlank() && nameInput.trim().isEmpty()) "Escribe un nombre" else null
            )
            AmountField(
                value = rateInput,
                onValueChange = { rateInput = it },
                label = "Valor en CUP",
                error = if (rateInput.isNotBlank() && !(parsedRate != null && parsedRate > BigDecimal.ZERO)) "Escribe un valor mayor que cero" else null
            )
        }
    }
}

/**
 * Corazón de Inicio: la acción de nueva venta.
 *
 * Botón ancho, igual que las tarjetas: fondo dorado, texto verde oscuro y
 * 52 dp de alto. Sin sombra. Un toque abre el formulario, sin pasos de más.
 */
@Composable
fun Accesos(onNavigate: (Int) -> Unit) {
    val oro = MarcaOro
    val tinta = MarcaTinta
    val forma = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(forma)
            .background(oro)
            .clickable(role = Role.Button, onClickLabel = "Abrir nueva venta") { onNavigate(5) }
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                Icons.Default.Add,
                contentDescription = null,
                tint = tinta,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "Nueva venta",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = tinta,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
