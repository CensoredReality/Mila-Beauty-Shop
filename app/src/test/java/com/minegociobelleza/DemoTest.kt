package com.minegociobelleza

import android.content.Context
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Comprueba que el modo demo no toca nada real y que al salir todo se descarta */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DemoTest {

    private val app: Context get() = RuntimeEnvironment.getApplication()

    @Before
    fun estadoLimpio() {
        if (Demo.activo) Demo.salir(app)
        Demo.prefsReales(app).edit().clear().commit()
    }

    private fun venta(id: Long, cliente: String) = LocalSale(
        id = id, client = cliente, product = "Producto", amountUsd = "10",
        dateKey = "2026-12-29", isPaid = true, paidUsd = "10", paidCup = "5200"
    )

    @Test
    fun entrar_en_demo_no_cambia_las_preferencias_reales() {
        Demo.prefsReales(app).edit().putString("rate", "400").putString("biz_name", "Real").commit()

        runBlocking { Demo.entrar(app) }

        assertTrue("el modo demo queda activo", Demo.activo)
        assertEquals("520", Demo.prefs(app).getString("rate", null))
        assertEquals("Belleza Demo", Demo.prefs(app).getString("biz_name", null))
        // La preferencia real sigue intacta
        assertEquals("400", Demo.prefsReales(app).getString("rate", null))
        assertEquals("Real", Demo.prefsReales(app).getString("biz_name", null))
    }

    @Test
    fun los_cambios_del_demo_se_descargan_al_salir() {
        Demo.prefsReales(app).edit().putString("rate", "400").putString("biz_name", "Real").commit()
        runBlocking { Demo.entrar(app) }

        // Mutaciones dentro del demo: tasa, datos del negocio y una venta
        Demo.prefs(app).edit().putString("rate", "999").putString("biz_name", "Editado").commit()
        runBlocking { Demo.db(app).sales().insertAll(listOf(venta(1L, "Cliente demo nuevo"))) }
        assertTrue(runBlocking { Demo.db(app).sales().all() }.isNotEmpty())

        Demo.salir(app)

        assertFalse("el modo demo queda apagado", Demo.activo)
        assertEquals("400", Demo.prefsReales(app).getString("rate", null))
        assertEquals("Real", Demo.prefsReales(app).getString("biz_name", null))
        // Sin archivo de preferencias demo y sin base real creada por el demo
        assertFalse(app.getSharedPreferences(Demo.PREFS_DEMO, Context.MODE_PRIVATE).all.isNotEmpty())
        assertFalse("el modo demo no crea vendi.db", app.getDatabasePath("vendi.db").exists())
    }

    @Test
    fun el_demo_trae_ventas_de_los_ultimos_30_dias() {
        runBlocking { Demo.entrar(app) }
        val ventas = runBlocking { Demo.db(app).sales().all() }
        val pedidos = runBlocking { Demo.db(app).pedidos().all() }
        val productos = runBlocking { Demo.db(app).products().all() }
        Demo.salir(app)

        assertTrue("hay ventas de prueba", ventas.size >= 30)
        assertEquals("tres pedidos pendientes", 3, pedidos.size)
        assertTrue("hay catálogo de prueba", productos.size >= 5)
        assertEquals("la tasa demo es propia", "520", Demo.prefsReales(app).getString("rate", null) ?: "520")
        assertEquals("la tasa no se escribe en las preferencias reales", null, Demo.prefsReales(app).getString("rate", null))
    }
}
