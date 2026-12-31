package com.minegociobelleza

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val CLAVE_HISTORIAL = "rate_history"

/** Guarda la tasa del día. Si cambias la tasa varias veces en un día, queda la última */
fun registrarTasa(prefs: android.content.SharedPreferences, tasa: String) {
    if (tasa.isBlank()) return
    val hoy = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    val obj = runCatching { JSONObject(prefs.getString(CLAVE_HISTORIAL, "{}") ?: "{}") }.getOrDefault(JSONObject())
    obj.put(hoy, tasa)
    prefs.edit().putString(CLAVE_HISTORIAL, obj.toString()).apply()
}

/** Lista de (fecha, tasa), de la más reciente a la más antigua */
private fun leerHistorial(prefs: android.content.SharedPreferences): List<Pair<String, String>> = runCatching {
    val obj = JSONObject(prefs.getString(CLAVE_HISTORIAL, "{}") ?: "{}")
    obj.keys().asSequence().map { it to obj.getString(it) }.sortedByDescending { it.first }.toList()
}.getOrDefault(emptyList())

/** Fecha larga y corta a partir de la clave guardada (yyyy-MM-dd) */
private fun fechaCorta(clave: String): String = clave.split("-").reversed().joinToString("/")

private fun fmtDecimal(v: BigDecimal): String =
    v.setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

/**
 * Historial de la tasa con tarjeta héroe, gráfica nativa de tendencia y filas limpias.
 * Cada fila copia la tasa o la aplica como tasa del día.
 */
@Composable
fun HistorialTasaDialog(
    onClose: () -> Unit,
    onAplicar: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val prefs = remember { Demo.prefs(context) }
    val historial = remember { leerHistorial(prefs) }
    var tasaActual by remember { mutableStateOf(prefs.getString("rate", "400") ?: "400") }

    val hoy = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    val actual = MoneyHelper.parse(tasaActual) ?: BigDecimal.ZERO
    // Cierre anterior: el último registro que no es el de hoy
    val cierrePrevio = historial.firstOrNull { it.first != hoy }?.second
        ?: historial.getOrNull(1)?.second
    val previa = cierrePrevio?.let { MoneyHelper.parse(it) }

    val oscuro = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val linea = if (oscuro) MaterialTheme.colorScheme.secondary else MarcaVerde
    val acento = if (oscuro) MaterialTheme.colorScheme.tertiary else MarcaOro

    // Serie de la gráfica: de la más antigua a la más nueva, con la tasa actual al final
    val serie = remember(historial, tasaActual) {
        val base = historial.sortedBy { it.first }.mapNotNull { MoneyHelper.parse(it.second) }
        if (base.isEmpty() || base.last().compareTo(actual) != 0) base + actual else base
    }

    val aplicarTasa: (String) -> Unit = { valor ->
        if (onAplicar != null) onAplicar.invoke(valor)
        else {
            prefs.edit().putString("rate", valor).apply()
            registrarTasa(prefs, valor)
        }
        tasaActual = valor
        Toast.makeText(context, "Tasa aplicada: $valor CUP", Toast.LENGTH_SHORT).show()
    }

    val copiarTasa: (String) -> Unit = { valor ->
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText("tasa", valor))
        Toast.makeText(context, "Tasa copiada: $valor CUP", Toast.LENGTH_SHORT).show()
    }

    VendiFullScreen(title = "Historial de la tasa", onClose = onClose) {
        TarjetaTasaActual(
            tasa = tasaActual,
            anterior = previa,
            linea = linea,
            acento = acento,
            serie = serie
        )

        if (historial.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ) {
                Text(
                    "Aún no hay cambios guardados. Se registra una tasa cada vez que la cambias.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
            return@VendiFullScreen
        }

        Text(
            "Registros",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, top = 2.dp)
        )

        historial.forEachIndexed { i, (fecha, tasa) ->
            val anterior = historial.getOrNull(i + 1)?.second
            val nueva = MoneyHelper.parse(tasa)
            val vieja = anterior?.let { MoneyHelper.parse(it) }
            FilaTasa(
                fecha = fecha,
                tasa = tasa,
                previa = vieja,
                esActual = nueva != null && nueva.compareTo(actual) == 0,
                onCopiar = { copiarTasa(tasa) },
                onAplicar = { aplicarTasa(tasa) }
            )
        }
    }
}

