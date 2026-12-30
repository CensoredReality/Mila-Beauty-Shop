package com.minegociobelleza

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** El interruptor Fiado debe guardar la venta como no cobrada y sumarla a la deuda */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
class FiadoVentaTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun preparar() {
        RuntimeEnvironment.getApplication()
            .getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("biz_name", "Belleza Mila")
            .putString("rate", "400")
            .putBoolean("welcomed", true)
            .putBoolean("room_migrated", true)
            .commit()
    }

    @Test
    fun guardar_con_fiado_deja_la_venta_sin_cobrar() {
        var guardada: LocalSale? = null
        compose.setContent {
            VendiTheme(darkTheme = false) {
                NuevaVenta(BigDecimal("400"), {}, null) { guardada = it }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Cantidad en USD").performTextInput("10")
        compose.onNodeWithText("Cliente (opcional)").performScrollTo().performTextInput("Ana")
        compose.onNode(hasText("Fiado · queda debiendo") and hasClickAction()).performScrollTo().performClick()
        compose.waitForIdle()
        capturar("venta-fiado.png")
        compose.onNodeWithText("Guardar").performClick()
        compose.waitForIdle()

        assertNotNull("la venta debe guardarse", guardada)
        assertFalse("la venta fiada no está cobrada", guardada!!.isPaid)
        assertTrue("la deuda queda a nombre del cliente", guardada!!.client.equals("Ana", ignoreCase = true))
        assertTrue(deudaDe(listOf(guardada!!), "Ana").signum() > 0)
    }

    /** Captura en la JVM: revisa el interruptor sin emulador */
    private fun capturar(nombre: String) {
        val vista = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView
        val ancho = if (vista.width > 0) vista.width else 720
        val alto = if (vista.height > 0) vista.height else 1480
        if (vista.width == 0 || vista.height == 0) {
            vista.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(ancho, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(alto, android.view.View.MeasureSpec.EXACTLY)
            )
            vista.layout(0, 0, ancho, alto)
        }
        val mapa = android.graphics.Bitmap.createBitmap(ancho, alto, android.graphics.Bitmap.Config.ARGB_8888)
        vista.draw(android.graphics.Canvas(mapa))
        val destino = java.io.File("build/capturas/$nombre").apply { parentFile?.mkdirs() }
        java.io.FileOutputStream(destino).use { mapa.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        println("captura: ${destino.absolutePath} (${mapa.width}x${mapa.height})")
    }
}
