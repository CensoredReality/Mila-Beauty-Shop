package com.minegociobelleza

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.io.File
import java.io.FileOutputStream
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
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
 * Dibuja Cálculo, Alarmas, Tarjetas y el cierre de caja en la JVM y guarda
 * capturas PNG en build/capturas. Sirve para revisar el diseño sin emulador.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
class CapturasOtrasPantallasTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun soloSiHayRed() {
        // Robolectric descarga su runtime de Android: en CI no hay red y se salta
        assumeTrue("Capturas solo en local: sin red para Robolectric", System.getenv("GITHUB_ACTIONS") == null)
    }

    private fun grabar(vista: View, nombre: String, ancho: Int = 720, alto: Int = 1480) {
        if (vista.width == 0 || vista.height == 0) {
            vista.measure(
                View.MeasureSpec.makeMeasureSpec(ancho, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(alto, View.MeasureSpec.EXACTLY)
            )
            vista.layout(0, 0, ancho, alto)
        }
        val w = if (vista.width > 0) vista.width else ancho
        val h = if (vista.height > 0) vista.height else alto
        val mapa = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        vista.draw(Canvas(mapa))
        val destino = File("build/capturas/$nombre").apply { parentFile?.mkdirs() }
        FileOutputStream(destino).use { mapa.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("captura: ${destino.absolutePath} (${mapa.width}x${mapa.height})")
    }

    private fun capturar(nombre: String) {
        compose.waitForIdle()
        grabar(compose.activity.window.decorView, nombre)
    }

    private fun mostrar(oscuro: Boolean, contenido: @Composable () -> Unit) {
        compose.setContent {
            VendiTheme(darkTheme = oscuro) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize()) { contenido() }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun calculo_en_modo_claro() {
        mostrar(false) { ToolsTab(BigDecimal("400"), 100, {}) }
        capturar("calculo-claro.png")
    }

    @Test
    fun calculo_en_modo_oscuro() {
        mostrar(true) { ToolsTab(BigDecimal("400"), 100, {}) }
        capturar("calculo-oscuro.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h700dp-xhdpi")
    fun calculo_en_pantalla_estrecha() {
        mostrar(false) { ToolsTab(BigDecimal("400"), 100, {}) }
        capturar("calculo-estrecho.png")
    }

    @Test
    fun alarmas_en_modo_claro() {
        mostrar(false) { RemindersTab(recordatorios(), {}) }
        capturar("alarmas-claro.png")
    }

    @Test
    fun alarmas_en_modo_oscuro() {
        mostrar(true) { RemindersTab(recordatorios(), {}) }
        capturar("alarmas-oscuro.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h700dp-xhdpi")
    fun alarmas_en_pantalla_estrecha() {
        mostrar(false) { RemindersTab(recordatorios(), {}) }
        capturar("alarmas-estrecho.png")
    }

    private fun recordatorios(): List<LocalReminder> = listOf(
        LocalReminder(1L, "Cobrar pedido a Ana", "Cobrar", "30/12/2026 09:00 AM", false, 0L),
        LocalReminder(2L, "Entregar crema hidratante a María", "Entregar", "29/12/2026 04:30 PM", true, 0L)
    )

    private fun sembrarTarjetas() {
        val json = JSONArray()
            .put(
                JSONObject()
                    .put("id", 1L).put("name", "Ana Pérez").put("bank", "BPA")
                    .put("currency", "CUP").put("number", "9200123456789012")
                    .put("phone", "5355123456").put("fav", true).put("qr", "")
                    .put("themeId", "vendi_emerald_neutral")
            )
            .put(
                JSONObject()
                    .put("id", 2L).put("name", "Luis Torres").put("bank", "BANDEC")
                    .put("currency", "USD").put("number", "9234567890123456")
                    .put("phone", "").put("fav", false).put("qr", "")
                    .put("themeId", "vendi_emerald_neutral")
            )
        RuntimeEnvironment.getApplication()
            .getSharedPreferences("belleza_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("cards_json", json.toString()).commit()
    }

    @Test
    fun tarjetas_en_modo_claro() {
        sembrarTarjetas()
        mostrar(false) { TarjetasTab() }
        capturar("tarjetas-claro.png")
    }

    @Test
    fun tarjetas_en_modo_oscuro() {
        sembrarTarjetas()
        mostrar(true) { TarjetasTab() }
        capturar("tarjetas-oscuro.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h700dp-xhdpi")
    fun tarjetas_en_pantalla_estrecha() {
        sembrarTarjetas()
        mostrar(false) { TarjetasTab() }
        capturar("tarjetas-estrecho.png")
    }

    @Test
    fun cierre_en_modo_oscuro() {
        val hoy = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val ventas = listOf(
            LocalSale(1_767_000_000_000L, "Ana", "Labial", "850.00", hoy, true, "20.00", "332000.00", viaUsd = "Transferencia"),
            LocalSale(1_767_000_100_000L, "Carlos Pérez", "Base líquida", "2200.00", hoy, true, paidCup = "880000.00")
        )
        compose.setContent {
            VendiTheme(darkTheme = true) { CierreCaja(ventas, hoy) {} }
        }
        compose.waitForIdle()
        val vista = ShadowDialog.getLatestDialog().window!!.decorView
        vista.measure(
            View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1480, View.MeasureSpec.EXACTLY)
        )
        vista.layout(0, 0, 720, 1480)
        compose.waitForIdle()
        grabar(vista, "cierre-oscuro.png")
    }

    @Test
    fun cierre_en_modo_claro() {
        val hoy = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val ventas = listOf(
            LocalSale(1_767_000_000_000L, "Ana", "Labial", "850.00", hoy, true, "20.00", "332000.00", viaUsd = "Transferencia"),
            LocalSale(1_767_000_100_000L, "Carlos Pérez", "Base líquida", "2200.00", hoy, true, paidCup = "880000.00")
        )
        compose.setContent {
            VendiTheme(darkTheme = false) { CierreCaja(ventas, hoy) {} }
        }
        compose.waitForIdle()
        val vista = ShadowDialog.getLatestDialog().window!!.decorView
        vista.measure(
            View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1480, View.MeasureSpec.EXACTLY)
        )
        vista.layout(0, 0, 720, 1480)
        compose.waitForIdle()
        grabar(vista, "cierre-claro.png")
    }
}
