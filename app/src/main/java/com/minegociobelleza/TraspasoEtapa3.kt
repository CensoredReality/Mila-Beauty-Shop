package com.minegociobelleza
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
@Composable
internal fun Etapa3Traspaso(
  v: VistaPreviaTraspaso,
  hoy: String,
  aplicando: Boolean,
  error: String?,
  aplicarTasa: Boolean = false,
  onAplicarTasa: (Boolean) -> Unit = {},
  onUnir: () -> Unit,
  onReemplazar: () -> Unit
) {
  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
      .padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    Box(
      Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(SuperficieT)
        .border(1.dp, BordeT, RoundedCornerShape(22.dp))
    ) {
      Row(
        Modifier.fillMaxWidth().padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Box(
          Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(EsmeraldaSuaveT),
          contentAlignment = Alignment.Center
        ) {
          Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = EsmeraldaClaroT, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f)) {
          Text("Origen del paquete", fontSize = 12.sp, color = TextoSecT)
          Text(
            v.paquete.deviceName, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextoT,
            maxLines = 1, overflow = TextOverflow.Ellipsis
          )
          Text(
            SimpleDateFormat("dd/MM/yyyy · hh:mm a", Locale("es", "CU")).format(Date(v.paquete.exportedAt)),
            fontSize = 12.sp, color = TextoSecT,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
          )
        }
      }
    }
    // El paquete ya trae solo lo que el teléfono emisor eligió enviar
    if (v.paquete.sales.isNotEmpty()) {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MetricaT("${v.nuevas}", "Nuevas", "se añadirán a tu caja", true, Modifier.weight(1f))
        MetricaT("${v.duplicadas}", "Duplicadas", "ya existen en tu caja", false, Modifier.weight(1f))
      }
    }
    if (v.paquete.products.isNotEmpty()) {
      Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(SuperficieT)
          .border(1.dp, BordeT, RoundedCornerShape(18.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Column(Modifier.weight(1f)) {
          Text("Catálogo", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextoT)
          val cats = v.categoriasNuevas
          Text(
            listOfNotNull(
              when {
                v.productosNuevos == 0 -> null
                v.productosNuevos == 1 -> "1 producto nuevo"
                else -> "${v.productosNuevos} productos nuevos"
              },
              when {
                v.productosActualizados == 0 -> null
                v.productosActualizados == 1 -> "1 producto actualizado"
                else -> "${v.productosActualizados} productos actualizados"
              },
              if (cats.isEmpty()) null
              else "${cats.size} ${if (cats.size == 1) "categoría nueva" else "categorías nuevas"}"
            ).joinToString(" · ").ifEmpty { "Sin cambios en el catálogo" },
            fontSize = 12.sp, color = TextoSecT,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
          )
          if (cats.isNotEmpty()) {
            Text(
              cats.joinToString(", "), fontSize = 12.sp, color = EsmeraldaClaroT,
              maxLines = 2, overflow = TextOverflow.Ellipsis
            )
          }
        }
        Text(
          "${v.paquete.products.size}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = EsmeraldaClaroT,
          style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
      }
    }
    if (v.paquete.pedidos.isNotEmpty()) {
      Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(SuperficieT)
          .border(1.dp, BordeT, RoundedCornerShape(18.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Column(Modifier.weight(1f)) {
          Text("Pedidos pendientes", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextoT)
          Text(
            if (v.pedidosNuevos == 0) "No hay pedidos nuevos"
            else "${v.pedidosNuevos} ${if (v.pedidosNuevos == 1) "nuevo" else "nuevos"} · " +
              "${v.pedidosExistentes} ya ${if (v.pedidosExistentes == 1) "existe" else "existen"}",
            fontSize = 12.sp, color = TextoSecT,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
          )
        }
        Text(
          "${v.paquete.pedidos.size}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = EsmeraldaClaroT,
          style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
      }
    }
    if (v.paquete.clientes.isNotEmpty() || v.paquete.notas.isNotEmpty() || v.paquete.abonos.isNotEmpty() || v.paquete.cierres.isNotEmpty()) {
      Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(SuperficieT)
          .border(1.dp, BordeT, RoundedCornerShape(18.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Column(Modifier.weight(1f)) {
          Text("Otros datos", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextoT)
          val partes = mutableListOf<String>()
          if (v.paquete.clientes.isNotEmpty()) partes.add("${v.clientesNuevos} clientes nuevos de ${v.paquete.clientes.size}")
          if (v.paquete.notas.isNotEmpty()) partes.add("${v.notasNuevas} notas nuevas de ${v.paquete.notas.size}")
          if (v.paquete.abonos.isNotEmpty()) partes.add("${v.abonosNuevos} abonos nuevos de ${v.paquete.abonos.size}")
          if (v.paquete.cierres.isNotEmpty()) partes.add("${v.cierresNuevos} cierres nuevos de ${v.paquete.cierres.size}")
          Text(
            partes.joinToString(" · ").ifEmpty { "Sin cambios" },
            fontSize = 12.sp, color = TextoSecT,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
          )
        }
      }
    }
    val tasa = v.paquete.rate.trim()
    if (v.paquete.rate.isNotBlank()) {
      Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(SuperficieT)
          .border(1.dp, BordeT, RoundedCornerShape(18.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Column(Modifier.weight(1f)) {
          Text("Tasa", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextoT)
          Text(
            "Recibida: 1 USD = ${v.rateRecibida} CUP · Local: ${if (v.rateLocal.isBlank()) "—" else "1 USD = ${v.rateLocal} CUP"}",
            fontSize = 12.sp, color = TextoSecT,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
          )
          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = aplicarTasa, onCheckedChange = onAplicarTasa)
            Text("Aplicar tasa recibida al unir/reemplazar", fontSize = 12.sp, color = TextoSecT)
          }
        }
      }
    }
    if (v.dias.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("Por día", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextoSecT)
      val diasVisibles = v.dias.take(4)
      diasVisibles.forEachIndexed { i, d ->
        Row(
          Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column {
            Text(
              etiquetaDiaTraspaso(d.fecha, hoy), fontSize = 13.sp,
              color = TextoT, fontWeight = FontWeight.SemiBold
            )
            Text(
              "${d.cantidad} ${if (d.cantidad == 1) "venta" else "ventas"}",
              fontSize = 12.sp, color = TextoSecT,
              style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
          }
          Text(
            "${d.totalUsd.stripTrailingZeros().toPlainString()} USD",
            fontSize = 13.sp, color = TextoT, fontWeight = FontWeight.SemiBold,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
          )
        }
        if (i < diasVisibles.lastIndex) HorizontalDivider(color = BordeT)
      }
      if (v.dias.size > 4) Text("+ ${v.dias.size - 4} días más en el paquete", fontSize = 12.sp, color = TextoSecT)
    }
    if (v.pagos.isNotEmpty()) {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Por tarjeta / método", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextoSecT)
        Row(
          Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
          v.pagos.forEach { p ->
            Row(
              modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(SuperficieAltaT)
                .border(1.dp, BordeT, RoundedCornerShape(999.dp))
                .padding(horizontal = 10.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
              Text(p.etiqueta, fontSize = 12.sp, color = TextoT)
              Text(
                "· ${p.cantidad}", fontSize = 12.sp, color = EsmeraldaClaroT,
                fontWeight = FontWeight.Bold,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
              )
            }
          }
        }
      }
    }
    Spacer(Modifier.height(2.dp))
    BotonPrincipalT(
      text = if (aplicando) "Aplicando…" else "Unir sin perder mi caja",
      enabled = !aplicando,
      onClick = onUnir,
      modifier = Modifier.fillMaxWidth()
    )
    OutlinedButton(
      onClick = onReemplazar,
      enabled = !aplicando,
      shape = RoundedCornerShape(16.dp),
      border = BorderStroke(1.dp, BordeT),
      colors = ButtonDefaults.outlinedButtonColors(contentColor = TextoT),
      modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
    ) {
      Text(
        "Reemplazar caja actual (crea respaldo previo)",
        fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center
      )
    }
    error?.let { msg -> Text(msg, fontSize = 12.sp, color = ErrorT) }
    Text(
      "El paquete trae solo lo que el otro teléfono eligió enviar.\n\n" +
        "Unir: en ventas añade las nuevas y actualiza las que ya existen por su identificador; " +
        "en catálogo agrega los productos y categorías que no tienes y actualiza precios y nombres " +
        "de los que ya tienes; en pedidos suma los que faltan. Nada de lo tuyo se borra.\n\n" +
        "Reemplazar: cambia solo lo que trae el paquete; lo que no viene en el paquete queda igual. " +
        "Antes guarda un respaldo y lo borra al terminar. Si algo falla, tus datos quedan como estaban.\n\n" +
        "El traspaso ahora lleva clientes, notas, abonos y cierres además de ventas, catálogo y pedidos. " +
        "No lleva recordatorios, tarjetas ni ajustes: para pasar todo a un teléfono nuevo usa Copia de seguridad.",
      fontSize = 12.sp, color = TextoSecT, lineHeight = 16.sp
    )
    Spacer(Modifier.height(100.dp))
  }
}
