package com.minegociobelleza
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.provider.Settings
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
/** Traspaso rápido sin conexión: paquete de caja, vista previa y fusión. */
const val PREFS_VENDI = "belleza_prefs"
const val CLAVE_ULTIMO_CORTE = "ultimo_corte_ts"
const val CLAVE_DISPOSITIVO = "traspaso_device_id"
/** Clave antigua de preferencias; el respaldo ahora vive en un archivo privado */
private const val CLAVE_RESPALDO_VIEJA = "traspaso_respaldo_previo"
private const val ARCHIVO_RESPALDO = "respaldo-previo.json"

/** Archivo privado con el respaldo previo a un reemplazo de caja */
internal fun archivoRespaldoTraspaso(context: Context): File =
  File(File(context.filesDir, "traspaso").apply { mkdirs() }, ARCHIVO_RESPALDO)
private const val APP_PAQUETE = "VendiTraspaso"
private const val SCHEMA_PAQUETE = 2
private const val MAX_BYTES_PAQUETE = 50_000_000
enum class AlcanceTraspaso(val etiqueta: String) {
  ULTIMO_CORTE("Desde último corte"),
  HOY("Hoy"),
  TODO("Todo")
}
enum class MetodoTraspaso(val etiqueta: String) {
  P2P("Directo P2P"),
  QR("Por código QR")
}
enum class RolTraspaso {
  ENVIAR, RECIBIR
}
/** Qué parte del paquete se aplica en el teléfono receptor */
enum class SeleccionTraspaso(val etiqueta: String) {
  TODO("Todo"),
  VENTAS("Solo ventas"),
  CATALOGO("Solo catálogo"),
  PEDIDOS("Solo pedidos")
}
fun incluyeVentas(s: SeleccionTraspaso): Boolean =
  s == SeleccionTraspaso.TODO || s == SeleccionTraspaso.VENTAS
fun incluyeCatalogo(s: SeleccionTraspaso): Boolean =
  s == SeleccionTraspaso.TODO || s == SeleccionTraspaso.CATALOGO
fun incluyePedidos(s: SeleccionTraspaso): Boolean =
  s == SeleccionTraspaso.TODO || s == SeleccionTraspaso.PEDIDOS
/** Al reemplazar solo se cambia una parte si el paquete realmente la trae; si viene vacía, no se borra nada */
fun seReemplazanVentas(s: SeleccionTraspaso, p: PaqueteTraspaso): Boolean =
  incluyeVentas(s) && p.sales.isNotEmpty()
fun seReemplazaCatalogo(s: SeleccionTraspaso, p: PaqueteTraspaso): Boolean =
  incluyeCatalogo(s) && p.products.isNotEmpty()
fun seReemplazanPedidos(s: SeleccionTraspaso, p: PaqueteTraspaso): Boolean =
  incluyePedidos(s) && p.pedidos.isNotEmpty()
/** Caja empaquetada para viajar de un teléfono a otro */
data class PaqueteTraspaso(
  val deviceId: String,
  val deviceName: String,
  val exportedAt: Long,
  val rangeFrom: String,
  val rangeTo: String,
  val rate: String,
  val sales: List<LocalSale>,
  val products: List<Product> = emptyList(),
  val pedidos: List<Pedido> = emptyList()
)
data class ResumenDia(
  val fecha: String,
  val cantidad: Int,
  val totalUsd: BigDecimal
)
data class ResumenPago(
  val etiqueta: String,
  val cantidad: Int
)
/** Todo lo que se muestra en la etapa 3 antes de tocar Room */
data class VistaPreviaTraspaso(
  val paquete: PaqueteTraspaso,
  val nuevas: Int,
  val duplicadas: Int,
  val dias: List<ResumenDia>,
  val pagos: List<ResumenPago>,
  val totalUsd: BigDecimal,
  val productosNuevos: Int = 0,
  val productosExistentes: Int = 0,
  val productosActualizados: Int = 0,
  val categoriasNuevas: List<String> = emptyList(),
  val pedidosNuevos: Int = 0,
  val pedidosExistentes: Int = 0
)
/** Cuánto se aplicó de cada tipo al unir el paquete */
data class ResultadoTraspaso(
  val ventas: Int = 0,
  val productos: Int = 0,
  val categorias: List<String> = emptyList(),
  val pedidos: Int = 0,
  val ventasActualizadas: Int = 0,
  val productosActualizados: Int = 0
) {
  val vacio: Boolean
    get() = ventas == 0 && ventasActualizadas == 0 && productos == 0 &&
      productosActualizados == 0 && pedidos == 0
}
fun hoyKey(fecha: Date = Date()): String =
  SimpleDateFormat("yyyy-MM-dd", Locale.US).format(fecha)
