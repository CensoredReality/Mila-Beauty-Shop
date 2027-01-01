package com.minegociobelleza

import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Dibuja el widget en la JVM y guarda las capturas en build/capturas.
 * Sirve para revisar el widget sin teléfono y comparar antes/después.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class CapturaWidgetTest {

    @Before
    fun soloSiHayRed() {
        // Robolectric descarga su runtime de Android: en CI no hay red y se salta
        assumeTrue(
            "Capturas solo en local: sin red para Robolectric",
            System.getenv("GITHUB_ACTIONS") == null
        )
    }

    private fun datos(hayVentas: Boolean = true, ventas: Int = 5, pedidos: Int = 2) = DatosWidget(
        hayVentas = hayVentas,
        fecha = "lun 19 ene",
        textoUsd = "1,240.50 USD",
        textoCup = "+ 12,400 CUP",
        ventas = ventas,
        ultima = "14:32",
        pedidos = pedidos,
        parteUsd = 0.35f,
        semana = listOf(10f, 0f, 45f, 30f, 0f, 60f, 85f),
        letrasSemana = listOf("L", "M", "M", "J", "V", "S", "D")
    )

    private fun guardar(nombre: String, bmp: Bitmap) {
        // El widget dibuja texto claro sobre fondo transparente: se compone sobre el verde
        // de la tarjeta para que la captura muestre el contraste real.
        val fondo = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
        val lienzo = android.graphics.Canvas(fondo)
        lienzo.drawColor(android.graphics.Color.rgb(11, 47, 40))
        lienzo.drawBitmap(bmp, 0f, 0f, null)
        val destino = File("build/capturas/$nombre").apply { parentFile?.mkdirs() }
        FileOutputStream(destino).use { fondo.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("captura: ${destino.absolutePath} (${fondo.width}x${fondo.height})")
        assertTrue(destino.length() > 0)
    }

    @Test
    fun widget_con_ventas_y_pedidos() {
        // Celda de 4x2: 250 x 230 dp a densidad 2
        val imagen = dibujarWidget(datos(), wPx = 468 * 2, hPx = 158 * 2, densidad = 2f)
        guardar("widget-hoy.png", imagen)
    }

    @Test
    fun widget_vacio() {
        val imagen = dibujarWidget(datos(hayVentas = false, pedidos = 0), wPx = 468 * 2, hPx = 158 * 2, densidad = 2f)
        guardar("widget-vacio.png", imagen)
    }

    @Test
    fun widget_estrecho_con_letra_grande() {
        // Celda mínima de 2x1: 110 dp de ancho con letra al 150 %
        val imagen = dibujarWidget(datos(ventas = 1, pedidos = 1), wPx = 94 * 2, hPx = 100 * 2, densidad = 2f)
        guardar("widget-estrecho.png", imagen)
    }
}
