package com.minegociobelleza

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Tarjeta de banco de Vendí.
 *
 * En modo `preview` no muestra acciones (Ver QR, favorito): solo pinta lo escrito
 * en el formulario, para que el usuario vea el estilo antes de guardar.
 */
@Composable
fun BankCardItem(
    t: Tarjeta,
    catalog: CardCatalog,
    onClick: () -> Unit,
    onFav: () -> Unit,
    modifier: Modifier = Modifier,
    preview: Boolean = false
) {
    val theme = remember(t.themeId) {
        catalog.themes[t.themeId] ?: catalog.themes["vendi_emerald_neutral"]
    }
    if (theme == null) return

    val shape = RoundedCornerShape(20.dp)
    val isSplit = theme.kind == "split_card"
    val isLight = theme.kind == "light_card"
    val primary = theme.color(theme.textPrimary)
    val secondary = theme.color(theme.textSecondary)
    val accent = theme.color(theme.accent)
    val issuerName = t.issuer?.let { catalog.issuers[it]?.name } ?: t.bank.ifBlank { "Tarjeta" }
    val topColor = theme.color(theme.topColor)
    val topText = theme.color(theme.topText)
    val bottomText = theme.color(theme.bottomText)
    val (borderWidth, borderColor) = if (isLight)
        1.5.dp to accent else 1.dp to Color.White.copy(alpha = 0.18f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            // El fondo se dibuja al tamaño real: la tarjeta puede crecer con texto grande
            .drawBehind {
                if (isSplit) {
                    val mitad = size.height / 2f
                    drawRect(color = topColor, size = Size(size.width, mitad))
                    drawRect(
                        brush = Brush.verticalGradient(theme.bottomGradient.map { theme.color(it) }),
                        topLeft = Offset(0f, mitad),
                        size = Size(size.width, size.height - mitad)
                    )
                } else {
                    drawRect(brush = Brush.linearGradient(theme.gradient.map { theme.color(it) }))
                }
            }
            .border(borderWidth, borderColor, shape)
            .clickable(
                enabled = !preview,
                onClickLabel = if (preview) null else "Ver código QR",
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 148.dp).padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Cabecera: emisor y moneda
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = issuerName,
                    color = if (isSplit) topText else primary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Surface(color = accent.copy(alpha = 0.22f), shape = RoundedCornerShape(50.dp)) {
                    Text(
                        text = t.currency,
                        color = if (isSplit) topText else primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Número enmascarado: una línea, nunca se corta el final
            Text(
                text = maskedCardNumber(t.number),
                color = if (isSplit) bottomText else primary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Fila inferior: titular a la izquierda, acciones a la derecha.
            // El titular se lleva el espacio sobrante, así nunca tapa los botones.
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f).padding(end = 6.dp)) {
                    Text(
                        text = t.name.ifBlank { issuerName },
                        color = if (isSplit) bottomText else secondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val qualifier = t.qualifier
                    if (!qualifier.isNullOrBlank()) Text(
                        text = qualifier,
                        color = if (isSplit) bottomText else secondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!preview) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Ver QR",
                            color = accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val (favSrc, favMod) = pressFeedback("fav" to t.id)
                        TextButton(
                            onClick = onFav,
                            interactionSource = favSrc,
                            modifier = favMod.minimumInteractiveComponentSize(),
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text(
                                if (t.fav) "★" else "☆",
                                fontSize = 18.sp,
                                color = if (isSplit) bottomText else primary,
                                modifier = Modifier.semantics {
                                    contentDescription =
                                        if (t.fav) "Quitar de favoritas" else "Marcar como favorita"
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Muestra en miniatura de un estilo: sirve para elegirlo sin leer ids técnicos */
@Composable
fun ThemeSwatch(theme: VisualTheme, selected: Boolean, label: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val colors = if (theme.kind == "split_card")
        listOf(theme.color(theme.topColor)) + theme.bottomGradient.map { theme.color(it) }
    else theme.gradient.map { theme.color(it) }
    Surface(
        selected = selected,
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        ),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.heightIn(min = 44.dp).minimumInteractiveComponentSize().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val swatch = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp))
            Box(
                if (colors.size >= 2) swatch.background(Brush.linearGradient(colors))
                else swatch.background(colors.firstOrNull() ?: Color.Gray)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                label,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
