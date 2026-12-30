package com.minegociobelleza

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IdsTest {

    @Test fun ids_unicos_aunque_los_creen_en_el_mismo_instante() {
        val ahora = 1_700_000_000_000L
        val ids = (1..1000).map { nuevoIdUnico(ahora) }
        assertEquals(1000, ids.toSet().size)
        assertTrue(ids.all { it > 0 })
        // Siguen ordenados por tiempo
        assertTrue(nuevoIdUnico(ahora + 1, 0) > nuevoIdUnico(ahora, 0xFFFFF))
    }
}
