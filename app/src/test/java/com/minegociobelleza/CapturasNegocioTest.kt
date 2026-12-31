package com.minegociobelleza

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import java.io.File
import java.io.FileOutputStream
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/**
 * Captura la hoja de Info del negocio con datos ya guardados, para revisar
 * horarios y el pie de la pantalla sin emulador.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class CapturasNegocioTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val ancho = 720

    @Before
    fun soloSiHayRed() {
        // Robolectric descarga su runtime de Android: en CI no hay red y se salta
        org.junit.Assume.assumeTrue(
            "Capturas solo en local: sin red para Robolectric",
            System.getenv("GITHUB_ACTIONS") == null
        )
    }

    @Before
    fun preparar() {
        RuntimeEnvironment.getApplication()
            .getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("biz_name", "Belleza Mila")
            .putString("biz_address", "Calle La Cruz")
            .putString("biz_phone", "5555 1234")
            .putString("biz_hours", "08:00 - 17:00")
            .putString("biz_delivery_hours", "09:00 - 18:00")
            .putString("biz_weekend_hours", "09:00 - 13:00")
            .putString("biz_location", "https://maps.google.com/x")
            .putString("biz_extra", "Aceptamos transferencia")
            .commit()
    }

    /** La ventana del diálogo no se mide sola en la JVM: se mide y se coloca a mano */
    private fun ventana(alto: Int): View {
        val vista: View = ShadowDialog.getLatestDialog().window!!.decorView
        vista.measure(
            View.MeasureSpec.makeMeasureSpec(ancho, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(alto, View.MeasureSpec.EXACTLY)
        )
        vista.layout(0, 0, ancho, alto)
        compose.waitForIdle()
        return vista
    }

    private fun abrir(oscuro: Boolean, alto: Int = 1280) {
        compose.setContent {
            VendiTheme(darkTheme = oscuro) { InfoNegocioDialog(onClose = {}) }
        }
        compose.waitForIdle()
        ventana(alto)
    }

    private fun guardarCaptura(nombre: String, alto: Int = 1280) {
        val vista = ventana(alto)
        val mapa = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
        vista.draw(Canvas(mapa))
        val destino = File("build/capturas/$nombre").apply { parentFile?.mkdirs() }
        FileOutputStream(destino).use { mapa.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("captura: ${destino.absolutePath}")
    }

    @Test
    fun negocio_en_modo_oscuro() {
        abrir(oscuro = true)
        guardarCaptura("negocio-oscuro.png")
    }

    @Test
    fun negocio_en_modo_claro() {
        abrir(oscuro = false)
        guardarCaptura("negocio-claro.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h1000dp-xhdpi")
    fun los_horarios_guardados_se_ven_en_las_ranuras() {
        abrir(oscuro = false, alto = 2000)
        compose.onNodeWithText("08:00").assertExists()
        compose.onNodeWithText("17:00").assertExists()
        // Mensajería (09:00 - 18:00) y fin de semana (09:00 - 13:00)
        compose.onAllNodesWithText("09:00").assertCountEquals(2)
        compose.onNodeWithText("18:00").assertExists()
        compose.onNodeWithText("13:00").assertExists()
        guardarCaptura("negocio-horarios.png", alto = 2000)
    }

    @Test
    fun captura_del_final_con_los_dos_botones() {
        abrir(oscuro = true)
        compose.onNodeWithText("Guardar").performScrollTo()
        compose.waitForIdle()
        guardarCaptura("negocio-botones.png")
    }

    @Test
    fun guardar_va_junto_a_compartir() {
        abrir(oscuro = true)
        // Los dos botones viven dentro del scroll, no en un pie fijo
        compose.onNodeWithText("Guardar").assertExists()
        compose.onNodeWithText("Compartir").assertExists()
        compose.onNodeWithText("Cerrar sin guardar").assertExists()
    }
}
