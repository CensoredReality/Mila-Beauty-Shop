package com.minegociobelleza

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

/** Altura del difuminado en cada extremo de las listas */
object VendiScroll {
    /** Difuminado corto, pegado al borde de la pantalla */
    val FadeHeight: Dp = 14.dp
    /** Margen superior del contenido */
    val ContentPadding: Dp = 8.dp
    /** Alto de la barra de navegación de abajo */
    val BottomBarSpace: Dp = 80.dp
    /** Difuminado extra que se sumerge por detrás de la barra de abajo */
    val BottomFadeExtra: Dp = 24.dp
    /** Alto de la barra de arriba */
    val TopBarSpace: Dp = 64.dp
    /** Difuminado extra que se sumerge por detrás de la barra de arriba */
    val TopFadeExtra: Dp = 24.dp
}

/**
 * Espacio que ocupa la barra de arriba (barra + área del sistema).
 * Las listas usan esta medida como margen y como difuminado superior, así el
 * contenido pasa por detrás de la cabecera y se desvanece ahí.
 */
@Composable
fun vendiTopSpace(): Dp =
    WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + VendiScroll.TopBarSpace

/**
 * Espacio que ocupa la barra de navegación de abajo (barra + área del sistema).
 * Las listas usan esta medida como margen y como difuminado inferior, así el
 * contenido pasa por detrás de los botones y se desvanece ahí.
 */
@Composable
fun vendiBottomSpace(): Dp =
    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + VendiScroll.BottomBarSpace

/**
 * Difumina el contenido al llegar a los bordes superior e inferior del área de scroll.
 * No pinta ningún color por encima del contenido: baja la opacidad del propio contenido,
 * así que el fondo de la app se sigue viendo igual en toda la pantalla.
 * Solo dibuja; no bloquea toques ni gestos.
 */
@Composable
fun Modifier.vendiEdgeFade(
    topFadeHeight: Dp = VendiScroll.FadeHeight,
    bottomFadeHeight: Dp = VendiScroll.FadeHeight
): Modifier {
    val density = LocalDensity.current
    val topPx = with(density) { topFadeHeight.toPx() }
    val bottomPx = with(density) { bottomFadeHeight.toPx() }
    return this.drawWithContent {
        val h = size.height
        val topStop = (topPx / h).coerceIn(0f, 1f)
        val bottomStop = (1f - bottomPx / h).coerceIn(0f, 1f)
        if (h <= 0f || topStop >= bottomStop) {
            drawContent()
        } else {
            drawIntoCanvas { canvas ->
                canvas.saveLayer(Rect(Offset.Zero, size), Paint())
            }
            drawContent()
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Transparent,
                    topStop to Color.Black,
                    bottomStop to Color.Black,
                    1f to Color.Transparent
                ),
                blendMode = BlendMode.DstIn
            )
            drawIntoCanvas { canvas -> canvas.restore() }
        }
    }
}

/** Tarjeta base de Vendí: 24dp por defecto, borde fino y color de superficie */
@Composable
fun VendiCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    shape: RoundedCornerShape = RoundedCornerShape(24.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    val border = BorderStroke(1.dp, MaterialTheme.vendi.bordeTarjeta)
    if (onClick != null) {
        Card(onClick = onClick, modifier = modifier, shape = shape, colors = colors, border = border) {
            Column(content = content)
        }
    } else {
        Card(modifier = modifier, shape = shape, colors = colors, border = border) {
            Column(content = content)
        }
    }
}

/**
 * Hoja inferior estándar de Vendí: cabecera fija (título + X), contenido con scroll
 * y acción principal anclada abajo. El teclado no tapa los campos (imePadding).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VendiSheet(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    primaryAction: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        modifier = modifier
    ) {
        Column(Modifier.fillMaxWidth().imePadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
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
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp + margenLectura(), end = 20.dp + margenLectura(), top = 14.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content
            )
            if (primaryAction != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(start = 20.dp + margenLectura(), end = 20.dp + margenLectura(), top = 12.dp, bottom = 16.dp)
                ) { primaryAction() }
            }
        }
    }
}

/**
 * Margen extra a cada lado en pantallas anchas (tableta u horizontal) para que el
 * contenido de las pantallas principales no pase de 640 dp de ancho de lectura.
 * En teléfonos devuelve 0 dp.
 */
