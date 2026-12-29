package com.minegociobelleza

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InfoNegocioTest {

    private fun lleno() = DatosNegocio(
        nombre = "Belleza Mila",
        direccion = "Calle 23 #456",
        telefono = "5555 1234",
        horario = "08:00 - 17:00",
        mensajeria = "09:00 - 18:00",
        finDeSemana = "09:00 - 13:00",
        ubicacion = "https://maps.google.com/x",
        extra = "Aceptamos transferencia"
    )

    @Test
    fun el_mensaje_mantiene_el_formato_de_siempre() {
        val esperado = """
            BELLEZA MILA
            📍 Calle 23 #456
            📞 5555 1234
            🕒 Atención: 08:00 - 17:00
            🚚 Mensajería a domicilio: 09:00 - 18:00
            📅 Fin de semana: 09:00 - 13:00
            🗺️ https://maps.google.com/x

            Aceptamos transferencia
        """.trimIndent()
        assertEquals(esperado, mensajeNegocio(lleno()))
    }

    @Test
    fun solo_salen_los_campos_con_contenido() {
        val mensaje = mensajeNegocio(DatosNegocio(nombre = "Mila", telefono = "123"))
        assertEquals("MILA\n📞 123", mensaje)
        assertFalse(mensaje.contains("Horario"))
        assertFalse(mensaje.contains("\n\n"))
    }

    @Test
    fun sin_datos_el_mensaje_queda_vacio() {
        assertEquals("", mensajeNegocio(DatosNegocio()))
        assertEquals("", mensajeNegocio(DatosNegocio(nombre = "   ", extra = "  ")))
    }

    @Test
    fun los_espacios_no_ensucian_el_mensaje() {
        val mensaje = mensajeNegocio(DatosNegocio(nombre = " Mila ", direccion = " Calle 1 "))
        assertEquals("MILA\n📍 Calle 1", mensaje)
    }

    @Test
    fun la_variante_de_pago_pide_los_datos_para_pagar() {
        val esperado = """
            BELLEZA MILA
            Datos para el pago
            📍 Calle 23 #456
            📞 5555 1234
            🗺️ https://maps.google.com/x

            Aceptamos transferencia
        """.trimIndent()
        assertEquals(esperado, mensajeNegocio(lleno(), MensajeWhatsApp.PAGO))
    }

    @Test
    fun la_variante_de_confirmacion_es_corta() {
        assertEquals(
            "BELLEZA MILA\nPago confirmado. ¡Gracias!\n📞 5555 1234\n🕒 Atención: 08:00 - 17:00",
            mensajeNegocio(lleno(), MensajeWhatsApp.CONFIRMACION)
        )
    }

    @Test
    fun las_variantes_no_muestran_campos_vacios() {
        val corto = DatosNegocio(nombre = "Mila")
        assertEquals("MILA\nDatos para el pago", mensajeNegocio(corto, MensajeWhatsApp.PAGO))
        assertEquals("MILA\nPago confirmado. ¡Gracias!", mensajeNegocio(corto, MensajeWhatsApp.CONFIRMACION))
    }

    @Test
    fun el_formulario_limpio_no_marca_cambios() {
        val sucio = DatosNegocio(nombre = " Mila ", telefono = " 123 ", logo = "abc")
        assertEquals(sucio, sucio)
        val limpio = sucio.limpio()
        assertEquals("Mila", limpio.nombre)
        assertEquals("123", limpio.telefono)
        assertEquals("abc", limpio.logo) // el logo no se recorta
        assertTrue(limpio != sucio)
        assertEquals(limpio, limpio.limpio())
    }
}
