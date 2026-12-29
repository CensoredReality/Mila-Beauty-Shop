@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.minegociobelleza

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Datos del negocio tal como se guardan en las preferencias.
 * Un solo estado: comparar con el original dice si hay cambios sin guardar.
 */
internal data class DatosNegocio(
    val nombre: String = "",
    val direccion: String = "",
    val telefono: String = "",
    val horario: String = "",
    val mensajeria: String = "",
    val finDeSemana: String = "",
    val ubicacion: String = "",
    val extra: String = "",
    val logo: String = "",
    val mapa: String = ""
) {
    /** Texto limpio: se guarda y se envía siempre sin espacios sobrantes */
    fun limpio(): DatosNegocio = copy(
        nombre = nombre.trim(),
        direccion = direccion.trim(),
        telefono = telefono.trim(),
        horario = horario.trim(),
        mensajeria = mensajeria.trim(),
        finDeSemana = finDeSemana.trim(),
        ubicacion = ubicacion.trim(),
        extra = extra.trim()
    )
}

/** Lee el formulario de las preferencias (mismas claves de siempre) */
internal fun leerDatosNegocio(prefs: android.content.SharedPreferences): DatosNegocio {
    fun leer(k: String) = prefs.getString(k, "") ?: ""
    return DatosNegocio(
        nombre = leer("biz_name"),
        direccion = leer("biz_address"),
        telefono = leer("biz_phone"),
        horario = leer("biz_hours"),
        mensajeria = leer("biz_delivery_hours"),
        finDeSemana = leer("biz_weekend_hours"),
        ubicacion = leer("biz_location"),
        extra = leer("biz_extra"),
        logo = leer("biz_logo"),
        mapa = leer("biz_map")
    )
}

/** Las tres variantes del mensaje de WhatsApp */
enum class MensajeWhatsApp(val etiqueta: String, val sello: String) {
    HORARIO("Horario", ""),
    PAGO("Pago", "Datos para el pago"),
    CONFIRMACION("Confirmación", "Pago confirmado. ¡Gracias!")
}

/**
 * Mensaje que se envía por WhatsApp. Solo aparecen los campos con contenido y
 * nunca cifras internas. La variante «Horario» es el texto de siempre.
 */
internal fun mensajeNegocio(d: DatosNegocio, variante: MensajeWhatsApp = MensajeWhatsApp.HORARIO): String {
    val campos = when (variante) {
        MensajeWhatsApp.HORARIO -> listOf(
            "📍 " to d.direccion,
            "📞 " to d.telefono,
            "🕒 Atención: " to d.horario,
            "🚚 Mensajería a domicilio: " to d.mensajeria,
            "📅 Fin de semana: " to d.finDeSemana,
            "🗺️ " to d.ubicacion
        )
        MensajeWhatsApp.PAGO -> listOf(
            "📍 " to d.direccion,
            "📞 " to d.telefono,
            "🗺️ " to d.ubicacion
        )
        MensajeWhatsApp.CONFIRMACION -> listOf(
            "📞 " to d.telefono,
            "🕒 Atención: " to d.horario
        )
    }
    val lineas = buildList {
        d.nombre.trim().uppercase().takeIf { it.isNotEmpty() }?.let { add(it) }
        variante.sello.takeIf { it.isNotEmpty() }?.let { add(it) }
        campos.forEach { (prefijo, valor) ->
            valor.trim().takeIf { it.isNotEmpty() }?.let { add(prefijo + it) }
        }
        val notas = d.extra.trim()
        if (notas.isNotEmpty() && variante != MensajeWhatsApp.CONFIRMACION) {
            add("")
            add(notas)
        }
    }
    return lineas.joinToString("\n").trim()
}

/**
 * Decodifica una imagen guardada en base64 con tamaño acotado.
 * Primero lee solo las medidas y después usa inSampleSize: nunca se carga
 * el bitmap completo para una miniatura.
 */
internal fun miniaturaBase64(texto: String, maxPx: Int): ImageBitmap? = runCatching {
    val bytes = Base64.decode(texto, Base64.NO_WRAP)
    if (bytes.isEmpty()) return null
    val medidas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, medidas)
    var escala = 1
    val mayor = maxOf(medidas.outWidth, medidas.outHeight)
    while (mayor / escala > maxPx) escala *= 2
    val opciones = BitmapFactory.Options().apply { inSampleSize = escala }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opciones)?.asImageBitmap()
}.getOrNull()

