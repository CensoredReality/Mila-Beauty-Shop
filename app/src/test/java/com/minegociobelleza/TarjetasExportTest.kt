package com.minegociobelleza

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TarjetasExportTest {

    private lateinit var prefs: android.content.SharedPreferences

    @Before
    fun preparar() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        prefs = ctx.getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        prefs.edit().putString("cards_json", "[{\"id\":1,\"name\":\"T\",\"bank\":\"B\",\"currency\":\"CUP\",\"number\":\"1234\",\"phone\":\"\",\"fav\":false,\"qr\":\"\",\"themeId\":0,\"userOverrodeStyle\":false,\"issuer\":\"\",\"qualifier\":\"\",\"confidence\":1.0}]").commit()
    }

    @Test
    fun exportar_con_contrasena_corta_devuelve_null() {
        assertNull(exportarTarjetasCifradas(prefs, "123"))
        assertNull(exportarTarjetasCifradas(prefs, ""))
    }

    @Test
    fun exportar_con_contrasena_larga_devuelve_texto() {
        val cifrado = exportarTarjetasCifradas(prefs, "clave-segura")
        assertTrue(cifrado != null && cifrado.contains("\"cifrado\":true"))
    }

    @Test
    fun blob_corrupto_bloquea_store() {
        prefs.edit().putString("cards_json", "{\"dispositivo\":true,\"iv\":\"AAAA\",\"datos\":\"BBBB\"}").commit()
        assertTrue(tarjetasConErrorDescifrado(prefs))
        // load no debe guardar en claro ni sobrescribir el blob corrupto
        assertTrue(tarjetasGuardadas(prefs).isEmpty())
        val despues = prefs.getString("cards_json", "")
        assertTrue(despues == "{\"dispositivo\":true,\"iv\":\"AAAA\",\"datos\":\"BBBB\"}")
    }
}
