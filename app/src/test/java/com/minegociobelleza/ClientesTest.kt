package com.minegociobelleza

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClientesTest {

    private fun venta(
        id: Long,
        client: String,
        monto: String,
        pagada: Boolean = false
    ) = LocalSale(id, client, "Crema", monto, "2026-12-29", pagada)

    private val ventas = listOf(
        venta(1, "Ana", "10"),
        venta(2, "ana ", "5"),
        venta(3, "Mila", "20"),
        venta(4, "Cliente", "99"),
        venta(5, "Ana", "7", pagada = true),
        venta(6, "", "50")
    )

    @Test fun normaliza_el_nombre_del_cliente() {
        assertEquals("ana pérez", normCliente("  Ana   Pérez "))
        assertEquals("", normCliente("   "))
        assertTrue(esClienteGenerico("Cliente"))
        assertTrue(esClienteGenerico("cliente "))
        assertTrue(esClienteGenerico(""))
        assertFalse(esClienteGenerico("Ana"))
    }

    @Test fun suma_lo_que_debe_cada_cliente() {
        val fichas = fichasDeClientes(ventas, emptyList())
        // Ana debe 15 (10 + 5); la venta pagada no cuenta. "Cliente" y el vacío no son personas.
        assertEquals(2, fichas.size)
        assertEquals("Mila", fichas[0].nombre) // Mila debe 20 y va primero
        assertEquals(BigDecimal("20"), fichas[0].deudaUsd)
        assertEquals("Ana", fichas[1].nombre)
        assertEquals(BigDecimal("15"), fichas[1].deudaUsd)
        assertEquals(2, fichas[1].pendientes)
        assertNull(fichas[1].limiteUsd)
    }

    @Test fun la_agenda_aporta_nombre_y_limite() {
        val agenda = listOf(Cliente(1, "Ana María", "ana", limiteUsd = "10", ultimoUso = 3))
        // La agenda se guarda con el nombre normalizado "ana", así que Ana María es la misma Ana
        val fichas = fichasDeClientes(ventas, agenda)
        val ana = fichas.first { it.nombre == "Ana María" }
        assertEquals("Ana María", ana.nombre)
        assertEquals(BigDecimal("10"), ana.limiteUsd)
        assertTrue(ana.sobrepasa)
    }

    @Test fun un_cliente_sin_deudas_tambien_aparece() {
        val agenda = listOf(Cliente(1, "Yeni", "yeni", ultimoUso = 99))
        val fichas = fichasDeClientes(ventas, agenda)
        val yeni = fichas.first { it.nombre == "Yeni" }
        assertEquals(BigDecimal.ZERO, yeni.deudaUsd)
        assertEquals(0, yeni.pendientes)
        // Los que deben van primero
        assertEquals("Mila", fichas.first().nombre)
    }

    @Test fun un_cliente_con_ventas_pagadas_sigue_en_la_lista() {
        // Un cliente con todo pagado aparece en la lista, sin deuda
        val fichas = fichasDeClientes(listOf(venta(1, "Yeni", "8", pagada = true)), emptyList())
        assertEquals(1, fichas.size)
        assertEquals("Yeni", fichas[0].nombre)
        assertEquals(BigDecimal.ZERO, fichas[0].deudaUsd)
        assertEquals(0, fichas[0].pendientes)
    }

    @Test fun el_estado_de_cuenta_lista_lo_que_debe_el_cliente() {
        val texto = textoEstadoCuenta("ana", ventas, negocio = "Belleza Mila", fechaTexto = "01/01/2027")
        assertEquals(
            "Estado de cuenta\nBelleza Mila\nCliente: ana\nFecha: 01/01/2027\n\n" +
                "• 29/12/2026 · Crema · 10.00 USD\n• 29/12/2026 · Crema · 5.00 USD\n\n" +
                "Total pendiente: 15.00 USD (2 ventas)",
            texto
        )
        // Un cliente sin deudas: lista vacía y total en cero
        assertTrue(textoEstadoCuenta("Yeni", ventas).contains("Total pendiente: 0.00 USD (0 ventas)"))
    }

    @Test fun el_aviso_de_fiado_cambia_con_el_limite() {
        assertNull(avisoFiado("", ventas, null))
        assertNull(avisoFiado("Yeni", ventas, null))
        // El aviso usa el nombre tal como se escribió
        assertEquals(
            "ana debe 15.00 USD de ventas anteriores.",
            avisoFiado("ana", ventas, null)
        )
        assertEquals(
            "Ana debe 15.00 USD. Su límite es 50.00 USD.",
            avisoFiado("Ana", ventas, "50")
        )
        assertEquals(
            "Ana debe 15.00 USD y ya llegó a su límite de 10.00 USD.",
            avisoFiado("Ana", ventas, "10")
        )
    }

    @Test fun los_chips_sugieren_clientes_por_lo_escrito() {
        val agenda = listOf(
            Cliente(1, "Yeni", "yeni", ultimoUso = 90),
            Cliente(2, "Ana María", "ana maría", ultimoUso = 10)
        )
        assertEquals(listOf("Yeni", "Ana María", "Ana", "Mila"), sugerenciasDeClientes("", agenda, ventas))
        assertEquals(listOf("Ana María", "Ana"), sugerenciasDeClientes("an", agenda, ventas))
        assertEquals(listOf("Ana María"), sugerenciasDeClientes("ana m", agenda, ventas))
        // Si ya está escrito completo, no se sugiere otra vez
        assertEquals(emptyList<String>(), sugerenciasDeClientes("Yeni", agenda, ventas))
    }

    @Test fun un_abono_parcial_reduce_la_deuda_y_guarda_historial() {
        val venta = LocalSale(10, "Ana", "Crema", "10", "2027-01-10", false, paidUsd = "10")
        val res = aplicarAbono(listOf(venta), "Ana", BigDecimal("4"), "USD", BigDecimal("400"), ahora = 1_800_000_000_000L)
        assertEquals(1, res.abonos.size)
        assertEquals(0, BigDecimal("4").compareTo(MoneyHelper.parse(res.abonos[0].monto)))
        assertEquals("USD", res.abonos[0].moneda)
        assertEquals(0, BigDecimal("4").compareTo(MoneyHelper.parse(res.abonos[0].montoUsd)))
        val nueva = res.ventas[0]
        assertFalse(nueva.isPaid)
        assertEquals(0, BigDecimal("6").compareTo(MoneyHelper.parse(nueva.amountUsd)))
        assertEquals(0, BigDecimal("6").compareTo(MoneyHelper.parse(nueva.paidUsd)))
        assertEquals(0, BigDecimal("6").compareTo(deudaDe(res.ventas, "Ana")))
        assertEquals(res.abonos, abonosDesdeJson(abonosAJson(res.abonos)))
    }

    @Test fun un_abono_que_cubre_toda_la_deuda_marca_la_venta_cobrada() {
        val venta = LocalSale(10, "Ana", "Crema", "10", "2027-01-10", false, paidUsd = "10")
        val res = aplicarAbono(listOf(venta), "Ana", BigDecimal("10"), "USD", BigDecimal("400"), ahora = 1_800_000_000_000L)
        assertTrue(res.ventas[0].isPaid)
        assertEquals(0, deudaDe(res.ventas, "Ana").signum())
        assertEquals(1, res.abonos.size)
    }

    @Test fun un_abono_en_cup_se_convierte_y_se_reparte_desde_la_venta_mas_vieja() {
        val vieja = LocalSale(1, "Ana", "Crema", "10", "2027-01-01", false, paidUsd = "10")
        val nueva = LocalSale(2, "Ana", "Labial", "5", "2027-01-05", false, paidUsd = "5")
        // 5200 CUP a 400 = 13 USD: paga la vieja (10) y deja 2 en la nueva
        val res = aplicarAbono(listOf(nueva, vieja), "Ana", BigDecimal("5200"), "CUP", BigDecimal("400"), ahora = 1_800_000_000_000L)
        assertTrue(res.ventas.first { it.id == 1L }.isPaid)
        val restante = res.ventas.first { it.id == 2L }
        assertFalse(restante.isPaid)
        assertEquals(0, BigDecimal("2").compareTo(MoneyHelper.parse(restante.amountUsd)))
        assertEquals(2, res.abonos.size)
        assertEquals(0, BigDecimal("13").compareTo(MoneyHelper.parse(res.abonos.fold(BigDecimal.ZERO) { a, x -> a.add(MoneyHelper.parse(x.montoUsd) ?: BigDecimal.ZERO) }.toPlainString())))
    }

    @Test fun un_abono_mayor_que_la_deuda_registra_el_sobrante_como_saldo_a_favor() {
        val venta = LocalSale(10, "Ana", "Crema", "10", "2027-01-10", false, paidUsd = "10")
        val res = aplicarAbono(listOf(venta), "Ana", BigDecimal("50"), "USD", BigDecimal("400"), ahora = 1_800_000_000_000L)
        assertTrue(res.ventas[0].isPaid)
        assertEquals(2, res.abonos.size)
        assertEquals(0, BigDecimal("10").compareTo(MoneyHelper.parse(res.abonos[0].montoUsd)))
        val sobrante = res.abonos.first { it.saleId == 0L }
        assertEquals(0, BigDecimal("40").compareTo(MoneyHelper.parse(sobrante.montoUsd)))
        // Un monto vacío o en cero no cambia nada
        val nada = aplicarAbono(listOf(venta), "Ana", BigDecimal.ZERO, "USD", BigDecimal("400"))
        assertTrue(nada.abonos.isEmpty())
        assertEquals(listOf(venta), nada.ventas)
    }
}
