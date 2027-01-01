package com.minegociobelleza

import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordatoriosTest {

    private fun ahora(): Calendar = Calendar.getInstance().apply {
        set(2027, Calendar.JANUARY, 10, 15, 30, 0)
        set(Calendar.MILLISECOND, 0)
    }

    @Test fun el_titulo_de_cobro_nombra_cliente_y_monto() {
        assertEquals("Cobrar a Ana: 15 USD", tituloRecordatorioCobro("  Ana ", "15"))
    }

    @Test fun el_titulo_del_pedido_resume_los_montos() {
        assertEquals("Cobrar pedido de María: 20 USD + 500 CUP", tituloRecordatorioPedido("María", "20 USD + 500 CUP"))
        assertEquals("Cobrar pedido de Cliente", tituloRecordatorioPedido("", ""))
    }

    @Test fun manana_y_tres_dias_suenan_a_las_nueve() {
        val manana = cuandoRecordatorio("manana", ahora(), ahora())!!
        assertEquals(11, manana.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, manana.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, manana.get(Calendar.MINUTE))

        val tres = cuandoRecordatorio("3dias", ahora(), ahora())!!
        assertEquals(13, tres.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, tres.get(Calendar.HOUR_OF_DAY))
    }

    @Test fun otra_usa_la_fecha_elegida_y_ninguno_no_programa_nada() {
        val elegida = ahora().apply { add(Calendar.DAY_OF_YEAR, 10); set(Calendar.HOUR_OF_DAY, 18) }
        val otra = cuandoRecordatorio("otra", elegida, ahora())!!
        assertEquals(20, otra.get(Calendar.DAY_OF_MONTH))
        assertEquals(18, otra.get(Calendar.HOUR_OF_DAY))
        assertNull(cuandoRecordatorio("ninguno", elegida, ahora()))
    }

    @Test fun el_recordatorio_de_cobro_guarda_cliente_y_venta() {
        val cuando = cuandoRecordatorio("manana", ahora(), ahora())!!
        val r = recordatorioCobro(99L, " Ana ", "15", cuando, saleId = 77L)
        assertEquals("Cobrar a Ana: 15 USD", r.title)
        assertEquals("Cobrar", r.category)
        assertEquals("Ana", r.client)
        assertEquals(77L, r.saleId)
        assertTrue(r.triggerAtMillis > ahora().timeInMillis)
        assertEquals(cuando.timeInMillis, r.triggerAtMillis)
    }

    @Test fun el_recordatorio_del_pedido_no_tiene_venta_asociada() {
        val cuando = cuandoRecordatorio("3dias", ahora(), ahora())!!
        val r = recordatorioPedido(123L, "María", "20 USD + 500 CUP", cuando)
        assertEquals("Cobrar pedido de María: 20 USD + 500 CUP", r.title)
        assertEquals("Cobrar", r.category)
        assertEquals("María", r.client)
        assertEquals(0L, r.saleId)
    }

    @Test fun el_aviso_de_cierre_suena_hoy_si_falta_y_si_no_manana() {
        val base = ahora().timeInMillis // 10 de enero, 15:30
        val hoy = siguienteAvisoCierre(20, 0, base)
        val calHoy = Calendar.getInstance().apply { timeInMillis = hoy }
        assertEquals(10, calHoy.get(Calendar.DAY_OF_MONTH))
        assertEquals(20, calHoy.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, calHoy.get(Calendar.MINUTE))

        val manana = siguienteAvisoCierre(9, 0, base)
        val calManana = Calendar.getInstance().apply { timeInMillis = manana }
        assertEquals(11, calManana.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, calManana.get(Calendar.HOUR_OF_DAY))

        // Justo a la hora del aviso, el siguiente es al día siguiente
        val despues = siguienteAvisoCierre(15, 30, base)
        val calDespues = Calendar.getInstance().apply { timeInMillis = despues }
        assertEquals(11, calDespues.get(Calendar.DAY_OF_MONTH))
        assertEquals(15, calDespues.get(Calendar.HOUR_OF_DAY))
    }
}
