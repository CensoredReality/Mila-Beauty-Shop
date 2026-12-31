package com.minegociobelleza

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun Etapa2Traspaso(progreso: ProgresoTransferencia, onCancelar: () -> Unit, onFinalizar: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp).padding(top = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Colores leídos en la composición; el Canvas no puede leer el tema
        val colorPista = SuperficieMasAltaT
        val colorArco = EsmeraldaClaroT
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(210.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val grosor = 12.dp.toPx()
                val inset = grosor / 2
                val arcoTam = Size(size.width - grosor, size.height - grosor)
                val inicio = Offset(inset, inset)
                drawArc(
                    color = colorPista, startAngle = -90f, sweepAngle = 360f,
                    useCenter = false, topLeft = inicio, size = arcoTam,
                    style = Stroke(width = grosor, cap = StrokeCap.Round)
                )
                drawArc(
                    color = colorArco, startAngle = -90f,
                    sweepAngle = 360f * (progreso.porcentaje.coerceIn(0, 100) / 100f),
                    useCenter = false, topLeft = inicio, size = arcoTam,
                    style = Stroke(width = grosor, cap = StrokeCap.Round)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        "${progreso.porcentaje}", fontSize = 46.sp, fontWeight = FontWeight.Bold, color = TextoT,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                    Text(
                        "%", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = EsmeraldaClaroT,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                Text(if (progreso.completa) "Completado" else "Transfiriendo", fontSize = 12.sp, color = TextoSecT)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Transferido", fontSize = 12.sp, color = TextoSecT)
                Text(
                    "${formatoBytes(progreso.enviados)} / ${formatoBytes(progreso.total)}",
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextoT,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Velocidad", fontSize = 12.sp, color = TextoSecT)
                Text(
                    formatoVelocidad(progreso.velocidadBps),
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = EsmeraldaClaroT,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        }
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(SuperficieT)
                .border(1.dp, BordeT, RoundedCornerShape(24.dp))
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Paquete en curso", fontSize = 12.sp, color = TextoSecT)
                Text(
                    progreso.paquete, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextoT,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                HorizontalDivider(color = BordeT)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = EsmeraldaClaroT, modifier = Modifier.size(18.dp))
                    Column {
                        Text("Dispositivo conectado", fontSize = 12.sp, color = TextoSecT)
                        Text(progreso.dispositivo, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextoT)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = EsmeraldaClaroT, modifier = Modifier.size(16.dp))
                    Box(Modifier.size(7.dp).clip(CircleShape).background(EsmeraldaClaroT))
                    Text("Enlace local · ${progreso.enlace}", fontSize = 12.sp, color = TextoSecT)
                }
            }
        }
        if (progreso.completa) {
            BotonPrincipalT("Finalizar", onClick = onFinalizar, modifier = Modifier.fillMaxWidth())
        } else {
            OutlinedButton(
                onClick = onCancelar,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, BordeT),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorT),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) { Text("Cancelar", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        }
        Spacer(Modifier.height(100.dp))
    }
}
