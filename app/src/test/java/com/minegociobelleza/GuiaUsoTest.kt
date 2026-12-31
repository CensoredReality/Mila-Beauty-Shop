package com.minegociobelleza

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** La guía de uso abre dentro de la app, se puede recorrer y se cierra con X */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
class GuiaUsoTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun guia_muestra_titulo_y_cierra_con_la_x() {
        var cerrada = false
        compose.setContent { VendiTheme(darkTheme = false) { GuiaUsoDialog(onClose = { cerrada = true }) } }
        compose.waitForIdle()
        compose.onNodeWithText("Guía de uso").assertExists()
        compose.onNodeWithContentDescription("Cerrar").performClick()
        compose.waitForIdle()
        assertTrue(cerrada)
    }

    @Test
    fun guia_ensena_los_pasos_de_nueva_venta_y_cierre_de_caja() {
        compose.setContent { VendiTheme(darkTheme = true) { GuiaUsoDialog(onClose = {}) } }
        compose.waitForIdle()
        // Indica dónde tocar en cada sección
        compose.onNodeWithTag("guia-lista").performScrollToNode(hasText("Dónde tocar", substring = true))
        compose.waitForIdle()
        // Contiene las tareas principales
        compose.onNodeWithTag("guia-lista").performScrollToNode(hasText("Nueva venta", substring = true))
        compose.waitForIdle()
        compose.onNodeWithTag("guia-lista").performScrollToNode(hasText("Cierre de caja", substring = true))
        compose.waitForIdle()
        compose.onNodeWithText("Cierre de caja", substring = true, useUnmergedTree = true).assertExists()
    }
}
