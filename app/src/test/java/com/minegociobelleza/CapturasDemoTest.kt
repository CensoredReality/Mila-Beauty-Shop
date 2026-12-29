package com.minegociobelleza

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File
import java.io.FileOutputStream
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** Captura la cinta de modo demo y la fila de Ajustes, sin emulador */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class CapturasDemoTest {

    @get:Rule
    val compose = createComposeRule()

    private val ancho = 720

    @Before
    fun soloSiHayRed() {
        org.junit.Assume.assumeTrue(
            "Capturas solo en local: sin red para Robolectric",
            System.getenv("GITHUB_ACTIONS") == null
        )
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

    private fun guardar(nombre: String, alto: Int) {
        val vista = ventana(alto)
        val mapa = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
        vista.draw(Canvas(mapa))
        val destino = File("build/capturas/$nombre").apply { parentFile?.mkdirs() }
        FileOutputStream(destino).use { mapa.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun cinta_de_modo_demo() {
        compose.setContent {
            VendiTheme(darkTheme = false) {
                Dialog(
                    onDismissRequest = {},
                    properties = DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        Text(
                            "Contenido de la app",
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.height(120.dp)
                        )
                        CintaDemo(onSalir = {})
                        Spacer(Modifier.height(16.dp))
                        Text("Inicio", color = MaterialTheme.colorScheme.onBackground)
                    }
                }
            }
        }
        compose.waitForIdle()
        guardar("demo-cinta.png", alto = 360)
    }

    @Test
    fun modo_demo_en_ajustes() {
        compose.setContent {
            VendiTheme(darkTheme = true) { AjustesDialog(onClose = {}) }
        }
        compose.waitForIdle()
        guardar("demo-ajustes.png", alto = 1280)
    }
}
