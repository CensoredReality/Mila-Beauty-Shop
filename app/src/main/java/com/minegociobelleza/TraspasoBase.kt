package com.minegociobelleza
import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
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
// Paleta oscura esmeralda del traspaso, alineada con VendíTheme (oscuro)
internal val FondoT = Color(0xFF080E0C)
internal val SuperficieT = Color(0xFF111C18)
internal val SuperficieAltaT = Color(0xFF17251F)
internal val SuperficieMasAltaT = Color(0xFF1D2E27)
internal val BordeT = Color(0xFF20352D)
internal val EsmeraldaT = Color(0xFF1E7B60)
internal val EsmeraldaSuaveT = Color(0xFF0F3B2E)
internal val EsmeraldaClaroT = Color(0xFF7EF0D4)
internal val TextoT = Color(0xFFE3EDE8)
internal val TextoSecT = Color(0xFFA4B8AF)
internal val AmbarT = Color(0xFFFFD37A)
internal val AmbarContT = Color(0xFF4A3410)
internal val ErrorT = Color(0xFFFFB4AB)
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
  if (res.pedidos > 0) partes.add("${res.pedidos} ${if (res.pedidos == 1) "pedido" else "pedidos"}")
  return "Se unió: " + partes.joinToString(", ") + "."
}