/** Tarjeta héroe: tasa actual, delta frente al cierre anterior y tendencia dibujada a mano */
@Composable
private fun TarjetaTasaActual(
    tasa: String,
    anterior: BigDecimal?,
    linea: Color,
    acento: Color,
    serie: List<BigDecimal>
) {
    val c = MaterialTheme.colorScheme
    val actual = MoneyHelper.parse(tasa) ?: BigDecimal.ZERO
    val delta = anterior?.let { actual.subtract(it) }
    val tono = when {
        delta == null -> Tono2.NEUTRO
        delta > BigDecimal.ZERO -> Tono2.SUBE
        delta < BigDecimal.ZERO -> Tono2.BAJA
        else -> Tono2.NEUTRO
    }
    val colorDelta = when (tono) {
        Tono2.SUBE -> MaterialTheme.vendi.success
        Tono2.BAJA -> c.error
        Tono2.NEUTRO -> c.onSurfaceVariant
    }
    val textoDelta = when {
        delta == null -> "Sin cierre anterior"
        delta == BigDecimal.ZERO -> "Sin cambio"
        else -> {
            val signo = if (delta > BigDecimal.ZERO) "+" else "−"
            val abs = delta.abs()
            val pct = anterior?.takeIf { it > BigDecimal.ZERO }?.let {
                abs.divide(it, 4, RoundingMode.HALF_UP).multiply(BigDecimal(100))
            }
            val pctTxt = if (pct != null) " · ${signo}${fmtDecimal(pct)} %" else ""
            "$signo${fmtDecimal(abs)} CUP$pctTxt"
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = c.surfaceContainerHigh,
        border = BorderStroke(1.dp, c.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(
                "Tasa actual",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = c.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    tasa,
                    fontSize = 34.sp,
                    lineHeight = 38.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = LocalTextStyle.current.tnum,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "CUP",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }
            Text(
                "1 USD",
                fontSize = 12.sp,
                color = c.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = colorDelta.copy(alpha = 0.12f)
            ) {
                Text(
                    textoDelta,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorDelta,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp).semantics {
                        contentDescription = "Variación: $textoDelta"
                    },
                    style = LocalTextStyle.current.tnum
                )
            }
            Spacer(Modifier.height(12.dp))
            GraficaTendencia(serie = serie, linea = linea, acento = acento)
        }
    }
}

private enum class Tono2 { SUBE, BAJA, NEUTRO }

