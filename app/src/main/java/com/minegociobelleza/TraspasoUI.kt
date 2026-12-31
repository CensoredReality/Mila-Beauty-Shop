package com.minegociobelleza

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun BotonPrincipalT(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = EsmeraldaT,
            contentColor = Color.White,
            disabledContainerColor = EsmeraldaT.copy(alpha = 0.4f),
            disabledContentColor = Color.White.copy(alpha = 0.7f)
        ),
        modifier = modifier.heightIn(min = 52.dp)
    ) { Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
internal fun CapsulaT(texto: String, activo: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (activo) EsmeraldaT else SuperficieAltaT)
            .border(1.dp, if (activo) EsmeraldaClaroT.copy(alpha = 0.5f) else BordeT, RoundedCornerShape(999.dp))
            .heightIn(min = 48.dp)
            .selectable(selected = activo, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            texto,
            fontSize = 12.sp,
            fontWeight = if (activo) FontWeight.SemiBold else FontWeight.Normal,
            color = if (activo) Color.White else TextoSecT,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun TarjetaRol(
    titulo: String,
    sub: String,
    icono: ImageVector,
    activo: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(if (activo) EsmeraldaSuaveT else SuperficieT)
            .border(1.dp, if (activo) EsmeraldaClaroT.copy(alpha = 0.55f) else BordeT, RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .semantics { selected = activo }
            .padding(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(13.dp))
                    .background(if (activo) EsmeraldaT else SuperficieAltaT),
                contentAlignment = Alignment.Center
            ) {
                Icon(icono, contentDescription = null, tint = if (activo) Color.White else TextoSecT, modifier = Modifier.size(21.dp))
            }
            Text(titulo, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextoT)
            Text(sub, fontSize = 12.sp, color = TextoSecT, lineHeight = 16.sp)
        }
    }
}

@Composable
internal fun RadarCircular(activo: Boolean) {
    val transicion = rememberInfiniteTransition(label = "radarTraspaso")
    val pulso by transicion.animateFloat(
        initialValue = 0.15f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        label = "pulsoRadar"
    )
    val giro by transicion.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4500, easing = LinearEasing), RepeatMode.Restart),
        label = "giroRadar"
    )
    // Los colores se leen aquí: dentro del Canvas ya no hay composición
    val colorBorde = BordeT
    val colorPulso = EsmeraldaClaroT
    Canvas(Modifier.size(190.dp)) {
        val centro = Offset(size.width / 2f, size.height / 2f)
        val radioMax = size.minDimension / 2f
        listOf(0.35f, 0.6f, 0.85f, 0.98f).forEach { f ->
            drawCircle(color = colorBorde, radius = radioMax * f, center = centro, style = Stroke(1.dp.toPx()))
        }
        if (activo) {
            drawCircle(color = colorPulso.copy(alpha = (1f - pulso) * 0.22f), radius = radioMax * pulso, center = centro)
            drawArc(
                color = colorPulso.copy(alpha = 0.55f),
                startAngle = giro,
                sweepAngle = 55f,
                useCenter = true,
                topLeft = Offset(centro.x - radioMax * 0.98f, centro.y - radioMax * 0.98f),
                size = Size(radioMax * 1.96f, radioMax * 1.96f)
            )
        }
        drawCircle(color = colorPulso.copy(alpha = if (activo) 0.9f else 0.5f), radius = 4.dp.toPx(), center = centro)
    }
}

@Composable
internal fun MetricaT(valor: String, titulo: String, detalle: String, destacada: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(22.dp))
            .background(SuperficieT)
            .border(1.dp, if (destacada) EsmeraldaClaroT.copy(alpha = 0.4f) else BordeT, RoundedCornerShape(22.dp))
            .padding(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                valor, fontSize = 32.sp, fontWeight = FontWeight.Bold,
                color = if (destacada) EsmeraldaClaroT else TextoT,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Text(titulo, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextoT)
            Text(detalle, fontSize = 12.sp, color = TextoSecT)
        }
    }
}
