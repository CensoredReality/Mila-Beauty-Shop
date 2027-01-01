package com.minegociobelleza

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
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
 * Recorrido de todas las pantallas a varios anchos (320 dp de teléfono pequeño,
 * teléfono en horizontal y tableta) para detectar desbordes y recortes.
 * Guarda las capturas como build/capturas/ancho-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
class CapturasAnchoTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var contenido by mutableStateOf<(@Composable () -> Unit)?>(null)

    @Before
    fun soloSiHayRed() {
        assumeTrue("Capturas solo en local: sin red para Robolectric", System.getenv("GITHUB_ACTIONS") == null)
    }

    @Before
    fun preparar() {
        val app = RuntimeEnvironment.getApplication()
        val json = JSONArray()
            .put(
                JSONObject().put("id", 1L).put("name", "Ana Pérez").put("bank", "BPA")
                    .put("currency", "CUP").put("number", "9200123456789012")
                    .put("phone", "5355123456").put("fav", true).put("qr", "")
                    .put("themeId", "vendi_emerald_neutral")
            )
        app.getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE).edit()
            .putString("biz_name", "Belleza Mila")
            .putString("biz_address", "Calle La Cruz")
            .putString("biz_phone", "5555 1234")
            .putString("biz_hours", "08:00 - 17:00")
            .putString("rate", "400")
            .putString("cards_json", json.toString())
            .commit()
    }

    private fun hoy(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun ventas(): List<LocalSale> = listOf(
        LocalSale(
            id = 1_767_000_000_000L, client = "María Pérez González", product = "Crema hidratante",
            amountUsd = "271.32", dateKey = hoy(), isPaid = true,
            paidUsd = "0", paidCup = "239073.20", viaCup = "BANDEC", wholesale = true
        ),
        LocalSale(
            id = 1_767_000_100_000L, client = "Ana Gómez", product = "Base líquida",
            amountUsd = "2200.00", dateKey = hoy(), isPaid = false
        ),
        LocalSale(
            id = 1_766_900_000_000L, client = "Luis Torres", product = "Labial",
            amountUsd = "15.00", dateKey = "2026-12-29", isPaid = true, paidUsd = "15.00"
        )
    )

    private fun guardar(vista: View, nombre: String) {
        val w = if (vista.width > 0) vista.width else vista.measuredWidth
        val h = if (vista.height > 0) vista.height else vista.measuredHeight
        val mapa = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        vista.draw(Canvas(mapa))
        val destino = File("build/capturas/$nombre.png").apply { parentFile?.mkdirs() }
        FileOutputStream(destino).use { mapa.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("captura: ${destino.absolutePath} (${mapa.width}x${mapa.height})")
    }

    private fun raiz(): View {
        val dm = RuntimeEnvironment.getApplication().resources.displayMetrics
        val vista = compose.activity.window.decorView
        if (vista.width == 0 || vista.height == 0) {
            vista.measure(
                View.MeasureSpec.makeMeasureSpec(dm.widthPixels, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dm.heightPixels, View.MeasureSpec.EXACTLY)
            )
            vista.layout(0, 0, dm.widthPixels, dm.heightPixels)
        }
        return vista
    }

    private fun dialogo(): View {
        val dm = RuntimeEnvironment.getApplication().resources.displayMetrics
        val vista = ShadowDialog.getLatestDialog().window!!.decorView
        vista.measure(
            View.MeasureSpec.makeMeasureSpec(dm.widthPixels, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(dm.heightPixels, View.MeasureSpec.EXACTLY)
        )
        vista.layout(0, 0, dm.widthPixels, dm.heightPixels)
        compose.waitForIdle()
        return vista
    }

    private fun esperaListo(espera: (() -> Boolean)? = null) {
        compose.waitForIdle()
        if (espera != null) {
            runCatching { compose.waitUntil(5_000) { espera() } }
            compose.waitForIdle()
        }
    }

    private fun pantalla(alias: String, nombre: String, espera: (() -> Boolean)? = null, vista: (() -> View)? = null) {
        runCatching {
            esperaListo(espera)
            guardar(vista?.invoke() ?: raiz(), "ancho-$alias-$nombre")
        }.onFailure { println("FALLO ancho-$alias-$nombre: $it") }
    }

    private class Paso(val nombre: String, val espera: (() -> Boolean)? = null, val contenido: @Composable () -> Unit)

    private fun poner(c: @Composable () -> Unit) {
        runCatching { compose.runOnUiThread { contenido = c } }.onFailure { println("FALLO poner: $it") }
    }

    private fun recorrer(alias: String, dialogs: Boolean = true, pantallas: Boolean = true) {
        val dm = RuntimeEnvironment.getApplication().resources.displayMetrics
        compose.setContent {
            VendiTheme(darkTheme = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize()) { contenido?.invoke() }
                }
            }
        }
        compose.waitForIdle()

        // App completa: inicio, con menú lateral abierto
        poner { BellezaMainApp() }
        pantalla(alias, "app-inicio")
        runCatching {
            compose.onNodeWithContentDescription("Abrir menú").performClick()
            compose.waitForIdle()
        }.onFailure { println("FALLO menu abrir $alias: $it") }
        pantalla(alias, "app-menu", vista = { raiz() })

        if (pantallas) {
            poner { HomeTab(BigDecimal("400"), "400", 100, ventas(), {}, {}) }
            pantalla(alias, "inicio")
            poner { VentasTab(ventas(), {}, {}) }
            pantalla(alias, "ventas")
            poner { ToolsTab(BigDecimal("400"), 100, {}) }
            pantalla(alias, "calculo")
            poner { RemindersTab(listOf(LocalReminder(1L, "Entregar crema hidratante a María", "Entregar", "29/12/2026 04:30 PM", false, 0L)), {}) }
            pantalla(alias, "alarmas")
            poner { TarjetasTab() }
            pantalla(alias, "tarjetas")
        }
        if (!dialogs) return

        val pasos = listOf(
            Paso("nueva-venta") { NuevaVenta(BigDecimal("400"), {}, null) {} },
            Paso("catalogo") { CatalogoDialog {} },
            Paso("pedidos") { PedidosDialog(BigDecimal("400"), {}, {}) },
            Paso("clientes", { compose.onAllNodesWithText("Clientes").fetchSemanticsNodes().isNotEmpty() }) { ClientesDialog(ventas(), {}, onClose = {}) },
            Paso("metricas", { compose.onAllNodesWithText("Ventas").fetchSemanticsNodes().isNotEmpty() }) { MetricasDialog(ventas(), {}) },
            Paso("tasa") { HistorialTasaDialog({}) },
            Paso("negocio") { InfoNegocioDialog({}) },
            Paso("ajustes") { AjustesDialog({}) },
            Paso("cierre") { CierreCaja(ventas(), hoy(), {}) },
            Paso("informe") { InformeMesDialog(ventas(), {}) }
        )
        for (paso in pasos) {
            poner(paso.contenido)
            pantalla(alias, paso.nombre, espera = paso.espera, vista = { dialogo() })
        }
        println("ancho $alias: ${dm.widthPixels}x${dm.heightPixels} px")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h700dp-xhdpi")
    fun telefono_pequeno_320dp() = recorrer("320")

    @Test
    @Config(sdk = [34], qualifiers = "w844dp-h390dp-xhdpi")
    fun telefono_horizontal() = recorrer("horizontal")

    @Test
    @Config(sdk = [34], qualifiers = "w720dp-h1024dp-xhdpi")
    fun tableta_720dp() = recorrer("tableta")
}