/** Ventas que entran en el alcance elegido al enviar */
fun ventasParaAlcance(
  sales: List<LocalSale>,
  alcance: AlcanceTraspaso,
  corteTs: Long = 0L,
  hoy: String = hoyKey()
): List<LocalSale> = when (alcance) {
  AlcanceTraspaso.TODO -> sales
  AlcanceTraspaso.HOY -> sales.filter { it.dateKey == hoy }
  AlcanceTraspaso.ULTIMO_CORTE ->
    if (corteTs > 0L) sales.filter { it.id > corteTs }
    else sales.filter { it.dateKey == hoy }
}
fun dispositivoId(context: Context): String {
  val prefs = Demo.prefs(context)
  val guardado = prefs.getString(CLAVE_DISPOSITIVO, null)
  if (!guardado.isNullOrBlank()) return guardado
  val id = runCatching {
    Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
  }.getOrNull()?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
  prefs.edit().putString(CLAVE_DISPOSITIVO, id).apply()
  return id
}
fun nombreDispositivo(): String =
  Build.MODEL?.takeIf { it.isNotBlank() } ?: "Teléfono"
/** Productos que el receptor no tiene: por id y también por categoría + nombre */
fun productosFaltantes(products: List<Product>, actuales: List<Product>): List<Product> {
  val ids = actuales.map { it.id }.toSet()
  val claves = actuales.map { claveProducto(it) }.toSet()
  return products
    .filter { it.id !in ids && claveProducto(it) !in claves }
    .distinctBy { claveProducto(it) }
    .distinctBy { it.id }
}
private fun claveProducto(p: Product): String =
  p.category.trim().lowercase(Locale.ROOT) + "|" + p.name.trim().lowercase(Locale.ROOT)

/** Cambios que produce unir catálogo: productos nuevos y productos que ya existen con datos distintos */
data class CambiosCatalogo(
  val insertar: List<Product>,
  val actualizar: List<Product>
)
/**
 * Compara el catálogo que llega con el del teléfono. Un producto se reconoce por su id o por
 * categoría + nombre. Si ya existe y cambió el precio, el nombre o la categoría, se actualiza
 * conservando su id; si no existe, se agrega.
 */
fun cambiosCatalogo(products: List<Product>, actuales: List<Product>): CambiosCatalogo {
  val porId = actuales.associateBy { it.id }
  val porClave = actuales.associateBy { claveProducto(it) }
  val insertar = mutableListOf<Product>()
  val actualizar = mutableListOf<Product>()
  val entrantes = products.distinctBy { claveProducto(it) }.distinctBy { it.id }
  entrantes.forEach { p ->
    val actual = porId[p.id] ?: porClave[claveProducto(p)]
    if (actual == null) {
      insertar.add(p)
    } else {
      val conIdActual = p.copy(id = actual.id)
      if (conIdActual != actual) actualizar.add(conIdActual)
    }
  }
  return CambiosCatalogo(insertar, actualizar)
}
/** Pedidos que el receptor no tiene, por su identificador */
fun pedidosFaltantes(pedidos: List<Pedido>, actuales: List<Pedido>): List<Pedido> {
  val ids = actuales.map { it.id }.toSet()
  return pedidos.filter { it.id !in ids }.distinctBy { it.id }
}
/** Categorías que aparecen por primera vez con los productos faltantes */
fun categoriasFaltantes(productosFaltantes: List<Product>, actuales: List<Product>): List<String> {
  val conocidas = actuales.map { it.category.trim().lowercase(Locale.ROOT) }.toSet()
  val resultado = mutableListOf<String>()
  val vistas = mutableSetOf<String>()
  productosFaltantes.forEach { p ->
    val nombre = p.category.trim()
    val clave = nombre.lowercase(Locale.ROOT)
    if (nombre.isNotBlank() && clave !in conocidas && vistas.add(clave)) resultado.add(nombre)
  }
  return resultado
}
/**
 * Lee la caja actual y la empaqueta según el alcance y lo que el emisor elija enviar.
 * Lo que no se elige no entra al paquete: el otro teléfono nunca lo recibe.
 */
