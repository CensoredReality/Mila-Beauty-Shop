package com.minegociobelleza

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Piezas compartidas del recordatorio de cobro: se usa al guardar una venta fiada
 * y al guardar un pedido pendiente. Sin estado, se puede probar sin Android.
 */

/** Título del aviso que se guarda en Alarmas al fiar a un cliente */
internal fun tituloRecordatorioCobro(cliente: String, montoUsd: String): String =
    "Cobrar a ${cliente.trim()}: $montoUsd USD"

/** Título del aviso de un pedido pendiente: "15 USD" o "15 USD + 500 CUP" */
internal fun tituloRecordatorioPedido(cliente: String, montos: String): String {
    val nombre = cliente.trim().ifBlank { "Cliente" }
    val cifra = montos.trim()
    return if (cifra.isBlank()) "Cobrar pedido de $nombre" else "Cobrar pedido de $nombre: $cifra"
}

/**
 * Momento del aviso según el chip elegido: "manana" (mañana 9:00), "3dias" (en 3 días
 * a las 9:00), "otra" (la fecha elegida a mano) o "ninguno" (sin aviso).
 */
internal fun cuandoRecordatorio(tipo: String, otra: Calendar, ahora: Calendar = Calendar.getInstance()): Calendar? = when (tipo) {
    "manana" -> (ahora.clone() as Calendar).apply {
        add(Calendar.DAY_OF_YEAR, 1)
        set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    "3dias" -> (ahora.clone() as Calendar).apply {
        add(Calendar.DAY_OF_YEAR, 3)
        set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    "otra" -> (otra.clone() as Calendar)
    else -> null
}

internal val formatoRecordatorio: SimpleDateFormat
    get() = SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale("es", "CU"))

/** Aviso de cobro de una venta fiada: guarda el cliente y la venta que se salda */
internal fun recordatorioCobro(
    id: Long,
    cliente: String,
    montoUsd: String,
    cuando: Calendar,
    saleId: Long = 0L
): LocalReminder = LocalReminder(
    id = id,
    title = tituloRecordatorioCobro(cliente, montoUsd),
    category = "Cobrar",
    whenText = sinCortarHora(formatoRecordatorio.format(cuando.time)),
    isDone = false,
    triggerAtMillis = cuando.timeInMillis,
    client = cliente.trim(),
    saleId = saleId
)

/** Aviso de un pedido pendiente: sin venta asociada, solo recuerda cobrarlo */
internal fun recordatorioPedido(
    id: Long,
    cliente: String,
    montos: String,
    cuando: Calendar
): LocalReminder = LocalReminder(
    id = id,
    title = tituloRecordatorioPedido(cliente, montos),
    category = "Cobrar",
    whenText = sinCortarHora(formatoRecordatorio.format(cuando.time)),
    isDone = false,
    triggerAtMillis = cuando.timeInMillis,
    client = cliente.trim()
)
