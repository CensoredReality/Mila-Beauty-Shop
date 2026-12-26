package com.minegociobelleza

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class CestaVentaTest {
    @After
    fun limpiarCesta() {
        CestaVenta.limpiar()
    }

    @Test
    fun editar_venta_rehidrata_todos_los_productos_antes_de_modificar_uno() {
        val ladrillos = Product(1, "Construcción", "Ladrillos", "1", "400")
        val zapatos = Product(2, "Calzado", "Pares de zapatos", "20", "8000")
        val horquillas = Product(3, "Accesorios", "Horquillas", "2", "800")
        val lineasGuardadas = listOf(
            TicketLinea("Ladrillos", 20, "20", "8000", false),
            TicketLinea("Pares de zapatos", 20, "400", "160000", false),
            TicketLinea("Horquillas", 3, "6", "2400", false)
        )

        CestaVenta.cargar(lineasGuardadas, listOf(ladrillos, zapatos, horquillas))
        CestaVenta.cart[ladrillos.id] = CestaVenta.cart.getValue(ladrillos.id) + 1

        assertEquals(21, CestaVenta.cart[ladrillos.id])
        assertEquals(20, CestaVenta.cart[zapatos.id])
        assertEquals(3, CestaVenta.cart[horquillas.id])
    }
}