suspend fun crearPaqueteTraspaso(
  context: Context,
  alcance: AlcanceTraspaso,
  seleccion: SeleccionTraspaso = SeleccionTraspaso.TODO
): PaqueteTraspaso =
  withContext(Dispatchers.IO) {
    val prefs = Demo.prefs(context)
    val hoy = hoyKey()
    val corte = prefs.getLong(CLAVE_ULTIMO_CORTE, 0L)
    val db = AppDatabase.get(context)
    val enviarVentas = incluyeVentas(seleccion)
    val todas = if (enviarVentas) db.sales().all() else emptyList()
    val ventas = if (enviarVentas) ventasParaAlcance(todas, alcance, corte, hoy) else emptyList()
    val desde = when (alcance) {
      AlcanceTraspaso.TODO -> ""
      AlcanceTraspaso.HOY -> hoy
      AlcanceTraspaso.ULTIMO_CORTE ->
        if (corte > 0L) SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(corte)) else hoy
    }
    PaqueteTraspaso(
      deviceId = dispositivoId(context),
      deviceName = nombreDispositivo(),
      exportedAt = System.currentTimeMillis(),
      rangeFrom = if (enviarVentas) desde else "",
      rangeTo = if (enviarVentas) hoy else "",
      rate = if (enviarVentas) prefs.getString("rate", "") ?: "" else "",
      sales = ventas,
      products = if (incluyeCatalogo(seleccion)) db.products().all() else emptyList(),
      pedidos = if (incluyePedidos(seleccion)) db.pedidos().all() else emptyList()
    )
  }
fun sha256Texto(texto: String): String {
  val digest = MessageDigest.getInstance("SHA-256").digest(texto.toByteArray(Charsets.UTF_8))
  return digest.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
}
private fun huellaPaquete(deviceId: String, exportedAt: Long, salesJson: String, extra: String = ""): String =
  sha256Texto("$deviceId|$exportedAt|$salesJson$extra")
