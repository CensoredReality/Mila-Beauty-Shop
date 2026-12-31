package com.minegociobelleza

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Periodos disponibles en Métricas. El texto es el que ve el usuario. */
private enum class RangoMetricas(val etiqueta: String, val dias: Int, val titulo: String) {
    SEMANA("Semana", 7, "Métricas · Última semana"),
    MES("Mes", 30, "Métricas · Últimos 30 días"),
    ANIO("Año", 365, "Métricas · Últimos 12 meses")
}

/** Todo lo que muestra la pantalla para un periodo, ya calculado lejos del hilo principal */
private data class MetricasPeriodo(
    val ventas: Int,
    val total: BigDecimal,
    val ticket: BigDecimal,
    val top: List<Pair<String, Int>>,
    val horas: List<Pair<Int, Int>>,
    val ventasPrevias: Int,
    val totalPrevio: BigDecimal,
    val ticketPrevio: BigDecimal
)

/** Día de hace N días en el formato guardado de las ventas (yyyy-MM-dd) */
private fun claveDia(diasAtras: Int): String {
    val c = Calendar.getInstance()
    c.add(Calendar.DAY_OF_YEAR, -diasAtras)
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.time)
}

private fun ventasEntre(sales: List<LocalSale>, desde: String, hasta: String): List<LocalSale> =
    sales.filter { it.isPaid && it.dateKey >= desde && it.dateKey <= hasta }

private fun totalDe(ventas: List<LocalSale>): BigDecimal =
    ventas.fold(BigDecimal.ZERO) { a, s -> a.add(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO) }

private fun ticketDe(total: BigDecimal, cantidad: Int): BigDecimal =
    if (cantidad <= 0) BigDecimal.ZERO
    else total.divide(BigDecimal(cantidad), 2, RoundingMode.HALF_UP)

/** Cuenta cada producto de los textos de venta ("2× Crema, Shampoo") */
private fun topProductos(ventas: List<LocalSale>): List<Pair<String, Int>> {
    val conteo = mutableMapOf<String, Int>()
    ventas.forEach { s ->
        s.product.split(",").map { it.trim() }.filter { it.isNotBlank() && !it.equals("Venta", true) }
            .forEach { parte ->
                val limpia = parte.replace(Regex("""\s*\(total [^)]*\)"""), "")
                val m = Regex("""^(\d+)×\s*(.+)$""").find(limpia)
                val cant = m?.groupValues?.get(1)?.toIntOrNull() ?: 1
                val nombre = m?.groupValues?.get(2) ?: limpia
                conteo[nombre] = (conteo[nombre] ?: 0) + cant
            }
    }
    return conteo.entries.sortedByDescending { it.value }.take(5).map { it.key to it.value }
}

private fun calcularMetricas(sales: List<LocalSale>, rango: RangoMetricas): MetricasPeriodo {
    val hoy = claveDia(0)
    val desde = claveDia(rango.dias - 1)
    val hastaPrevio = claveDia(rango.dias)
    val desdePrevio = claveDia(rango.dias * 2 - 1)

    val actuales = ventasEntre(sales, desde, hoy)
    val previas = ventasEntre(sales, desdePrevio, hastaPrevio)

    val total = totalDe(actuales)
    val totalPrevio = totalDe(previas)
    val horas = actuales
        .groupingBy { SimpleDateFormat("HH", Locale.US).format(Date(it.id)).toInt() }
        .eachCount()
    return MetricasPeriodo(
        ventas = actuales.size,
        total = total,
        ticket = ticketDe(total, actuales.size),
        top = topProductos(actuales),
        horas = horas.entries.sortedByDescending { it.value }.take(3).map { it.key to it.value },
        ventasPrevias = previas.size,
        totalPrevio = totalPrevio,
        ticketPrevio = ticketDe(totalPrevio, previas.size)
    )
}

/** Signo de la variación: sirve para elegir el color sin repetir la comparación */
private enum class Tono { SUBE, BAJA, NEUTRO }