@Composable
internal fun margenLectura(): androidx.compose.ui.unit.Dp =
    (((androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp - 640) / 2).coerceAtLeast(0)).dp

/**
 * Vista a pantalla completa para registros y auditorías largas
 * (cierre de caja, resumen semanal, métricas...). Cabecera fija con título y X.
 */
@Composable
fun VendiFullScreen(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    headerActions: (@Composable RowScope.() -> Unit)? = null,
    bottomBar: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp + margenLectura(), end = 8.dp + margenLectura(), top = 12.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        title,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    headerActions?.invoke(this)
                    IconButton(onClick = onClose) {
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
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 20.dp + margenLectura(), end = 20.dp + margenLectura(), top = 14.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    content()
                    if (bottomBar != null) {
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(8.dp))
                        bottomBar()
                        Spacer(Modifier.height(100.dp))
                    }
                }
            }
        }
    }
}

/**
 * Feedback de pulsación: el elemento se encoge y baja un poco de opacidad
 * mientras se mantiene presionado. Devuelve el interactionSource y el Modifier.
 */
@Composable
fun pressFeedback(key: Any? = null): Pair<MutableInteractionSource, Modifier> {
    val interactionSource = remember(key) { MutableInteractionSource() }
    val scale = remember(key) { Animatable(1f) }
    val alpha = remember(key) { Animatable(1f) }
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    scale.stop()
                    alpha.stop()
                    launch { scale.animateTo(0.82f, tween(durationMillis = 90, easing = FastOutSlowInEasing)) }
                    launch { alpha.animateTo(0.55f, tween(durationMillis = 90, easing = FastOutSlowInEasing)) }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    scale.stop()
                    alpha.stop()
                    launch { scale.animateTo(1f, tween(durationMillis = 140, easing = FastOutSlowInEasing)) }
                    launch { alpha.animateTo(1f, tween(durationMillis = 140, easing = FastOutSlowInEasing)) }
                }
            }
        }
    }
    return interactionSource to Modifier.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        this.alpha = alpha.value
    }
}

/**
 * Medidas del sistema de botones de Vendí.
 * Un solo sitio para la altura táctil, las esquinas y el borde de los secundarios.
 */
object VendiButton {
    /** Altura táctil mínima: cómoda con una mano y en pantallas pequeñas */
    val Height: Dp = 50.dp
    val Shape: RoundedCornerShape = RoundedCornerShape(16.dp)
    /** El borde del secundario llega a 3:1 sobre el fondo (WCAG 1.4.11) */
    val BorderAlpha: Float = 1f
}

/**
 * Botón primario de Vendí: una sola acción por pantalla.
 * Superficie opaca, 50dp de alto, texto en una línea con puntos suspensivos e icono separado.
 */
@Composable
fun VendiPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val c = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(VendiButton.Height),
        shape = VendiButton.Shape,
        contentPadding = PaddingValues(horizontal = 18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = c.primary,
            contentColor = c.onPrimary,
            disabledContainerColor = c.surfaceVariant,
            disabledContentColor = c.onSurfaceVariant.copy(alpha = 0.55f)
        )
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Botón secundario de Vendí: misma altura y esquinas que el primario,
 * superficie opaca y borde fino translúcido. Sin sombras.
 */
@Composable
fun VendiSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val c = MaterialTheme.colorScheme
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(VendiButton.Height),
        shape = VendiButton.Shape,
        contentPadding = PaddingValues(horizontal = 18.dp),
        border = BorderStroke(1.dp, c.onSurfaceVariant.copy(alpha = VendiButton.BorderAlpha)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = c.surface,
            contentColor = c.onSurface,
            disabledContentColor = c.onSurfaceVariant.copy(alpha = 0.55f)
        )
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Estado vacío de Vendí: un dibujo quieto (estante y caja abierta) y una frase corta.
 * Todo se pinta por código: sin imágenes externas y sin animaciones infinitas.
 */
