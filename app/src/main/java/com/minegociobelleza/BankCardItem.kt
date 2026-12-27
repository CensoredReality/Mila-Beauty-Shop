package com.minegociobelleza

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun BankCardItem(t: Tarjeta, catalog: CardCatalog, onClick: () -> Unit, onFav: () -> Unit, modifier: Modifier = Modifier) {
    val theme = catalog.themes.getOrElse(t.themeId) { catalog.themes["vendi_emerald_neutral"]!! }
    val shape = RoundedCornerShape(20.dp)
    val primary = theme.color(theme.textPrimary)
    val secondary = theme.color(theme.textSecondary)
    val accent = theme.color(theme.accent)
    val issuerName = t.issuer?.let { catalog.issuers[it]?.name } ?: t.bank.ifBlank { "Tarjeta" }
    val (borderWidth, borderColor) = if (theme.kind == "light_card")
        1.5.dp to theme.color(theme.accent) else 1.dp to Color.White.copy(alpha = 0.18f)
    val border = Modifier.border(borderWidth, borderColor, shape)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 148.dp)
            .clip(shape)
            .then(border)
            .clickable(onClick = onClick)
    ) {
        // Background
        if (theme.kind == "split_card") {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().weight(1f).background(theme.color(theme.topColor)))
                Box(Modifier.fillMaxWidth().weight(1f).background(
                    Brush.verticalGradient(theme.bottomGradient.map { theme.color(it) })
                ))
            }
        } else {
            Box(Modifier.fillMaxSize().background(
                Brush.linearGradient(theme.gradient.map { theme.color(it) })
            ))
        }

        Column(
            Modifier.fillMaxSize().padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = issuerName,
                        color = if (theme.kind == "split_card") theme.color(theme.topText) else primary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 1
                    )
                }
                Surface(
                    color = accent.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(50.dp)
                ) {
                    Text(
                        text = t.currency,
                        color = if (theme.kind == "split_card") theme.color(theme.topText) else primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Number
            Text(
                text = "•••• •••• •••• ${t.number.takeLast(4)}",
                color = if (theme.kind == "split_card") theme.color(theme.bottomText) else primary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                maxLines = 1
            )

            // Footer
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = t.name.ifBlank { issuerName },
                        color = if (theme.kind == "split_card") theme.color(theme.bottomText) else secondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!t.qualifier.isNullOrBlank()) Text(
                        text = t.qualifier!!,
                        color = if (theme.kind == "split_card") theme.color(theme.bottomText) else secondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Ver QR",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    val (favSrc, favMod) = pressFeedback("fav" to t.id)
                    TextButton(
                        onClick = onFav,
                        interactionSource = favSrc,
                        modifier = Modifier.size(40.dp).then(favMod),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text(
                            if (t.fav) "★" else "☆",
                            fontSize = 20.sp,
                            color = if (theme.kind == "split_card") theme.color(theme.bottomText) else primary,
                            modifier = Modifier.semantics {
                                contentDescription = if (t.fav) "Quitar de favoritas" else "Marcar como favorita"
                            }
                        )
                    }
                }
            }
        }
    }
}
