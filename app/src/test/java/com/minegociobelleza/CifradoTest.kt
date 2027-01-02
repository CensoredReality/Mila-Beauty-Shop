package com.minegociobelleza

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CifradoTest {

    @Test fun ida_y_vuelta_con_la_clave_correcta() {
        val texto = """{"app":"MiNegocioBelleza","data":{"nota":"hola"}}"""
        val cifrado = cifrarTexto(texto, "clave-segura")
        assertEquals(texto, descifrarTexto(JSONObject(cifrado), "clave-segura"))
    }

    @Test fun el_cifrado_no_muestra_el_texto() {
        val cifrado = cifrarTexto("datos privados", "clave-segura")
        assertFalse(cifrado.contains("datos privados"))
        assertTrue(JSONObject(cifrado).getBoolean("cifrado"))
    }

    @Test fun clave_incorrecta_falla() {
        val cifrado = cifrarTexto("datos privados", "clave-segura")
        assertThrows(Exception::class.java) {
            descifrarTexto(JSONObject(cifrado), "otra-clave")
        }
    }

    @Test fun datos_alterados_no_se_abren() {
        val cifrado = JSONObject(cifrarTexto("datos privados", "clave-segura"))
        val datos = cifrado.getString("datos")
        val otro = (if (datos[0] == 'A') 'B' else 'A') + datos.substring(1)
        cifrado.put("datos", otro)
        assertThrows(Exception::class.java) {
            descifrarTexto(cifrado, "clave-segura")
        }
    }

    @Test fun cada_cifrado_usa_sal_y_iv_nuevos() {
        val a = JSONObject(cifrarTexto("igual", "clave-segura"))
        val b = JSONObject(cifrarTexto("igual", "clave-segura"))
        assertNotEquals(a.getString("salt"), b.getString("salt"))
        assertNotEquals(a.getString("iv"), b.getString("iv"))
        assertNotEquals(a.getString("datos"), b.getString("datos"))
    }

    @Test fun cifrado_nuevo_guarda_iteraciones_y_se_abre() {
        val cifrado = JSONObject(cifrarTexto("datos privados", "clave-segura"))
        assertEquals(600000, cifrado.getInt("iteraciones"))
        assertEquals("datos privados", descifrarTexto(cifrado, "clave-segura"))
    }

    @Test fun texto_largo_con_acentos() {
        val texto = "Vendí: ñandú, café, 10 USD + 4000 CUP. ".repeat(200)
        val cifrado = cifrarTexto(texto, "clave-segura")
        assertEquals(texto, descifrarTexto(JSONObject(cifrado), "clave-segura"))
    }
}