@Composable
fun VendiEmptyState(
    titulo: String,
    detalle: String? = null,
    accion: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val c = MaterialTheme.colorScheme
    val extras = MaterialTheme.vendi
    val esmeralda = extras.ilustracion
    val oro = extras.oroDecor
    val claro = c.background.red + c.background.green + c.background.blue >= 1.5f
    val aEstante = if (claro) 0.85f else 0.55f
    val aEstante2 = if (claro) 0.45f else 0.28f
    val aCaja = if (claro) 0.22f else 0.14f
    val aTrazo = if (claro) 0.90f else 0.65f
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier.size(96.dp).clip(RoundedCornerShape(28.dp)).background(extras.plato),
            contentAlignment = Alignment.Center
        ) {
        Canvas(Modifier.fillMaxSize()) {
            val ancho = size.width
            val alto = size.height
            val trazo = ancho * 0.035f
            val estanteY = alto * 0.74f
            // Estante de la trastienda
            drawLine(
                color = esmeralda.copy(alpha = aEstante),
                start = Offset(ancho * 0.08f, estanteY),
                end = Offset(ancho * 0.92f, estanteY),
                strokeWidth = trazo
            )
            drawLine(
                color = esmeralda.copy(alpha = aEstante2),
                start = Offset(ancho * 0.16f, estanteY + trazo * 3f),
                end = Offset(ancho * 0.84f, estanteY + trazo * 3f),
                strokeWidth = trazo * 0.7f
            )
            // Caja abierta sobre el estante
            val caja = Size(ancho * 0.52f, alto * 0.26f)
            val esquina = CornerRadius(ancho * 0.06f, ancho * 0.06f)
            val inicio = Offset(ancho * 0.24f, estanteY - caja.height)
            drawRoundRect(
                color = esmeralda.copy(alpha = aCaja),
                topLeft = inicio,
                size = caja,
                cornerRadius = esquina
            )
            drawRoundRect(
                color = esmeralda.copy(alpha = aTrazo),
                topLeft = inicio,
                size = caja,
                cornerRadius = esquina,
                style = Stroke(trazo)
            )
            // Tapa abierta en uve
            drawLine(
                color = esmeralda.copy(alpha = aTrazo),
                start = Offset(inicio.x, inicio.y),
                end = Offset(ancho * 0.18f, alto * 0.30f),
                strokeWidth = trazo
            )
            drawLine(
                color = esmeralda.copy(alpha = aTrazo),
                start = Offset(inicio.x + caja.width, inicio.y),
                end = Offset(ancho * 0.82f, alto * 0.30f),
                strokeWidth = trazo
            )
            // Un punto dorado adentro: la primera venta que falta
            drawCircle(
                color = oro,
                radius = ancho * 0.045f,
                center = Offset(ancho * 0.5f, inicio.y + caja.height * 0.55f)
            )
        }
        }
        Text(
            titulo,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = c.onSurface,
            textAlign = TextAlign.Center
        )
        if (!detalle.isNullOrBlank()) Text(
            detalle,
            fontSize = 12.sp,
            color = c.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        accion?.invoke()
    }
}

/** Acción principal: una sola por pantalla, verde esmeralda en ambos temas */
@Composable
fun PrimaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    VendiPrimaryButton(text = text, onClick = onClick, modifier = modifier, enabled = enabled)
}

/** Cápsula de pestañas con indicador deslizante; un solo estado activo */
@Composable
fun SegmentedPillBar(
    options: List<String>,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit
) {
    if (options.isEmpty()) return
    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = tween(VendiMotion.TAB_MS, easing = VendiMotion.easing),
        label = "segmentedIndex"
    )
    val indicatorColor by animateColorAsState(
        targetValue = MaterialTheme.vendi.pill,
        animationSpec = tween(VendiMotion.THEME_MS, easing = VendiMotion.easing),
        label = "segmentedIndicator"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(4.dp)
    ) {
        // Indicador deslizante: ocupa una porción igual y se traslada según la pestaña activa
        Box(Modifier.matchParentSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(1f / options.size)
                    .fillMaxHeight()
                    .graphicsLayer { translationX = animatedIndex * size.width }
                    .clip(RoundedCornerShape(999.dp))
                    .background(indicatorColor)
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            options.forEachIndexed { i, label ->
                val selected = i == selectedIndex
                val textColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.vendi.onPill
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(VendiMotion.TAB_MS, easing = VendiMotion.easing),
                    label = "segmentedText"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(999.dp))
                        .selectable(
                            selected = selected,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Tab
                        ) { onSelect(i) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = textColor
                    )
                }
            }
        }
    }
}

