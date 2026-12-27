package com.minegociobelleza

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class TraspasoRapidoTest {
    private fun sale(
        id: Long,
        uuid: String,
        product: String,
        date: String = "2026-12-26"
    ) = LocalSale(
        id = id,
        client = "Ana",
        product = product,
        amountUsd = "12.50",
        dateKey = date,
        isPaid = true,
        paidUsd = "10",
        paidCup = "1000",
        lines = """[{"name":"$product","qty":2}]""",
        transferUuid = uuid
    )

    @Test
    fun serializa_y_verifica_archivo_cifrado_con_ventas_y_clasifica_ids() {
        val existing = sale(1, "61cc5d1e-cd4d-4d32-9dfd-5870cc113da2", "Crema")
        val newSale = sale(2, "7da97532-8488-4aab-b422-430843cb3465", "Champú")
        val exported = exportarTraspaso(
            listOf(existing, newSale), TransferScope.FULL_HISTORY, 0, "clave-segura", "2026-12-26", 100L
        )

        val preview = leerTraspaso(exported.bytes, "clave-segura", listOf(existing))

        assertEquals(2, preview.sales.size)
        assertEquals(1, preview.newCount)
        assertEquals(1, preview.duplicateCount)
        assertEquals(exported.manifest, preview.manifest)
        assertEquals("12.50", preview.sales[0].amountUsd)
        assertTrue(preview.sales[0].lines.contains("Crema"))
    }

    @Test
    fun rechaza_contrasena_incorrecta_y_checksum_modificado() {
        val exported = exportarTraspaso(
            listOf(sale(1, "61cc5d1e-cd4d-4d32-9dfd-5870cc113da2", "Crema")),
            TransferScope.FULL_HISTORY, 0, "clave-segura", "2026-12-26", 100L
        )
        assertThrows(Exception::class.java) {
            leerTraspaso(exported.bytes, "clave-incorrecta", emptyList())
        }

        val text = exported.bytes.toString(Charsets.UTF_8)
        val checksumValue = text.indexOf("\"checksum\":\"") + "\"checksum\":\"".length
        val modified = text.toCharArray().also {
            it[checksumValue] = if (it[checksumValue] == '0') '1' else '0'
        }.concatToString().toByteArray(Charsets.UTF_8)
        assertThrows(Exception::class.java) { leerTraspaso(modified, "clave-segura", emptyList()) }
    }

    @Test
    fun exporta_delta_desde_el_corte_y_solo_ventas_de_hoy() {
        val sales = listOf(
            sale(10, "61cc5d1e-cd4d-4d32-9dfd-5870cc113da2", "Ayer", "2026-12-25"),
            sale(20, "7da97532-8488-4aab-b422-430843cb3465", "Hoy"),
            sale(30, "0d8b6d1a-c3e2-4278-ae58-3fa5bf37f864", "Otra hoy")
        )

        val delta = leerTraspaso(
            exportarTraspaso(sales, TransferScope.DELTA_SINCE_LAST_CUT, 10, "clave-segura", "2026-12-26").bytes,
            "clave-segura",
            emptyList()
        )
        val today = leerTraspaso(
            exportarTraspaso(sales, TransferScope.TODAY, 0, "clave-segura", "2026-12-26").bytes,
            "clave-segura",
            emptyList()
        )

        assertEquals(listOf(20L, 30L), delta.sales.map { it.id })
        assertEquals(10L, delta.manifest.fromExclusiveId)
        assertEquals(listOf("Hoy", "Otra hoy"), today.sales.map { it.product })
    }

    @Test
    fun fusion_actualiza_por_uuid_y_resuelve_colision_de_id() {
        val existing = sale(100, "61cc5d1e-cd4d-4d32-9dfd-5870cc113da2", "Versión anterior")
        val updated = sale(100, existing.transferUuid, "Versión nueva")
        val collidingNew = sale(100, "7da97532-8488-4aab-b422-430843cb3465", "Nueva")

        val once = mergeTransferSales(listOf(existing), listOf(updated, collidingNew))
        val result = mergeTransferSales(once, listOf(updated, collidingNew))

        assertEquals(2, result.size)
        assertEquals("Versión nueva", result.single { it.transferUuid == existing.transferUuid }.product)
        assertEquals(100L, result.single { it.transferUuid == existing.transferUuid }.id)
        assertNotEquals(100L, result.single { it.transferUuid == collidingNew.transferUuid }.id)
        assertEquals(2, result.map { it.id }.distinct().size)
        assertFalse(result.any { it.product == "Versión anterior" })
    }
}
