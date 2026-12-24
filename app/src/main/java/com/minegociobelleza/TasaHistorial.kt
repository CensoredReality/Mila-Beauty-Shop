package com.minegociobelleza

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Historial de la tasa") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tasa actual: 1 USD = $actual CUP", fontWeight = FontWeight.Bold)
                if (lista.isEmpty()) {
                    Text("Aún no hay cambios guardados. Se registra una tasa cada vez que la cambias.")
                }
                lista.forEachIndexed { i, (fecha, tasa) ->
                    val anterior = lista.getOrNull(i + 1)?.second
                    val cambio = when {
                        anterior == null -> ""
                        else -> {
                            val nueva = MoneyHelper.parse(tasa)
                            val vieja = MoneyHelper.parse(anterior)
                            when {
                                nueva == null || vieja == null -> ""
                                nueva > vieja -> "  ▲"
                                nueva < vieja -> "  ▼"
                                else -> "  ="
                            }
                        }
                    }
                    Text("${fecha.split("-").reversed().joinToString("/")}:  $tasa CUP$cambio")
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text("Cerrar") } }
    )
}
