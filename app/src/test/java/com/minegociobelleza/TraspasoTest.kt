package com.minegociobelleza

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TraspasoTest {
    private fun venta(id: Long, dateKey: String = "2026-12-27", monto: String = "10") = LocalSale(
        id = id,
        client = "Cliente $id",
        product = "Producto",
        amountUsd = monto,
        dateKey = dateKey,
        isPaid = true
    )

    private fun paquete(sales: List<LocalSale>) = PaqueteTraspaso(
        deviceId = "dev-1",
        deviceName = "Teléfono A",
        exportedAt = 1_700_000_000_000L,
        rangeFrom = "2026-12-27",
        rangeTo = "2026-12-27",
        rate = "400",
        sales = sales
    )

    @Test fun alcance_filtra_por_dia_corte_y_todo() {
        val sales = listOf(
            venta(1000, "2026-12-25"),
            venta(2000, "2026-12-26"),
            venta(3000, "2026-12-27")
        )
        assertEquals(1, ventasParaAlcance(sales, AlcanceTraspaso.HOY, 0L, "2026-12-27").size)
        assertEquals(3, ventasParaAlcance(sales, AlcanceTraspaso.TODO, 0L, "2026-12-27").size)
        assertEquals(1, ventasParaAlcance(sales, AlcanceTraspaso.ULTIMO_CORTE, 2500L, "2026-12-27").size)
        // Sin corte previo, usa las ventas de hoy
        assertEquals(1, ventasParaAlcance(sales, AlcanceTraspaso.ULTIMO_CORTE, 0L, "2026-12-27").size)
    }

    @Test fun paquete_ida_y_vuelta_con_ventas() {
        val original = paquete(listOf(venta(10), venta(20, monto = "12.5")))
        val leido = leerPaqueteJson(paqueteAJson(original))
        assertEquals("Teléfono A", leido.deviceName)
        assertEquals("400", leido.rate)
        assertEquals(2, leido.sales.size)
        assertEquals("12.5", leido.sales[1].amountUsd)
    }

    @Test fun paquete_danado_se_rechaza() {
        val json = paqueteAJson(paquete(listOf(venta(10))))
        val danado = json.replace("\"12.5\"", "\"99\"").replace("\"10\"", "\"99\"")
        val fallo = runCatching { leerPaqueteJson(danado) }.isFailure
        assertTrue(fallo)
    }

    @Test fun compresion_ida_y_vuelta() {
        val texto = "{\"hola\":\"mundo\"}"
        assertEquals(texto, descomprimirTexto(comprimirTexto(texto)))
    }

    @Test fun vista_previa_separa_nuevas_duplicadas_y_resume() {
        val sales = listOf(
            venta(10, "2026-12-26", "10"),
            venta(20, "2026-12-27", "20"),
            venta(30, "2026-12-27", "30")
        )
        val v = calcularVistaPrevia(paquete(sales), setOf(10L, 30L))
        assertEquals(1, v.nuevas)
        assertEquals(2, v.duplicadas)
        assertEquals(2, v.dias.size)
        assertEquals("2026-12-27", v.dias[0].fecha)
        assertEquals(50.toBigDecimal().setScale(2), v.dias[0].totalUsd)
        assertEquals(60.toBigDecimal().setScale(2), v.totalUsd)
        assertTrue(v.pagos.any { it.etiqueta == "Efectivo" && it.cantidad == 3 })
    }

    @Test fun etiqueta_pago_distingue_tarjeta_y_transferencia() {
        assertEquals("Efectivo", etiquetaPago(venta(1)))
        assertEquals("Transferencia", etiquetaPago(venta(1).copy(viaCup = "Transferencia")))
        assertEquals("Tarjeta Principal", etiquetaPago(venta(1).copy(viaUsd = "Principal")))
    }

    @Test fun huella_cambia_si_cambia_el_contenido() {
        val a = sha256Texto("uno")
        val b = sha256Texto("dos")
        assertFalse(a == b)
        assertEquals(64, a.length)
    }
}
