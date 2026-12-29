package com.minegociobelleza

import java.io.ByteArrayInputStream
import java.math.BigDecimal
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XlsxExportTest {

    private val tasa = BigDecimal("400")

    private fun ventasDePrueba(): List<LocalSale> = listOf(
        LocalSale(
            id = 1_700_000_000_000L,
            client = "Ana \"La Jefa\"",
            product = "Té & \"<br>\"",
            amountUsd = "20.00",
            dateKey = "2026-12-27",
            isPaid = true,
            paidUsd = "20.00",
            viaUsd = "Transferencia",
            lines = """[{"name":"Té & \"<br>\"","qty":2,"usd":"20.00","cup":"8000.00","especial":false,"uUsd":"10.00","uCup":"4000.00"}]"""
        ),
        LocalSale(
            id = 1_700_000_100_000L,
            client = "Carlos",
            product = "Shampoo =SUM(A1)",
            amountUsd = "2.00",
            dateKey = "2026-12-28",
            isPaid = true,
            paidCup = "800.00",
            viaCup = "Tarjeta BANDEC",
            lines = """[{"name":"Shampoo =SUM(A1)","qty":1,"usd":"2.00","cup":"800.00","especial":false,"uUsd":"2.00","uCup":"800.00"}]"""
        ),
        LocalSale(
            id = 1_700_000_200_000L,
            client = "Venta antigua",
            product = "Base líquida",
            amountUsd = "15.00",
            dateKey = "2026-12-28",
            isPaid = true
        )
    )

    private fun libro(): Map<String, String> {
        val bytes = construirXlsxVentas(ventasDePrueba(), ConfigExportacion("Mi Negocio", tasa))
        val entradas = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                entradas[e.name] = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
            }
        }
        return entradas
    }

    @Test
    fun el_archivo_es_un_xlsx_valido_con_dos_hojas() {
        val zip = libro()
        assertTrue(zip.containsKey("[Content_Types].xml"))
        assertTrue(zip.containsKey("_rels/.rels"))
        assertTrue(zip.containsKey("xl/workbook.xml"))
        assertTrue(zip.containsKey("xl/styles.xml"))
        assertTrue(zip.containsKey("xl/worksheets/sheet1.xml"))
        assertTrue(zip.containsKey("xl/worksheets/sheet2.xml"))
        assertTrue(zip["[Content_Types].xml"]!!.contains("spreadsheetml.sheet.main+xml"))
        assertTrue(zip["xl/workbook.xml"]!!.contains("name=\"Resumen\""))
        assertTrue(zip["xl/workbook.xml"]!!.contains("name=\"Detalle de Ventas\""))
    }

    @Test
    fun todos_los_xml_son_bien_formados() {
        val zip = libro()
        val fab = DocumentBuilderFactory.newInstance()
        fab.isNamespaceAware = true
        zip.filterKeys { it.endsWith(".xml") || it.endsWith(".rels") }.forEach { (nombre, texto) ->
            val doc = fab.newDocumentBuilder().parse(texto.byteInputStream())
            assertNotNull("$nombre sin raíz", doc.documentElement)
        }
    }

    @Test
    fun el_detalle_tiene_filtro_congelado_y_estilos_de_vendi() {
        val detalle = libro()["xl/worksheets/sheet2.xml"]!!
        assertTrue(detalle.contains("<pane ySplit=\"1\""))
        assertTrue(detalle.contains("state=\"frozen\""))
        assertTrue(detalle.contains("<autoFilter ref=\"A1:L4\"/>"))
        assertTrue(detalle.contains("Fecha"))
        assertTrue(detalle.contains("Equiv. CUP"))
        assertTrue(detalle.contains("<f>SUM(I2:I4)</f>"))
        assertTrue(detalle.contains("<f>SUM(E2:E4)</f>"))
        // Filas con altura cómoda y anchos ajustados
        assertTrue(detalle.contains("customHeight=\"1\""))
        assertTrue(detalle.contains("<cols>"))
        assertTrue(detalle.contains("customWidth=\"1\""))
    }

    @Test
    fun los_estilos_llevan_los_colores_y_formatos_pedidos() {
        val estilos = libro()["xl/styles.xml"]!!
        assertTrue(estilos.contains("FF0E6640"))
        assertTrue(estilos.contains("FFF6C344"))
        assertTrue(estilos.contains("FFF2F8F4"))
        assertTrue(estilos.contains("FFD6E2DA"))
        assertTrue(estilos.contains("dd/mm/yyyy"))
        assertTrue(estilos.contains("#,##0.00&quot; CUP&quot;"))
        assertTrue(estilos.contains("&quot;\$&quot;#,##0.00"))
        assertTrue(estilos.contains("applyNumberFormat=\"1\""))
    }

    @Test
    fun el_resumen_usa_formulas_reales() {
        val resumen = libro()["xl/worksheets/sheet1.xml"]!!
        assertTrue(resumen.contains("<f>SUMPRODUCT(1/COUNTIF('Detalle de Ventas'!K2:K4,"))
        assertTrue(resumen.contains("SUMIF('Detalle de Ventas'!G2:G4,\"USD\""))
        assertTrue(resumen.contains("SUMIF('Detalle de Ventas'!G2:G4,\"CUP\""))
        assertTrue(resumen.contains("<f>SUM('Detalle de Ventas'!I2:I4)</f>"))
        assertTrue(resumen.contains("AVERAGE('Detalle de Ventas'!I2:I4)"))
        assertTrue(resumen.contains("Total Ventas"))
        assertTrue(resumen.contains("Ticket Promedio"))
        assertTrue(resumen.contains("Top productos más vendidos"))
    }

    @Test
    fun respeta_los_nombres_guardados_y_evita_inyectar_formulas() {
        val detalle = libro()["xl/worksheets/sheet2.xml"]!!
        assertTrue(detalle.contains("Té &amp; &quot;&lt;br&gt;&quot;".replace("&quot;", "\"")))
        assertTrue(detalle.contains("Ana \"La Jefa\""))
        // El nombre que empieza con "=" queda como texto, nunca como fórmula
        assertTrue(detalle.contains("<t xml:space=\"preserve\">Shampoo =SUM(A1)</t>"))
        assertFalse(detalle.contains("<f>SUM(A1)</f>"))
    }

    @Test
    fun las_fechas_son_numeros_reales_no_texto() {
        val detalle = libro()["xl/worksheets/sheet2.xml"]!!
        assertTrue(detalle.contains("<v>46383</v>")) // 2026-12-27 en serie de Excel
        assertFalse(detalle.contains(">2026-12-27<"))
    }

    @Test
    fun las_hojas_sin_ventas_tambien_generan_un_libro_valido() {
        val bytes = construirXlsxVentas(emptyList(), ConfigExportacion("", tasa))
        val entradas = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                entradas[e.name] = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
            }
        }
        val fab = DocumentBuilderFactory.newInstance()
        fab.isNamespaceAware = true
        entradas.filterKeys { it.endsWith(".xml") }.forEach { (nombre, texto) ->
            assertNotNull(nombre, fab.newDocumentBuilder().parse(texto.byteInputStream()).documentElement)
        }
        assertTrue(entradas["xl/worksheets/sheet1.xml"]!!.contains("Mi Negocio"))
        assertTrue(entradas["xl/worksheets/sheet1.xml"]!!.contains("Sin ventas en este período."))
        val detalle = entradas["xl/worksheets/sheet2.xml"]!!
        assertTrue(detalle.contains("TOTALES"))
        assertFalse(detalle.contains("<f>")) // sin datos no hay rangos vacíos ni referencias circulares
    }

    @Test
    fun la_serie_de_fecha_coincide_con_excel() {
        assertEquals(45292.0, serialExcel("2024-01-01")!!, 0.0001)
        assertEquals(44927.0, serialExcel("2023-01-01")!!, 0.0001)
        assertEquals(null, serialExcel("no es fecha"))
    }

    @Test
    fun el_detalle_separa_monedas_y_calcula_equivalentes() {
        val filas = filasDetalle(ventasDePrueba(), tasa)
        assertEquals(3, filas.size)
        assertEquals("USD", filas[0].moneda)
        assertEquals(BigDecimal("20.00"), filas[0].subtotal)
        assertEquals(BigDecimal("20.00"), filas[0].equivUsd)
        assertEquals(BigDecimal("8000.00"), filas[0].equivCup)
        assertEquals("CUP", filas[1].moneda)
        assertEquals(BigDecimal("800.00"), filas[1].subtotal)
        assertEquals(BigDecimal("2.00"), filas[1].equivUsd)
        // Venta antigua sin detalle de cobro: cuenta como USD
        assertEquals("USD", filas[2].moneda)
        assertEquals(BigDecimal("15.00"), filas[2].equivUsd)
        assertEquals(1, filas[0].venta)
        assertEquals(3, filas[2].venta)
    }

    @Test
    fun el_top_de_productos_ordena_por_unidades() {
        val filas = filasDetalle(ventasDePrueba(), tasa)
        val top = topProductos(filas)
        assertEquals("Té & \"<br>\"", top[0].first)
        assertEquals(2, top[0].second)
        assertEquals(BigDecimal("20.00"), top[0].third)
    }

    @Test
    fun la_moneda_de_la_venta_sale_de_como_se_cobro() {
        val cup = ventasDePrueba()[1]
        val usd = ventasDePrueba()[0]
        val antigua = ventasDePrueba()[2]
        assertEquals("CUP", monedaDeVenta(cup))
        assertEquals("USD", monedaDeVenta(usd))
        assertEquals("USD", monedaDeVenta(antigua))
    }

    @Test
    fun el_ancho_de_columna_deja_margen() {
        assertEquals(12.0, anchoPara(listOf(""), 12.0, 34.0), 0.001)
        assertEquals(28.0, anchoPara(listOf("Nombre largo de producto"), 20.0, 44.0), 0.001)
        assertEquals(44.0, anchoPara(listOf("x".repeat(90)), 20.0, 44.0), 0.001)
    }

    @Test
    fun el_texto_xml_escapa_y_quita_control() {
        assertEquals("A &amp; B &lt;c&gt;", xmlTexto("A & B <c>"))
        assertEquals("ab", xmlTexto("a\u0001b"))
        assertEquals("Ana &quot;La Jefa&quot;", xmlAtributo("Ana \"La Jefa\""))
    }
}
