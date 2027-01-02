package com.minegociobelleza
import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Job
import java.net.ServerSocket
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Locale
internal const val PUERTO_TRASPASO = 47821
internal const val MAX_BYTES_TRASPASO = 50_000_000
// Paleta del traspaso tomada del tema: cambia con el modo claro y oscuro.
// Son getters de composición, así que deben leerse dentro de un @Composable.
internal val FondoT: Color
  @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.background
internal val SuperficieT: Color
  @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surface
internal val SuperficieAltaT: Color
  @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerHigh
internal val SuperficieMasAltaT: Color
  @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerHighest
internal val BordeT: Color
  @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant
internal val EsmeraldaT: Color
  @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
internal val EsmeraldaSuaveT: Color
  @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primaryContainer
internal val EsmeraldaClaroT: Color
  @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.secondary
internal val TextoT: Color
  @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurface
internal val TextoSecT: Color
  @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant
internal val AmbarT: Color
  @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.tertiary
internal val AmbarContT: Color
  @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.tertiaryContainer
internal val ErrorT: Color
  @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.error
internal data class ProgresoTransferencia(
  val porcentaje: Int = 0,
  val enviados: Long = 0L,
  val total: Long = 0L,
  val velocidadBps: Long = 0L,
  val dispositivo: String = "",
  val paquete: String = "",
  val enlace: String = "Wi-Fi Direct",
  val completa: Boolean = false
)
internal class RecursosTransferencia {
  var job: Job? = null
  var servidor: ServerSocket? = null
  var socket: Socket? = null
}
internal fun nuevoCodigoEnlace(): String {
  val letras = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
  return (1..6).map { letras.random() }.joinToString("")
}

/** Deja el código en mayúsculas y sin caracteres raros; máximo 6 */
internal fun limpiarCodigoEnlace(texto: String): String =
  texto.trim().uppercase(Locale.ROOT).filter { it in 'A'..'Z' || it in '0'..'9' }.take(6)