/** Gráfica de tendencia: línea esmeralda, puntos clave en dorado. Sin librerías. */
@Composable
private fun GraficaTendencia(serie: List<BigDecimal>, linea: Color, acento: Color) {
    val c = MaterialTheme.colorScheme
    val rejilla = c.outlineVariant
    val fondoTrazo = linea.copy(alpha = 0.12f)
    val tamanoTexto = 12.sp

    if (serie.size < 2) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = c.surfaceContainerLow,
            border = BorderStroke(1.dp, c.outlineVariant.copy(alpha = 0.5f))
        ) {
            Text(
                "Necesitas al menos dos tasas guardadas para ver la tendencia.",
                fontSize = 12.sp,
                color = c.onSurfaceVariant,
                modifier = Modifier.padding(14.dp)
            )
        }
        return
    }

    Column(Modifier.fillMaxWidth()) {
        val resumenTendencia = "Tendencia de la tasa: ${serie.size} registros, mínimo ${serie.min().stripTrailingZeros().toPlainString()} CUP, máximo ${serie.max().stripTrailingZeros().toPlainString()} CUP, ahora ${serie.last().stripTrailingZeros().toPlainString()} CUP"
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(124.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(c.surfaceContainerLow)
                .semantics { contentDescription = resumenTendencia }
        ) {
            val valores = serie.map { it.toFloat() }
            val min = valores.minOrNull() ?: 0f
            val max = valores.maxOrNull() ?: 0f
            val rango = (max - min).takeIf { it > 0f } ?: 1f
            val margenV = 10.dp.toPx()
            val ancho = size.width
            val alto = size.height - margenV * 2
            val n = valores.size

            fun x(i: Int): Float = ancho * i / (n - 1)
            fun y(v: Float): Float = margenV + alto - ((v - min) / rango) * alto

            // Rejilla fina, sin sombras
            listOf(0f, 0.5f, 1f).forEach { f ->
                val yy = margenV + alto * f
                drawLine(
                    color = rejilla.copy(alpha = 0.5f),
                    start = androidx.compose.ui.geometry.Offset(0f, yy),
                    end = androidx.compose.ui.geometry.Offset(ancho, yy),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val trazo = Path()
            valores.forEachIndexed { i, v ->
                if (i == 0) trazo.moveTo(x(i), y(v)) else trazo.lineTo(x(i), y(v))
            }

            // Relleno suave bajo la línea, opaco sobre la tarjeta
            val area = Path().apply {
                addPath(trazo)
                lineTo(ancho, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(area, color = fondoTrazo)
            drawPath(
                path = trazo,
                color = linea,
                style = Stroke(
                    width = 2.5.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // Puntos clave en dorado: mínimo y máximo
            val iMin = valores.indexOf(min)
            val iMax = valores.indexOf(max)
            listOf(iMin, iMax).distinct().forEach { i ->
                drawCircle(color = acento, radius = 3.5.dp.toPx(), center = androidx.compose.ui.geometry.Offset(x(i), y(valores[i])))
            }
            // Punto actual: más grande, con anillo del color de la línea
            drawCircle(
                color = linea.copy(alpha = 0.25f),
                radius = 8.dp.toPx(),
                center = androidx.compose.ui.geometry.Offset(x(n - 1), y(valores.last()))
            )
            drawCircle(
                color = linea,
                radius = 4.5.dp.toPx(),
                center = androidx.compose.ui.geometry.Offset(x(n - 1), y(valores.last()))
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "${serie.size} registros",
                fontSize = tamanoTexto,
                color = c.onSurfaceVariant,
                maxLines = 1,
                style = LocalTextStyle.current.tnum
            )
            Text(
                "Ahora ${serie.last().stripTrailingZeros().toPlainString()}",
                fontSize = tamanoTexto,
                color = c.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = LocalTextStyle.current.tnum
            )
        }
    }
}

/** Fila de historial: fecha, valor, variación y acciones rápidas (copiar, aplicar) */
@Composable
private fun FilaTasa(
    fecha: String,
    tasa: String,
    previa: BigDecimal?,
    esActual: Boolean,
    onCopiar: () -> Unit,
    onAplicar: () -> Unit
) {
    val c = MaterialTheme.colorScheme
    val nueva = MoneyHelper.parse(tasa)
    val delta = if (nueva != null && previa != null) nueva.subtract(previa) else null
    val colorDelta = when {
        delta == null -> c.onSurfaceVariant
        delta > BigDecimal.ZERO -> MaterialTheme.vendi.success
        delta < BigDecimal.ZERO -> c.error
        else -> c.onSurfaceVariant
    }
    val textoDelta = when {
        delta == null -> "—"
        delta > BigDecimal.ZERO -> "▲ +${fmtDecimal(delta)}"
        delta < BigDecimal.ZERO -> "▼ −${fmtDecimal(delta.abs())}"
        else -> "= 0"
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = c.surfaceContainerLow,
        border = BorderStroke(1.dp, c.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    fechaCorta(fecha),
                    fontSize = 12.sp,
                    color = c.onSurfaceVariant,
                    maxLines = 1,
                    style = LocalTextStyle.current.tnum
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "$tasa CUP",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.onSurface,
                        maxLines = 1,
                        style = LocalTextStyle.current.tnum
                    )
                    Text(
                        textoDelta,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorDelta,
                        maxLines = 1,
                        style = LocalTextStyle.current.tnum
                    )
                }
                if (esActual) {
                    Text(
                        "Tasa en uso",
                        fontSize = 12.sp,
                        color = c.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            IconButton(
                onClick = onCopiar
            ) {
                Icon(
                    Icons.Default.ContentCopy,
                    contentDescription = "Copiar tasa del $fecha",
                    tint = c.onSurfaceVariant,
                    modifier = Modifier.size(17.dp)
                )
            }
            if (!esActual) {
                IconButton(
                    onClick = onAplicar
                ) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = "Usar la tasa del $fecha",
                        tint = c.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                Spacer(Modifier.width(48.dp))
            }
        }
    }
}
