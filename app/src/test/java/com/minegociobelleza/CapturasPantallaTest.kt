package com.minegociobelleza

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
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

/**
 * Captura la app completa, con la barra de arriba y la de abajo, en la JVM.
 * Sirve para revisar el encabezado y el dock sin emulador, con scroll arriba y abajo.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
class CapturasPantallaTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun soloSiHayRed() {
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
            .putString("rate", "400")
            .commit()
    }

    private fun guardar(nombre: String) {
        compose.waitForIdle()
        val vista: View = compose.activity.window.decorView
        val ancho = if (vista.width > 0) vista.width else 720
        val alto = if (vista.height > 0) vista.height else 1480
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

    private fun abrirApp(oscuro: Boolean = false) {
        compose.setContent {
            VendiTheme(darkTheme = oscuro) { BellezaMainApp(darkMode = oscuro) }
        }
        compose.waitForIdle()
    }

    private fun desplazarAbajo(veces: Int = 3) {
        repeat(veces) {
            compose.onAllNodes(hasScrollAction()).onFirst()
                .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 2000f) }
            compose.waitForIdle()
        }
    }

    @Test
    fun inicio_completo_arriba() {
        abrirApp()
        guardar("pantalla-inicio-arriba.png")
    }

    @Test
    fun inicio_completo_con_scroll_abajo() {
        abrirApp()
        desplazarAbajo()
        guardar("pantalla-inicio-abajo.png")
    }

    @Test
    fun inicio_completo_oscuro_abajo() {
        abrirApp(oscuro = true)
        desplazarAbajo()
        guardar("pantalla-inicio-abajo-oscuro.png")
    }

    /** La pantalla completa se abre en un diálogo: se dibuja su ventana */
    private fun guardarDialogo(nombre: String) {
        compose.waitForIdle()
        val dialogo = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        val vista: View = dialogo.window!!.decorView
        val ancho = if (vista.width > 0) vista.width else 720
        val alto = if (vista.height > 0) vista.height else 1480
        if (vista.width == 0 || vista.height == 0) {
            vista.measure(
                View.MeasureSpec.makeMeasureSpec(ancho, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(alto, View.MeasureSpec.EXACTLY)
            )
            vista.layout(0, 0, ancho, alto)
        }
        val mapa = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
        vista.draw(Canvas(mapa))
        val destino = File("build/capturas/$nombre.png").apply { parentFile?.mkdirs() }
        FileOutputStream(destino).use { mapa.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("captura: ${destino.absolutePath} (${mapa.width}x${mapa.height})")
    }

    private fun hoy(): String =
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())

    /** Pantalla de cierre sola: el botón real de cerrar caja, sin navegar el menú */
    @Test
    fun cierre_de_caja_con_boton() {
        val base = System.currentTimeMillis()
        val ventas = listOf(
            LocalSale(
                id = base, client = "Ana", product = "Labial",
                amountUsd = "10.00", dateKey = hoy(), isPaid = true,
                paidUsd = "10.00", viaUsd = "", paidCup = "",
                viaCup = "", otherCur = "", otherAmt = "", viaOther = ""
            ),
            LocalSale(
                id = base + 1, client = "Yeni", product = "Crema",
                amountUsd = "12.50", dateKey = hoy(), isPaid = true,
                paidUsd = "", viaUsd = "", paidCup = "5000",
                viaCup = "BPA", otherCur = "", otherAmt = "", viaOther = ""
            ),
            LocalSale(
                id = base + 2, client = "Mila", product = "Set",
                amountUsd = "20.00", dateKey = hoy(), isPaid = true,
                paidUsd = "20.00", viaUsd = "Transferencia", paidCup = "",
                viaCup = "", otherCur = "", otherAmt = "", viaOther = ""
            )
        )
        compose.setContent {
            VendiTheme(darkTheme = false) { CierreCaja(ventas, hoy(), {}) }
        }
        compose.waitForIdle()
        guardarDialogo("pantalla-cierre")
        compose.onNodeWithText("Cerrar caja de hoy").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Caja cerrada hoy").assertExists()
        guardarDialogo("pantalla-cierre-cerrada")
    }
}
