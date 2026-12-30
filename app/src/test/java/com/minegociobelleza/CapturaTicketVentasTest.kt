package com.minegociobelleza

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Dibuja la tarjeta-ticket en la JVM y mide la cabecera.
 * Comprueba que el badge no se parte y que, en ancho de teléfono,
 * el total baja a la línea siguiente antes que romper el badge.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
class CapturaTicketVentasTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun venta(id: Long, uuid: Boolean) = LocalSale(
        id = id,
        client = "María Pérez",
        product = "Crema hidratante",
        amountUsd = "597.68",
        dateKey = "2026-12-30",
        isPaid = uuid,
        paidUsd = "",
        paidCup = "239073.20"
    )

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

    @Test
    fun ticket_ancho_telefono_badge_entero_y_total_abajo() {
        compose.setContent {
            VendiTheme(darkTheme = false) {
                Box(
                    modifier = Modifier
                        .width(320.dp)
                        .background(MaterialTheme.colorScheme.background)
                        .padding(12.dp)
                ) {
                    TarjetaVentaTicket(venta(1735554241000L, uuid = false), {}, {}, {})
                }
            }
        }
        compose.waitForIdle()
        guardar("ticket-ventas-telefono.png")

        val badge = compose.onNodeWithText("Por cobrar").getUnclippedBoundsInRoot()
        val total = compose.onNodeWithText("239,073.20 CUP").getUnclippedBoundsInRoot()
        // El badge cabe en una línea: su alto es el de una fuente de 10sp con poco relleno.
        assertTrue("Badge partido en vertical: alto=${(badge.bottom - badge.top)}", (badge.bottom - badge.top) < 28.dp)
        // En ancho de teléfono el total va debajo del badge.
        assertTrue("El total no bajó de línea: badge=${badge.top}..${badge.bottom}, total=${total.top}", total.top >= badge.bottom)
        // El cliente sigue visible en la primera línea.
        compose.onNodeWithText("María Pérez").assertExists()
    }

    @Test
    fun cabecera_dia_telefono_sin_corte_y_total_abajo() {
        compose.setContent {
            VendiTheme(darkTheme = false) {
                Box(
                    modifier = Modifier
                        .width(244.dp)
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    CabeceraDiaVenta(
                        fecha = "Martes 29/12/2026",
                        conteo = "12 ventas",
                        total = "271.32 USD + 239,073.2 CUP",
                        expandido = false,
                        onClick = {}
                    )
                }
            }
        }
        compose.waitForIdle()
        guardar("cabecera-dia-ventas-telefono.png")

        val fecha = compose.onNodeWithText("Martes 29/12/2026", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val total = compose.onNodeWithText("271.32 USD + 239,073.2 CUP", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val conteo = compose.onNodeWithText("12 ventas", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("Fecha partida en varias líneas: alto=${fecha.bottom - fecha.top}", (fecha.bottom - fecha.top) < 30.dp)
        assertTrue("Fecha fuera del ancho: right=${fecha.right}", fecha.right <= 244.dp)
        assertTrue("Conteo fuera del ancho: right=${conteo.right}", conteo.right <= 244.dp && (conteo.bottom - conteo.top) < 30.dp)
        assertTrue("Total fuera del ancho: right=${total.right}", total.right <= 244.dp)
        assertTrue("En teléfono el total debe ir debajo de la fecha", total.top >= fecha.bottom)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w720dp-h1024dp-xhdpi")
    fun cabecera_dia_ancha_total_en_la_misma_linea() {
        compose.setContent {
            VendiTheme(darkTheme = false) {
                Box(
                    modifier = Modifier
                        .width(520.dp)
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    CabeceraDiaVenta(
                        fecha = "Martes 29/12/2026",
                        conteo = "12 ventas",
                        total = "271.32 USD + 239,073.2 CUP",
                        expandido = false,
                        onClick = {}
                    )
                }
            }
        }
        compose.waitForIdle()
        guardar("cabecera-dia-ventas-ancha.png")

        val fecha = compose.onNodeWithText("Martes 29/12/2026", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val total = compose.onNodeWithText("271.32 USD + 239,073.2 CUP", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("Fecha partida en varias líneas: alto=${fecha.bottom - fecha.top}", (fecha.bottom - fecha.top) < 30.dp)
        assertTrue("En ancho grande el total debe ir al lado de la fecha", total.top < fecha.bottom)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w720dp-h1024dp-xhdpi")
    fun ticket_ancho_tablet_badge_y_total_en_la_misma_linea() {
        compose.setContent {
            VendiTheme(darkTheme = false) {
                Box(
                    modifier = Modifier
                        .width(520.dp)
                        .background(MaterialTheme.colorScheme.background)
                        .padding(12.dp)
                ) {
                    TarjetaVentaTicket(venta(1735554241000L, uuid = true), {}, {}, {})
                }
            }
        }
        compose.waitForIdle()
        guardar("ticket-ventas-tablet.png")

        val badge = compose.onNodeWithText("Cobrada").getUnclippedBoundsInRoot()
        val total = compose.onNodeWithText("239,073.20 CUP").getUnclippedBoundsInRoot()
        assertTrue("Badge partido en vertical: alto=${(badge.bottom - badge.top)}", (badge.bottom - badge.top) < 28.dp)
        assertTrue("En ancho grande el total debe ir al lado del badge", total.top < badge.bottom)
    }
}
