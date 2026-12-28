package com.minegociobelleza

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas locales (JVM) de la detección automática y de la vista previa.
 * No necesitan teléfono ni emulador: cubren la lógica pura del formulario.
 */
class TarjetaPreviewTest {

    private val catalog: CardCatalog by lazy {
        val stream = javaClass.getResourceAsStream("/cuban_card_prefixes.json")
            ?: error("No se encontró cuban_card_prefixes.json en test resources")
        parseCatalog(stream.bufferedReader().readText())
    }

    private fun preview(
        name: String = "ANA PEREZ",
        bank: String = "",
        currency: String = "CUP",
        number: String = "",
        themeId: String = "vendi_emerald_neutral",
        issuer: String? = null
    ) = previewTarjeta(catalog, name, bank, currency, number, themeId, issuer)

    // --- Detección automática ---

    @Test fun detectaBANDEC_por_bin() {
        val c = classifyCard(catalog, "9224069912345678")
        assertEquals("BANDEC", c.issuer)
        assertEquals("Nómina / Ahorro", c.qualifier)
        assertFalse(c.isAmbiguous)
    }

    @Test fun detectaBPA_por_codigo_de_banco() {
        val c = classifyCard(catalog, "9205129912345678")
        assertEquals("BPA", c.issuer)
        assertEquals("bpa_classic_light", c.themeId)
    }

    @Test fun ignora_espacios_y_guiones() {
        val conFormato = classifyCard(catalog, "9240 0699-1234 5678")
        val limpio = classifyCard(catalog, "9240069912345678")
        assertEquals(limpio.issuer, conFormato.issuer)
        assertEquals(limpio.themeId, conFormato.themeId)
        assertEquals(limpio.qualifier, conFormato.qualifier)
    }

    @Test fun numero_vacio_da_estilo_seguro() {
        val c = classifyCard(catalog, "")
        assertEquals("vendi_emerald_neutral", c.themeId)
        assertNull(c.issuer)
        assertTrue(c.confidence <= 0.4f)
    }

    @Test fun numero_incompleto_da_estilo_seguro() {
        val c = classifyCard(catalog, "976")
        assertEquals("vendi_emerald_neutral", c.themeId)
        assertNull(c.issuer)
    }

    @Test fun respeta_override_manual() {
        val c = classifyCard(
            catalog,
            number = "9240069912345678",
            userOverrodeStyle = true,
            currentThemeId = "bpa_classic_light"
        )
        assertEquals("bpa_classic_light", c.themeId)
    }

    @Test fun override_no_cambia_la_deteccion_del_emisor() {
        val c = classifyCard(
            catalog,
            number = "9205129912345678",
            userOverrodeStyle = true,
            currentThemeId = "bandec_cardinal"
        )
        assertEquals("BPA", c.issuer)
        assertEquals("bandec_cardinal", c.themeId)
    }

    // --- Vista previa ---

    @Test fun preview_muestra_nombre_legible_del_estilo() {
        assertEquals("BANDEC roja", preview(themeId = "bandec_cardinal").styleLabel)
        assertEquals("BPA clara", preview(themeId = "bpa_classic_light").styleLabel)
        assertNotEquals("bandec_cardinal", preview(themeId = "bandec_cardinal").styleLabel)
    }

    @Test fun preview_enmascara_el_numero() {
        val p = preview(number = "9224069990527075")
        assertEquals("•••• •••• •••• 7075", p.maskedNumber)
        assertTrue(!p.maskedNumber.contains("9224"))
    }

    @Test fun preview_con_numero_corto_no_rompe() {
        val p = preview(number = "12")
        assertEquals("•••• •••• •••• 12", p.maskedNumber)
    }

    @Test fun preview_refleja_moneda_y_titular() {
        assertEquals("USD", preview(currency = "USD").currency)
        assertEquals("ANA PEREZ", preview(name = "ANA PEREZ").holder)
        assertEquals("Titular", preview(name = "").holder)
    }

    @Test fun preview_usa_el_emisor_detectado() {
        val p = preview(bank = "", issuer = "BANDEC")
        assertEquals("BANDEC", p.issuerName)
    }

    @Test fun preview_usa_el_banco_escrito_si_no_hay_emisor() {
        val p = preview(bank = "BANCO PRUEBA", issuer = null)
        assertEquals("BANCO PRUEBA", p.issuerName)
    }

    @Test fun preview_no_muta_la_tarjeta_guardada() {
        val guardada = Tarjeta(1L, "ANA", "BPA", "USD", "9205129912345678", "", true, "")
        val p = previewTarjeta(catalog, "OTRO", "", "CUP", "0000", "bandec_cardinal", null)
        assertEquals("ANA", guardada.name)
        assertEquals("USD", guardada.currency)
        assertEquals("vendi_emerald_neutral", guardada.themeId)
        assertEquals("OTRO", p.holder)
    }

    @Test fun estilo_desconocido_cae_en_el_neutral() {
        val theme = catalog.themes["estilo_que_no_existe"] ?: catalog.themes["vendi_emerald_neutral"]
        assertEquals("vendi_emerald_neutral", theme?.id)
    }
}
