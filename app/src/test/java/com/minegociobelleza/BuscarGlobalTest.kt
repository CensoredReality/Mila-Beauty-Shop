package com.minegociobelleza

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuscarGlobalTest {

    private fun pedido(id: Long, client: String, product: String, note: String = "") =
        Pedido(id, client, product, "15", "", false, "2026-12-20", note = note)

    private fun nota(id: Long, title: String, body: String, pinned: Boolean = false) =
        Nota(id, title, body, pinned, 1000L)

    @Test fun busca_pedidos_por_cliente_producto_o_nota() {
        val lista = listOf(
            pedido(1, "María Pérez", "Esmalte rojo", "Entrega el viernes"),
            pedido(2, "Ana", "Crema facial")
        )
        assertEquals(listOf(1L), filtrarPedidos(lista, "maría").map { it.id })
        assertEquals(listOf(1L), filtrarPedidos(lista, "ROJO").map { it.id })
        assertEquals(listOf(1L), filtrarPedidos(lista, "viernes").map { it.id })
        assertEquals(listOf(2L), filtrarPedidos(lista, "crema").map { it.id })
        assertTrue(filtrarPedidos(lista, "   ").isEmpty())
        assertTrue(filtrarPedidos(lista, "zapato").isEmpty())
    }

    @Test fun busca_notas_por_titulo_o_cuerpo() {
        val lista = listOf(
            nota(1, "Proveedor", "Llamar el lunes por el pedido de bases"),
            nota(2, "Ideas", "Promoción de labiales")
        )
        assertEquals(listOf(1L), filtrarNotas(lista, "proveedor").map { it.id })
        assertEquals(listOf(1L), filtrarNotas(lista, "bases").map { it.id })
        assertEquals(listOf(2L), filtrarNotas(lista, "LABIALES").map { it.id })
        assertTrue(filtrarNotas(lista, "").isEmpty())
        assertTrue(filtrarNotas(lista, "sombras").isEmpty())
    }
}
