package com.minegociobelleza

import android.content.Context
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Productos y clientes nuevos reciben un id con parte al azar; al editarlos conservan su id */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IdsDbTest {

    private val app: Context get() = RuntimeEnvironment.getApplication()

    @Test
    fun producto_nuevo_recibe_id_unico_y_al_editarlo_conserva_el_suyo(): Unit = runBlocking {
        val db = AppDatabase.enMemoria(app)
        val ahora = 1_700_000_000_000L
        db.products().save(Product(ahora, "Uñas", "Esmalte", "5", "2000"))
        // Dos productos creados en el mismo milisegundo no chocan
        db.products().save(Product(ahora, "Cabello", "Shampoo", "8", "3200"))
        val guardados = db.products().all()
        assertEquals(2, guardados.size)
        assertEquals(2, guardados.map { it.id }.toSet().size)
        val primero = guardados.first { it.name == "Esmalte" }
        assertNotEquals(ahora, primero.id)
        // Editarlo conserva su id
        db.products().save(primero.copy(priceUsd = "6"))
        assertEquals(2, db.products().all().size)
        assertEquals(primero.id, db.products().all().first { it.name == "Esmalte" }.id)
        assertEquals("6", db.products().all().first { it.name == "Esmalte" }.priceUsd)
        db.close()
    }

    @Test
    fun cliente_nuevo_recibe_id_unico_y_conserva_el_suyo(): Unit = runBlocking {
        val db = AppDatabase.enMemoria(app)
        val ahora = 1_700_000_000_000L
        db.clientes().save(Cliente(ahora, "Ana", "ana", "", ahora))
        val guardado = db.clientes().porNombre("ana")!!
        assertNotEquals(ahora, guardado.id)
        db.clientes().save(guardado.copy(limiteUsd = "20"))
        assertEquals(1, db.clientes().all().size)
        assertEquals(guardado.id, db.clientes().porNombre("ana")!!.id)
        db.close()
    }
}