@Composable
fun InfoNegocioDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { Demo.prefs(context) }
    val inicial = remember { leerDatosNegocio(prefs) }
    var form by remember { mutableStateOf(inicial) }
    var guardado by remember { mutableStateOf(inicial) }
    var confirmarSalida by remember { mutableStateOf(false) }
    var previaAbierta by remember { mutableStateOf(false) }
    var variante by remember { mutableStateOf(MensajeWhatsApp.HORARIO) }
    val hayCambios = form != guardado

    val elegirLogo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { imagenABase64(context, it, 320) }?.let { form = form.copy(logo = it) }
    }
    val elegirMapa = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { imagenABase64(context, it, 900) }?.let { form = form.copy(mapa = it) }
    }

    val logoMini by produceState<ImageBitmap?>(initialValue = null, key1 = form.logo) {
        value = if (form.logo.isBlank()) null
        else withContext(Dispatchers.Default) { miniaturaBase64(form.logo, 160) }
    }
    val mapaMini by produceState<ImageBitmap?>(initialValue = null, key1 = form.mapa) {
        value = if (form.mapa.isBlank()) null
        else withContext(Dispatchers.Default) { miniaturaBase64(form.mapa, 320) }
    }

    val mensaje = remember(form, variante) { mensajeNegocio(form, variante) }

    fun guardar() {
        val limpio = form.limpio()
        prefs.edit()
            .putString("biz_name", limpio.nombre).putString("biz_address", limpio.direccion)
            .putString("biz_phone", limpio.telefono).putString("biz_hours", limpio.horario)
            .putString("biz_delivery_hours", limpio.mensajeria)
            .putString("biz_weekend_hours", limpio.finDeSemana)
            .putString("biz_location", limpio.ubicacion).putString("biz_extra", limpio.extra)
            .putString("biz_logo", limpio.logo).putString("biz_map", limpio.mapa)
            .apply()
        form = limpio
        guardado = limpio
    }

    fun compartir() {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, mensajeNegocio(form, variante))
        runCatching { context.startActivity(Intent.createChooser(send, "Enviar info del negocio")) }
    }

    fun cerrar() {
        if (hayCambios) confirmarSalida = true else onClose()
    }

    // Fija la ventana al tamaño de la pantalla. Sin esto, en algunos teléfonos la
    // ventana queda más alta que el marco y el pie con Guardar se pierde abajo.
    val vista = LocalView.current
    LaunchedEffect(vista) {
        val ventana = (vista.parent as? DialogWindowProvider)?.window ?: return@LaunchedEffect
        ventana.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
    }

    Dialog(
        onDismissRequest = { cerrar() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            // safeDrawingPadding deja libre la barra de estado, la de navegación y los
            // recortes de pantalla; imePadding evita que el teclado tape los campos.
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Info del negocio",
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            if (hayCambios) "Cambios sin guardar" else "Así aparece en tus tickets",
                            fontSize = 11.sp,
                            color = if (hayCambios) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { cerrar() }) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Cerrar",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Esta información aparece en los tickets y se puede enviar por WhatsApp.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    TarjetaSeccion("Identidad y contacto", Icons.Default.Storefront) {
                        key("logo") {
                            MedioSlot(
                                titulo = "Logo del negocio",
                                detalle = if (logoMini == null) "Sin logo" else "Se muestra arriba del ticket",
                                imagen = logoMini,
                                anchoMini = 56.dp,
                                altoMini = 56.dp,
                                onElegir = { elegirLogo.launch("image/*") },
                                onQuitar = if (form.logo.isNotBlank()) ({ form = form.copy(logo = "") }) else null
                            )
                        }
                        Campo(form.nombre, { form = form.copy(nombre = it) }, "Nombre del negocio")
                        Campo(
                            form.direccion, { form = form.copy(direccion = it) },
                            "Dirección", lineas = 2, multilinea = true
                        )
                        Campo(
                            form.telefono, { form = form.copy(telefono = it) },
                            "Teléfono", tipo = KeyboardType.Phone
                        )
                    }

                    TarjetaSeccion("Horarios", Icons.Default.Schedule) {
                        HorarioCampo("Horario de atención (lunes a viernes)", form.horario) {
                            form = form.copy(horario = it)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        HorarioCampo("Horario de mensajería", form.mensajeria) {
                            form = form.copy(mensajeria = it)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        HorarioCampo("Horario de fin de semana", form.finDeSemana) {
                            form = form.copy(finDeSemana = it)
                        }
                    }

                    TarjetaSeccion("Ubicación", Icons.Default.Place) {
                        Campo(
                            form.ubicacion, { form = form.copy(ubicacion = it) },
                            "Enlace de ubicación (Google Maps)"
                        )
                        key("mapa") {
                            MedioSlot(
                                titulo = "Imagen de la ubicación",
                                detalle = if (mapaMini == null) "Sin imagen" else "Captura del mapa",
                                imagen = mapaMini,
                                anchoMini = 88.dp,
                                altoMini = 56.dp,
                                onElegir = { elegirMapa.launch("image/*") },
                                onQuitar = if (form.mapa.isNotBlank()) ({ form = form.copy(mapa = "") }) else null
                            )
                        }
                    }

                    TarjetaSeccion("Notas para tickets / WhatsApp", Icons.AutoMirrored.Filled.Notes) {
                        Campo(
                            form.extra, { form = form.copy(extra = it) },
                            "Otra información (formas de pago, entregas…)",
                            lineas = 3,
                            multilinea = true
                        )
                    }

                    TarjetaVistaPrevia(
                        mensaje = mensaje,
                        variante = variante,
                        onVariante = { variante = it },
                        abierta = previaAbierta,
                        onAlternar = { previaAbierta = !previaAbierta },
                        onCopiar = {
                            val portapapeles = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            portapapeles?.setPrimaryClip(ClipData.newPlainText("Info del negocio", mensaje))
                            Toast.makeText(context, "Texto copiado", Toast.LENGTH_SHORT).show()
                        }
                    )

                    Spacer(Modifier.height(2.dp))
                    // Guardar va aquí, junto a WhatsApp: así siempre se llega a él con scroll
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        VendiSecondaryButton(
                            text = "WhatsApp",
                            onClick = { guardar(); compartir() },
                            modifier = Modifier.weight(1f),
                            icon = Icons.Default.Share
                        )
                        VendiPrimaryButton(
                            text = "Guardar",
                            onClick = { guardar(); onClose() },
                            modifier = Modifier.weight(1f),
                            icon = Icons.Default.Check
                        )
                    }
                    TextButton(
                        onClick = { if (hayCambios) confirmarSalida = true else onClose() },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp)
                    ) {
                        Text(
                            "Cerrar sin guardar",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    // Aire al final del scroll: deja subir los botones sobre el borde inferior
                    Spacer(Modifier.height(80.dp))
                }
            }
        }
    }

    if (confirmarSalida) {
        AlertDialog(
            onDismissRequest = { confirmarSalida = false },
            title = { Text("¿Descartar los cambios?") },
            text = { Text("Si sales ahora, lo que escribiste se pierde.") },
            confirmButton = {
                TextButton({ confirmarSalida = false; onClose() }) { Text("Descartar") }
            },
            dismissButton = {
                TextButton({ confirmarSalida = false }) { Text("Seguir editando") }
            }
        )
    }
}

