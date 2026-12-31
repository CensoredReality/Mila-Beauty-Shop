package com.minegociobelleza

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class VozCentroTest {
    private val products = listOf(
        Product(1L, "Perfumes", "Perfume", "10", "4000"),
        Product(2L, "Esmaltes", "Esmalte", "5", "2000"),
        Product(3L, "Cremas", "Crema de manos", "", "1500"),
        Product(4L, "Perfumes", "Perfume Árabe", "12", "4800")
    )
    private val clientes = listOf(
        Cliente(1L, "Ana Pérez", "ana perez", "", 10L),
        Cliente(2L, "Luis", "luis", "", 5L)
    )

    @Test
    fun catalogoLlenaCantidadYPrecio() {
        val v = VozParser.interpretar("Dos perfumes para Ana")
        val r = VozCatalogo.resolver(v, products, clientes, "USD", BigDecimal("400"))
        assertEquals("2× Perfume", r.datos.producto)
        assertEquals("Ana Pérez", r.datos.cliente)
        assertEquals("20", r.datos.monto)
        assertEquals("USD", r.datos.moneda)
        assertEquals("20", r.totalUsd)
        assertEquals("8000", r.totalCup)
        val json = JSONArray(r.lineasJson)
        assertEquals(1, json.length())
        assertEquals("Perfume", json.getJSONObject(0).getString("name"))
        assertEquals(2, json.getJSONObject(0).getInt("qty"))
        assertEquals("8000", json.getJSONObject(0).getString("cup"))
    }

    @Test
    fun catalogoRespetaMontoDicho() {
        val v = VozParser.interpretar("Dos perfumes a 300 pesos para Ana")
        val r = VozCatalogo.resolver(v, products, clientes, "CUP", BigDecimal("400"))
        assertEquals("2× Perfume", r.datos.producto)
        assertEquals("300", r.datos.monto)
        assertEquals("CUP", r.datos.moneda)
        assertNull(r.lineasJson)
    }

    @Test
    fun catalogoCruzaClienteParecido() {
        val v = VozParser.interpretar("Un esmalte a 5 dólares para ana")
        val r = VozCatalogo.resolver(v, products, clientes, "USD", BigDecimal("400"))
        assertEquals("Esmalte", r.datos.producto)
        assertEquals("Ana Pérez", r.datos.cliente)
        assertEquals("5", r.datos.monto)
        assertNull(r.lineasJson)
    }

    @Test
    fun productoConDeInteriorYPalabras() {
        val v = VozParser.interpretar("Crema de manos para Luis")
        val r = VozCatalogo.resolver(v, products, clientes, "CUP", BigDecimal("400"))
        assertEquals("Crema de manos", r.datos.producto)
        assertEquals("Luis", r.datos.cliente)
        assertEquals("1500", r.datos.monto)
        assertEquals("CUP", r.datos.moneda)
        assertNotNull(r.lineasJson)
    }

    @Test
    fun fiadoYAbono() {
        val v = VozParser.interpretar("Vende un esmalte a 5 dólares fiado a Ana")
        assertEquals("Esmalte", v.producto)
        assertEquals("5", v.monto)
        assertEquals("Ana", v.cliente)
        assertTrue(v.fiado)
        assertNull(v.abono)

        val w = VozParser.interpretar("Crea una venta de 300 pesos de un perfume para Ana fiado con abono de 100 pesos")
        assertEquals("Perfume", w.producto)
        assertEquals("300", w.monto)
        assertEquals("CUP", w.moneda)
        assertEquals("Ana", w.cliente)
        assertTrue(w.fiado)
        assertEquals("100", w.abono)
        assertEquals("CUP", w.abonoMoneda)
    }

    @Test
    fun aliasAprendidoCambiaProducto() {
        val v = VozParser.interpretar("Dos perfumes para Ana")
        val r = VozCatalogo.resolver(
            v, products, clientes, "USD", BigDecimal("400"),
            aliasProductos = mapOf("perfumes" to "Perfume Árabe")
        )
        assertEquals("2× Perfume Árabe", r.datos.producto)
        assertEquals("24", r.datos.monto)
        assertEquals("perfumes", VozAlias.claveProducto("Dos perfumes"))
    }

    @Test
    fun filtroDeOrdenesUtilesEnSegundoPlano() {
        assertTrue(VozOrdenes.pareceOrden("Vendí, crea una venta de 300 pesos de un perfume para Ana"))
        assertTrue(VozOrdenes.pareceOrden("Vendí un esmalte a 5 dólares"))
        assertTrue(VozOrdenes.pareceOrden("Vendí un perfume para Ana"))
        assertTrue(VozOrdenes.pareceOrden("cuánto vendí hoy"))
        assertTrue(VozOrdenes.pareceOrden("Vendí, abre clientes"))
        assertTrue(!VozOrdenes.pareceOrden("Vendí"))
        assertTrue(!VozOrdenes.pareceOrden("Vendí todo"))
        assertTrue(!VozOrdenes.pareceOrden("Vendí dos perfumes"))
    }

    @Test
    fun resumenDeVenta() {
        val v = VozParser.interpretar("Un esmalte a 5 dólares para Ana")
        val t = VozOrdenes.resumenVenta(v)
        assertTrue(t.contains("Esmalte"))
        assertTrue(t.contains("5 USD"))
        assertTrue(t.contains("Ana"))
    }

    @Test
    fun catalogoEncuentraPorUnaPalabra() {
        val v = VozParser.interpretar("Crema para Luis")
        val r = VozCatalogo.resolver(v, products, clientes, "CUP", BigDecimal("400"))
        assertEquals("Crema de manos", r.datos.producto)
        assertEquals("1500", r.datos.monto)
        assertEquals("CUP", r.datos.moneda)
        assertEquals("Luis", r.datos.cliente)
    }

    @Test
    fun catalogoPrefiereElNombreMasParecido() {
        val v = VozParser.interpretar("Perfume árabe para Ana")
        val r = VozCatalogo.resolver(v, products, clientes, "USD", BigDecimal("400"))
        assertEquals("Perfume Árabe", r.datos.producto)
        assertEquals("12", r.datos.monto)
        assertEquals("USD", r.datos.moneda)
    }

    @Test
    fun catalogoToleraUnaLetraCambiada() {
        val v = VozParser.interpretar("Un esmalta a 5 dólares para Ana")
        val r = VozCatalogo.resolver(v, products, clientes, "USD", BigDecimal("400"))
        assertEquals("Esmalte", r.datos.producto)
        assertEquals("5", r.datos.monto)
    }

    @Test
    fun aliasSeEncuentraAunqueCambieElPlural() {
        val v = VozParser.interpretar("Un perfume para Ana")
        val r = VozCatalogo.resolver(
            v, products, clientes, "USD", BigDecimal("400"),
            aliasProductos = mapOf("perfumes" to "Perfume Árabe")
        )
        assertEquals("Perfume Árabe", r.datos.producto)
        assertEquals("12", r.datos.monto)
    }

    @Test
    fun nuevasConsultasSeReconocenComoOrden() {
        assertTrue(VozOrdenes.pareceOrden("Vendí, cuánto debe Ana"))
        assertTrue(VozOrdenes.pareceOrden("Vendí, cuántas ventas hoy"))
        assertTrue(VozOrdenes.pareceOrden("Vendí, producto más vendido"))
        assertTrue(VozOrdenes.pareceOrden("Vendí, cuánto está el dólar"))
    }
}
