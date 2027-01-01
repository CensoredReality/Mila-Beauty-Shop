package com.minegociobelleza

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class CuentasTest {

    private fun venta(
        id: Long = 1, usd: String = "", cupPagado: String = "", usdPagado: String = "",
        viaUsd: String = "", viaCup: String = "", vuelto: String = ""
    ) = LocalSale(
        id = id, client = "", product = "", amountUsd = usd, dateKey = "2026-12-22", isPaid = true,
        paidUsd = usdPagado, paidCup = cupPagado, viaUsd = viaUsd, viaCup = viaCup, vueltoCup = vuelto
    )

    // ---- Conversión y lectura de montos ----

    @Test fun lee_comas_y_puntos() {
        assertEquals(BigDecimal("10.5"), MoneyHelper.parse("10,5"))
        assertEquals(BigDecimal("10.5"), MoneyHelper.parse(" 10.5 "))
    }

    @Test fun texto_invalido_no_es_numero() {
        assertNull(MoneyHelper.parse("abc"))
        assertNull(MoneyHelper.parse(""))
    }

    @Test fun convierte_usd_a_cup_con_la_tasa() {
        assertEquals(BigDecimal("4000"), MoneyHelper.usdToCup(BigDecimal("10"), BigDecimal("400"), 1))
    }

    @Test fun redondea_cup_al_paso_elegido() {
        // 3.33 USD * 400 = 1332 -> redondeado a múltiplos de 50 = 1350
        assertEquals(BigDecimal("1350"), MoneyHelper.usdToCup(BigDecimal("3.33"), BigDecimal("400"), 50))
    }

    @Test fun tasa_cero_no_da_resultados_raros() {
        assertEquals(BigDecimal.ZERO, MoneyHelper.usdToCup(BigDecimal("10"), BigDecimal.ZERO, 1))
    }

    // ---- Total cobrado ----

    @Test fun cobro_solo_en_usd() {
        val t = cobrado(listOf(venta(usdPagado = "10")))
        assertEquals("10.00 USD + 0.00 CUP", t)
    }

    @Test fun ventas_anteriores_cuentan_como_usd() {
        val t = cobrado(listOf(venta(usd = "7.5")))
        assertEquals("7.50 USD + 0.00 CUP", t)
    }

    @Test fun venta_pendiente_no_se_cuenta_como_cobro() {
        val pendiente = venta(usd = "7.5").copy(isPaid = false)
        assertEquals("0.00 USD + 0.00 CUP", cobrado(listOf(pendiente)))
        assertEquals("Pendiente · 7.50 USD", detalleCobro(pendiente))
        assertEquals("≈ 0.00 USD en total", equivalente(listOf(pendiente)))
    }

    @Test fun vuelto_en_cup_se_resta_del_total_cup() {
        // Pagó 20 USD y 4000 CUP; le devolvieron 4000 CUP
        val t = cobrado(listOf(venta(usdPagado = "20", cupPagado = "4000", vuelto = "4000")))
        assertEquals("20.00 USD + 0.00 CUP", t)
    }

    @Test fun vuelto_mayor_que_lo_cobrado_muestra_negativo() {
        val t = cobrado(listOf(venta(usdPagado = "20", vuelto = "4000")))
        assertTrue(t, t.contains("− 4,000.00 CUP"))
    }

    // ---- Cierre de caja ----

    @Test fun cierre_separa_efectivo_y_transferencia() {
        val texto = cierreTexto(listOf(
            venta(id = 1, usdPagado = "5", viaUsd = ""),
            venta(id = 2, cupPagado = "1200", viaCup = "Principal")
        ))
        assertTrue(texto, texto.contains("Efectivo:\n5 USD"))
        assertTrue(texto, texto.contains("Transferencia (Principal):\n1200 CUP"))
        assertTrue(texto, texto.contains("Ventas: 2"))
    }

    @Test fun cierre_resta_el_vuelto_del_efectivo_en_cup() {
        val texto = cierreTexto(listOf(venta(usdPagado = "20", vuelto = "4000")))
        assertTrue(texto, texto.contains("20 USD · -4000 CUP"))
        assertTrue(texto, texto.contains("Vuelto entregado: 4000 CUP"))
    }

    @Test fun cierre_sin_ventas_no_falla() {
        val texto = cierreTexto(emptyList())
        assertTrue(texto, texto.contains("Ventas: 0"))
    }

    @Test fun mutaciones_concurrentes_preservan_cambios_en_ventas_distintas() {
        val primera = venta(id = 1, usdPagado = "5")
        val segunda = venta(id = 2, usdPagado = "8")
        val base = listOf(primera, segunda)
        val unaActualizada = base.map { if (it.id == 1L) it.copy(isPaid = false) else it }
        val dosActualizada = mergeSalesChanges(base, unaActualizada, listOf(primera.copy(isPaid = false), segunda))
        val final = mergeSalesChanges(base, base.map { if (it.id == 2L) it.copy(isPaid = false) else it }, dosActualizada)

        assertEquals(false, final.single { it.id == 1L }.isPaid)
        assertEquals(false, final.single { it.id == 2L }.isPaid)
    }
}