/** Variación porcentual discreta frente al periodo anterior. null cuando no hay con qué comparar */
private fun variacion(actual: BigDecimal, previo: BigDecimal): String? {
    if (previo.compareTo(BigDecimal.ZERO) <= 0) {
        return if (actual.compareTo(BigDecimal.ZERO) > 0) "nuevo" else null
    }
    val pct = actual.subtract(previo)
        .divide(previo, 4, RoundingMode.HALF_UP)
        .multiply(BigDecimal(100))
    val redondeado = pct.setScale(1, RoundingMode.HALF_UP)
    return when {
        redondeado.compareTo(BigDecimal.ZERO) == 0 -> "igual"
        redondeado > BigDecimal.ZERO -> "+${catalogMoney(redondeado)} %"
        else -> "−${catalogMoney(redondeado.abs())} %"
    }
}

private fun tonoDe(actual: BigDecimal, previo: BigDecimal): Tono = when {
    actual > previo -> Tono.SUBE
    actual < previo -> Tono.BAJA
    else -> Tono.NEUTRO
}

/** Color de la variación: verde al subir, rojo al bajar, gris si no cambia */
@Composable
private fun colorTono(tono: Tono): Color {
    val c = MaterialTheme.colorScheme
    return when (tono) {
        Tono.SUBE -> MaterialTheme.vendi.success
        Tono.BAJA -> c.error
        Tono.NEUTRO -> c.onSurfaceVariant
    }
}

/**
 * Métricas por rango (Semana, Mes, Año): KPIs con variación frente al periodo anterior,
 * productos más vendidos y horas de más venta. El cálculo corre fuera del hilo principal.
 */
