package com.minegociobelleza

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhoneAndroid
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun Etapa3Traspaso(
    v: VistaPreviaTraspaso,
    hoy: String,
    aplicando: Boolean,
    error: String?,
    onUnir: () -> Unit,
    onReemplazar: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(SuperficieT)
                .border(1.dp, BordeT, RoundedCornerShape(22.dp))
        ) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(EsmeraldaSuaveT),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = EsmeraldaClaroT, modifier = Modifier.size(22.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text("Origen del paquete", fontSize = 11.sp, color = TextoSecT)
                    Text(
                        v.paquete.deviceName, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextoT,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        SimpleDateFormat("dd/MM/yyyy · hh:mm a", Locale("es", "CU")).format(Date(v.paquete.exportedAt)),
                        fontSize = 12.sp, color = TextoSecT,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricaT("${v.nuevas}", "Nuevas", "se añadirán a tu caja", true, Modifier.weight(1f))
            MetricaT("${v.duplicadas}", "Duplicadas", "ya existen en tu caja", false, Modifier.weight(1f))
        }
        val tasa = v.paquete.rate.trim()
        Row(
            modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(AmbarContT)
                .border(1.dp, AmbarT.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(AmbarT))
            Text("Tasa de referencia", fontSize = 11.sp, color = AmbarT.copy(alpha = 0.85f))
            Text(
                if (tasa.isBlank()) "—" else "1 USD = $tasa CUP",
                fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AmbarT,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Por día", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextoSecT)
            val diasVisibles = v.dias.take(4)
            diasVisibles.forEachIndexed { i, d ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            etiquetaDiaTraspaso(d.fecha, hoy), fontSize = 13.sp,
                            color = TextoT, fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "${d.cantidad} ${if (d.cantidad == 1) "venta" else "ventas"}",
                            fontSize = 11.sp, color = TextoSecT,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                    }
                    Text(
                        "${d.totalUsd.stripTrailingZeros().toPlainString()} USD",
                        fontSize = 13.sp, color = TextoT, fontWeight = FontWeight.SemiBold,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                }
                if (i < diasVisibles.lastIndex) HorizontalDivider(color = BordeT)
            }
            if (v.dias.size > 4) Text("+ ${v.dias.size - 4} días más en el paquete", fontSize = 11.sp, color = TextoSecT)
        }
        if (v.pagos.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Por tarjeta / método", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextoSecT)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    v.pagos.forEach { p ->
                        Row(
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(SuperficieAltaT)
                                .border(1.dp, BordeT, RoundedCornerShape(999.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(p.etiqueta, fontSize = 11.sp, color = TextoT)
                            Text(
                                "· ${p.cantidad}", fontSize = 11.sp, color = EsmeraldaClaroT,
                                fontWeight = FontWeight.Bold,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        BotonPrincipalT(
            text = if (aplicando) "Aplicando…" else "Unir sin perder mi caja",
            enabled = !aplicando,
            onClick = onUnir,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedButton(
            onClick = onReemplazar,
            enabled = !aplicando,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, BordeT),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextoT),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) {
            Text(
                "Reemplazar caja actual (crea respaldo previo)",
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center
            )
        }
        error?.let { msg -> Text(msg, fontSize = 12.sp, color = ErrorT) }
        Text(
            "Unir añade las ventas nuevas y actualiza las que ya existen por su UUID, sin borrar el resto de tu caja.\n\n" +
                "Reemplazar guarda antes un respaldo de tu caja actual y después la cambia por la del paquete. " +
                "Si algo falla, se restaura el respaldo.",
            fontSize = 11.sp, color = TextoSecT, lineHeight = 16.sp
        )
    }
}
