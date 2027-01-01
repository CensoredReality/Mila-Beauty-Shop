package com.minegociobelleza

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Test

class InicioTest {

    @Test
    fun agrupa_los_miles_sin_tocar_los_decimales() {
        assertEquals("999", agruparMiles("999"))
        assertEquals("1,000", agruparMiles("1000"))
        assertEquals("1,234.5", agruparMiles("1234.5"))
        assertEquals("1,234,567.89", agruparMiles("1234567.89"))
        assertEquals("-12,500", agruparMiles("-12500"))
        assertEquals("0.5", agruparMiles("0.5"))
    }

    @Test
    fun agrupa_cada_numero_de_un_texto() {
        assertEquals("1,200 USD + 48,000 CUP", conMiles("1200 USD + 48000 CUP"))
        assertEquals("10,000 CUP por 1 USD", conMiles("10000 CUP por 1 USD"))
        assertEquals("Sin ventas todavía", conMiles("Sin ventas todavía"))
    }

    @Test
    fun la_meta_del_dia_calcula_lo_que_falta() {
        val meta = metaDelDia("50", BigDecimal("12.50"))!!
        assertEquals(BigDecimal("37.50"), meta.falta)
        assertEquals(false, meta.cumplida)
        assertEquals(0.25f, meta.avance)

        val cumplida = metaDelDia("50", BigDecimal("60"))!!
        assertEquals(BigDecimal.ZERO, cumplida.falta)
        assertEquals(true, cumplida.cumplida)
        assertEquals(1f, cumplida.avance)
    }

    @Test
    fun sin_meta_valida_no_hay_meta() {
        assertEquals(null, metaDelDia(null, BigDecimal("10")))
        assertEquals(null, metaDelDia("", BigDecimal("10")))
        assertEquals(null, metaDelDia("0", BigDecimal("10")))
        assertEquals(null, metaDelDia("abc", BigDecimal("10")))
    }

    @Test
    fun el_monto_en_usd_lleva_dos_decimales_y_miles() {
        assertEquals("1,234.50", montoUsd(BigDecimal("1234.5")))
        assertEquals("0.00", montoUsd(BigDecimal.ZERO))
        assertEquals("12,345,678.90", montoUsd(BigDecimal("12345678.9")))
    }

    @Test
    fun solo_se_avisa_la_meta_una_vez_al_dia() {
        assertEquals(true, debeAvisarMeta(true, null, "2027-01-01"))
        assertEquals(false, debeAvisarMeta(true, "2027-01-01", "2027-01-01"))
        assertEquals(true, debeAvisarMeta(true, "2026-12-31", "2027-01-01"))
        assertEquals(false, debeAvisarMeta(false, null, "2027-01-01"))
    }
}
