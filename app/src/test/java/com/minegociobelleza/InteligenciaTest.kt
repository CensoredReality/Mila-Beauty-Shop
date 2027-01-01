package com.minegociobelleza

import android.content.Context
import android.content.SharedPreferences
import java.io.ByteArrayInputStream
import java.math.BigDecimal
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Pruebas de las funciones inteligentes: avisos, redondeo, borrador y exportación */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InteligenciaTest {

    private val app: Context get() = RuntimeEnvironment.getApplication()

    @Before
    fun estadoLimpio() {
        Demo.prefsReales(app).edit().clear().commit()
    }

    private fun prefs(): SharedPreferences = Demo.prefsReales(app)

    private fun venta(
        id: Long,
        monto: String = "10",
        producto: String = "Tinte",
        pagada: Boolean = true
    ) = LocalSale(
        id = id,
        client = "Cliente",
        product = producto,
        amountUsd = monto,
        dateKey = "2026-12-29",
        isPaid = pagada,
        paidUsd = monto
    )

    // ---------- Desviación de la tasa ----------

    @Test
    fun la_desviacion_es_el_porcentaje_del_salto() {
        assertEquals(
            BigDecimal("30.0"),
            desviacionTasa(BigDecimal("520"), BigDecimal("400"))
        )
        assertEquals(
            BigDecimal("0"),
            desviacionTasa(BigDecimal("500"), null)
        )
    }

    @Test
    fun el_salto_avisa_solo_si_supera_el_umbral() {
        val anterior = BigDecimal("500")
        // 600 es justo 20 %: no supera el umbral por defecto
        assertFalse(saltoDeTasaSuperaUmbral(BigDecimal("600"), anterior, 20))
        assertTrue(saltoDeTasaSuperaUmbral(BigDecimal("601"), anterior, 20))
        assertFalse(saltoDeTasaSuperaUmbral(BigDecimal("601"), anterior, 30))
        assertFalse(saltoDeTasaSuperaUmbral(BigDecimal("500"), null, 20))
    }

    @Test
    fun el_umbral_se_guarda_y_se_limita() {
        assertEquals(UMBRAL_TASA_DEFECTO, umbralTasaPct(prefs()))
        fijarUmbralTasaPct(prefs(), 35)
        assertEquals(35, umbralTasaPct(prefs()))
        fijarUmbralTasaPct(prefs(), 1)
        assertEquals(5, umbralTasaPct(prefs()))
    }

    // ---------- Redondeo amable ----------

    @Test
    fun sugiere_el_billete_mas_comodo() {
        val cup = redondeoAmable(BigDecimal("870"), "CUP")!!
        assertEquals(BigDecimal("1000"), cup.entregar)
        assertEquals(BigDecimal("130"), cup.cambio)
        assertTrue(cup.texto.contains("1,000 CUP"))
        assertTrue(cup.texto.contains("cambio 130"))

        val usd = redondeoAmable(BigDecimal("12.50"), "USD")!!
        assertEquals(BigDecimal("20"), usd.entregar)
        assertEquals(BigDecimal("7.50"), usd.cambio)
    }

    @Test
    fun no_sugiere_nada_si_el_monto_ya_es_un_billete() {
        assertNull(redondeoAmable(BigDecimal("1000"), "CUP"))
        assertNull(redondeoAmable(BigDecimal("20"), "USD"))
        assertNull(redondeoAmable(BigDecimal.ZERO, "CUP"))
        assertNull(redondeoAmable(null, "CUP"))
        // Un monto mayor que el billete más grande sube al siguiente múltiplo
        assertEquals(BigDecimal("20000"), redondeoAmable(BigDecimal("15000"), "CUP")!!.entregar)
    }

    // ---------- Casi duplicado ----------

    @Test
    fun detecta_un_cobro_igual_dentro_de_tres_minutos() {
        val ahora = 1_700_000_000_000L
        val previa = venta(ahora - 60_000L, monto = "10.00")
        val hallada = esCasiDuplicado(BigDecimal("10.00"), "Tinte", listOf(previa), ahora)
        assertNotNull(hallada)
        assertEquals(previa.id, hallada!!.id)
        // Un centésimo de diferencia también cuenta como parecido
        assertNotNull(esCasiDuplicado(BigDecimal("10.01"), "Tinte", listOf(previa), ahora))
    }

    @Test
    fun no_avisa_fuera_de_la_ventana_ni_con_otro_concepto() {
        val ahora = 1_700_000_000_000L
        val vieja = venta(ahora - VENTANA_DUPLICADO_MS - 1_000L)
        val otra = venta(ahora - 30_000L, monto = "10", producto = "Labial")
        val pendiente = venta(ahora - 30_000L, pagada = false)
        assertNull(esCasiDuplicado(BigDecimal("10"), "Tinte", listOf(vieja), ahora))
        assertNull(esCasiDuplicado(BigDecimal("10"), "Tinte", listOf(otra), ahora))
        assertNull(esCasiDuplicado(BigDecimal("10"), "Tinte", listOf(pendiente), ahora))
        assertNull(esCasiDuplicado(BigDecimal("99"), "Tinte", listOf(venta(ahora - 1_000L)), ahora))
    }

    // ---------- Borrador invisible ----------

    @Test
    fun el_borrador_guarda_y_restaura_la_venta_a_medias() {
        val borrador = BorradorVenta(
            mode = "Mixto",
            client = "Ana",
            product = "Tinte",
            usd = "5",
            cup = "2000",
            cur = "EUR",
            curText = "3",
            curRate = "500",
            plus = "USD",
            viaUsd = "Transferencia",
            viaCup = "Efectivo",
            viaOther = "",
            wholesale = true,
            lines = """[{"name":"Tinte"}]"""
        )
        guardarBorrador(prefs(), borrador)

        val leido = leerBorrador(prefs())!!
        assertEquals("Mixto", leido.mode)
        assertEquals("Ana", leido.client)
        assertEquals("2000", leido.cup)
        assertEquals("EUR", leido.cur)
        assertEquals("500", leido.curRate)
        assertEquals("Transferencia", leido.viaUsd)
        assertTrue(leido.wholesale)
        assertEquals("""[{"name":"Tinte"}]""", leido.lines)

        limpiarBorrador(prefs())
        assertNull(leerBorrador(prefs()))
    }

    @Test
    fun el_borrador_vacio_no_se_guarda_y_el_viejo_se_descarta() {
        guardarBorrador(prefs(), BorradorVenta())
        assertNull(leerBorrador(prefs()))

        val hace_dos_dias = 2L * 24L * 60L * 60L * 1000L
        guardarBorrador(
            prefs(),
            BorradorVenta(product = "Tinte", guardadoMs = System.currentTimeMillis() - hace_dos_dias)
        )
        assertNull(leerBorrador(prefs()))
        assertFalse(prefs().contains("borrador_venta"))
    }

    // ---------- Snapshot de la tasa en la exportación ----------

    private fun hojas(bytes: ByteArray): Map<String, String> {
        val salida = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                salida[e.name] = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
            }
        }
        return salida
    }

    @Test
    fun la_exportacion_congela_la_tasa_del_momento() {
        val ventas = listOf(venta(1_700_000_000_000L, monto = "20.00"))
        val zip = hojas(
            construirXlsxVentas(ventas, ConfigExportacion(negocio = "Mi Negocio", tasa = BigDecimal("520")))
        )
        val detalle = zip["xl/worksheets/sheet2.xml"]!!
        assertTrue(detalle.contains("Tasa del momento"))
        // La columna L lleva la tasa con la que se calcularon las cifras
        assertTrue(detalle.contains("<c r=\"L2\""))
        assertTrue(detalle.contains("<v>520</v>"))
        val resumen = zip["xl/worksheets/sheet1.xml"]!!
        assertTrue(resumen.contains("congelados con la tasa de la fila 5"))
        assertTrue(resumen.contains("<v>520</v>"))
    }

    @Test
    fun una_tasa_distinta_produce_otras_cifras_pero_mismo_formato() {
        val ventas = listOf(venta(1_700_000_000_000L, monto = "20.00"))
        val conCuatrocientos = hojas(
            construirXlsxVentas(ventas, ConfigExportacion("N", BigDecimal("400")))
        )["xl/worksheets/sheet2.xml"]!!
        val conQuinientos = hojas(
            construirXlsxVentas(ventas, ConfigExportacion("N", BigDecimal("500")))
        )["xl/worksheets/sheet2.xml"]!!
        assertTrue(conCuatrocientos.contains("<v>8000</v>"))
        assertTrue(conQuinientos.contains("<v>10000</v>"))
        assertTrue(conQuinientos.contains("Tasa del momento"))
    }

    // ---------- Jornada de la caja ----------

    @Test
    fun la_jornada_corta_igual_que_el_saludo() {
        assertEquals(FranjaDia.MANANA, franjaDeJornada(5))
        assertEquals(FranjaDia.MANANA, franjaDeJornada(11))
        assertEquals(FranjaDia.TARDE, franjaDeJornada(12))
        assertEquals(FranjaDia.TARDE, franjaDeJornada(18))
        assertEquals(FranjaDia.NOCHE, franjaDeJornada(19))
        assertEquals(FranjaDia.NOCHE, franjaDeJornada(4))
    }

    @Test
    fun la_jornada_admite_horas_raras() {
        assertEquals(franjaDeJornada(23), franjaDeJornada(30))
        assertEquals(franjaDeJornada(0), franjaDeJornada(-5))
    }

    // ---------- Sugerencia de cobro ----------

    @Test
    fun con_pocas_ventas_no_sugiere_nada() {
        val dos = listOf(venta(1), venta(2))
        assertNull(sugerenciaDeCobro(dos))
        assertNotNull(sugerenciaDeCobro(dos, minimo = 2))
    }

    @Test
    fun sugiere_la_moneda_y_la_tarjeta_mas_usadas() {
        val lista = listOf(
            venta(4),
            venta(3).copy(viaUsd = "BPA"),
            venta(2).copy(viaUsd = "BPA"),
            venta(1).copy(paidUsd = "", paidCup = "500")
        )
        assertEquals(SugerenciaCobro("USD", "BPA", ""), sugerenciaDeCobro(lista))
    }

    @Test
    fun en_empate_gana_la_mas_reciente() {
        val lista = listOf(
            venta(4).copy(viaUsd = "BPA"),
            venta(3),
            venta(2).copy(viaUsd = "BPA"),
            venta(1)
        )
        assertEquals("BPA", sugerenciaDeCobro(lista)?.viaUsd)
    }

    @Test
    fun otra_moneda_y_las_ventas_pendientes_no_sugieren() {
        val otra = listOf(
            venta(3).copy(paidUsd = "", otherCur = "EUR", otherAmt = "10"),
            venta(2).copy(paidUsd = "", otherCur = "EUR", otherAmt = "10"),
            venta(1).copy(paidUsd = "", otherCur = "EUR", otherAmt = "10")
        )
        assertNull(sugerenciaDeCobro(otra))
        assertNull(sugerenciaDeCobro(listOf(venta(1), venta(2), venta(3, pagada = false))))
    }

    @Test
    fun el_detalle_junta_moneda_y_pago() {
        assertEquals("USD · Efectivo", SugerenciaCobro("USD", "", "").detalle)
        assertEquals("CUP · Transferencia", SugerenciaCobro("CUP", "", "Transferencia").detalle)
        assertEquals("USD + CUP · Efectivo", SugerenciaCobro("Mixto", "", "").detalle)
    }

    @Test
    fun el_aviso_se_calla_por_un_tiempo() {
        val ahora = 1_000_000L
        val dia = 24L * 60L * 60L * 1000L
        assertFalse(sugerenciaSilenciada(prefs(), ahora))
        silenciarSugerencia(prefs(), ahora)
        assertTrue(sugerenciaSilenciada(prefs(), ahora))
        assertTrue(sugerenciaSilenciada(prefs(), ahora + 13 * dia))
        assertFalse(sugerenciaSilenciada(prefs(), ahora + 15 * dia))
    }

    @Test
    fun la_jornada_tiene_su_propia_linea() {
        assertTrue(lineaDeJornada(9).startsWith("Apertura"))
        assertTrue(lineaDeJornada(15).startsWith("Media jornada"))
        assertTrue(lineaDeJornada(22).startsWith("Cierre del día"))
    }

    @Test
    fun el_historial_de_cierres_guarda_reemplaza_y_ordena_por_dia() {
        val a = CierreGuardado(
            day = "2027-01-01", ts = 100L, totalUsd = "50.00", ventas = 2,
            efectivo = mapOf("USD" to "20.00"),
            porVia = mapOf("Transferencia" to mapOf("USD" to "30.00"))
        )
        val texto = agregarCierreHistorial(null, a)
        assertEquals(listOf(a), cierresDesdeJson(texto))

        val corregido = a.copy(totalUsd = "60.00")
        val lista = cierresDesdeJson(agregarCierreHistorial(texto, corregido))
        assertEquals(1, lista.size)
        assertEquals("60.00", lista[0].totalUsd)

        val anterior = CierreGuardado(day = "2026-12-31", ts = 50L, totalUsd = "10.00", ventas = 1)
        val orden = cierresDesdeJson(agregarCierreHistorial(agregarCierreHistorial(null, a), anterior))
        assertEquals(listOf("2027-01-01", "2026-12-31"), orden.map { it.day })
    }

    @Test
    fun el_historial_de_cierres_vacio_o_danado_no_falla() {
        assertTrue(cierresDesdeJson(null).isEmpty())
        assertTrue(cierresDesdeJson("").isEmpty())
        assertTrue(cierresDesdeJson("no es json").isEmpty())
    }
}
