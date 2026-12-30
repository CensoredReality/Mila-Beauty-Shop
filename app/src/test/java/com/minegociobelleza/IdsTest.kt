package com.minegociobelleza

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IdsTest {

    @Test fun ids_unicos_y_ordenados_por_tiempo() {
        val ahora = 1_700_000_000_000L
        val ids = (1..1000).map { nuevoIdUnico(ahora + it, 0) }
        assertEquals(1000, ids.toSet().size)
        assertTrue(ids.all { it > 0 })
        assertEquals(ids.sorted(), ids)
        // En el mismo milisegundo, distinto azar da distinto id
        assertTrue(nuevoIdUnico(ahora, 1) != nuevoIdUnico(ahora, 2))
        assertTrue(nuevoIdUnico(ahora + 1, 0) > nuevoIdUnico(ahora, 0xFFFFF))
    }
}