/** Campo de monto: relleno suave, borde sutil y esquinas de 16dp */
@Composable
fun AmountInput(
    value: String,
    onValueChange: (String) -> Unit,
    label: String = "",
    placeholder: String? = null,
    modifier: Modifier = Modifier,
    readOnly: Boolean = false,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    trailingIcon: (@Composable () -> Unit)? = null,
    keyboardType: KeyboardType = KeyboardType.Decimal,
    isError: Boolean = false
) {
    val colors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
        focusedBorderColor = MaterialTheme.colorScheme.secondary,
        unfocusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
        disabledBorderColor = MaterialTheme.colorScheme.outlineVariant,
        focusedLabelColor = MaterialTheme.colorScheme.secondary,
        cursorColor = MaterialTheme.colorScheme.secondary,
        errorBorderColor = MaterialTheme.colorScheme.error,
        errorLabelColor = MaterialTheme.colorScheme.error
    )
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = if (label.isBlank()) null else { { Text(label) } },
        placeholder = placeholder?.let { { Text(it) } },
        readOnly = readOnly,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        trailingIcon = trailingIcon,
        isError = isError,
        shape = RoundedCornerShape(16.dp),
        colors = colors,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        textStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
        modifier = modifier
    )
}

/**
 * Campo con altura estable: reserva siempre una línea para el mensaje de validación,
 * así el contenido de abajo no salta al escribir.
 */
@Composable
fun AmountField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String = "",
    error: String? = null,
    modifier: Modifier = Modifier,
    readOnly: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Decimal,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    Column(modifier) {
        AmountInput(
            value = value,
            onValueChange = onValueChange,
            label = label,
            readOnly = readOnly,
            trailingIcon = trailingIcon,
            keyboardType = keyboardType,
            isError = error != null,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = error ?: " ",
            fontSize = 12.sp,
            maxLines = 1,
            color = if (error != null) MaterialTheme.colorScheme.error else Color.Transparent,
            modifier = Modifier.padding(start = 10.dp, top = 2.dp)
        )
    }
}

/** Texto de monto con cifras tabulares y color de acento legible en ambos temas */
@Composable
fun AmountText(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: Int = 15,
    color: Color = MaterialTheme.colorScheme.secondary,
    maxLines: Int = Int.MAX_VALUE,
    textAlign: TextAlign? = null,
    overflow: TextOverflow = TextOverflow.Ellipsis
) {
    Text(
        text = text,
        modifier = modifier,
        fontSize = fontSize.sp,
        fontWeight = FontWeight.Bold,
        maxLines = maxLines,
        overflow = overflow,
        textAlign = textAlign,
        color = color,
        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
    )
}

/**
 * Opción Mayorista: misma pieza en venta, pedido y cualquier formulario que la ofrezca.
 * La descripción ocupa su propio espacio para que no se apriete ni se corte.
 */
@Composable
fun MayoristaToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (checked) c.primaryContainer.copy(alpha = 0.55f) else c.surfaceContainerHigh,
        border = BorderStroke(
            1.dp,
            if (checked) c.primary.copy(alpha = 0.45f) else c.outlineVariant.copy(alpha = 0.6f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
                .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Mayorista",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (checked) c.onPrimaryContainer else c.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "Precios por línea: al elegir productos del catálogo podrás poner un total especial a cada uno.",
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = if (checked) c.onPrimaryContainer.copy(alpha = 0.85f) else c.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Switch(checked = checked, onCheckedChange = null)
        }
    }
}

