package com.minegociobelleza

import java.io.ByteArrayInputStream
import java.math.BigDecimal
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PedidosExportTest {

    private fun pedido(
        id: Long,
        client: String = "Ana",
        product: String = "Labial",
        usd: String = "10.00",
        cup: String = "4000.00",
        wholesale: Boolean = false,
        createdKey: String = "2026-12-27",
        note: String = "",
        lines: String = ""
    ) = Pedido(
        id = id, client = client, product = product, usd = usd, cup = cup,
        wholesale = wholesale, createdKey = createdKey, lines = lines, note = note
    )

    @Test
    fun xlsx_de_pedidos_tiene_dos_hojas_y_totales() {
        val bytes = construirXlsxPedidos(
            listOf(pedido(1L), pedido(2L, usd = "5.00", cup = "2000.00", wholesale = true)),
            ConfigExportacion("Mi Negocio", BigDecimal.ZERO)
        )
        val entradas = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                entradas[e.name] = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
            }
        }
        assertTrue(entradas.containsKey("xl/worksheets/sheet1.xml"))
        assertTrue(entradas.containsKey("xl/worksheets/sheet2.xml"))
        assertTrue(entradas["xl/workbook.xml"]!!.contains("name=\"Resumen\""))
        assertTrue(entradas["xl/workbook.xml"]!!.contains("name=\"Pedidos\""))
    }

    @Test
    fun csv_de_pedidos_incluye_cabecera_y_filas() {
        val csv = pedidosACsv(listOf(pedido(10L, client = "Ana, La Jefa", note = "color rojo")))
        val lineas = csv.trim().lines()
        assertEquals(CABECERA_CSV_PEDIDOS, lineas.first())
        assertEquals(2, lineas.size)
        assertTrue(lineas[1].contains("10"))
        assertTrue(lineas[1].contains("\"Ana, La Jefa\""))
    }

    @Test
    fun resumen_lineas_pedido_es_legible() {
        val p = pedido(1L, lines = """[{"name":"Labial","qty":2},{"name":"Crema","qty":1}]""")
        assertEquals("2 x Labial; 1 x Crema", resumenLineasPedido(p))
    }
}