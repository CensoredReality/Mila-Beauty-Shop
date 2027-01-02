package com.minegociobelleza

import android.content.Context
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ImpresionTest {

    private val app: Context get() = RuntimeEnvironment.getApplication()

    @Before
    fun estadoLimpio() {
        if (Demo.activo) Demo.salir(app)
        Demo.prefsReales(app).edit().clear().commit()
    }

    @Test
    fun printer_mac_se_guarda_y_aisla_demo_de_real() {
        guardarPrinterMac(app, "AA:BB:CC:DD:EE:FF")
        assertEquals("AA:BB:CC:DD:EE:FF", printerMacGuardada(app))

        runBlocking { Demo.entrar(app) }
        // En demo no hereda la impresora real
        assertNull(printerMacGuardada(app))
        guardarPrinterMac(app, "11:22:33:44:55:66")
        assertEquals("11:22:33:44:55:66", printerMacGuardada(app))

        Demo.salir(app)
        // Al salir, la impresora real sigue intacta
        assertEquals("AA:BB:CC:DD:EE:FF", printerMacGuardada(app))
    }

    @Test
    fun olvidar_printer_mac_elimina_la_clave() {
        guardarPrinterMac(app, "AA:BB:CC:DD:EE:FF")
        olvidarPrinterMac(app)
        assertNull(printerMacGuardada(app))
    }
}