package com.minegociobelleza

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import java.io.File
import java.io.FileOutputStream
import java.math.BigDecimal
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Revisa la hoja de "Nueva venta": cabecera fija, 3 secciones opacas y compartir abajo */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class CapturaNuevaVentaTest {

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
    fun nueva_venta_en_secciones() {
        compose.setContent {
            VendiTheme(darkTheme = false) {
                NuevaVenta(BigDecimal("400"), {}, null) {}
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Nueva venta").assertExists()
        compose.onNodeWithText("Cobro").assertExists()
        compose.onNodeWithText("Cantidad en USD").performTextInput("45")
        compose.waitForIdle()
        capturar("nueva-venta-secciones.png")
        compose.onNodeWithText("Productos").performScrollTo()
        compose.onNodeWithText("Producto (opcional)").assertExists()
        compose.waitForIdle()
        capturar("nueva-venta-productos.png")
        compose.onNodeWithText("Compartir imagen del ticket").performScrollTo()
        compose.onNodeWithText("Cliente (opcional)").assertExists()
        compose.onNodeWithText("Mayorista", useUnmergedTree = true).assertExists()
        compose.waitForIdle()
        capturar("nueva-venta-compartir.png")
        // El botón Guardar queda fijo en el footer y sigue habilitado con monto
        compose.onNodeWithText("Guardar").assertExists()
        compose.onNodeWithText("Cancelar").assertExists()
        assertTrue(
            "las 3 secciones deben existir",
            listOf("Cobro", "Productos", "Cliente y condiciones").all {
                compose.onAllNodes(hasText(it)).fetchSemanticsNodes().isNotEmpty()
            }
        )
    }

    /** Captura en la JVM: revisa la hoja sin emulador */
    private fun capturar(nombre: String) {
        compose.waitForIdle()
        val vista: View = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView
        val ancho = if (vista.width > 0) vista.width else 780
        val alto = if (vista.height > 0) vista.height else 1688
        if (vista.width == 0 || vista.height == 0) {
            vista.measure(
                View.MeasureSpec.makeMeasureSpec(ancho, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(alto, View.MeasureSpec.EXACTLY)
            )
            vista.layout(0, 0, ancho, alto)
        }
        val mapa = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
        vista.draw(Canvas(mapa))
        val destino = File("build/capturas/$nombre").apply { parentFile?.mkdirs() }
        FileOutputStream(destino).use { mapa.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("captura: ${destino.absolutePath} (${mapa.width}x${mapa.height})")
    }
}
