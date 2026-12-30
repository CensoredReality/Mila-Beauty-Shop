package com.minegociobelleza

import kotlin.random.Random

/**
 * Identificador para productos, clientes y otros datos que no necesitan la hora como fecha.
 * Lleva la hora actual y una parte al azar: dos teléfonos pueden crear cosas en el
 * mismo instante sin que una pise a la otra al unir datos.
 * Las ventas no usan este id: su id es la hora en milisegundos y sirve para el widget
 * y para el último corte.
 */
fun nuevoIdUnico(
    ahora: Long = System.currentTimeMillis(),
    azar: Int = Random.nextInt(1 shl 20)
): Long = (ahora shl 20) or (azar.toLong() and 0xFFFFF)
