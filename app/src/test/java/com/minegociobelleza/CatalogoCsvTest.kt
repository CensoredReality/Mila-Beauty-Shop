package com.minegociobelleza

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogoCsvTest {

    private val catalogo = listOf(
        Product(1L, "Labios", "Labial rojo", "8", "3200", "Mate"),
        Product(2L, "Cabello", "Shampoo, 500 ml", "", "12000", ""),
        Product(3L, "Rostro", "Crema \"Aloe\"", "12.50", "", "")
    )

    @Test fun exportar_incluye_cabecera_y_escapa_comas_y_comillas() {
        val csv = catalogoACsv(catalogo)
        val lineas = csv.trim().lines()
        assertEquals(CABECERA_CSV_CATALOGO, lineas.first())
        assertEquals(4, lineas.size)
        assertTrue(lineas[1] == "Labios,Mate,Labial rojo,8,3200")
        assertTrue(lineas[2] == "Cabello,,\"Shampoo, 500 ml\",,12000")
        assertTrue(lineas[3] == "Rostro,,\"Crema \"\"Aloe\"\"\",12.50,")
    }

    @Test fun exportar_y_volver_a_importar_conserva_todo() {
        val csv = catalogoACsv(catalogo)
        val r = productosDesdeCsv(csv, emptyList(), idBase = 100L)
        assertEquals(3, r.nuevos)
        assertEquals(0, r.actualizados)
        assertEquals(0, r.omitidos)
        val porNombre = r.guardar.associateBy { it.name }
        assertEquals("Labios", porNombre["Labial rojo"]!!.category)
        assertEquals("Mate", porNombre["Labial rojo"]!!.subcategory)
        assertEquals("8", porNombre["Labial rojo"]!!.priceUsd)
        assertEquals("3200", porNombre["Labial rojo"]!!.priceCup)
        assertEquals("Shampoo, 500 ml", porNombre["Shampoo, 500 ml"]!!.name)
        assertEquals("12000", porNombre["Shampoo, 500 ml"]!!.priceCup)
        assertEquals("Crema \"Aloe\"", porNombre["Crema \"Aloe\""]!!.name)
        assertEquals("12.5", porNombre["Crema \"Aloe\""]!!.priceUsd)
        assertEquals(100L, porNombre["Labial rojo"]!!.id)
    }

    @Test fun actualiza_por_nombre_sin_cambiar_el_id_y_agrega_los_nuevos() {
        val existentes = listOf(Product(55L, "Labios", "Labial rojo", "7", "2800", "Mate"))
        val csv = "Categoria,Subcategoria,Nombre,Precio USD,Precio CUP\n" +
            "Labios,Mate,labial rojo,9,3500\n" +
            "Rostro,,Rubor,10,\n"
        val r = productosDesdeCsv(csv, existentes, idBase = 900L)
        assertEquals(1, r.nuevos)
        assertEquals(1, r.actualizados)
        val porNombre = r.guardar.associateBy { it.name.lowercase() }
        assertEquals(55L, porNombre["labial rojo"]!!.id)
        assertEquals("9", porNombre["labial rojo"]!!.priceUsd)
        assertEquals("3500", porNombre["labial rojo"]!!.priceCup)
        assertEquals("Rubor", porNombre["rubor"]!!.name)
        assertEquals(900L, porNombre["rubor"]!!.id)
    }

    @Test fun omite_filas_sin_nombre_sin_precio_o_con_precio_cero() {
        val csv = "Categoria,Subcategoria,Nombre,Precio USD,Precio CUP\n" +
            "\n" +
            "Rostro,,Sin precio,,\n" +
            "Rostro,,Precio cero,0,\n" +
            ",,,\n" +
            "Rostro,,Válido,5,\n"
        val r = productosDesdeCsv(csv, emptyList())
        assertEquals(1, r.nuevos)
        assertEquals(3, r.omitidos)
        assertEquals("Válido", r.guardar.single().name)
    }

    @Test fun acepta_bom_y_avisa_cuando_no_hay_nada() {
        val csv = "\uFEFFCategoria,Subcategoria,Nombre,Precio USD,Precio CUP\nRostro,,Sérum,,\n"
        val r = productosDesdeCsv(csv, emptyList())
        assertTrue(r.guardar.isEmpty())
        assertEquals(1, r.omitidos)
        assertEquals("0 nuevos, 0 actualizados, 1 omitidos", resumenImportacion(r))
    }
}
