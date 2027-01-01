package com.minegociobelleza

import android.content.SharedPreferences

/**
 * Motor de hábitos de Vendí: reglas locales y deterministas sobre las ventas
 * guardadas. No usa red, no añade tablas y ninguna sugerencia cambia datos sola.
 */

/** Clave de preferencia: las sugerencias están encendidas */
const val CLAVE_HABITOS = "habitos_activos"

/** Tipo de sugerencia: el producto habitual de un cliente */
const val TIPO_HABITO_PRODUCTO = "producto_cliente"

/** Días que una sugerencia queda callada después de «Ahora no» */
const val DIAS_SILENCIO_HABITO = 14L

internal const val PREFIJO_SILENCIO_HABITO = "habito_silencio_"
private const val MS_DIA = 24L * 60L * 60L * 1000L

/** Las sugerencias están encendidas salvo que el usuario las apague */
fun habitosActivos(prefs: SharedPreferences): Boolean =
    prefs.getBoolean(CLAVE_HABITOS, true)

fun fijarHabitos(prefs: SharedPreferences, activo: Boolean) {
    prefs.edit().putBoolean(CLAVE_HABITOS, activo).apply()
}

/** Un producto que el cliente suele llevar */
data class SugerenciaProducto(
    val cliente: String,
    val producto: String,
    val usos: Int,
    val ventas: Int,
    val detalle: String
)

/**
 * Producto que más veces llevó un cliente. Solo sugiere cuando ese cliente
 * tiene al menos [minimo] ventas con producto y el producto aparece al menos
 * [minimo] veces. En empate gana el que se usó más recientemente.
 */
fun productoHabitualDeCliente(
    cliente: String,
    ventas: List<LocalSale>,
    minimo: Int = 3
): SugerenciaProducto? {
    if (esClienteGenerico(cliente) || minimo <= 0) return null
    val norm = normCliente(cliente)
    val delCliente = ventas.filter {
        !esClienteGenerico(it.client) && normCliente(it.client) == norm
    }
    val conProducto = delCliente.mapNotNull { s ->
        val nombres = nombresDeProductos(s.product)
        if (nombres.isEmpty()) null else s to nombres
    }
    if (conProducto.size < minimo) return null

    // Un producto cuenta una sola vez por venta; el nombre visible es el de la venta más reciente
    data class Cuenta(val nombre: String, val usos: Int, val ultimoId: Long)
    val cuentas = mutableMapOf<String, Cuenta>()
    conProducto.sortedBy { it.first.id }.forEach { (venta, nombres) ->
        nombres.map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .forEach { nombre ->
                val clave = nombre.lowercase()
                val previa = cuentas[clave]
                cuentas[clave] = Cuenta(
                    nombre = nombre,
                    usos = (previa?.usos ?: 0) + 1,
                    ultimoId = venta.id
                )
            }
    }
    val top = cuentas.values
        .filter { it.usos >= minimo }
        .maxWithOrNull(compareBy<Cuenta> { it.usos }.thenBy { it.ultimoId })
        ?: return null
    val nombreCliente = delCliente.maxByOrNull { it.id }?.client?.trim().orEmpty()
        .ifBlank { cliente.trim() }
    val total = conProducto.size
    return SugerenciaProducto(
        cliente = nombreCliente,
        producto = top.nombre,
        usos = top.usos,
        ventas = total,
        detalle = "Lo usaste ${top.usos} de $total ventas con $nombreCliente"
    )
}

// ---------- Silencios del usuario ----------

fun claveSilencioHabito(tipo: String): String = PREFIJO_SILENCIO_HABITO + tipo

/** Calla una sugerencia durante [dias] días desde [ahoraMs] */
fun silenciarHabito(
    prefs: SharedPreferences,
    tipo: String,
    ahoraMs: Long = System.currentTimeMillis(),
    dias: Long = DIAS_SILENCIO_HABITO
) {
    prefs.edit().putLong(claveSilencioHabito(tipo), ahoraMs + dias * MS_DIA).apply()
}

/** Verdadero mientras la sugerencia siga callada */
fun habitoSilenciado(
    prefs: SharedPreferences,
    tipo: String,
    ahoraMs: Long = System.currentTimeMillis()
): Boolean = prefs.getLong(claveSilencioHabito(tipo), 0L) > ahoraMs

/** Vuelve a mostrar las sugerencias silenciadas. No toca ventas ni catálogo */
fun restablecerSugerencias(prefs: SharedPreferences) {
    val edit = prefs.edit().remove(CLAVE_SUGERENCIA)
    prefs.all.keys
        .filter { it.startsWith(PREFIJO_SILENCIO_HABITO) }
        .forEach { edit.remove(it) }
    edit.apply()
}
