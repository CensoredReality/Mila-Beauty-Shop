package com.minegociobelleza

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** True si la caja se cerró hoy con el botón «Cerrar caja» */
internal fun cerradaHoy(prefs: SharedPreferences, ahora: Date = Date()): Boolean {
    val ts = prefs.getLong(CLAVE_ULTIMO_CORTE, 0L)
    if (ts <= 0L) return false
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return fmt.format(Date(ts)) == fmt.format(ahora)
}

/** Texto del estado de caja que se muestra en la cabecera del menú */
internal fun estadoCaja(prefs: SharedPreferences, ahora: Date = Date()): String {
    val ts = prefs.getLong(CLAVE_ULTIMO_CORTE, 0L)
    if (ts <= 0L) return "Sin cierre"
    return if (cerradaHoy(prefs, ahora)) "Cerrada hoy" else "Cierre pendiente"
}

/** Hay red si el teléfono tiene una red activa con salida a internet */
internal fun hayRed(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
    val red = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(red) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

/** Se consulta cada 3 s mientras el menú está abierto: nunca bloquea la interfaz */
@Composable
internal fun sinConexion(abierto: Boolean): Boolean {
    val context = LocalContext.current
    var sinRed by remember { mutableStateOf(false) }
    LaunchedEffect(abierto) {
        if (!abierto) return@LaunchedEffect
        while (true) {
            sinRed = !hayRed(context)
            delay(3000)
        }
    }
    return sinRed
}

/**
 * Menú lateral de Vendí: cabecera con caja, tasa y aviso sin conexión;
 * filas agrupadas en cápsulas opacas; selector de tema claro/oscuro abajo.
 * Sin blur y sin dependencias nuevas: solo Material y Compose.
 */
@Composable
internal fun MenuVendi(
    darkMode: Boolean,
    onToggleDark: () -> Unit,
    tasa: String,
    prefs: SharedPreferences,
    abierto: Boolean,
    activo: String?,
    onAccion: (String) -> Unit
) {
    val sinRed = sinConexion(abierto)
    var ahora by remember { mutableStateOf(Date()) }
    LaunchedEffect(abierto) {
        if (abierto) ahora = Date()
    }
    val caja = remember(abierto, prefs.getLong(CLAVE_ULTIMO_CORTE, 0L)) { estadoCaja(prefs, ahora) }

    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        drawerShape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp)
    ) {
        Column(Modifier.fillMaxHeight().padding(horizontal = 12.dp)) {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 12.dp)
            ) {
                CabeceraMenu(tasa = tasa, caja = caja, sinRed = sinRed)

                SeccionMenu("Operación")
                FilaMenu("Cierre de caja", Icons.Default.ReceiptLong, activo == "cierre") { onAccion("cierre") }
                FilaMenu("Pedidos pendientes", Icons.Default.ShoppingCart, activo == "pedidos") { onAccion("pedidos") }
                FilaMenu("Catálogo de productos", Icons.Default.Category, activo == "catalogo") { onAccion("catalogo") }

                SeccionMenu("Análisis")
                FilaMenu("Métricas", Icons.Default.Star, activo == "metricas") { onAccion("metricas") }
                FilaMenu("Informe del mes (imagen)", Icons.Default.Share, activo == "informe") { onAccion("informe") }
                FilaMenu("Historial de la tasa", Icons.Default.Info, activo == "tasa") { onAccion("tasa") }
                FilaMenu("Clientes y fiado", Icons.Default.Person, activo == "clientes") { onAccion("clientes") }

                SeccionMenu("Herramientas")
                FilaMenu("Herramientas", Icons.Default.Calculate, activo == "herramientas") { onAccion("herramientas") }
                FilaMenu("Ajustes", Icons.Default.Settings, activo == "ajustes") { onAccion("ajustes") }
                FilaMenu("Info del negocio", Icons.Default.Business, activo == "info") { onAccion("info") }

                SeccionMenu("Ayuda")
                FilaMenu("Guía de uso", Icons.AutoMirrored.Filled.MenuBook, activo == "guia") { onAccion("guia") }
            }

            SelectorTema(darkMode = darkMode, onToggleDark = onToggleDark)
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** Cabecera esmeralda opaca: logo, aviso sin conexión, estado de caja y tasa */
@Composable
private fun CabeceraMenu(tasa: String, caja: String, sinRed: Boolean) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cs.primary,
        contentColor = cs.onPrimary,
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 20.dp, bottom = 10.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.ic_logo),
                    contentDescription = null,
                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp))
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Vendí", fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(
                        "Tu negocio, en orden",
                        fontSize = 12.sp,
                        color = cs.onPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (sinRed) {
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = cs.tertiary,
                        contentColor = cs.onTertiary
                    ) {
                        Row(
                            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CloudOff, contentDescription = null, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sin conexión", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DatoCabecera("Caja", caja, Modifier.weight(1f))
                DatoCabecera("Tasa", "1 USD = $tasa", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun DatoCabecera(etiqueta: String, valor: String, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cs.primaryContainer,
        contentColor = cs.onPrimaryContainer,
        modifier = modifier
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(etiqueta, fontSize = 12.sp, color = cs.onPrimaryContainer.copy(alpha = 0.8f), maxLines = 1)
            Text(
                valor,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SeccionMenu(titulo: String) {
    Text(
        titulo.uppercase(Locale("es")),
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 14.dp, top = 14.dp, bottom = 6.dp)
    )
}

/** Fila en cápsula opaca. La activa usa un tono esmeralda suave y una barra fina al final */
@Composable
private fun FilaMenu(etiqueta: String, icono: ImageVector, activa: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val fondo = if (activa) cs.secondaryContainer else cs.surface
    val tinta = if (activa) cs.onSecondaryContainer else cs.onSurface
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = fondo,
        contentColor = tinta,
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).semantics { selected = activa }
    ) {
        Row(
            Modifier.padding(start = 10.dp, end = 12.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (activa) cs.primary else cs.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icono,
                    contentDescription = null,
                    tint = if (activa) cs.onPrimary else cs.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                etiqueta,
                fontSize = 14.sp,
                fontWeight = if (activa) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (activa) {
                Box(
                    Modifier
                        .width(3.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(50.dp))
                        .background(cs.onSecondaryContainer)
                )
            }
        }
    }
}

/** Selector de tema: dos mitades en una cápsula opaca */
@Composable
private fun SelectorTema(darkMode: Boolean, onToggleDark: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
    ) {
        Row(Modifier.padding(4.dp)) {
            OpcionTema("Claro", Icons.Default.LightMode, activa = !darkMode, Modifier.weight(1f)) {
                if (darkMode) onToggleDark()
            }
            OpcionTema("Oscuro", Icons.Default.DarkMode, activa = darkMode, Modifier.weight(1f)) {
                if (!darkMode) onToggleDark()
            }
        }
    }
}

@Composable
private fun OpcionTema(etiqueta: String, icono: ImageVector, activa: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val fondo = if (activa) cs.primary else Color.Transparent
    val tinta = if (activa) cs.onPrimary else cs.onSurfaceVariant
    Row(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(fondo)
            .heightIn(min = 48.dp)
            .selectable(selected = activa, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icono, contentDescription = null, tint = tinta, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(etiqueta, fontSize = 13.sp, fontWeight = if (activa) FontWeight.SemiBold else FontWeight.Medium, color = tinta)
    }
}
