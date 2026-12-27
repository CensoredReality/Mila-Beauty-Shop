package com.minegociobelleza

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardClassifierTest {

    private val catalog: CardCatalog by lazy {
        val stream = javaClass.getResourceAsStream("/cuban_card_prefixes.json")
            ?: error("No se encontró cuban_card_prefixes.json en test resources")
        parseCatalog(stream.bufferedReader().readText())
    }

    private fun cls(number: String, alias: String = "", override: Boolean = false, current: String? = null) =
        classifyCard(catalog, number, alias, override, current)

    @Test fun nonRed_976004() {
        val c = cls("976004123456")
        assertEquals("FINCIMEX_CLASICA", c.issuer)
        assertEquals("USD", c.currency)
        assertEquals("clasica_incentivos_navy", c.themeId)
        assertEquals("Clásica Empresarial", c.qualifier)
        assertFalse(c.isAmbiguous)
    }

    @Test fun nonRed_976003() {
        val c = cls("976003123456")
        assertEquals("Clásica", c.qualifier)
        assertEquals("USD", c.currency)
    }

    @Test fun nonRed_9760() {
        val c = cls("976012345678")
        assertEquals("FINCIMEX_CLASICA", c.issuer)
        assertEquals("Clásica", c.qualifier)
        assertEquals("USD", c.currency)
        assertEquals("clasica_incentivos_navy", c.themeId)
    }

    @Test fun nonRed_9550() {
        val c = cls("955012345678")
        assertEquals("FINCIMEX_AIS", c.issuer)
        assertEquals("AIS CUP", c.qualifier)
        assertEquals("CUP", c.currency)
        assertEquals("ais_split_blue", c.themeId)
    }

    @Test fun nonRed_9560() {
        val c = cls("956012345678")
        assertEquals("FINCIMEX_AIS", c.issuer)
        assertEquals("AIS USD", c.qualifier)
        assertEquals("USD", c.currency)
        assertEquals("ais_split_blue", c.themeId)
    }

    @Test fun red_9240_BANDEC_tropical() {
        val c = cls("9240069912345678")
        assertEquals("BANDEC", c.issuer)
        assertEquals("0699", c.redCode)
        assertEquals("bandec_tropical_aqua", c.themeId)
        assertEquals("USD", c.currency)
        assertEquals("Tropical Prepago", c.qualifier)
    }

    @Test fun red_bankCode_BPA() {
        val c = cls("9205129912345678")
        assertEquals("BPA", c.issuer)
        assertEquals("1299", c.redCode)
        assertEquals("bpa_classic_light", c.themeId)
    }

    @Test fun red_bankCode_METROPOLITANO() {
        val c = cls("9200959812345678")
        assertEquals("METROPOLITANO", c.issuer)
        assertEquals("9598", c.redCode)
        assertEquals("metropolitano_lime_light", c.themeId)
    }

    @Test fun ambiguous_prefix_4() {
        // bank code desconocido -> regla 9200 con 2 emisores
        val c = cls("9200123456789012")
        assertTrue(c.isAmbiguous)
        assertEquals(2, c.confirmedIssuers.size)
        assertEquals("vendi_emerald_neutral", c.themeId)
    }

    @Test fun single_issuer_prefix() {
        val c = cls("9206123456789012") // 9206 -> solo BANDEC, pero bank code "1234" desconocido -> regla 9206
        assertFalse(c.isAmbiguous)
        assertEquals(listOf("BANDEC"), c.confirmedIssuers)
        assertEquals("bandec_cardinal", c.themeId)
    }

    @Test fun alias_tildes_normalized() {
        assertEquals("nomina", normalizeAlias("Nómina"))
        assertEquals("jubilacion", normalizeAlias("Jubilación"))
    }

    @Test fun luhn_valid() {
        // número de prueba válido Luhn
        val n = "4532015112830366"
        assertTrue(luhnValid(n) == true)
    }

    @Test fun luhn_invalid() {
        val n = "4532015112830367"
        assertFalse(luhnValid(n) == true)
    }

    @Test fun luhn_short_returns_null() {
        assertNull(luhnValid("123"))
    }

    @Test fun userOverrodeStyle_keeps_theme() {
        val c = cls("976004123456", override = true, current = "custom_theme")
        assertEquals("custom_theme", c.themeId)
    }

    @Test fun fallback_neutral() {
        val c = cls("1234567890123456")
        assertEquals("vendi_emerald_neutral", c.themeId)
        assertTrue(c.confidence <= 0.4f)
    }
}
