package com.minegociobelleza

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Métricas de los últimos 30 días: total, ticket promedio, productos más vendidos y horas de más venta.
 * Solo dibujo: el cálculo es el de siempre y no toca los textos guardados.
 */
@Composable
fun MetricasDialog(sales: List<LocalSale>, onClose: () -> Unit) {
    val desde = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -30) }
    val desdeKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(desde.time)
    val ventas = sales.filter { it.isPaid && it.dateKey >= desdeKey }

    val total = ventas.fold(BigDecimal.ZERO) { a, s -> a.add(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO) }
    val promedio = if (ventas.isEmpty()) BigDecimal.ZERO
        else total.divide(BigDecimal(ventas.size), 2, RoundingMode.HALF_UP)

    // Productos: cuenta las cantidades de cada texto de venta ("2× Crema, Shampoo")
    val conteo = mutableMapOf<String, Int>()
    ventas.forEach { s ->
        s.product.split(",").map { it.trim() }.filter { it.isNotBlank() && !it.equals("Venta", true) }.forEach { parte ->
            val limpia = parte.replace(Regex("""\s*\(total [^)]*\)"""), "")
            val m = Regex("""^(\d+)×\s*(.+)$""").find(limpia)
            val cant = m?.groupValues?.get(1)?.toIntOrNull() ?: 1
            val nombre = m?.groupValues?.get(2) ?: limpia
            conteo[nombre] = (conteo[nombre] ?: 0) + cant
        }
    }
    val top = conteo.entries.sortedByDescending { it.value }.take(5)

    // Horas de más venta
    val horas = ventas.groupingBy { SimpleDateFormat("HH", Locale.US).format(Date(it.id)).toInt() }.eachCount()
    val horasTop = horas.entries.sortedByDescending { it.value }.take(3)
    val horasMax = horasTop.maxOfOrNull { it.value } ?: 1

    val c = MaterialTheme.colorScheme

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            shape = RoundedCornerShape(20.dp),
            color = c.surfaceContainer,
            border = BorderStroke(1.dp, c.outlineVariant.copy(alpha = 0.7f))
        ) {
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp)) {
                // Cabecera: el título nunca se parte en dos líneas torpes
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Métricas · últimos 30 días",
                        fontSize = 18.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        style = LocalTextStyle.current.tnum,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClose, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Cerrar") }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (ventas.isEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = c.surfaceContainerHigh,
                            border = BorderStroke(1.dp, c.outlineVariant.copy(alpha = 0.5f))
                        ) {
                            Text(
                                "Aún no hay ventas en los últimos 30 días.",
                                fontSize = 13.sp,
                                color = c.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        // KPIs en celdas compactas
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            KpiCell(
                                label = "Ventas",
                                value = ventas.size.toString(),
                                modifier = Modifier.weight(1f)
                            )
                            KpiCell(
                                label = "Total",
                                value = "${catalogMoney(total)} USD",
                                modifier = Modifier.weight(1.25f)
                            )
                            KpiCell(
                                label = "Ticket",
                                value = "${catalogMoney(promedio)} USD",
                                modifier = Modifier.weight(1.25f)
                            )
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
                                if (top.isEmpty()) {
                                    Text(
                                        "Sin productos registrados.",
                                        fontSize = 12.sp,
                                        color = c.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                                top.forEachIndexed { i, e ->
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
                                                modifier = Modifier.width(22.dp).padding(vertical = 3.dp),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = TextAlign.Center,
                                                color = if (i == 0) c.onPrimaryContainer else c.onSurfaceVariant,
                                                maxLines = 1,
                                                style = LocalTextStyle.current.tnum
                                            )
                                        }
                                        Text(
                                            e.key,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            "${e.value} u.",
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
                                horasTop.forEach { e ->
                                    val frac = (e.value.toFloat() / horasMax.toFloat()).coerceIn(0.08f, 1f)
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            "${"%02d".format(e.key)}:00–${"%02d".format((e.key + 1) % 24)}:00",
                                            fontSize = 11.sp,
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
                                            if (e.value == 1) "1 venta" else "${e.value} ventas",
                                            fontSize = 11.sp,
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

                // Cierre separado del contenido
                HorizontalDivider(
                    color = c.outlineVariant.copy(alpha = 0.5f),
                    modifier = Modifier.padding(top = 12.dp)
                )
                OutlinedButton(
                    onClick = onClose,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(46.dp)
                ) { Text("Cerrar") }
            }
        }
    }
}

/** Celda compacta de KPI: etiqueta arriba, cifra tabular abajo */
@Composable
private fun KpiCell(label: String, value: String, modifier: Modifier = Modifier) {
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
                fontSize = 10.sp,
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
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = LocalTextStyle.current.tnum
            )
        }
    }
}

/** Etiqueta de sección dentro de las tarjetas */
@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 4.dp)
    )
}
