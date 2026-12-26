package com.minegociobelleza

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun DetalleCierre(sales: List<LocalSale>, label: String, onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val cierre = cierreTexto(sales.filter { it.isPaid })
    fun linea(s: LocalSale): String = listOf(
        (if (s.wholesale) "[MAYORISTA] " else "") + "${s.client} · ${s.product}",
        cobrado(listOf(s)),
        if (s.vueltoCup.isNotEmpty()) "Vuelto: ${s.vueltoCup} CUP" else "",
        transferencias(s).ifEmpty { "Efectivo" }
    ).filter { it.isNotEmpty() }.joinToString("\n")

    VendiFullScreen(
        title = "Detalle · $label",
        onClose = onClose,
        bottomBar = {
            OutlinedButton(
                onClick = {
                    val texto = "Ventas $label\n\n" + sales.sortedBy { it.id }.joinToString("\n\n") { linea(it) } + "\n\n" + cierre
                    val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                        .setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, texto)
                    runCatching { context.startActivity(android.content.Intent.createChooser(send, "Compartir detalle")) }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) { Text("Compartir") }
        }
    ) {
        Column(Modifier.fillMaxWidth().privacidadBlur(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            sales.sortedBy { it.id }.forEach { s ->
                Column {
                    Text(
                        java.text.SimpleDateFormat("h:mm a", java.util.Locale.US).format(java.util.Date(s.id)),
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(linea(s), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            Text("Resumen del día", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text("Mayoristas: ${sales.count { it.wholesale }} · Regulares: ${sales.count { !it.wholesale }}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(cierre, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
        }
    }
}
