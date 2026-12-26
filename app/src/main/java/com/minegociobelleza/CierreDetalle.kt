package com.minegociobelleza

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Texto completo del cierre: cada venta con su hora, cliente, productos, montos y forma de pago */
internal fun detalleCierreTexto(sales: List<LocalSale>, label: String): String {
    val ventas = sales.sortedBy { it.id }
    fun monto(s: String): BigDecimal = MoneyHelper.parse(s) ?: BigDecimal.ZERO

    var totalUsd = BigDecimal.ZERO
    var totalCup = BigDecimal.ZERO
    val otras = linkedMapOf<String, BigDecimal>()
    val mayoristas = ventas.count { it.wholesale }
    val totalVentas = ventas.fold(BigDecimal.ZERO) { a, s -> a.add(monto(s.amountUsd)) }

    val out = StringBuilder()
    out.append("🧾 CIERRE DE CAJA · $label\n")
    out.append("👥 Ventas: ${ventas.size}")
    if (mayoristas > 0) out.append(" · 🏷 Mayoristas: $mayoristas")
    out.append("\n")
    if (ventas.isNotEmpty()) {
        val promedio = totalVentas.divide(BigDecimal(ventas.size), 2, RoundingMode.HALF_UP)
        out.append("📊 Ticket promedio: ${catalogMoney(promedio)} USD\n")
    }
    out.append("\n──────────────────\n\n")

    ventas.forEach { s ->
        val hora = SimpleDateFormat("HH:mm", Locale.US).format(Date(s.id))
        val cliente = s.client.ifBlank { "Venta" }
        out.append("🕒 $hora · $cliente")
        if (s.wholesale) out.append(" · MAYORISTA")
        out.append("\n")
        val lineas = parseLineas(s.lines)
        if (lineas.isNotEmpty()) {
            lineas.forEach { l ->
                val unit = listOfNotNull(
                    l.uUsd.takeIf { it.isNotBlank() && it != "0" }?.let { "$it USD" },
                    l.uCup.takeIf { it.isNotBlank() && it != "0" }?.let { "$it CUP" }
                ).joinToString(" · ")
                val total = listOfNotNull(
                    l.usd.takeIf { it != "0" }?.let { "$it USD" },
                    l.cup.takeIf { it != "0" }?.let { "$it CUP" }
                ).joinToString(" · ")
                out.append("🛍 ${l.cant} × ${l.nombre}")
                if (unit.isNotEmpty()) out.append(" · Precio: $unit")
                out.append("\n")
                if (total.isNotEmpty()) {
                    out.append("   Total: $total")
                    if (l.especial) out.append(" (precio especial)")
                    out.append("\n")
                }
            }
        } else if (s.product.isNotBlank()) {
            out.append("🛍 ${s.product} · Precio: ${s.amountUsd} USD\n")
        }
        out.append("💰 Total: ${s.amountUsd} USD\n")
        val antigua = s.paidUsd.isEmpty() && s.paidCup.isEmpty() && s.otherAmt.isEmpty()
        if (antigua) {
            totalUsd = totalUsd.add(monto(s.amountUsd))
        } else {
            if (s.paidUsd.isNotBlank()) {
                out.append("   USD ${s.paidUsd} · ${pagoTexto(s.viaUsd)}\n")
                totalUsd = totalUsd.add(monto(s.paidUsd))
            }
            if (s.paidCup.isNotBlank()) {
                out.append("   CUP ${s.paidCup} · ${pagoTexto(s.viaCup)}\n")
                totalCup = totalCup.add(monto(s.paidCup))
            }
            if (s.vueltoCup.isNotBlank()) {
                out.append("   Vuelto: ${s.vueltoCup} CUP\n")
                totalCup = totalCup.subtract(monto(s.vueltoCup))
            }
            if (s.otherAmt.isNotBlank()) {
                out.append("   ${s.otherCur} ${s.otherAmt} · ${pagoTexto(s.viaOther)}\n")
                otras[s.otherCur] = (otras[s.otherCur] ?: BigDecimal.ZERO).add(monto(s.otherAmt))
            }
        }
        out.append("\n")
    }

    out.append("──────────────────\n")
    out.append("💵 TOTAL COBRADO\n")
    if (totalUsd.signum() > 0) out.append("USD: ${catalogMoney(totalUsd)}\n")
    if (totalCup.signum() > 0) out.append("CUP: ${catalogMoney(totalCup)}\n")
    otras.forEach { (cur, v) -> if (v.signum() > 0) out.append("$cur: ${catalogMoney(v)}\n") }
    return out.toString().trimEnd()
}

/** Ventana del detalle del cierre, con botón para compartirlo */
@Composable
internal fun DetalleCierre(sales: List<LocalSale>, label: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val texto = detalleCierreTexto(sales, label)
    VendiFullScreen(
        title = "Detalle del cierre",
        onClose = onClose,
        bottomBar = {
            OutlinedButton(
                onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto)
                    runCatching { context.startActivity(Intent.createChooser(send, "Compartir detalle")) }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) { Text("Compartir") }
        }
    ) {
        Text(
            texto,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.privacidadBlur(),
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
    }
}
