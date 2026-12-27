package com.minegociobelleza

import android.content.SharedPreferences
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Utilidades para detectar saltos atipicos en montos o tasas frente al historial reciente. */

fun diasAtrasKey(dias: Int, hoy: String? = null): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val cal = Calendar.getInstance()
    if (hoy != null) {
        val parsed = runCatching { sdf.parse(hoy) }.getOrNull()
        if (parsed != null) cal.time = parsed
    }
    cal.add(Calendar.DAY_OF_YEAR, -dias)
    return sdf.format(cal.time)
}

fun ventasRecientes(sales: List<LocalSale>, dias: Int = 30, hoy: String? = null): List<LocalSale> {
    val limite = diasAtrasKey(dias, hoy)
    return sales.filter { it.dateKey >= limite }
}

fun montosRecientes(sales: List<LocalSale>, dias: Int = 30, hoy: String? = null): List<BigDecimal> {
    return ventasRecientes(sales, dias, hoy)
        .mapNotNull { MoneyHelper.parse(it.amountUsd) }
        .filter { it.signum() > 0 }
}

fun tasasRecientes(prefs: SharedPreferences, dias: Int = 30, hoy: String? = null): List<BigDecimal> {
    val limite = diasAtrasKey(dias, hoy)
    val obj = runCatching { org.json.JSONObject(prefs.getString("rate_history", "{}") ?: "{}") }.getOrDefault(org.json.JSONObject())
    val out = mutableListOf<BigDecimal>()
    val keys = obj.keys()
    while (keys.hasNext()) {
        val k = keys.next()
        if (k >= limite) {
            MoneyHelper.parse(obj.optString(k))?.let { if (it.signum() > 0) out.add(it) }
        }
    }
    return out
}

fun esAnomaloMonto(valor: BigDecimal, historial: List<BigDecimal>): Boolean {
    if (valor.signum() <= 0) return false
    val hist = historial.filter { it.signum() > 0 }
    if (hist.size < 3) return false
    val max = hist.maxOrNull() ?: return false
    val min = hist.minOrNull() ?: return false
    // Ceros extra: el valor es 10x/100x/1000x de un valor historico.
    if (hist.any { valor.compareTo(it.multiply(BigDecimal.TEN)) == 0 ||
            valor.compareTo(it.multiply(BigDecimal("100"))) == 0 ||
            valor.compareTo(it.multiply(BigDecimal("1000"))) == 0 }) return true
    // Fuera de rango.
    if (valor.compareTo(max.multiply(BigDecimal(3))) > 0) return true
    if (min.compareTo(BigDecimal.ZERO) > 0 && valor.compareTo(min.divide(BigDecimal(3), 2, RoundingMode.HALF_UP)) < 0) return true
    return false
}

fun esAnomaloTasa(nueva: BigDecimal, historial: List<BigDecimal>, actual: BigDecimal? = null): Boolean {
    if (nueva.signum() <= 0) return false
    val hist = (historial + listOfNotNull(actual)).filter { it.signum() > 0 }.distinct()
    if (hist.isEmpty()) return false
    // Ceros extra.
    if (hist.any { nueva.compareTo(it.multiply(BigDecimal.TEN)) == 0 ||
            nueva.compareTo(it.multiply(BigDecimal("100"))) == 0 ||
            nueva.compareTo(it.multiply(BigDecimal("1000"))) == 0 }) return true
    val max = hist.maxOrNull() ?: return false
    val min = hist.minOrNull() ?: return false
    if (nueva.compareTo(max.multiply(BigDecimal(2))) > 0) return true
    if (min.compareTo(BigDecimal.ZERO) > 0 && nueva.compareTo(min.divide(BigDecimal(2), 2, RoundingMode.HALF_UP)) < 0) return true
    if (hist.size >= 3) {
        val sorted = hist.sorted()
        val median = sorted[sorted.size / 2]
        if (median.signum() > 0) {
            val ratio = nueva.divide(median, 4, RoundingMode.HALF_UP)
            if (ratio.compareTo(BigDecimal("1.5")) > 0) return true
            if (ratio.compareTo(BigDecimal("0.67")) < 0) return true
        }
    }
    return false
}
