package com.minegociobelleza

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupTest {

    private fun datos() = JSONObject().put("biz_name", "Mila").put("rate", "400")

    private fun copiaPlana(): String =
        JSONObject().put("app", "MiNegocioBelleza").put("data", datos()).toString()

    @Test fun abre_una_copia_sin_clave() {
        val data = abrirCopia(copiaPlana(), null)
        assertEquals("Mila", data.getString("biz_name"))
    }

    @Test fun archivo_ajeno_no_es_una_copia() {
        assertThrows(Exception::class.java) {
            abrirCopia("""{"app":"OtraApp","data":{}}""", null)
        }
        assertThrows(Exception::class.java) { abrirCopia("esto no es json", null) }
        assertThrows(Exception::class.java) { abrirCopia("""{"datos":1}""", null) }
    }

    @Test fun copia_cifrada_pide_y_comprueba_la_clave() {
        val interno = JSONObject().put("app", "MiNegocioBelleza").put("data", datos()).toString()
        val cifrada = cifrarTexto(interno, "clave-segura")
        assertEquals("Mila", abrirCopia(cifrada, "clave-segura").getString("biz_name"))
        assertThrows(Exception::class.java) { abrirCopia(cifrada, null) }
        assertThrows(Exception::class.java) { abrirCopia(cifrada, "otra-clave") }
    }

    @Test fun lee_ventas_del_formato_nuevo() {
        val data = JSONObject().put("sales", JSONArray().put(JSONObject().apply {
            put("id", 7L)
            put("client", "Ana")
            put("product", "Crema")
            put("amountUsd", "5")
            put("dateKey", "2026-12-24")
        }))
        val ventas = ventasDe(data)
        assertEquals(1, ventas.size)
        assertEquals(7L, ventas[0].id)
        assertEquals("Ana", ventas[0].client)
        assertEquals("Crema", ventas[0].product)
    }

    @Test fun lee_ventas_del_formato_antiguo() {
        val raw = JSONArray().put(JSONObject().apply {
            put("id", 3L)
            put("client", "")
            put("product", "Shampoo")
            put("amountUsd", "2")
            put("dateKey", "2025-01-01")
            put("isPaid", true)
        }).toString()
        val ventas = ventasDe(JSONObject().put("sales_json", raw))
        assertEquals(1, ventas.size)
        assertEquals(3L, ventas[0].id)
        assertEquals("Shampoo", ventas[0].product)
        assertEquals(ventas[0].transferUuid, ventasDe(JSONObject().put("sales_json", raw))[0].transferUuid)
    }

    @Test fun copia_vacia_no_trae_ventas() {
        assertEquals(0, ventasDe(JSONObject()).size)
        assertEquals(0, ventasDe(JSONObject().put("sales", JSONArray())).size)
    }
}
