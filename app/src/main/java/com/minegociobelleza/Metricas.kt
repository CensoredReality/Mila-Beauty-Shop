package com.minegociobelleza

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Métricas de los últimos 30 días: total, ticket promedio, productos más vendidos y horas de más venta */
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

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Métricas · últimos 30 días") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (ventas.isEmpty()) {
                    Text("Aún no hay ventas en los últimos 30 días.")
                } else {
                    Text("Ventas: ${ventas.size}", fontWeight = FontWeight.Bold)
                    Text("Total: ${catalogMoney(total)} USD")
                    Text("Ticket promedio: ${catalogMoney(promedio)} USD")

                    Text("Productos más vendidos", fontWeight = FontWeight.Bold)
                    if (top.isEmpty()) Text("Sin productos registrados.")
                    top.forEachIndexed { i, e -> Text("${i + 1}. ${e.key}: ${e.value} u.") }

                    Text("Horas de más venta", fontWeight = FontWeight.Bold)
                    horasTop.forEach { e ->
                        Text("${"%02d".format(e.key)}:00 a ${"%02d".format((e.key + 1) % 24)}:00 · ${e.value} ventas")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text("Cerrar") } }
    )
}