@Composable
fun MetricasDialog(sales: List<LocalSale>, onClose: () -> Unit) {
    var rango by remember { mutableStateOf(RangoMetricas.MES) }
    // se recalcula al cambiar de rango o cuando llegan ventas nuevas, sin tocar la UI
    val datos by produceState<MetricasPeriodo?>(initialValue = null, sales, rango) {
        value = withContext(Dispatchers.IO) { calcularMetricas(sales, rango) }
    }

    val c = MaterialTheme.colorScheme

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            shape = RoundedCornerShape(20.dp),
            color = c.surfaceContainer,
            border = BorderStroke(1.dp, c.outlineVariant.copy(alpha = 0.7f))
        ) {
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp)) {
                // Cabecera: el título nunca se parte en dos líneas torpes
                Text(
                    rango.titulo,
                    fontSize = 18.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    style = LocalTextStyle.current.tnum,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(10.dp))

                SegmentedPillBar(
                    options = RangoMetricas.values().map { it.etiqueta },
                    selectedIndex = rango.ordinal,
                    modifier = Modifier.fillMaxWidth()
                ) { rango = RangoMetricas.values()[it] }

                Text(
                    "Comparado con los ${rango.dias} días anteriores",
                    fontSize = 12.sp,
                    color = c.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 4.dp, top = 6.dp)
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val d = datos
                    if (d == null) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = c.surfaceContainerHigh,
                            border = BorderStroke(1.dp, c.outlineVariant.copy(alpha = 0.5f))
                        ) {
                            Text(
                                "Calculando…",
                                fontSize = 13.sp,
                                color = c.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else if (d.ventas == 0) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = c.surfaceContainerHigh,
                            border = BorderStroke(1.dp, c.outlineVariant.copy(alpha = 0.5f))
                        ) {
                            Text(
                                "Aún no hay ventas en este periodo.",
                                fontSize = 13.sp,
                                color = c.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        // KPIs en celdas compactas, con la variación debajo.
                        // En pantalla estrecha la cifra puede ocupar dos líneas.
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val kpiEstrecho = maxWidth < 300.dp
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val ventasAct = BigDecimal(d.ventas)
                            val ventasPrev = BigDecimal(d.ventasPrevias)
                            KpiCell(
                                label = "Ventas",
                                value = d.ventas.toString(),
                                delta = variacion(ventasAct, ventasPrev),
                                tono = tonoDe(ventasAct, ventasPrev),
                                estrecho = kpiEstrecho,
                                modifier = Modifier.weight(1f)
                            )
                            KpiCell(
                                label = "Total",
                                value = "${catalogMoney(d.total)} USD",
                                delta = variacion(d.total, d.totalPrevio),
                                tono = tonoDe(d.total, d.totalPrevio),
                                estrecho = kpiEstrecho,
                                modifier = Modifier.weight(1.25f)
                            )
                            KpiCell(
                                label = "Ticket",
                                value = "${catalogMoney(d.ticket)} USD",
                                delta = variacion(d.ticket, d.ticketPrevio),
                                tono = tonoDe(d.ticket, d.ticketPrevio),
                                estrecho = kpiEstrecho,
                                modifier = Modifier.weight(1.25f)
                            )
                        }
                        }

                        // Productos más vendidos
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = c.surfaceContainerLow,
                            border = BorderStroke(1.dp, c.outlineVariant.copy(alpha = 0.5f))
                        ) {
                            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                SectionLabel("Productos más vendidos")
                                if (d.top.isEmpty()) {
                                    Text(
                                        "Sin productos registrados.",
                                        fontSize = 12.sp,
                                        color = c.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                                d.top.forEachIndexed { i, e ->
                                    if (i > 0) HorizontalDivider(
                                        color = c.outlineVariant.copy(alpha = 0.4f),
                                        modifier = Modifier.padding(horizontal = 14.dp)
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        // Posición como badge
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (i == 0) c.primaryContainer else c.surfaceContainerHigh
                                        ) {
                                            Text(
                                                text = (i + 1).toString(),
                                                modifier = Modifier.width(24.dp).padding(vertical = 3.dp),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = TextAlign.Center,
                                                color = if (i == 0) c.onPrimaryContainer else c.onSurfaceVariant,
                                                maxLines = 1,
                                                style = LocalTextStyle.current.tnum
                                            )
                                        }
                                        Text(
                                            e.first,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            "${e.second} u.",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = c.onSurfaceVariant,
                                            maxLines = 1,
                                            style = LocalTextStyle.current.tnum
                                        )
                                    }
                                }
                            }
                        }

                        // Horas de más venta: barras proporcionales al volumen
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = c.surfaceContainerLow,
                            border = BorderStroke(1.dp, c.outlineVariant.copy(alpha = 0.5f))
                        ) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
                                SectionLabel("Horas de más venta")
                                if (d.horas.isEmpty()) {
                                    Text(
                                        "Sin datos de horario.",
                                        fontSize = 12.sp,
                                        color = c.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                }
                                val horasMax = d.horas.maxOfOrNull { it.second } ?: 1
                                d.horas.forEach { e ->
                                    val frac = (e.second.toFloat() / horasMax.toFloat()).coerceIn(0.08f, 1f)
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            etiquetaHora(e.first),
                                            fontSize = 12.sp,
                                            color = c.onSurfaceVariant,
                                            maxLines = 1,
                                            style = LocalTextStyle.current.tnum
                                        )
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(c.surfaceContainerHighest)
                                        ) {
                                            Box(
                                                Modifier
                                                    .fillMaxWidth(frac)
                                                    .fillMaxHeight()
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(c.primary)
                                            )
                                        }
                                        Text(
                                            if (e.second == 1) "1 venta" else "${e.second} ventas",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = c.onSurfaceVariant,
                                            maxLines = 1,
                                            style = LocalTextStyle.current.tnum
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                            }
                        }
                    }
                }

                // Un solo botón de cierre, igual al resto de la app
                HorizontalDivider(
                    color = c.outlineVariant.copy(alpha = 0.5f),
                    modifier = Modifier.padding(top = 12.dp)
                )
                VendiSecondaryButton(
                    text = "Cerrar",
                    onClick = onClose,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                )
            }
        }
    }
}

/** Celda compacta de KPI: etiqueta, cifra tabular y variación discreta */
@Composable
private fun KpiCell(
    label: String,
    value: String,
    delta: String?,
    tono: Tono,
    estrecho: Boolean = false,
    modifier: Modifier = Modifier
) {
    val c = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = c.surfaceContainerHigh,
        border = BorderStroke(1.dp, c.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = c.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                value,
                fontSize = 15.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Bold,
                color = c.onSurface,
                maxLines = if (estrecho) 2 else 1,
                overflow = TextOverflow.Ellipsis,
                style = LocalTextStyle.current.tnum
            )
            Text(
                delta ?: "sin datos",
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontWeight = if (delta != null) FontWeight.SemiBold else FontWeight.Normal,
                color = if (delta != null) colorTono(tono) else c.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = LocalTextStyle.current.tnum
            )
        }
    }
}

/** Franja horaria legible ("09:00–10:00") sin comillas dentro del texto */
private fun etiquetaHora(hora: Int): String =
    String.format(Locale.US, "%02d:00–%02d:00", hora, (hora + 1) % 24)

/** Etiqueta de sección dentro de las tarjetas */
@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 4.dp)
    )
}