fun paqueteAJson(paquete: PaqueteTraspaso): String {
  val salesJson = salesToJson(paquete.sales)
  val productsJson = productsToJson(paquete.products)
  val pedidosJson = pedidosToJson(paquete.pedidos)
  return JSONObject().apply {
    put("app", APP_PAQUETE)
    put("schema", SCHEMA_PAQUETE)
    put("deviceId", paquete.deviceId)
    put("deviceName", paquete.deviceName)
    put("exportedAt", paquete.exportedAt)
    put("rangeFrom", paquete.rangeFrom)
    put("rangeTo", paquete.rangeTo)
    put("rate", paquete.rate)
    put("sales", salesJson)
    put("products", productsJson)
    put("pedidos", pedidosJson)
    put(
      "checksum",
      huellaPaquete(paquete.deviceId, paquete.exportedAt, salesJson.toString(), "|$productsJson|$pedidosJson")
    )
  }.toString()
}
/** Abre un paquete y comprueba que llegó completo y sin daños */
fun leerPaqueteJson(texto: String): PaqueteTraspaso {
  val o = JSONObject(texto)
  require(o.optString("app") == APP_PAQUETE) { "El paquete no es de Vendí" }
  val salesJson = o.getJSONArray("sales")
  val productsArr = o.optJSONArray("products")
  val pedidosArr = o.optJSONArray("pedidos")
  val deviceId = o.optString("deviceId")
  val exportedAt = o.optLong("exportedAt")
  // Los paquetes de la versión anterior no traen catálogo ni pedidos
  val esperada = if (o.optInt("schema", 1) >= 2) {
    huellaPaquete(
      deviceId, exportedAt, salesJson.toString(),
      "|${productsArr?.toString() ?: "[]"}|${pedidosArr?.toString() ?: "[]"}"
    )
  } else {
    huellaPaquete(deviceId, exportedAt, salesJson.toString())
  }
  require(esperada == o.optString("checksum")) {
    "El paquete llegó dañado"
  }
  return PaqueteTraspaso(
    deviceId = deviceId,
    deviceName = o.optString("deviceName").ifBlank { "Teléfono" },
    exportedAt = exportedAt,
    rangeFrom = o.optString("rangeFrom"),
    rangeTo = o.optString("rangeTo"),
    rate = o.optString("rate"),
    sales = salesFromJson(salesJson),
    products = productsArr?.let { productsFromJson(it) } ?: emptyList(),
    pedidos = pedidosArr?.let { pedidosFromJson(it) } ?: emptyList()
  )
}
fun comprimirTexto(texto: String): ByteArray {
  val bos = ByteArrayOutputStream()
  GZIPOutputStream(bos).use { it.write(texto.toByteArray(Charsets.UTF_8)) }
  return bos.toByteArray()
}
fun descomprimirTexto(bytes: ByteArray): String {
  require(bytes.size in 1..MAX_BYTES_PAQUETE) { "Paquete fuera de rango" }
  // Lee por partes y corta si el resultado supera el máximo: un paquete pequeño
  // podría descomprimirse a algo enorme y llenar la memoria del teléfono.
  GZIPInputStream(ByteArrayInputStream(bytes)).use { entrada ->
    val salida = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
      val n = entrada.read(buffer)
      if (n < 0) break
      require(salida.size() + n <= MAX_BYTES_PAQUETE) { "Paquete fuera de rango" }
      salida.write(buffer, 0, n)
    }
    return salida.toString(Charsets.UTF_8)
  }
}
/** Etiqueta corta del método de cobro o tarjeta usada en la venta */
fun etiquetaPago(s: LocalSale): String {
  val vias = listOf(s.viaUsd, s.viaCup, s.viaOther).filter { it.isNotBlank() }
  val tarjetas = vias.filter { it != "Transferencia" }.distinct()
  if (tarjetas.isNotEmpty()) return "Tarjeta " + tarjetas.joinToString(" / ")
  if (vias.any { it == "Transferencia" }) return "Transferencia"
  return "Efectivo"
}
/** Calcula nuevas/duplicadas, días, métodos y faltantes sin modificar la base de datos */
fun calcularVistaPrevia(
  paquete: PaqueteTraspaso,
  idsExistentes: Set<Long>,
  productosExistentes: List<Product> = emptyList(),
  pedidosExistentes: List<Pedido> = emptyList()
): VistaPreviaTraspaso {
  val nuevas = paquete.sales.count { it.id !in idsExistentes }
  val duplicadas = paquete.sales.size - nuevas
  val dias = paquete.sales
    .groupBy { it.dateKey }
    .toSortedMap(compareByDescending { it })
    .map { (fecha, lista) ->
      val total = lista.fold(BigDecimal.ZERO) { acc, s ->
        acc.add(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO)
      }
      ResumenDia(fecha, lista.size, total.setScale(2, RoundingMode.HALF_UP))
    }
  val pagos = paquete.sales
    .groupingBy { etiquetaPago(it) }
    .eachCount()
    .map { (etiqueta, cantidad) -> ResumenPago(etiqueta, cantidad) }
    .sortedWith(compareByDescending<ResumenPago> { it.cantidad }.thenBy { it.etiqueta })
  val totalUsd = dias.fold(BigDecimal.ZERO) { acc, d -> acc.add(d.totalUsd) }
  val productos = productosFaltantes(paquete.products, productosExistentes)
  val cambios = cambiosCatalogo(paquete.products, productosExistentes)
  val pedidos = pedidosFaltantes(paquete.pedidos, pedidosExistentes)
  return VistaPreviaTraspaso(
    paquete = paquete,
    nuevas = nuevas,
    duplicadas = duplicadas,
    dias = dias,
    pagos = pagos,
    totalUsd = totalUsd,
    productosNuevos = productos.size,
    productosExistentes = paquete.products.size - productos.size,
    productosActualizados = cambios.actualizar.size,
    categoriasNuevas = categoriasFaltantes(productos, productosExistentes),
    pedidosNuevos = pedidos.size,
    pedidosExistentes = paquete.pedidos.size - pedidos.size
  )
}
/**
* Une el paquete con el teléfono actual: upsert de ventas por id,
* catálogo (agrega lo que falta y actualiza precios y nombres de lo que ya existe)
* y pedidos solo lo que falta.
*/
suspend fun unirPaqueteEnCaja(
  context: Context,
  paquete: PaqueteTraspaso,
  seleccion: SeleccionTraspaso = SeleccionTraspaso.TODO
): ResultadoTraspaso = withContext(Dispatchers.IO) {
  val db = AppDatabase.get(context)
  val resultado = db.withTransaction {
    var ventas = 0
    var ventasActualizadas = 0
    if (incluyeVentas(seleccion) && paquete.sales.isNotEmpty()) {
      val idsActuales = db.sales().all().map { it.id }.toSet()
      val unicas = paquete.sales.distinctBy { it.id }
      ventas = unicas.count { it.id !in idsActuales }
      ventasActualizadas = unicas.size - ventas
      db.sales().insertAll(paquete.sales)
    }
    var productos = 0
    var productosActualizados = 0
    var categorias = emptyList<String>()
    if (incluyeCatalogo(seleccion)) {
      val actuales = db.products().all()
      val faltan = productosFaltantes(paquete.products, actuales)
      if (faltan.isNotEmpty()) {
        db.products().insertAll(faltan)
        productos = faltan.size
        categorias = categoriasFaltantes(faltan, actuales)
      }
      val cambios = cambiosCatalogo(paquete.products, actuales)
      if (cambios.actualizar.isNotEmpty()) {
        db.products().insertAll(cambios.actualizar)
        productosActualizados = cambios.actualizar.size
      }
    }
    var pedidos = 0
    if (incluyePedidos(seleccion)) {
      val actuales = db.pedidos().all()
      val faltan = pedidosFaltantes(paquete.pedidos, actuales)
      if (faltan.isNotEmpty()) {
        db.pedidos().insertAll(faltan)
        pedidos = faltan.size
      }
    }
    ResultadoTraspaso(
      ventas = ventas,
      productos = productos,
      categorias = categorias,
      pedidos = pedidos,
      ventasActualizadas = ventasActualizadas,
      productosActualizados = productosActualizados
    )
  }
  VentasWidget.actualizar(context)
  resultado
}
/**
 * Reemplaza en el teléfono actual solo lo que el paquete trae (ventas, catálogo y/o pedidos).
 * Un paquete parcial nunca borra las partes que no trae. Antes guarda un respaldo en un archivo
 * privado de la app; el cambio se hace en una sola transacción (si falla, la base queda como
 * estaba) y el respaldo se borra al terminar bien.
 */