/** Compara dos códigos de enlace sin importar mayúsculas ni espacios */
internal fun codigoCoincide(esperado: String, recibido: String): Boolean {
  val a = limpiarCodigoEnlace(esperado)
  val b = limpiarCodigoEnlace(recibido)
  return a.isNotEmpty() && a == b
}
internal fun permisosRequeridos(metodo: MetodoTraspaso, rol: RolTraspaso): List<String> {
  val lista = mutableListOf<String>()
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) lista.add(Manifest.permission.NEARBY_WIFI_DEVICES)
  else lista.add(Manifest.permission.ACCESS_FINE_LOCATION)
  if (rol == RolTraspaso.RECIBIR && metodo == MetodoTraspaso.QR) lista.add(Manifest.permission.CAMERA)
  return lista
}
internal fun formatoBytes(b: Long): String = when {
  b >= 1_048_576L -> String.format(Locale.US, "%.2f MB", b / 1_048_576.0)
  b >= 1024L -> String.format(Locale.US, "%.1f KB", b / 1024.0)
  else -> "$b B"
}
internal fun formatoVelocidad(bps: Long): String = String.format(Locale.US, "%.2f MB/s", bps / 1_048_576.0)
internal fun velocidadBps(bytes: Long, inicioNanos: Long): Long {
  val segundos = ((System.nanoTime() - inicioNanos) / 1_000_000_000.0).coerceAtLeast(0.001)
  return (bytes / segundos).toLong()
}
internal fun generarQrBitmap(texto: String, tamano: Int = 640): ImageBitmap? = runCatching {
  val pistas = mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.CHARACTER_SET to "UTF-8")
  val matriz = QRCodeWriter().encode(texto, BarcodeFormat.QR_CODE, tamano, tamano, pistas)
  val bitmap = Bitmap.createBitmap(tamano, tamano, Bitmap.Config.ARGB_8888)
  for (x in 0 until tamano) {
    for (y in 0 until tamano) {
      bitmap.setPixel(x, y, if (matriz[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
    }
  }
  bitmap.asImageBitmap()
}.getOrNull()
internal fun parsearQrTraspaso(texto: String): Pair<String, String>? = runCatching {
  val uri = Uri.parse(texto)
  if (uri.scheme != "vendi" || uri.host != "traspaso") return null
  val c = uri.getQueryParameter("codigo")?.takeIf { it.isNotBlank() } ?: return null
  val d = uri.getQueryParameter("dispositivo").orEmpty()
  c to d
}.getOrNull()
internal fun etiquetaDiaTraspaso(fecha: String, hoy: String): String {
  if (fecha == hoy) return "Hoy · ${fecha.split("-").reversed().joinToString("/")}"
  val parsed = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(fecha) }.getOrNull() ?: return fecha
  return SimpleDateFormat("EEE d MMM", Locale("es", "CU")).format(parsed).replaceFirstChar { it.uppercase() }
}
internal fun nombreDispositivoSeguro(context: Context): String = nombreDispositivo()
internal fun resumenPaqueteTraspaso(p: PaqueteTraspaso): String = buildList {
  if (p.sales.isNotEmpty()) add(
    "${p.sales.size} ${if (p.sales.size == 1) "venta" else "ventas"} · " +
      "${p.rangeFrom.ifBlank { "Todo" }} → ${p.rangeTo}"
  )
  if (p.products.isNotEmpty()) add("Catálogo (${p.products.size})")
  if (p.pedidos.isNotEmpty()) add("${p.pedidos.size} ${if (p.pedidos.size == 1) "pedido" else "pedidos"}")
}.joinToString(" · ")
internal fun textoUnionTraspaso(res: ResultadoTraspaso): String {
  if (res.vacio) return "No había nada nuevo que unir en lo elegido."
  val partes = mutableListOf<String>()
  if (res.ventas > 0) {
    val act = if (res.ventasActualizadas == 0) "" else
      " (${res.ventasActualizadas} ${if (res.ventasActualizadas == 1) "actualizada" else "actualizadas"})"
    partes.add("${res.ventas} ${if (res.ventas == 1) "venta nueva" else "ventas nuevas"}$act")
  } else if (res.ventasActualizadas > 0) {
    partes.add("${res.ventasActualizadas} ${if (res.ventasActualizadas == 1) "venta actualizada" else "ventas actualizadas"}")
  }
  if (res.productos > 0) {
    val extra = if (res.categorias.isEmpty()) "" else
      " (${res.categorias.size} ${if (res.categorias.size == 1) "categoría nueva" else "categorías nuevas"})"
    partes.add("${res.productos} ${if (res.productos == 1) "producto" else "productos"} de catálogo$extra")
  }
  if (res.productosActualizados > 0) {
    partes.add("${res.productosActualizados} ${if (res.productosActualizados == 1) "producto actualizado" else "productos actualizados"}")
  }
  if (res.pedidos > 0) partes.add("${res.pedidos} ${if (res.pedidos == 1) "pedido" else "pedidos"}")
  if (res.clientes > 0) partes.add("${res.clientes} ${if (res.clientes == 1) "cliente" else "clientes"}")
  if (res.notas > 0) partes.add("${res.notas} ${if (res.notas == 1) "nota" else "notas"}")
  if (res.abonos > 0) partes.add("${res.abonos} ${if (res.abonos == 1) "abono" else "abonos"}")
  if (res.cierres > 0) partes.add("${res.cierres} ${if (res.cierres == 1) "cierre" else "cierres"}")
  if (res.ventasPreservadas > 0) partes.add("${res.ventasPreservadas} ${if (res.ventasPreservadas == 1) "venta preservada" else "ventas preservadas"} (con abonos)")
  return "Se unió: " + partes.joinToString(", ") + "."
}
/** Texto para confirmar un reemplazo: dice exactamente qué partes se cambian y cuáles quedan igual */
internal fun textoConfirmarReemplazo(p: PaqueteTraspaso): String {
  val partes = buildList {
    if (p.sales.isNotEmpty()) add("ventas (${p.sales.size})")
    if (p.products.isNotEmpty()) add("catálogo (${p.products.size} productos)")
    if (p.pedidos.isNotEmpty()) add("pedidos (${p.pedidos.size})")
    if (p.clientes.isNotEmpty()) add("clientes (${p.clientes.size})")
    if (p.notas.isNotEmpty()) add("notas (${p.notas.size})")
    if (p.abonos.isNotEmpty()) add("abonos (${p.abonos.size})")
    if (p.cierres.isNotEmpty()) add("cierres (${p.cierres.size})")
  }
  val cambia = if (partes.isEmpty()) "El paquete no trae datos" else "Se cambiará solo: " + partes.joinToString(", ")
  return "$cambia.\n\n" +
    "Lo que ya tienes y no viene en el paquete queda igual.\n\n" +
    "Antes se guarda un respaldo de tus ventas, catálogo, pedidos, clientes, notas, abonos y cierres. Si algo falla, todo queda como estaba."
}
