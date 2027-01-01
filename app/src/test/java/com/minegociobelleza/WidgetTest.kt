package com.minegociobelleza

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetTest {

    private fun datos(
        hayVentas: Boolean = true,
        ventas: Int = 5,
        pedidos: Int = 2,
        textoCup: String = "+ 12,400 CUP",
        ultima: String = "14:32"
    ) = DatosWidget(
        hayVentas = hayVentas,
        fecha = "lun 19 ene",
        textoUsd = "1,240.50 USD",
        textoCup = textoCup,
        ventas = ventas,
        ultima = ultima,
        pedidos = pedidos,
        parteUsd = 0.35f,
        semana = listOf(10f, 0f, 45f, 30f, 0f, 60f, 85f),
        letrasSemana = listOf("L", "M", "M", "J", "V", "S", "D")
    )

    @Test fun los_pedidos_pendientes_concuerdan_en_singular_y_plural() {
        assertEquals("1 pedido pendiente", textoPedidosPendientes(1))
        assertEquals("2 pedidos pendientes", textoPedidosPendientes(2))
        assertEquals("0 pedidos pendientes", textoPedidosPendientes(0))
    }

    @Test fun el_lector_de_pantalla_lee_las_cifras_del_widget() {
        assertEquals(
            "Hoy: 5 ventas, 1,240.50 USD y 12,400 CUP. Última venta 14:32. 2 pedidos pendientes. Toca para abrir Vendí.",
            descripcionWidget(datos())
        )
        // Una sola venta: singular
        assertEquals(
            "Hoy: 1 venta, 1,240.50 USD y 12,400 CUP. Última venta 14:32. 1 pedido pendiente. Toca para abrir Vendí.",
            descripcionWidget(datos(ventas = 1, pedidos = 1))
        )
        // Sin ventas y sin pedidos
        assertEquals("Sin ventas aún hoy. Toca para abrir Vendí.", descripcionWidget(datos(hayVentas = false, pedidos = 0)))
        // Sin parte en CUP no se nombra dos veces la moneda
        assertEquals(
            "Hoy: 5 ventas, 1,240.50 USD. Última venta 14:32. Toca para abrir Vendí.",
            descripcionWidget(datos(textoCup = "", pedidos = 0))
        )
    }
}