suspend fun reemplazarCajaConPaquete(
  context: Context,
  paquete: PaqueteTraspaso,
  seleccion: SeleccionTraspaso = SeleccionTraspaso.TODO
): Boolean = withContext(Dispatchers.IO) {
  val db = AppDatabase.get(context)
  val prefs = Demo.prefs(context)
  val actuales = db.sales().all()
  val actualesProductos = db.products().all()
  val actualesPedidos = db.pedidos().all()
  val respaldo = JSONObject()
    .put("creado", System.currentTimeMillis())
    .put("sales", salesToJson(actuales))
    .put("products", productsToJson(actualesProductos))
    .put("pedidos", pedidosToJson(actualesPedidos))
    .toString()
  val archivo = archivoRespaldoTraspaso(context)
  archivo.writeText(respaldo, Charsets.UTF_8)
  // Limpia la copia vieja que se guardaba en preferencias
  prefs.edit().remove(CLAVE_RESPALDO_VIEJA).apply()
  return@withContext try {
    db.withTransaction {
      if (seReemplazanVentas(seleccion, paquete)) db.sales().replaceAll(paquete.sales)
      if (seReemplazaCatalogo(seleccion, paquete)) db.products().replaceAll(paquete.products)
      if (seReemplazanPedidos(seleccion, paquete)) db.pedidos().replaceAll(paquete.pedidos)
    }
    runCatching { archivo.delete() }
    VentasWidget.actualizar(context)
    true
  } catch (e: Exception) {
    // El respaldo queda guardado por si hace falta revisarlo
    false
  }
}
/** El cierre de caja marca el momento desde el cual se cuenta el próximo traspaso */
fun registrarCorte(prefs: SharedPreferences) {
  prefs.edit().putLong(CLAVE_ULTIMO_CORTE, System.currentTimeMillis()).apply()
}
