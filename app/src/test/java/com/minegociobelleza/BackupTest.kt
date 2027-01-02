package com.minegociobelleza

import java.io.ByteArrayInputStream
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

    @Test fun copia_con_huella_se_abre_y_detecta_danos() {
        val data = datos()
        val copia = JSONObject()
            .put("app", "MiNegocioBelleza")
            .put("data", data)
            .put("checksum", sha256Texto(data.toString()))
            .toString()
        assertEquals("Mila", abrirCopia(copia, null).getString("biz_name"))
        // Si se cambia un dato de la copia, la huella ya no coincide
        val danada = copia.replace("Mila", "Otra")
        assertThrows(Exception::class.java) { abrirCopia(danada, null) }
        // También se revisa dentro de una copia cifrada
        val cifrada = cifrarTexto(copia, "clave-segura")
        assertEquals("Mila", abrirCopia(cifrada, "clave-segura").getString("biz_name"))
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
    }

    @Test fun copia_vacia_no_trae_ventas() {
        assertEquals(0, ventasDe(JSONObject()).size)
        assertEquals(0, ventasDe(JSONObject().put("sales", JSONArray())).size)
    }

    @Test fun copia_automatica_una_por_dia() {
        assertEquals(false, tocaCopiaAuto("2026-12-29", "2026-12-29", true))
        assertEquals(true, tocaCopiaAuto("2026-12-28", "2026-12-29", true))
        assertEquals(true, tocaCopiaAuto(null, "2026-12-29", true))
        // Sin datos no hay nada que copiar
        assertEquals(false, tocaCopiaAuto(null, "2026-12-29", false))
    }

    @Test fun nombre_y_dia_de_la_copia_automatica() {
        val ms = java.text.SimpleDateFormat("yyyy-MM-dd-HHmm", java.util.Locale.US)
            .parse("2026-12-29-2114")!!.time
        val nombre = nombreCopiaAuto(ms)
        assertEquals("auto-2026-12-29-2114.json", nombre)
        assertEquals("2026-12-29", diaDeCopiaAuto(nombre))
        assertEquals("", diaDeCopiaAuto("copia-2026-12-29.json"))
        assertEquals("Hoy, 21:14", etiquetaCopiaAuto(nombre, "2026-12-29"))
        assertEquals("29/12/2026, 21:14", etiquetaCopiaAuto(nombre, "2026-12-30"))
    }

    @Test fun conserva_solo_las_ultimas_copias() {
        val nombres = listOf(
            "auto-2026-12-01-0900.json", "auto-2026-12-02-0900.json",
            "auto-2026-12-03-0900.json", "auto-2026-12-04-0900.json",
            "auto-2026-12-05-0900.json", "auto-2026-12-06-0900.json",
            "auto-2026-12-07-0900.json", "auto-2026-12-08-0900.json",
            "auto-2026-12-09-0900.json"
        )
        assertEquals(
            listOf("auto-2026-12-01-0900.json", "auto-2026-12-02-0900.json"),
            copiasAutoSobrantes(nombres).sorted()
        )
        assertEquals(emptyList<String>(), copiasAutoSobrantes(nombres.take(3)))
    }

    @Test fun archivo_mayor_al_limite_falla() {
        assertThrows(Exception::class.java) {
            leerTextoConLimite(ByteArrayInputStream(ByteArray(21)), 20)
        }
    }
}
