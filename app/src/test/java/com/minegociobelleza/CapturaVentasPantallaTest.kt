package com.minegociobelleza

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Dibuja la pantalla completa de Ventas dentro del slot real de MainActivity:
 * barra superior opaca, zona de Ventas con weight(1f) y rail lateral fijo.
 * Usa un rail de muestra con los mismos ítems y medidas que MainActivity.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class CapturaVentasPantallaTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun venta(
        id: Long,
        day: String,
        client: String,
        isPaid: Boolean,
        paidUsd: String,
        paidCup: String
    ) = LocalSale(
        id = id,
        client = client,
        product = "Crema hidratante",
        amountUsd = "60",
        dateKey = day,
        isPaid = isPaid,
        paidUsd = paidUsd,
        paidCup = paidCup
    )

    private fun guardar(nombre: String) {
        compose.waitForIdle()
        val vista: View = compose.activity.window.decorView
        val ancho = if (vista.width > 0) vista.width else 780
        val alto = if (vista.height > 0) vista.height else 1688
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

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun pantalla_ventas_completa_con_rail() {
        val hoy = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val sales = listOf(
            // Día de hoy (expandido): un ticket cobrado y uno por cobrar
            venta(1767109200000L, hoy, "María Pérez", isPaid = true, paidUsd = "45", paidCup = "18,000"),
            venta(1767112800000L, hoy, "Ana Gómez", isPaid = false, paidUsd = "", paidCup = ""),
            // Martes 29/12/2026: total largo en USD y CUP
            venta(1767036600000L, "2026-12-29", "Luis Torres", isPaid = true, paidUsd = "271.32", paidCup = "239,073.20")
        ).map { s ->
            // Quita la coma de prueba para que el dato guardado sea el número real
            s.copy(paidCup = s.paidCup.replace(",", ""))
        }

        compose.setContent {
            VendiTheme(darkTheme = false) {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    topBar = {
                        TopAppBar(
                            title = { Text("Mi Negocio", fontWeight = FontWeight.Bold) },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                titleContentColor = MaterialTheme.colorScheme.onSurface
                            )
                        )
                    }
                ) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        // VentasTab ya reserva el rail en su lista; el bloque superior va a todo el ancho.
                        Box(Modifier.fillMaxSize()) {
                            VentasTab(sales = sales, onSave = {}, onNew = {})
                        }
                        Column(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .fillMaxHeight()
                                .navigationBarsPadding()
                                .padding(end = 4.dp, bottom = 80.dp)
                                .width(56.dp),
                            verticalArrangement = Arrangement.Bottom,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            val navItems = listOf(
                                "Inicio" to Icons.Default.Home,
                                "Ventas" to Icons.Default.ReceiptLong,
                                "Cálculo" to Icons.Default.Calculate,
                                "Alarmas" to Icons.Default.Notifications,
                                "Tarjetas" to Icons.Default.CreditCard
                            )
                            navItems.forEachIndexed { idx, (label, icon) ->
                                NavigationRailItem(
                                    selected = idx == 1,
                                    onClick = {},
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label, fontSize = 10.sp) },
                                    alwaysShowLabel = false
                                )
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        guardar("ventas-pantalla-completa.png")
        // Baja hasta el día con montos largos para verlo completo junto al rail.
        // Se elige la LazyColumn (tiene ScrollToIndex) y no las filas con scroll horizontal.
        compose.onNode(hasScrollAction() and hasScrollToIndexAction())
            .performScrollToNode(hasText("Martes 29/12/2026"))
        compose.waitForIdle()
        guardar("ventas-pantalla-dia-largo.png")
    }
}
