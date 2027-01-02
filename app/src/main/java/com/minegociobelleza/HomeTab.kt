package com.minegociobelleza

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HomeTab(
    rate: java.math.BigDecimal,
    rateText: String,
    roundingStep: Int,
    sales: List<LocalSale>,
    onUpdateRate: (String) -> Unit,
    onNavigate: (Int) -> Unit,
    onCierre: () -> Unit = {}
) {
    val topSpace = vendiTopSpace()
    val context = LocalContext.current
    val prefs = remember { Demo.prefs(context) }
    val abonos = remember(prefs) { leerAbonos(prefs) }
    var showWeeklyDialog by remember { mutableStateOf(false) }
    var showMonthlyDialog by remember { mutableStateOf(false) }
    var detailDay by remember { mutableStateOf<Pair<String, String>?>(null) }

    val hoyKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val mesKey = remember { SimpleDateFormat("yyyy-MM", Locale.US).format(Date()) }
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
    val abonosHoy = remember(abonos, hoyKey) { abonos.filter { it.fecha == hoyKey } }
    val abonosSemana = remember(abonos, weekKeys) { abonos.filter { it.fecha in weekKeys } }
    val abonosMes = remember(abonos, mesKey) { abonos.filter { it.fecha.startsWith(mesKey) } }
    val ventasHoy = remember(sales, hoyKey) { sales.filter { it.dateKey == hoyKey } }
    val ventasSemana = remember(sales, weekKeys) { sales.filter { it.dateKey in weekKeys } }
    val ventasMes = remember(sales, mesKey) { sales.filter { it.dateKey.startsWith(mesKey) } }

    LazyColumn(
        modifier = Modifier.fillMaxSize().vendiEdgeFade(
            topFadeHeight = topSpace + VendiScroll.TopFadeExtra,
            bottomFadeHeight = 0.dp
        ),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = topSpace,
            // Simetría: el pie "Creado por J.A.P.M" queda a la misma distancia (20 dp)
            // de la tarjeta de arriba y del extremo inferior del scroll
            bottom = 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "cabecera") { Cabecera(ventasHoy, onCierre) }

        // Corazón de Inicio: el CTA va primero, en el eje central y a un toque
        item(key = "cta") { Accesos(onNavigate) }

        // El CTA queda a 12 dp de la tarjeta de tasa, como el resto del ritmo
        item(key = "cambio") { BloqueCambio(rate, rateText, roundingStep, onUpdateRate) }

        item(key = "separador-periodos") { SeparadorSeccion() }
        item(key = "periodos") {
            TarjetaPeriodos(
                semana = ventasSemana,
                mes = ventasMes,
                onSemana = { showWeeklyDialog = true },
                onMes = { showMonthlyDialog = true }
            )
        }

        item(key = "credito") {
            SeparadorSeccion()
            Spacer(Modifier.height(4.dp))
            Text(
                "Creado por J.A.P.M",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showWeeklyDialog && detailDay == null) {
        VendiFullScreen(title = "Registro semanal", onClose = { showWeeklyDialog = false }) {
            weekDays.forEach { (key, label) ->
                val dayList = sales.filter { it.dateKey == key }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                        Text("${dayList.size} ${if (dayList.size == 1) "venta" else "ventas"}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (dayList.isNotEmpty()) TextButton({ detailDay = key to label }) { Text("Detalles", fontSize = 12.sp) }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        AmountText(conMiles(cobrado(dayList, abonos.filter { it.fecha == key })), fontSize = 12, maxLines = 1, textAlign = TextAlign.End)
                    }
                }
                if (key != weekDays.last().first) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Total 7 días: ${conMiles(cobrado(ventasSemana, abonosSemana))}\n${equivalente(ventasSemana)}",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
    }

    if (showMonthlyDialog && detailDay == null) {
        VendiFullScreen(title = "Registro mensual", onClose = { showMonthlyDialog = false }) {
            if (ventasMes.isEmpty()) {
                Text("Sin ventas este mes.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ventasMes.groupBy { it.dateKey }.toSortedMap(reverseOrder()).forEach { (day, l) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${day.takeLast(2)}/${day.substring(5, 7)}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    AmountText(conMiles(cobrado(l, abonos.filter { it.fecha == day })), fontSize = 13, maxLines = 1, textAlign = TextAlign.End)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            Text(
                "Total del mes: ${conMiles(cobrado(ventasMes, abonosMes))}",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
    }

    detailDay?.let { (key, label) ->
        DetalleDia(label, sales.filter { it.dateKey == key }) { detailDay = null }
    }
}

/** Aire extra entre secciones: completa los 16 dp sin tocar el ritmo de 12 dp */
@Composable
private fun SeparadorSeccion() {
    Spacer(Modifier.fillMaxWidth().height(4.dp))
}

/** Semana y mes en una sola tarjeta, con filas simétricas y separador fino */
@Composable
private fun TarjetaPeriodos(
    semana: List<LocalSale>,
    mes: List<LocalSale>,
    onSemana: () -> Unit,
    onMes: () -> Unit
) {
    VendiCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        FilaPeriodo("Semana", semana, onSemana)
        HorizontalDivider(
            Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant
        )
        FilaPeriodo("Este mes", mes, onMes)
    }
}

@Composable
private fun FilaPeriodo(titulo: String, lista: List<LocalSale>, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val total = remember(lista) { totalUsd(lista) }
    val detalle = remember(lista) { conMiles(cobrado(lista)) }
    val ventas = remember(lista) { lista.count { it.isPaid } }
    val forma = RoundedCornerShape(18.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(forma)
            .clickable(onClickLabel = "Ver detalle de $titulo", role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                titulo,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "≈ ${montoUsd(total)} USD",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = c.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(Modifier.width(2.dp))
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = c.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            "$ventas ${if (ventas == 1) "venta" else "ventas"} · $detalle",
            fontSize = 12.sp,
            color = c.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
    }
}
