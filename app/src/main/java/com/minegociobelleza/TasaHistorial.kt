package com.minegociobelleza

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val CLAVE_HISTORIAL = "rate_history"

/** Guarda la tasa del día. Si cambias la tasa varias veces en un día, queda la última */
fun registrarTasa(prefs: SharedPreferences, tasa: String) {
    if (tasa.isBlank()) return
    val hoy = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    val obj = runCatching { JSONObject(prefs.getString(CLAVE_HISTORIAL, "{}") ?: "{}") }.getOrDefault(JSONObject())
    obj.put(hoy, tasa)
    prefs.edit().putString(CLAVE_HISTORIAL, obj.toString()).apply()
}

/** Lista de (fecha, tasa), de la más reciente a la más antigua */
private fun leerHistorial(prefs: SharedPreferences): List<Pair<String, String>> = runCatching {
    val obj = JSONObject(prefs.getString(CLAVE_HISTORIAL, "{}") ?: "{}")
    obj.keys().asSequence().map { it to obj.getString(it) }.sortedByDescending { it.first }.toList()
}.getOrDefault(emptyList())

@Composable
fun HistorialTasaDialog(onClose: () -> Unit) {
    val prefs = LocalContext.current.getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE)
    val lista = remember { leerHistorial(prefs) }
    val actual = prefs.getString("rate", "400") ?: "400"

    VendiFullScreen(title = "Historial de la tasa", onClose = onClose) {
        Text(
            "Tasa actual: 1 USD = $actual CUP",
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
        if (lista.isEmpty()) {
            Text(
                "Aún no hay cambios guardados. Se registra una tasa cada vez que la cambias.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        lista.forEachIndexed { i, (fecha, tasa) ->
            val anterior = lista.getOrNull(i + 1)?.second
            val nueva = MoneyHelper.parse(tasa)
            val vieja = anterior?.let { MoneyHelper.parse(it) }
            // 1 = subió, -1 = bajó, 2 = igual, 0 = sin comparación
            val tipo = when {
                vieja == null || nueva == null -> 0
                nueva > vieja -> 1
                nueva < vieja -> -1
                else -> 2
            }
            val colorFlecha = when (tipo) {
                1 -> MaterialTheme.colorScheme.error
                -1 -> MaterialTheme.vendi.success
                2 -> MaterialTheme.colorScheme.secondary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    "${fecha.split("-").reversed().joinToString("/")}:  $tasa CUP",
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                when (tipo) {
                    1 -> Text("  ▲", color = colorFlecha, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { contentDescription = "Subió" })
                    -1 -> Text("  ▼", color = colorFlecha, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { contentDescription = "Bajó" })
                    2 -> Text("  =", color = colorFlecha, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { contentDescription = "Igual" })
                }
            }
        }
    }
}
