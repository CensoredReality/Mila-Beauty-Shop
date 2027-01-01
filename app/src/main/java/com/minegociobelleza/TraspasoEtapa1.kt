package com.minegociobelleza
import android.net.wifi.p2p.WifiP2pDevice
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
@Composable
internal fun Etapa1Traspaso(
  rol: RolTraspaso,
  onRol: (RolTraspaso) -> Unit,
  alcance: AlcanceTraspaso,
  onAlcance: (AlcanceTraspaso) -> Unit,
  seleccion: SeleccionTraspaso,
  onSeleccion: (SeleccionTraspaso) -> Unit,
  ventasDetectadas: Int,
  metodo: MetodoTraspaso,
  onMetodo: (MetodoTraspaso) -> Unit,
  codigo: String,
  onCodigo: (String) -> Unit,
  onCopiar: () -> Unit,
  estadoTexto: String,
  error: String?,
  buscando: Boolean,
  esperando: Boolean,
  trabajando: Boolean,
  qr: ImageBitmap?,
  dispositivos: List<WifiP2pDevice>,
  onConectar: (WifiP2pDevice) -> Unit,
  onAccionPrincipal: () -> Unit,
  onCancelar: () -> Unit
) {
  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
      .padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    GuiaTraspaso()
    Text("¿Qué quieres hacer?", fontSize = 13.sp, color = TextoSecT)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      TarjetaRol(
        "Enviar caja", "Comparte ventas, catálogo y pedidos", Icons.Default.Send,
        rol == RolTraspaso.ENVIAR, { onRol(RolTraspaso.ENVIAR) }, Modifier.weight(1f)
      )
      TarjetaRol(
        "Recibir caja", "Suma ventas, catálogo y pedidos", Icons.Default.Download,
        rol == RolTraspaso.RECIBIR, { onRol(RolTraspaso.RECIBIR) }, Modifier.weight(1f)
      )
    }
    // El emisor decide qué información va en el paquete; lo que no elige no sale del teléfono
    if (rol == RolTraspaso.ENVIAR) {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("¿Qué quieres enviar?", fontSize = 12.sp, color = TextoSecT, fontWeight = FontWeight.SemiBold)
        Row(
          Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
          SeleccionTraspaso.values().forEach { s ->
            CapsulaT(s.etiqueta, seleccion == s, { onSeleccion(s) })
          }
        }
      }
      if (incluyeVentas(seleccion)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Alcance", fontSize = 12.sp, color = TextoSecT, fontWeight = FontWeight.SemiBold)
          Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            AlcanceTraspaso.values().forEach { a ->
              CapsulaT(a.etiqueta, alcance == a, { onAlcance(a) })
            }
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(EsmeraldaClaroT))
            Text(
              "$ventasDetectadas ${if (ventasDetectadas == 1) "venta detectada" else "ventas detectadas"}",
              fontSize = 12.sp, color = TextoT,
              style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
          }
        }
      }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("Método de enlace", fontSize = 12.sp, color = TextoSecT, fontWeight = FontWeight.SemiBold)
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MetodoTraspaso.values().forEach { m ->
          CapsulaT(m.etiqueta, metodo == m, { onMetodo(m) }, Modifier.weight(1f))
        }
      }
    }
    Box(
      Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(SuperficieT)
        .border(1.dp, BordeT, RoundedCornerShape(24.dp))
    ) {
      Column(
        Modifier.fillMaxWidth().padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Box(contentAlignment = Alignment.Center) {
          RadarCircular(activo = buscando || esperando)
          Box(
            Modifier.size(54.dp).clip(CircleShape)
              .background(if (buscando || esperando) EsmeraldaT else SuperficieAltaT),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              if (rol == RolTraspaso.ENVIAR) Icons.Default.Send else Icons.Default.Download,
              contentDescription = null,
              tint = if (buscando || esperando) Color.White else TextoSecT,
              modifier = Modifier.size(24.dp)
            )
          }
        }
        Text(
          estadoTexto, fontSize = 13.sp,
          color = if (error != null) ErrorT else TextoT, textAlign = TextAlign.Center,
          modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
        if (rol == RolTraspaso.ENVIAR) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Código de enlace", fontSize = 12.sp, color = TextoSecT)
            Row(
              modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(SuperficieAltaT)
                .border(1.dp, BordeT, RoundedCornerShape(999.dp))
                .clickable(onClickLabel = "Copiar código") { onCopiar() }
                .heightIn(min = 40.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              Text(
                codigo, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = EsmeraldaClaroT,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
              )
              Icon(
                Icons.Default.ContentCopy, contentDescription = "Copiar código",
                tint = TextoSecT, modifier = Modifier.size(13.dp)
              )
            }
          }
        } else {
          // El receptor escribe el código que ve en el otro teléfono (o sale solo del QR)
          if (metodo == MetodoTraspaso.P2P) {
            OutlinedTextField(
              value = codigo,
              onValueChange = { onCodigo(it) },
              label = { Text("Código del otro teléfono") },
              placeholder = { Text("Ejemplo: K7M2QX") },
              singleLine = true,
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.fillMaxWidth()
            )
          } else {
            Text(
              "El código se lee solo al escanear el QR del otro teléfono.",
              fontSize = 12.sp, color = TextoSecT, textAlign = TextAlign.Center
            )
          }
        }
        qr?.let { bmp ->
          Box(Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White).padding(10.dp)) {
            Image(bitmap = bmp, contentDescription = "Código QR de enlace", modifier = Modifier.size(190.dp))
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Icon(Icons.Default.WifiOff, contentDescription = null, tint = TextoSecT, modifier = Modifier.size(15.dp))
          Text("No requiere internet ni datos móviles.", fontSize = 12.sp, color = TextoSecT, textAlign = TextAlign.Center)
        }
      }
    }
    if (dispositivos.isNotEmpty() && rol == RolTraspaso.RECIBIR && !esperando) {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Dispositivos cercanos", fontSize = 12.sp, color = TextoSecT, fontWeight = FontWeight.SemiBold)
        dispositivos.forEach { d ->
          Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
              .background(SuperficieT).border(1.dp, BordeT, RoundedCornerShape(16.dp))
              .clickable { onConectar(d) }
              .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = EsmeraldaClaroT, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f)) {
              Text(
                d.deviceName ?: "Dispositivo", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                color = TextoT, maxLines = 1, overflow = TextOverflow.Ellipsis
              )
              Text("Toca para conectar", fontSize = 12.sp, color = TextoSecT)
            }
          }
        }
      }
    }
    Spacer(Modifier.height(2.dp))
    if (esperando || buscando) {
      OutlinedButton(
        onClick = onCancelar,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, BordeT),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorT),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
      ) { Text("Cancelar", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
    } else {
      BotonPrincipalT(
        text = when {
          rol == RolTraspaso.ENVIAR ->
            if (metodo == MetodoTraspaso.QR) "Generar código QR y esperar" else "Buscar dispositivo y enviar"
          metodo == MetodoTraspaso.QR -> "Escanear código QR"
          else -> "Buscar dispositivos cercanos"
        },
        enabled = !trabajando && !(rol == RolTraspaso.RECIBIR && metodo == MetodoTraspaso.P2P && codigo.length < 6),
        onClick = onAccionPrincipal,
        modifier = Modifier.fillMaxWidth()
      )
    }
    Spacer(Modifier.height(100.dp))
  }
}

