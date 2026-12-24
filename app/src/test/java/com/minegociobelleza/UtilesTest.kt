package com.minegociobelleza

import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

class UtilesTest {

    private fun venta(viaUsd: String = "", viaCup: String = "", viaOther: String = "", otherCur: String = "") = LocalSale(
        id = 1, client = "", product = "", amountUsd = "0", dateKey = "2026-12-24", isPaid = true,
        paidUsd = "", paidCup = "", viaUsd = viaUsd, viaCup = viaCup, viaOther = viaOther, otherCur = otherCur
    )

    // ---- Nombres de productos (para sugerir agregarlos al catálogo) ----

    @Test fun quita_cantidades_del_nombre() {
        assertEquals(listOf("Crema", "Shampoo"), nombresDeProductos("2× Crema, 3× Shampoo"))
    }

    @Test fun quita_el_total_especial() {
        assertEquals(listOf("Drill", "Crema"), nombresDeProductos("Drill (total 20 USD), Crema"))
    }

    @Test fun ignora_venta_generica_y_vacio() {
        assertEquals(emptyList<String>(), nombresDeProductos("Venta"))
        assertEquals(emptyList<String>(), nombresDeProductos(""))
    }

    @Test fun no_repite_nombres() {
        assertEquals(listOf("Crema"), nombresDeProductos("Crema, crema"))
    }

    // ---- Forma de pago ----

    @Test fun pago_en_efectivo_si_no_hay_tarjeta() {
        assertEquals("Efectivo", pagoTexto(""))
    }

    @Test fun pago_por_transferencia_y_por_tarjeta() {
        assertEquals("Transferencia", pagoTexto("Transferencia"))
        assertEquals("Tarjeta Jose", pagoTexto("Jose"))
    }

    @Test fun transferencias_de_una_venta() {
        assertEquals("CUP a tarjeta Principal", transferencias(venta(viaCup = "Principal")))
        assertEquals("CUP por transferencia", transferencias(venta(viaCup = "Transferencia")))
        assertEquals("", transferencias(venta()))
    }

    // ---- Montos y número de tarjeta ----

    @Test fun montos_sin_ceros_de_mas() {
        assertEquals("10.5", catalogMoney(BigDecimal("10.50")))
        assertEquals("10", catalogMoney(BigDecimal("10.00")))
        assertEquals("1500", catalogMoney(BigDecimal("1500")))
    }

    @Test fun numero_de_tarjeta_en_grupos_de_cuatro() {
        assertEquals("9803-1299-9683-1460", formatCardNumber("9803129996831460"))
        assertEquals("9803-1", formatCardNumber("98031"))
    }

    @Test fun numero_de_tarjeta_solo_digitos_y_maximo_16() {
        assertEquals("12", formatCardNumber("abc12"))
        assertEquals("1234-5678-9012-3456", formatCardNumber("1234567890123456789"))
    }
}
