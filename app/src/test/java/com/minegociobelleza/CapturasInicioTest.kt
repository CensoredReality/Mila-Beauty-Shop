package com.minegociobelleza

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import java.io.File
import java.io.FileOutputStream
import java.math.BigDecimal
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Dibuja la pantalla de Inicio en la JVM y guarda capturas PNG en build/capturas.
 * Sirve para revisar el diseño sin emulador.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
class CapturasInicioTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun soloSiHayRed() {
        // Robolectric descarga su runtime de Android: en CI no hay red y se salta
        org.junit.Assume.assumeTrue(
            "Capturas solo en local: sin red para Robolectric",
            System.getenv("GITHUB_ACTIONS") == null
        )
    }

    private fun hoy(): String =
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())

    private fun ayer(): String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        .format(java.util.Date(System.currentTimeMillis() - 86_400_000L))

    private fun ventas(): List<LocalSale> = listOf(
        LocalSale(
            id = 1_767_000_000_000L, client = "Ana", product = "Labial",
            amountUsd = "850.00", dateKey = hoy(), isPaid = true,
            paidUsd = "20.00", paidCup = "332000.00", viaUsd = "Transferencia"
        ),
        LocalSale(
            id = 1_767_000_100_000L, client = "Carlos Pérez", product = "Base líquida",
            amountUsd = "2200.00", dateKey = hoy(), isPaid = true,
            paidCup = "880000.00"
        ),
        LocalSale(
            id = 1_766_900_000_000L, client = "Venta antigua", product = "Shampoo",
            amountUsd = "15.00", dateKey = ayer(), isPaid = true
        )
    )

    private fun capturar(oscuro: Boolean, nombre: String) {
        compose.setContent {
            VendiTheme(darkTheme = oscuro) {
                // El fondo de la app lo pinta MainActivity; aquí se imita para la captura
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    HomeTab(
                        rate = BigDecimal("400"),
                        rateText = "400",
                        roundingStep = 100,
                        sales = ventas(),
                        onUpdateRate = {},
                        onNavigate = {}
                    )
                }
            }
        }
        compose.waitForIdle()
        // Sin emulador no hay ventana real: se mide y se dibuja la vista en un bitmap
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

    @Test
    fun inicio_en_modo_claro() = capturar(oscuro = false, nombre = "inicio-claro.png")

    @Test
    fun inicio_en_modo_oscuro() = capturar(oscuro = true, nombre = "inicio-oscuro.png")

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h700dp-xhdpi")
    fun inicio_en_pantalla_estrecha() = capturar(oscuro = false, nombre = "inicio-estrecho.png")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h900dp-xhdpi")
    fun inicio_en_pantalla_alta() = capturar(oscuro = false, nombre = "inicio-alto.png")
}
