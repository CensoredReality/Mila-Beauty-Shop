package com.minegociobelleza

import org.junit.Assert.assertEquals
import org.junit.Test

class VentasFiltroTest {

    private fun venta(id: Long, client: String, product: String, monto: String, pagada: Boolean) =
        LocalSale(
            id = id,
            client = client,
            product = product,
            amountUsd = monto,
            dateKey = "2026-12-29",
            isPaid = pagada
        )

    private val ventas = listOf(
        venta(1, "Ana", "Crema facial", "12", true),
        venta(2, "Mila", "Shampoo", "5.5", false),
        venta(3, "ana", "Esmalte", "3", true)
    )

    @Test fun sin_texto_devuelve_todo() {
        assertEquals(3, filtrarVentas(ventas, "").size)
        assertEquals(3, filtrarVentas(ventas, "   ").size)
    }

    @Test fun busca_por_cliente_sin_mirar_mayusculas() {
        assertEquals(listOf(1L, 3L), filtrarVentas(ventas, "ana").map { it.id })
        assertEquals(listOf(2L), filtrarVentas(ventas, "MILA").map { it.id })
    }

    @Test fun busca_por_producto_y_por_monto() {
        assertEquals(listOf(1L), filtrarVentas(ventas, "crema").map { it.id })
        assertEquals(listOf(2L), filtrarVentas(ventas, "5.5").map { it.id })
        assertEquals(emptyList<Long>(), filtrarVentas(ventas, "labial").map { it.id })
    }

    @Test fun filtra_cobradas_y_por_cobrar() {
        assertEquals(listOf(1L, 3L), filtrarVentas(ventas, "", FiltroVentas.COBRADAS).map { it.id })
        assertEquals(listOf(2L), filtrarVentas(ventas, "", FiltroVentas.POR_COBRAR).map { it.id })
    }

    @Test fun texto_y_filtro_se_cruzan() {
        assertEquals(listOf(1L, 3L), filtrarVentas(ventas, "ana", FiltroVentas.COBRADAS).map { it.id })
        assertEquals(emptyList<Long>(), filtrarVentas(ventas, "ana", FiltroVentas.POR_COBRAR).map { it.id })
    }
}
