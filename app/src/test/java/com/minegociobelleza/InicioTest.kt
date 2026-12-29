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
    fun el_monto_en_usd_lleva_dos_decimales_y_miles() {
        assertEquals("1,234.50", montoUsd(BigDecimal("1234.5")))
        assertEquals("0.00", montoUsd(BigDecimal.ZERO))
        assertEquals("12,345,678.90", montoUsd(BigDecimal("12345678.9")))
    }
}