/**
 * Guía corta del traspaso: se abre con un toque y no ocupa espacio fijo.
 * El traspaso no es una acción diaria; sin guía el usuario puede abandonarlo.
 */
@Composable
private fun GuiaTraspaso() {
  var abierta by remember { mutableStateOf(false) }
  Column(
    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
      .background(SuperficieT).border(1.dp, BordeT, RoundedCornerShape(16.dp))
      .clickable { abierta = !abierta }
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        "¿Cómo funciona el traspaso?",
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = TextoT,
        modifier = Modifier.weight(1f)
      )
      Text(
        if (abierta) "Ocultar" else "Ver guía",
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = EsmeraldaClaroT
      )
    }
    if (abierta) {
      PasoGuia("1", "Pon los dos teléfonos uno al lado del otro.")
      PasoGuia("2", "En el teléfono que envía elige «Enviar caja» y qué quieres mandar. En el otro, «Recibir caja».")
      PasoGuia("3", "Toca el botón de abajo y acepta los permisos de Wi-Fi cercano.")
      PasoGuia("4", "Escribe en el teléfono que recibe el código de 6 caracteres que muestra el que envía, o escanea su QR.")
      Text(
        "Solo viaja lo que el teléfono que envía eligió: ventas, catálogo o pedidos. Lo demás no se copia. " +
          "Al unir, el catálogo agrega productos nuevos y actualiza precios y nombres de los que ya tienes. " +
          "Si eliges reemplazar, solo se cambia lo que trae el paquete y antes se guarda un respaldo. " +
          "El traspaso no lleva clientes, notas, recordatorios, tarjetas ni ajustes: para pasar todo a un teléfono nuevo usa Copia de seguridad.",
        fontSize = 12.sp,
        lineHeight = 15.sp,
        color = TextoSecT
      )
    } else {
      Text(
        "Cuatro pasos. No hace falta internet.",
        fontSize = 12.sp,
        color = TextoSecT
      )
    }
  }
}

@Composable
private fun PasoGuia(numero: String, texto: String) {
  Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Box(
      Modifier.size(18.dp).clip(CircleShape).background(EsmeraldaT),
      contentAlignment = Alignment.Center
    ) {
      Text(numero, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
    Text(texto, fontSize = 12.sp, lineHeight = 16.sp, color = TextoT, modifier = Modifier.weight(1f))
  }
}
