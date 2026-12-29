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
 * Dibuja el informe del mes en la JVM y guarda la imagen en build/capturas.
 * Sirve para revisar la imagen sin teléfono.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class CapturasInformeTest {

    @Before
    fun soloSiHayRed() {
        // Robolectric descarga su runtime de Android: en CI no hay red y se salta
        assumeTrue(
            "Capturas solo en local: sin red para Robolectric",
            System.getenv("GITHUB_ACTIONS") == null
        )
    }

    private fun ventas(): List<LocalSale> = listOf(
        LocalSale(1, "Ana", "Crema facial", "850.00", "2026-12-02", true, paidUsd = "850.00"),
        LocalSale(2, "Carlos Pérez", "Base líquida", "2200.00", "2026-12-12", true, paidUsd = "2200.00"),
        LocalSale(3, "Mila", "Labial", "15.00", "2026-12-12", true, paidUsd = "15.00"),
        LocalSale(4, "Cliente", "Shampoo", "5.00", "2026-12-20", false),
        LocalSale(5, "Yeni", "Crema facial", "30.00", "2026-12-24", true, paidUsd = "30.00", wholesale = true)
    )

    @Test
    fun dibuja_el_informe_del_mes() {
        val resumen = resumenDelMes(ventas(), 2026, 12)
        val imagen = dibujarInformeMes(resumen, "Mila Beauty Shop", "29/12/2026")
        org.junit.Assert.assertEquals(1080, imagen.width)
        val destino = File("build/capturas/informe-mes.png").apply { parentFile?.mkdirs() }
        FileOutputStream(destino).use { imagen.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("captura: ${destino.absolutePath}")
        assertTrue(destino.length() > 0)
    }

    @Test
    fun dibuja_el_informe_de_un_mes_sin_ventas() {
        val resumen = resumenDelMes(emptyList(), 2026, 11)
        val imagen = dibujarInformeMes(resumen, "", "29/12/2026")
        val destino = File("build/capturas/informe-vacio.png").apply { parentFile?.mkdirs() }
        FileOutputStream(destino).use { imagen.compress(Bitmap.CompressFormat.PNG, 100, it) }
        org.junit.Assert.assertFalse(resumen.hayVentas)
    }
}
