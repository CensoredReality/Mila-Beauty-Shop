package com.minegociobelleza

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Test

class InformeMesTest {

    private fun venta(
        id: Long,
        client: String,
        product: String,
        monto: String,
        dia: String,
        pagada: Boolean = true,
        mayorista: Boolean = false
    ) = LocalSale(
        id = id,
        client = client,
        product = product,
        amountUsd = monto,
        dateKey = dia,
        isPaid = pagada,
        wholesale = mayorista
    )

    private val ventas = listOf(
        venta(1, "Ana", "Crema facial", "10", "2026-12-02"),
        venta(2, "ana ", "Crema facial", "20", "2026-12-24"),
        venta(3, "Cliente", "Shampoo", "5", "2026-12-24", pagada = false),
        venta(4, "", "Shampoo", "7", "2026-12-30", mayorista = true),
        // Mes anterior: no debe entrar
        venta(5, "Carlos", "Labial", "99", "2026-11-30")
    )

    @Test fun cuenta_las_ventas_del_mes() {
        val r = resumenDelMes(ventas, 2026, 12)
        assertEquals(4, r.ventas)
        assertEquals(3, r.cobradas)
        assertEquals(1, r.porCobrar)
        assertEquals(1, r.mayoristas)
    }

    @Test fun suma_solo_lo_cobrado() {
        val r = resumenDelMes(ventas, 2026, 12)
        assertEquals(BigDecimal("37"), r.totalUsd)
    }

    @Test fun cuenta_clientes_sin_repetir_ni_contar_el_generico() {
        val r = resumenDelMes(ventas, 2026, 12)
        // Ana y "ana " son la misma persona; "Cliente" y el vacío no cuentan
        assertEquals(1, r.clientes)
    }

    @Test fun marca_el_mejor_dia() {
        val r = resumenDelMes(ventas, 2026, 12)
        assertEquals("2026-12-24", r.mejorDia)
        assertEquals(BigDecimal("20"), r.mejorDiaUsd)
    }

    @Test fun ordena_lo_mas_vendido() {
        val r = resumenDelMes(ventas, 2026, 12)
        assertEquals(listOf("Crema facial" to 2, "Shampoo" to 1), r.topProductos)
    }

    @Test fun compara_lo_cobrado_con_el_mes_anterior() {
        val r = resumenDelMes(ventas, 2026, 12)
        // Noviembre cobró 99 y diciembre 37: bajó
        assertEquals("Bajó 62.6 % vs mes anterior", r.comparacion)
        // Sin ventas el mes anterior y ventas este mes
        assertEquals("Sin ventas el mes anterior", comparacionMes(BigDecimal("50"), BigDecimal.ZERO))
        // Igual que el anterior
        assertEquals("Igual que el mes anterior", comparacionMes(BigDecimal("50"), BigDecimal("50")))
        // Sin ventas en ninguno de los dos: no hay frase
        assertEquals(null, comparacionMes(BigDecimal.ZERO, BigDecimal.ZERO))
    }

    @Test fun un_mes_sin_ventas_queda_vacio() {
        val r = resumenDelMes(ventas, 2025, 1)
        assertEquals(0, r.ventas)
        assertEquals(BigDecimal.ZERO, r.totalUsd)
        assertEquals(null, r.mejorDia)
        assertEquals(emptyList<Pair<String, Int>>(), r.topProductos)
        assertEquals("enero", nombreMes(1))
        assertEquals("diciembre", nombreMes(12))
    }
}
