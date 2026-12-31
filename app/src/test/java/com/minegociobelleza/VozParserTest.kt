package com.minegociobelleza

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VozParserTest {
    @Test
    fun esmalteEnDolares() {
        val v = VozParser.interpretar("Vendí un esmalte a cinco dólares")
        assertEquals("Esmalte", v.producto)
        assertEquals("5", v.monto)
        assertEquals("USD", v.moneda)
        assertNull(v.cliente)
    }

    @Test
    fun dosPerfumesEnPesosParaCliente() {
        val v = VozParser.interpretar("Dos perfumes a 300 pesos para Ana")
        assertEquals("Dos perfumes", v.producto)
        assertEquals("300", v.monto)
        assertEquals("CUP", v.moneda)
        assertEquals("Ana", v.cliente)
    }

    @Test
    fun numeroEnPalabrasYPagoEfectivo() {
        val v = VozParser.interpretar("Cobré trescientos cincuenta pesos en efectivo")
        assertNull(v.producto)
        assertEquals("350", v.monto)
        assertEquals("CUP", v.moneda)
        assertEquals("Efectivo", v.pago)
    }

    @Test
    fun decimalYTransferencia() {
        val v = VozParser.interpretar("Esmalte a 5.50 dólares por transferencia")
        assertEquals("Esmalte", v.producto)
        assertEquals("5.5", v.monto)
        assertEquals("USD", v.moneda)
        assertEquals("Transferencia", v.pago)
    }

    @Test
    fun centavosConLaPalabraCon() {
        val v = VozParser.interpretar("Cinco con cincuenta dólares")
        assertNull(v.producto)
        assertEquals("5.5", v.monto)
        assertEquals("USD", v.moneda)
    }

    @Test
    fun milQuinientos() {
        val v = VozParser.interpretar("Sacapuntas a mil quinientos pesos")
        assertEquals("Sacapuntas", v.producto)
        assertEquals("1500", v.monto)
        assertEquals("CUP", v.moneda)
    }

    @Test
    fun productoDespuesDelPrecio() {
        val v = VozParser.interpretar("A 10 dólares el esmalte")
        assertEquals("Esmalte", v.producto)
        assertEquals("10", v.monto)
        assertEquals("USD", v.moneda)
    }

    @Test
    fun montoSinMonedaUsaElModoActual() {
        val v = VozParser.interpretar("Un esmalte a 5")
        assertEquals("Esmalte", v.producto)
        assertEquals("5", v.monto)
        assertNull(v.moneda)
    }

    @Test
    fun clienteAntesDelProducto() {
        val v = VozParser.interpretar("Cliente Juan Pérez dos esmaltes a 8 dólares")
        assertEquals("Juan Pérez", v.cliente)
        assertEquals("Dos esmaltes", v.producto)
        assertEquals("8", v.monto)
        assertEquals("USD", v.moneda)
    }

    @Test
    fun fraseSinDatosNoInventa() {
        val v = VozParser.interpretar("No entendí nada")
        assertNull(v.producto)
        assertNull(v.monto)
        assertNull(v.moneda)
        assertNull(v.cliente)
        assertNull(v.pago)
        assertTrue(!v.hayDatos)
    }

    @Test
    fun fraseVacia() {
        val v = VozParser.interpretar("   ")
        assertTrue(!v.hayDatos)
    }

    @Test
    fun llamadaConOrdenCompleta() {
        val v = VozParser.interpretar("Vendí, crea una venta de 300 pesos de un Perfume para Ana")
        assertEquals("Perfume", v.producto)
        assertEquals("300", v.monto)
        assertEquals("CUP", v.moneda)
        assertEquals("Ana", v.cliente)
        assertTrue(VozParser.contieneLlamada("Vendí, crea una venta de 300 pesos"))
        assertTrue(VozParser.soloLlamada("Vendí"))
        assertTrue(VozParser.soloLlamada("Oye, Vendí"))
        assertTrue(!VozParser.soloLlamada("Vendí, crea una venta"))
    }

    @Test
    fun ordenSinLlamada() {
        val v = VozParser.interpretar("Crea una venta de 300 pesos de un Perfume para Ana")
        assertEquals("Perfume", v.producto)
        assertEquals("300", v.monto)
        assertEquals("CUP", v.moneda)
        assertEquals("Ana", v.cliente)
    }

    @Test
    fun ordenConProductoAntesDelPrecio() {
        val v = VozParser.interpretar("Vendí, crea una venta de un esmalte para Ana a 5 dólares")
        assertEquals("Esmalte", v.producto)
        assertEquals("5", v.monto)
        assertEquals("USD", v.moneda)
        assertEquals("Ana", v.cliente)
    }

    @Test
    fun productoConDeInteriorSeConserva() {
        val v = VozParser.interpretar("Crea una venta de 300 pesos de crema de manos para Ana")
        assertEquals("Crema de manos", v.producto)
        assertEquals("Ana", v.cliente)
    }

    @Test
    fun productoConCantidadEnDigitos() {
        val v = VozParser.interpretar("3 esmaltes a 15 dólares para Luis")
        assertEquals("3 esmaltes", v.producto)
        assertEquals(3, v.cantidad)
        assertEquals("15", v.monto)
        assertEquals("USD", v.moneda)
        assertEquals("Luis", v.cliente)
    }

    @Test
    fun productoParaClienteSinPrecio() {
        val v = VozParser.interpretar("Vendí un perfume para Ana")
        assertEquals("Perfume", v.producto)
        assertEquals("Ana", v.cliente)
        assertNull(v.monto)
    }

    @Test
    fun clienteConAEntreProductoYPrecio() {
        val v = VozParser.interpretar("Vendí un perfume a Ana por 300 pesos")
        assertEquals("Perfume", v.producto)
        assertEquals("Ana", v.cliente)
        assertEquals("300", v.monto)
        assertEquals("CUP", v.moneda)
    }

    @Test
    fun clienteDespuesDelPrecio() {
        val v = VozParser.interpretar("Vendí un perfume de 300 pesos a Ana")
        assertEquals("Perfume", v.producto)
        assertEquals("Ana", v.cliente)
        assertEquals("300", v.monto)
    }
}
