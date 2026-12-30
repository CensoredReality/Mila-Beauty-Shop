package com.minegociobelleza

import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/**
 * Identificador para productos, pedidos, notas, clientes, recordatorios y tarjetas.
 * Lleva la hora actual y una parte al azar: dos teléfonos pueden crear cosas en el
 * mismo instante sin que una pise a la otra al unir datos.
 */
fun nuevoIdUnico(
    ahora: Long = System.currentTimeMillis(),
    azar: Int = Random.nextInt(1 shl 20)
): Long = (ahora shl 20) or (azar.toLong() and 0xFFFFF)

private val ultimaVenta = AtomicLong(0L)

/**
 * Identificador de una venta nueva: la hora en milisegundos, como siempre,
 * pero nunca igual al de la venta anterior de este teléfono.
 * Las ventas conservan así su significado de fecha para el widget y el último corte.
 */
fun nuevoIdVenta(ahora: Long = System.currentTimeMillis()): Long {
    while (true) {
        val ultimo = ultimaVenta.get()
        val nuevo = if (ahora > ultimo) ahora else ultimo + 1
        if (ultimaVenta.compareAndSet(ultimo, nuevo)) return nuevo
    }
}
