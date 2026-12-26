package com.minegociobelleza

import org.junit.Assert.assertEquals
import org.junit.Test

class SugerenciaTest {
    private fun sale(product: String, lines: String = "") = LocalSale(
        id = 1,
        client = "Cliente",
        product = product,
        amountUsd = "10",
        dateKey = "2026-12-26",
        isPaid = true,
        lines = lines
    )

    @Test fun venta_con_varios_productos_del_catalogo_no_sugiere_productos_ausentes() {
        val catalog = listOf(Product(1, "Cabello", "Champú", "5", "2000"),
            Product(2, "Piel", "Crema", "5", "2000"))
        val lineas = """[{"name":"Champú","qty":1},{"name":"Crema","qty":1}]"""

        assertEquals(emptyList<String>(), productosNoRegistrados(sale("Champú\nCrema", lineas), catalog))
    }

    @Test fun venta_manual_separa_nombres_multilinea_y_omite_los_ya_registrados() {
        val catalog = listOf(Product(1, "Cabello", "Champú", "5", "2000"))

        assertEquals(listOf("Jabón"), productosNoRegistrados(sale("Champú\n2× Jabón"), catalog))
    }
}
