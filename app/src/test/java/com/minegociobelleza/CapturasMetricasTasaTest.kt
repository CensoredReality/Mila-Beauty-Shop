package com.minegociobelleza

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import org.json.JSONObject
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** Captura Métricas, el historial de la tasa y el traspaso en ambos temas, sin emulador */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class CapturasMetricasTasaTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val ancho = 720

    @Before
    fun soloSiHayRed() {
        org.junit.Assume.assumeTrue(
            "Capturas solo en local: sin red para Robolectric",
            System.getenv("GITHUB_ACTIONS") == null
        )
    }

    private fun dia(resta: Int): String {
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_YEAR, -resta)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.time)
    }

    private fun venta(n: Int, dias: Int, monto: String, producto: String): LocalSale {
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_YEAR, -dias)
        c.set(Calendar.HOUR_OF_DAY, 12 + (n % 6))
        return LocalSale(
            id = c.timeInMillis + n * 1000L,
            client = "Cliente $n",
            product = producto,
            amountUsd = monto,
            dateKey = dia(dias),
            isPaid = true
        )
    }

    private fun ventasDemo(): List<LocalSale> = listOf(
        venta(1, 0, "12.50", "2× Crema, Shampoo"),
        venta(2, 0, "8.00", "Esmalte"),
        venta(3, 1, "22.00", "1× Perfume"),
        venta(4, 2, "5.50", "Crema"),
        venta(5, 3, "15.00", "2× Shampoo"),
        venta(6, 5, "9.00", "Esmalte, Crema"),
        venta(7, 9, "30.00", "1× Perfume"),
        venta(8, 14, "7.00", "Shampoo"),
        venta(9, 22, "18.00", "2× Crema"),
        venta(10, 40, "11.00", "Esmalte"),
        venta(11, 90, "25.00", "Perfume")
    )

    @Before
    fun prepararTasa() {
        val hist = JSONObject()
            .put(dia(1), "505")
            .put(dia(3), "480")
            .put(dia(6), "500")
            .put(dia(12), "460")
        RuntimeEnvironment.getApplication()
            .getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("rate", "520")
            .putString("rate_history", hist.toString())
            .commit()
    }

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

    private fun guardar(nombre: String, alto: Int = 1280) {
        val vista = ventana(alto)
        val mapa = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
        vista.draw(Canvas(mapa))
        val destino = File("build/capturas/$nombre").apply { parentFile?.mkdirs() }
        FileOutputStream(destino).use { mapa.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun abrirMetricas(oscuro: Boolean) {
        compose.setContent {
            VendiTheme(darkTheme = oscuro) { MetricasDialog(ventasDemo(), onClose = {}) }
        }
        // el cálculo corre en Dispatchers.IO: se espera a que llegue
        runCatching {
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText("Ventas").fetchSemanticsNodes().isNotEmpty()
            }
        }
        ventana(1280)
    }

    @Test
    fun metricas_en_modo_claro() {
        abrirMetricas(oscuro = false)
        guardar("metricas-claro.png")
    }

    @Test
    fun metricas_en_modo_oscuro() {
        abrirMetricas(oscuro = true)
        guardar("metricas-oscuro.png")
    }

    @Test
    fun el_rango_cambia_titulo_y_cifras() {
        abrirMetricas(oscuro = false)
        compose.onNodeWithText("Semana").performClick()
        compose.waitForIdle()
        runCatching {
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText("Métricas · Última semana").fetchSemanticsNodes().isNotEmpty()
            }
        }
        compose.onNodeWithText("Métricas · Última semana").assertExists()
        guardar("metricas-semana.png")
    }

    private fun abrirTasa(oscuro: Boolean) {
        compose.setContent {
            VendiTheme(darkTheme = oscuro) { HistorialTasaDialog(onClose = {}) }
        }
        compose.waitForIdle()
        ventana(1280)
    }

    @Test
    fun tasa_en_modo_claro() {
        abrirTasa(oscuro = false)
        guardar("tasa-claro.png")
    }

    @Test
    fun tasa_en_modo_oscuro() {
        abrirTasa(oscuro = true)
        guardar("tasa-oscuro.png")
    }

    /** El traspaso rápido usaba una paleta oscura fija; ahora debe seguir el tema */
    private fun abrirTraspaso(oscuro: Boolean) {
        compose.setContent {
            VendiTheme(darkTheme = oscuro) {
                Surface(Modifier.fillMaxSize(), color = FondoT) {
                    Column(Modifier.fillMaxSize()) {
                        Text(
                            "Traspaso rápido",
                            fontSize = 22.sp,
                            color = TextoT,
                            modifier = Modifier.padding(start = 20.dp, top = 12.dp)
                        )
                        Text(
                            "Sin conexión · Enlace local",
                            fontSize = 12.sp,
                            color = TextoSecT,
                            modifier = Modifier.padding(start = 20.dp, bottom = 10.dp)
                        )
                        Etapa2Traspaso(
                            progreso = ProgresoTransferencia(
                                porcentaje = 42,
                                enviados = 2_400_000,
                                total = 5_800_000,
                                velocidadBps = 1_800_000,
                                dispositivo = "Teléfono emisor",
                                paquete = "Paquete de caja · 5.53 MB"
                            ),
                            onCancelar = {},
                            onFinalizar = {}
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** El traspaso se pinta en la actividad, sin diálogo: se captura su raíz */
    private fun guardarActividad(nombre: String, alto: Int = 1280) {
        val vista: View = compose.activity.window!!.decorView
        vista.measure(
            View.MeasureSpec.makeMeasureSpec(ancho, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(alto, View.MeasureSpec.EXACTLY)
        )
        vista.layout(0, 0, ancho, alto)
        compose.waitForIdle()
        val mapa = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
        vista.draw(Canvas(mapa))
        val destino = File("build/capturas/$nombre").apply { parentFile?.mkdirs() }
        FileOutputStream(destino).use { mapa.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun traspaso_en_modo_claro() {
        abrirTraspaso(oscuro = false)
        guardarActividad("traspaso-claro.png")
    }

    @Test
    fun traspaso_en_modo_oscuro() {
        abrirTraspaso(oscuro = true)
        guardarActividad("traspaso-oscuro.png")
    }
}