/** Tarjeta opaca con título: una sección del formulario */
@Composable
private fun TarjetaSeccion(
    titulo: String,
    icono: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = MaterialTheme.colorScheme
    VendiCard(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icono, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    titulo,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            content()
        }
    }
}

/** Campo de texto del formulario, con el estilo de la app */
@Composable
private fun Campo(
    valor: String,
    onCambio: (String) -> Unit,
    etiqueta: String,
    tipo: KeyboardType = KeyboardType.Text,
    lineas: Int = 1,
    multilinea: Boolean = false
) {
    AmountInput(
        value = valor,
        onValueChange = onCambio,
        label = etiqueta,
        keyboardType = tipo,
        singleLine = !multilinea,
        minLines = if (multilinea) lineas else 1,
        maxLines = if (multilinea) lineas else 1,
        modifier = Modifier.fillMaxWidth()
    )
}

/** Slot compacto de imagen: miniatura, nombre y acciones de reemplazar o quitar */
@Composable
private fun MedioSlot(
    titulo: String,
    detalle: String,
    imagen: ImageBitmap?,
    anchoMini: Dp,
    altoMini: Dp,
    onElegir: () -> Unit,
    onQuitar: (() -> Unit)?
) {
    val c = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = c.surfaceVariant,
        border = BorderStroke(1.dp, c.outlineVariant)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(anchoMini, altoMini)
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                if (imagen != null) {
                    Image(
                        bitmap = imagen,
                        contentDescription = titulo,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        Icons.Default.AddAPhoto,
                        contentDescription = null,
                        tint = c.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    titulo,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    detalle,
                    fontSize = 11.sp,
                    color = c.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onElegir, modifier = Modifier.size(40.dp)) {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = if (imagen == null) "Elegir $titulo" else "Reemplazar $titulo",
                    tint = c.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (onQuitar != null) {
                IconButton(onClick = onQuitar, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Quitar $titulo",
                        tint = c.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/** Ranura de hora: etiqueta arriba y hora con cifras tabulares */
@Composable
private fun HorarioSlot(
    etiqueta: String,
    hora: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val c = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = c.surfaceVariant,
        border = BorderStroke(1.dp, c.outline.copy(alpha = VendiButton.BorderAlpha)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                etiqueta,
                fontSize = 11.sp,
                color = c.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                hora ?: "--:--",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = if (hora == null) c.onSurfaceVariant else c.onSurface,
                maxLines = 1,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
    }
}

/** Horario con apertura y cierre simétricos y selector de hora */
@Composable
private fun HorarioCampo(titulo: String, valor: String, onCambio: (String) -> Unit) {
    val partes = valor.split("-").map { it.trim() }
    // Estado propio por ranura: la hora elegida se ve al instante, aunque la otra
    // ranura todavía esté vacía y por eso el horario no se guarde aún.
    var inicio by remember(valor) {
        mutableStateOf(partes.getOrNull(0)?.takeIf { it.isNotBlank() })
    }
    var fin by remember(valor) {
        mutableStateOf(partes.getOrNull(1)?.takeIf { it.isNotBlank() })
    }
    var editando by remember { mutableStateOf<Int?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            titulo,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HorarioSlot("Apertura", inicio, Modifier.weight(1f)) { editando = 0 }
            HorarioSlot("Cierre", fin, Modifier.weight(1f)) { editando = 1 }
        }
        if ((inicio == null) != (fin == null)) {
            Text(
                "Completa apertura y cierre para guardar este horario.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (inicio != null || fin != null) {
            TextButton(
                onClick = { inicio = null; fin = null; onCambio("") },
                contentPadding = PaddingValues(horizontal = 4.dp),
                modifier = Modifier.heightIn(min = 28.dp)
            ) {
                Text("Quitar horario", fontSize = 12.sp)
            }
        }
    }

    val cual = editando
    if (cual != null) {
        val hora = if (cual == 0) inicio else fin
        val h0 = hora?.substringBefore(":")?.toIntOrNull() ?: if (cual == 0) 8 else 17
        val m0 = hora?.substringAfter(":")?.toIntOrNull() ?: 0
        val estado = rememberTimePickerState(initialHour = h0, initialMinute = m0, is24Hour = true)
        AlertDialog(
            onDismissRequest = { editando = null },
            title = { Text(if (cual == 0) "Hora de apertura" else "Hora de cierre") },
            text = { TimePicker(state = estado) },
            confirmButton = {
                TextButton({
                    val elegida = "%02d:%02d".format(estado.hour, estado.minute)
                    val nuevoInicio = if (cual == 0) elegida else inicio
                    val nuevoFin = if (cual == 1) elegida else fin
                    inicio = nuevoInicio
                    fin = nuevoFin
                    // Solo se guarda el horario cuando hay apertura y cierre
                    if (nuevoInicio != null && nuevoFin != null) onCambio("$nuevoInicio - $nuevoFin")
                    editando = null
                }) { Text("Aceptar") }
            },
            dismissButton = {
                TextButton({ editando = null }) { Text("Cancelar") }
            }
        )
    }
}

/** Tarjeta colapsable con el mensaje que se envía por WhatsApp */
@Composable
private fun TarjetaVistaPrevia(
    mensaje: String,
    variante: MensajeWhatsApp,
    onVariante: (MensajeWhatsApp) -> Unit,
    abierta: Boolean,
    onAlternar: () -> Unit,
    onCopiar: () -> Unit
) {
    val c = MaterialTheme.colorScheme
    VendiCard(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .clickable(onClick = onAlternar)
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (abierta) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                tint = c.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "Vista previa del mensaje",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "Lo que se envía por WhatsApp",
                    fontSize = 11.sp,
                    color = c.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        AnimatedVisibility(
            visible = abierta,
            enter = expandVertically(animationSpec = tween(VendiMotion.FAST_MS, easing = VendiMotion.easing)) +
                fadeIn(animationSpec = tween(VendiMotion.FAST_MS, easing = VendiMotion.easing)),
            exit = shrinkVertically(animationSpec = tween(VendiMotion.EXIT_MS, easing = VendiMotion.easing)) +
                fadeOut(animationSpec = tween(VendiMotion.EXIT_MS, easing = VendiMotion.easing))
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HorizontalDivider(color = c.outlineVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MensajeWhatsApp.values().forEach { v ->
                        FilterChip(
                            selected = variante == v,
                            onClick = { onVariante(v) },
                            label = { Text(v.etiqueta, fontSize = 12.sp) }
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = c.surfaceVariant,
                    border = BorderStroke(1.dp, c.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = mensaje.ifEmpty { "Completa algunos datos para ver el mensaje." },
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = if (mensaje.isEmpty()) c.onSurfaceVariant else c.onSurface,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                TextButton(
                    onClick = onCopiar,
                    enabled = mensaje.isNotEmpty(),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    modifier = Modifier.heightIn(min = 32.dp)
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copiar texto", fontSize = 13.sp)
                }
            }
        }
    }
}
