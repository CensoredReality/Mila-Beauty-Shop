package com.minegociobelleza

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VentasExportTest {

    private fun venta(
        id: Long,
        cliente: String,
        producto: String,
        fecha: String = "2026-12-27",
        monto: String = "10.00",
        pagada: Boolean = true,
        mayorista: Boolean = false
    ) = LocalSale(
        id = id,
        client = cliente,
        product = producto,
        amountUsd = monto,
        dateKey = fecha,
        isPaid = pagada,
        wholesale = mayorista
    )

    @Test fun csv_incluye_cabecera_y_ordena_por_id() {
        val csv = ventasACsv(listOf(
            venta(20L, "Ana", "Labial", fecha = "2026-12-28"),
            venta(10L, "Luis", "Shampoo", fecha = "2026-12-27", mayorista = true, pagada = false)
        ))
        val lineas = csv.trim().lines()
        assertEquals(CABECERA_CSV_VENTAS, lineas.first())
        assertEquals(3, lineas.size)
        assertTrue(lineas[1].startsWith("2026-12-27,Luis,Shampoo,"))
        assertTrue(lineas[1].endsWith(",Mayorista,Por cobrar"))
        assertTrue(lineas[2].startsWith("2026-12-28,Ana,Labial,"))
        assertTrue(lineas[2].endsWith(",Regular,Cobrada"))
    }

    @Test fun csv_escapa_comas_comillas_y_saltos_de_linea() {
        val csv = ventasACsv(listOf(
            venta(1L, "Ana, La Jefa", "Crema \"Aloe\"\n500 ml")
        ))
        assertTrue(csv.contains(",\"Ana, La Jefa\","))
        assertTrue(csv.contains("\"Crema \"\"Aloe\"\"\n500 ml\""))
    }

    @Test fun pdf_trunca_cliente_y_producto_y_marca_el_estado() {
        val filas = filasPdfVentas(listOf(
            venta(2L, "Nombre de cliente muy largo", "Producto con nombre muy largo también", monto = "5.50", pagada = false),
            venta(1L, "Ana", "Labial", monto = "20.00")
        ))
        assertEquals(2, filas.size)
        assertEquals(listOf("2026-12-27", "Ana", "Labial", "20.00", "Cobrada"), filas[0])
        assertEquals(listOf("2026-12-27", "Nombre de cliente ", "Producto con nombre mu", "5.50", "Por cobrar"), filas[1])
    }
}
