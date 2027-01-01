package com.minegociobelleza

import android.content.Context
import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Pruebas del motor de hábitos: sugerencias locales y silencios del usuario */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HabitosTest {

    private val app: Context get() = RuntimeEnvironment.getApplication()

    @Before
    fun estadoLimpio() {
        Demo.prefsReales(app).edit().clear().commit()
    }

    private fun prefs(): SharedPreferences = Demo.prefsReales(app)

    private fun venta(id: Long, cliente: String, producto: String) = LocalSale(
        id = id,
        client = cliente,
        product = producto,
        amountUsd = "10",
        dateKey = "2026-12-29",
        isPaid = true,
        paidUsd = "10"
    )

    // ---------- Producto habitual por cliente ----------

    @Test
    fun sin_ventas_suficientes_no_sugiere() {
        val ventas = listOf(
            venta(1, "Ana", "Esmalte"),
            venta(2, "Ana", "Esmalte")
        )
        assertNull(productoHabitualDeCliente("Ana", ventas))
    }

    @Test
    fun con_tres_usos_del_mismo_producto_sugiere_y_explica() {
        val ventas = listOf(
            venta(1, "Ana", "Esmalte"),
            venta(2, "Ana", "Esmalte"),
            venta(3, "Ana", "Esmalte")
        )
        val s = productoHabitualDeCliente("Ana", ventas)
        assertNotNull(s)
        assertEquals("Ana", s!!.cliente)
        assertEquals("Esmalte", s.producto)
        assertEquals(3, s.usos)
        assertEquals(3, s.ventas)
        assertEquals("Lo usaste 3 de 3 ventas con Ana", s.detalle)
    }

    @Test
    fun elige_el_producto_mas_usado_aunque_haya_varios() {
        val ventas = listOf(
            venta(1, "Ana", "Esmalte"),
            venta(2, "Ana", "Esmalte"),
            venta(3, "Ana", "Crema"),
            venta(4, "Ana", "Esmalte")
        )
        val s = productoHabitualDeCliente("Ana", ventas)!!
        assertEquals("Esmalte", s.producto)
        assertEquals(3, s.usos)
        assertEquals(4, s.ventas)
        assertEquals("Lo usaste 3 de 4 ventas con Ana", s.detalle)
    }

    @Test
    fun en_empate_gana_el_producto_mas_reciente() {
        val ventas = listOf(
            venta(1, "Ana", "Esmalte"),
            venta(2, "Ana", "Crema"),
            venta(3, "Ana", "Esmalte"),
            venta(4, "Ana", "Crema"),
            venta(5, "Ana", "Esmalte"),
            venta(6, "Ana", "Crema")
        )
        assertEquals("Crema", productoHabitualDeCliente("Ana", ventas)!!.producto)
    }

    @Test
    fun normaliza_el_nombre_y_ignora_al_cliente_generico() {
        val ventas = listOf(
            venta(1, "  ana  ", "Esmalte"),
            venta(2, "ANA", "Esmalte"),
            venta(3, "Ana", "Esmalte")
        )
        assertEquals("Esmalte", productoHabitualDeCliente("ana", ventas)!!.producto)
        assertNull(productoHabitualDeCliente("Cliente", listOf(venta(1, "Cliente", "Esmalte"))))
        assertNull(productoHabitualDeCliente("", ventas))
    }

    @Test
    fun separa_productos_multiples_y_cuenta_una_vez_por_venta() {
        val ventas = listOf(
            venta(1, "Ana", "2× Esmalte\nEsmalte"),
            venta(2, "Ana", "Esmalte\nCrema"),
            venta(3, "Ana", "Esmalte")
        )
        val s = productoHabitualDeCliente("Ana", ventas)!!
        assertEquals("Esmalte", s.producto)
        assertEquals(3, s.usos)
        assertEquals(3, s.ventas)
    }

    // ---------- Interruptor, silencios y restablecer ----------

    @Test
    fun los_habitos_estan_activos_por_defecto_y_se_pueden_apagar() {
        assertTrue(habitosActivos(prefs()))
        fijarHabitos(prefs(), false)
        assertFalse(habitosActivos(prefs()))
        fijarHabitos(prefs(), true)
        assertTrue(habitosActivos(prefs()))
    }

    @Test
    fun el_silencio_dura_catorce_dias_y_luego_caduca() {
        val ahora = 1_000_000L
        silenciarHabito(prefs(), TIPO_HABITO_PRODUCTO, ahora)
        assertTrue(habitoSilenciado(prefs(), TIPO_HABITO_PRODUCTO, ahora + 1))
        assertTrue(habitoSilenciado(prefs(), TIPO_HABITO_PRODUCTO, ahora + DIAS_SILENCIO_HABITO * 86_400_000L - 1))
        assertFalse(habitoSilenciado(prefs(), TIPO_HABITO_PRODUCTO, ahora + DIAS_SILENCIO_HABITO * 86_400_000L))
    }

    @Test
    fun el_silencio_de_un_tipo_no_afecta_a_otro() {
        val ahora = 1_000_000L
        silenciarHabito(prefs(), TIPO_HABITO_PRODUCTO, ahora)
        assertFalse(habitoSilenciado(prefs(), "otro_tipo", ahora + 1))
    }

    @Test
    fun restablecer_borra_silencios_y_la_sugerencia_de_cobro() {
        val ahora = 1_000_000L
        silenciarHabito(prefs(), TIPO_HABITO_PRODUCTO, ahora)
        silenciarSugerencia(prefs(), ahora)
        assertTrue(habitoSilenciado(prefs(), TIPO_HABITO_PRODUCTO, ahora + 1))
        assertTrue(sugerenciaSilenciada(prefs(), ahora + 1))

        restablecerSugerencias(prefs())

        assertFalse(habitoSilenciado(prefs(), TIPO_HABITO_PRODUCTO, ahora + 1))
        assertFalse(sugerenciaSilenciada(prefs(), ahora + 1))
    }
}
