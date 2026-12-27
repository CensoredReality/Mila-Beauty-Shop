package com.minegociobelleza

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class QrTransferTest {
    @Test
    fun reensambla_chunks_en_orden_distinto_y_preserva_utf8() {
        val text = "Venta 🧴 · " + "horquillas-á".repeat(400)
        val transferId = "a5ae89b5-20e4-4873-87e7-b277a6140533"
        val chunks = dividirEnChunks(text, transferId)
        val assembler = QrChunkAssembler()

        var result: String? = null
        chunks.reversed().forEach { result = assembler.accept(it) ?: result }

        assertTrue(chunks.size > 1)
        assertEquals(text, result)
        assertEquals(chunks.size, assembler.received)
        assertNull(assembler.accept(chunks.first()))
    }

    @Test
    fun ignora_repetidos_y_chunks_de_otra_transferencia() {
        val firstId = "a5ae89b5-20e4-4873-87e7-b277a6140533"
        val otherId = "6c8dbb59-44d2-4974-bf00-b746639658a5"
        val chunks = dividirEnChunks("x".repeat(2000), firstId)
        val other = dividirEnChunks("otro paquete", otherId)
        val assembler = QrChunkAssembler()

        assertNull(assembler.accept(chunks.first()))
        assertEquals(1, assembler.received)
        assertNull(assembler.accept(chunks.first()))
        assertEquals(1, assembler.received)
        assertNull(assembler.accept(other.single()))
        assertEquals(chunks.size, assembler.total)
        assertEquals("x".repeat(2000), assembler.accept(chunks.last()))
        assertTrue(assembler.isComplete)
    }

    @Test
    fun rechaza_chunks_con_indice_o_sesion_invalidos() {
        val id = UUID.randomUUID().toString()
        assertNull(parseQrChunk("VENDI:not-a-uuid:0:1:eA=="))
        assertNull(parseQrChunk("VENDI:$id:1:1:eA=="))
        assertNull(parseQrChunk("VENDI:$id:0:10001:eA=="))
        assertTrue(runCatching { dividirEnChunks("") }.isFailure)
    }
}
