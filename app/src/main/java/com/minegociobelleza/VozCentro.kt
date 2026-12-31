package com.minegociobelleza

import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Evento de voz que llega desde el mosaico, el aviso o el servicio en segundo plano */
object VozEvento {
    val pendiente = MutableStateFlow<String?>(null)
}

/**
 * Aprendizaje de correcciones: si el usuario cambia el producto o el cliente que
 * entendió Vendí, se recuerda la corrección para la próxima vez. Vive solo en el teléfono.
 */
object VozAlias {
    private const val CLAVE = "voz_alias"
    private const val MAX = 60
    private val CANTIDADES_INICIO = setOf(
        "un", "una", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho",
        "nueve", "diez", "once", "doce", "quince", "veinte"
    )

    private fun norm(s: String): String = VozParser.normalizar(s)
        .replace(Regex("\\s+"), " ").trim()

    /** Clave sin cantidad al inicio: «Dos perfumes» y «perfumes» comparten clave */
    fun claveProducto(texto: String): String {
        val partes = norm(texto).split(" ").filter { it.isNotBlank() }.toMutableList()
        if (partes.size > 1) {
            val p = partes[0]
            if (p.toIntOrNull() != null || p in CANTIDADES_INICIO) partes.removeAt(0)
        }
        return partes.joinToString(" ")
    }

    private fun leerMapa(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val o = JSONObject(raw)
            val m = linkedMapOf<String, String>()
            o.keys().forEach { k ->
                val v = o.optString(k)
                if (k.isNotBlank() && v.isNotBlank()) m[k] = v
            }
            m.toMap()
        }.getOrDefault(emptyMap())
    }

    private fun guardarMapa(ctx: Context, clave: String, mapa: Map<String, String>) {
        val o = JSONObject()
        mapa.entries.toList().takeLast(MAX).forEach { (k, v) -> o.put(k, v) }
        Demo.prefs(ctx).edit().putString(clave, o.toString()).apply()
    }

    fun productos(ctx: Context): Map<String, String> =
        leerMapa(Demo.prefs(ctx).getString(CLAVE + "_prod", null))

    fun clientes(ctx: Context): Map<String, String> =
        leerMapa(Demo.prefs(ctx).getString(CLAVE + "_cli", null))

    fun registrarProducto(ctx: Context, dicho: String, corregido: String) {
        val k = claveProducto(dicho)
        val v = corregido.trim()
        if (k.isBlank() || v.isBlank() || norm(v) == k) return
        val m = productos(ctx).toMutableMap()
        m.remove(k)
        m[k] = v
        guardarMapa(ctx, CLAVE + "_prod", m)
    }

    fun registrarCliente(ctx: Context, dicho: String, corregido: String) {
        val k = normCliente(dicho)
        val v = corregido.trim()
        if (k.isBlank() || v.isBlank() || normCliente(v) == k) return
        val m = clientes(ctx).toMutableMap()
        m.remove(k)
        m[k] = v
        guardarMapa(ctx, CLAVE + "_cli", m)
    }

    fun limpiar(ctx: Context) {
        Demo.prefs(ctx).edit().remove(CLAVE + "_prod").remove(CLAVE + "_cli").apply()
    }
}

/** Estadísticas de aprendizaje: cuántas ventas se aplicaron por voz y cuántas se corrigieron */
object VozStats {
    private const val CLAVE = "voz_stats"

    data class Datos(
        val aplicadas: Int = 0,
        val guardadas: Int = 0,
        val corregidas: Int = 0,
        val corregidoProducto: Int = 0,
        val corregidoMonto: Int = 0,
        val corregidoCliente: Int = 0
    )

    fun leer(ctx: Context): Datos {
        val raw = Demo.prefs(ctx).getString(CLAVE, null) ?: return Datos()
        return runCatching {
            val o = JSONObject(raw)
            Datos(
                aplicadas = o.optInt("aplicadas"),
                guardadas = o.optInt("guardadas"),
                corregidas = o.optInt("corregidas"),
                corregidoProducto = o.optInt("producto"),
                corregidoMonto = o.optInt("monto"),
                corregidoCliente = o.optInt("cliente")
            )
        }.getOrDefault(Datos())
    }

    private fun escribir(ctx: Context, d: Datos) {
        val o = JSONObject()
            .put("aplicadas", d.aplicadas).put("guardadas", d.guardadas).put("corregidas", d.corregidas)
            .put("producto", d.corregidoProducto).put("monto", d.corregidoMonto).put("cliente", d.corregidoCliente)
        Demo.prefs(ctx).edit().putString(CLAVE, o.toString()).apply()
    }

    fun aplicada(ctx: Context) {
        escribir(ctx, leer(ctx).let { it.copy(aplicadas = it.aplicadas + 1) })
    }

    fun guardada(ctx: Context, corregidoProducto: Boolean, corregidoMonto: Boolean, corregidoCliente: Boolean) {
        val d = leer(ctx)
        val corregido = corregidoProducto || corregidoMonto || corregidoCliente
        escribir(
            ctx,
            d.copy(
                guardadas = d.guardadas + 1,
                corregidas = d.corregidas + if (corregido) 1 else 0,
                corregidoProducto = d.corregidoProducto + if (corregidoProducto) 1 else 0,
                corregidoMonto = d.corregidoMonto + if (corregidoMonto) 1 else 0,
                corregidoCliente = d.corregidoCliente + if (corregidoCliente) 1 else 0
            )
        )
    }

    fun reiniciar(ctx: Context) {
        Demo.prefs(ctx).edit().remove(CLAVE).apply()
    }

    fun resumen(ctx: Context): String {
        val d = leer(ctx)
        if (d.aplicadas == 0 && d.guardadas == 0) {
            return "Aún no has usado la voz para llenar una venta."
        }
        val partes = mutableListOf<String>()
        partes += "${d.aplicadas} ${if (d.aplicadas == 1) "venta" else "ventas"} por voz"
        if (d.guardadas > 0) {
            val errores = listOfNotNull(
                "producto".takeIf { d.corregidoProducto > 0 }?.let { "$it (${d.corregidoProducto})" },
                "monto".takeIf { d.corregidoMonto > 0 }?.let { "$it (${d.corregidoMonto})" },
                "cliente".takeIf { d.corregidoCliente > 0 }?.let { "$it (${d.corregidoCliente})" }
            )
            partes += if (errores.isEmpty()) "guardaste ${d.guardadas} sin corregir nada"
            else "corregiste ${d.corregidas} de ${d.guardadas}: ${errores.joinToString(", ")}"
        }
        return partes.joinToString(". ") + "."
    }
}

/** Valores que Vendí aplicó con la voz, para comparar al guardar y medir correcciones */
data class VozBaseVenta(
    val product: String,
    val usd: String,
    val cup: String,
    val curText: String,
    val client: String,
    val productoDicho: String = "",
    val clienteDicho: String = ""
)

/** Resultado ya enriquecido con catálogo y agenda */
internal data class VozResuelta(
    val datos: VozVenta,
    val lineasJson: String? = null,
    val productoId: Long? = null,
    val cantidad: Int = 1,
    val monedaCatalogo: String? = null,
    val totalUsd: String? = null,
    val totalCup: String? = null
)

/** Cruza lo entendido por la voz con el catálogo, la agenda de clientes y la tasa */
internal object VozCatalogo {
    private data class Norm(val texto: String, val palabras: List<String>)

    private fun norm(s: String): Norm {
        val sinAcento = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        val limpio = sinAcento.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9ñ ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val palabras = limpio.split(" ").filter { it.isNotBlank() }.map { singular(it) }
        return Norm(limpio, palabras)
    }

    private fun singular(w: String): String =
        if (w.length > 3 && w.endsWith("s")) w.dropLast(1) else w

    /** Distancia de edición corta: tolera errores de una letra del reconocedor */
    private fun distancia(a: String, b: String): Int {
        if (kotlin.math.abs(a.length - b.length) > 1) return 2
        var cambios = 0
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) { i++; j++ } else {
                cambios++
                if (cambios > 1) return 2
                if (a.length == b.length) { i++; j++ }
                else if (a.length > b.length) i++ else j++
            }
        }
        return cambios + (a.length - i) + (b.length - j)
    }

    private fun palabraIgual(a: String, b: String): Boolean =
        a == b || (a.length >= 4 && b.length >= 4 && (a.startsWith(b) || b.startsWith(a))) ||
            (a.length >= 5 && b.length >= 5 && distancia(a, b) <= 1)

    private val CANTIDADES = mapOf(
        "un" to 1, "una" to 1, "uno" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4,
        "cinco" to 5, "seis" to 6, "siete" to 7, "ocho" to 8, "nueve" to 9, "diez" to 10,
        "once" to 11, "doce" to 12, "quince" to 15, "veinte" to 20
    )

    private fun cantidadDeProducto(texto: String?): Int {
        if (texto.isNullOrBlank()) return 1
        val primera = VozParser.normalizar(texto).split(" ").firstOrNull() ?: return 1
        val n = primera.toIntOrNull() ?: CANTIDADES[primera] ?: return 1
        return n.coerceIn(1, 999)
    }

    private fun sinCantidad(texto: String): String {
        val t = texto.trim().split(Regex("\\s+")).toMutableList()
        if (t.size <= 1) return texto
        val p = VozParser.normalizar(t[0])
        if (p.toIntOrNull() != null || p in CANTIDADES) t.removeAt(0)
        return t.joinToString(" ")
    }

    private fun mejorProducto(consultado: String, products: List<Product>): Product? {
        val q = norm(sinCantidad(consultado))
        if (q.palabras.isEmpty()) return null
        var mejor: Product? = null
        var mejorPuntaje = 0
        for (p in products) {
            val n = norm(p.name)
            if (n.palabras.isEmpty()) continue
            // Cuánto del nombre del catálogo aparece en lo dicho y cuánto de lo dicho
            // aparece en el catálogo: así «crema» encuentra «Crema de manos» y
            // «perfume arabe» encuentra «Perfume Árabe».
            val comunes = n.palabras.count { w -> q.palabras.any { palabraIgual(w, it) } }
            if (comunes == 0) continue
            val enProducto = comunes * 100 / n.palabras.size
            val enDicho = q.palabras.count { w -> n.palabras.any { palabraIgual(w, it) } } * 100 / q.palabras.size
            var puntaje = (enProducto * 6 + enDicho * 4) / 10
            if (n.texto == q.texto) puntaje += 120
            else if (n.texto.contains(q.texto) || q.texto.contains(n.texto)) puntaje += 50
            if (puntaje > mejorPuntaje) {
                mejorPuntaje = puntaje
                mejor = p
            }
        }
        return mejor?.takeIf { mejorPuntaje >= 55 }
    }

    private fun singularClave(k: String): String =
        k.split(" ").joinToString(" ") { if (it.length > 3 && it.endsWith("s")) it.dropLast(1) else it }

    private fun aliasDe(mapa: Map<String, String>, clave: String): String? {
        mapa[clave]?.let { return it }
        val s = singularClave(clave)
        mapa[s]?.let { return it }
        // «perfume» y «perfumes» son la misma clave aprendida
        return mapa.entries.firstOrNull { singularClave(it.key) == s }?.value
    }

    private fun mejorCliente(consultado: String, clientes: List<Cliente>): String {
        val q = normCliente(consultado)
        val exacto = clientes.firstOrNull { it.nombreNorm == q }
        if (exacto != null) return exacto.nombre
        val porInicio = clientes
            .filter { it.nombreNorm.startsWith(q) || q.startsWith(it.nombreNorm) }
            .maxByOrNull { it.ultimoUso }
        return porInicio?.nombre ?: consultado.trim()
    }

    private fun monto(v: BigDecimal): String =
        v.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

    private fun pos(s: String?): BigDecimal? = s?.let { MoneyHelper.parse(it) }?.takeIf { it.signum() > 0 }

    fun resolver(
        v: VozVenta,
        products: List<Product>,
        clientes: List<Cliente>,
        monedaPreferida: String,
        rate: BigDecimal,
        aliasProductos: Map<String, String> = emptyMap(),
        aliasClientes: Map<String, String> = emptyMap()
    ): VozResuelta {
        val cantidad = v.cantidad ?: cantidadDeProducto(v.producto)
        val textoProducto = v.producto?.let { p ->
            aliasDe(aliasProductos, VozAlias.claveProducto(p)) ?: p
        }
        val producto = textoProducto?.let { mejorProducto(it, products) }
        val nombreProducto = when {
            producto == null -> textoProducto
            cantidad > 1 -> "$cantidad× ${producto.name}"
            else -> producto.name
        }
        val textoCliente = v.cliente?.let { c -> aliasDe(aliasClientes, normCliente(c)) ?: c }
        val cliente = textoCliente?.let { mejorCliente(it, clientes) }
        var datos = v.copy(producto = nombreProducto, cliente = cliente, cantidad = cantidad.takeIf { it > 1 })

        // Sin monto dicho y con producto del catálogo: usa su precio y arma las líneas del ticket
        if (producto != null && v.monto == null) {
            val unitUsd = pos(producto.priceUsd)
                ?: pos(producto.priceCup)?.takeIf { rate.signum() > 0 }
                    ?.divide(rate, 2, RoundingMode.HALF_UP)
                ?: BigDecimal.ZERO
            val unitCup = pos(producto.priceCup)
                ?: pos(producto.priceUsd)?.multiply(rate)
                ?: BigDecimal.ZERO
            if (unitUsd.signum() > 0 || unitCup.signum() > 0) {
                val totalUsd = unitUsd.multiply(BigDecimal(cantidad))
                val totalCup = unitCup.multiply(BigDecimal(cantidad))
                val linea = JSONArray().put(
                    JSONObject().put("name", producto.name).put("qty", cantidad)
                        .put("usd", monto(totalUsd)).put("cup", monto(totalCup))
                        .put("especial", false).put("uUsd", monto(unitUsd)).put("uCup", monto(unitCup))
                ).toString()
                val moneda = when {
                    monedaPreferida == "CUP" && unitCup.signum() > 0 -> "CUP"
                    unitUsd.signum() > 0 -> "USD"
                    else -> "CUP"
                }
                datos = datos.copy(
                    monto = if (moneda == "USD") monto(totalUsd) else monto(totalCup),
                    moneda = moneda
                )
                return VozResuelta(
                    datos = datos,
                    lineasJson = linea,
                    productoId = producto.id,
                    cantidad = cantidad,
                    monedaCatalogo = moneda,
                    totalUsd = monto(totalUsd),
                    totalCup = monto(totalCup)
                )
            }
        }
        return VozResuelta(datos = datos, productoId = producto?.id, cantidad = cantidad)
    }
}

/** Lo que Vendí entendió de una frase */
sealed class VozResultado {
    /** Para llenar el formulario de venta */
    data class Venta(val datos: VozVenta, val respuesta: String) : VozResultado()

    /** Una consulta o frase informativa; se responde y, si se puede, se habla */
    data class Respuesta(val texto: String) : VozResultado()

    /** Abrir una pantalla de la app */
    data class Abrir(val destino: String, val texto: String) : VozResultado()
}

/** Clasifica la orden dicha y ejecuta consultas sencillas con los datos del negocio */
internal object VozOrdenes {
    private fun norm(s: String): String = VozParser.normalizar(s)
        .replace(Regex("\\s+"), " ").trim()

    private fun monto(v: BigDecimal): String =
        v.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

    /**
     * ¿La frase parece una orden útil? Sirve para el modo en segundo plano:
     * evita abrir avisos por frases casuales que solo dijeron «Vendí».
     */
    fun pareceOrden(frase: String): Boolean {
        val n = norm(frase)
        if (n.contains("cuanto vendi") || n.contains("cuanto llevo") ||
            n.contains("ventas de hoy") || n.contains("cuanto he vendido") ||
            n.contains("total de hoy") || n.contains("quien me debe") ||
            n.contains("cuanto me deben") || n.contains("me deben") ||
            n.contains("deudas") || n.contains("por cobrar") || n.contains("ayuda") ||
            n.contains("que puedes hacer") || n.contains("que sabes hacer") ||
            n.contains("comandos") || n.contains("abre ") || n.contains("abrir ") ||
            n.startsWith("ver ") || n == "clientes" || n == "cierre" || n == "catalogo" ||
            n == "ventas" || n == "ajustes" || n.contains("cierra la caja") ||
            n.contains("cerrar caja") || n.contains("cierre de caja") ||
            n.contains("cuantas ventas") || n.contains("producto mas vendido") ||
            n.contains("mas vendido") || n.contains("que mas vendo") ||
            n.contains("cuanto debe") || n.contains("la tasa") ||
            n.contains("cuanto esta el dolar") || n.contains("valor del dolar")
        ) return true
        val v = VozParser.interpretar(frase)
        if (v.monto != null || v.cliente != null || v.pago != null || v.fiado || v.abono != null) return true
        val inicio = norm(frase).split(" ").firstOrNull() ?: ""
        return v.producto != null && inicio in setOf("crea", "crear", "creame", "anota", "anotame", "apunta", "registra", "registrame", "agrega", "agregame", "haz", "hazme")
    }

    fun resumenVenta(v: VozVenta): String {
        val partes = mutableListOf<String>()
        v.producto?.let { partes += it }
        v.monto?.let { m ->
            val mon = v.moneda ?: ""
            partes += listOf(m, mon).filter { it.isNotBlank() }.joinToString(" ")
        }
        v.cliente?.let { partes += "para $it" }
        v.pago?.let { partes += "con $it" }
        v.abono?.let { partes += "abono $it ${v.abonoMoneda ?: ""}".trim() }
        if (v.fiado) partes += "fiado"
        return if (partes.isEmpty()) "No entendí los datos."
        else "Esto entendí: ${partes.joinToString(", ")}."
    }

    suspend fun ejecutar(ctx: Context, frase: String): VozResultado {
        val n = norm(frase)
        val db = AppDatabase.get(ctx)

        if (n.contains("cuanto vendi") || n.contains("cuanto llevo") ||
            n.contains("ventas de hoy") || n.contains("cuanto he vendido") ||
            n.contains("total de hoy")
        ) {
            val hoy = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val sales = db.sales().all().filter { it.isPaid && it.dateKey == hoy }
            val total = totalUsd(sales)
            val cup = sales.fold(BigDecimal.ZERO) { a, s ->
                a.add(
                    (MoneyHelper.parse(s.paidCup) ?: BigDecimal.ZERO)
                        .subtract(MoneyHelper.parse(s.vueltoCup) ?: BigDecimal.ZERO)
                )
            }
            val texto = when {
                sales.isEmpty() -> "Hoy no tienes ventas cobradas."
                cup.signum() > 0 -> "Hoy llevas ${sales.size} ${if (sales.size == 1) "venta" else "ventas"}: " +
                    "${monto(total)} USD y ${monto(cup)} CUP."
                else -> "Hoy llevas ${sales.size} ${if (sales.size == 1) "venta" else "ventas"} por ${monto(total)} USD."
            }
            return VozResultado.Respuesta(texto)
        }

        if (n.contains("quien me debe") || n.contains("cuanto me deben") ||
            n.contains("me deben") || n.contains("deudas") || n.contains("por cobrar")
        ) {
            val sales = db.sales().all().filter { !it.isPaid && !esClienteGenerico(it.client) }
            if (sales.isEmpty()) return VozResultado.Respuesta("No tienes ventas fiadas pendientes.")
            val total = sales.fold(BigDecimal.ZERO) { a, s ->
                a.add(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO)
            }
            val porCliente = sales.groupBy { normCliente(it.client) }
            val mayor = porCliente.entries.maxByOrNull { e ->
                e.value.fold(BigDecimal.ZERO) { a, s -> a.add(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO) }
            }
            val deudaMayor = mayor?.value?.fold(BigDecimal.ZERO) { a, s ->
                a.add(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO)
            }
            val nombreMayor = mayor?.value?.firstOrNull()?.client?.trim()
            val texto = buildString {
                append("Te deben ${monto(total)} USD de ${porCliente.size} ")
                append(if (porCliente.size == 1) "cliente." else "clientes.")
                if (nombreMayor != null && deudaMayor != null) {
                    append(" El mayor es $nombreMayor con ${monto(deudaMayor)} USD.")
                }
            }
            return VozResultado.Respuesta(texto)
        }

        // Deuda de un cliente concreto: «cuánto debe Ana»
        if (Regex("\\bcuanto (?:me )?debe\\b").containsMatchIn(n)) {
            val resto = n.substringAfterLast("debe").trim()
            val consulta = resto.split(" ").filter { it.isNotBlank() && it !in setOf("hoy", "total", "en", "de", "el", "la") }.joinToString(" ")
            if (consulta.isNotBlank()) {
                val fiadas = db.sales().all().filter { !it.isPaid && !esClienteGenerico(it.client) }
                val q = normCliente(consulta)
                val coincide = fiadas.filter {
                    val nc = normCliente(it.client)
                    nc == q || nc.contains(q) || q.contains(nc)
                }
                if (coincide.isEmpty()) {
                    return VozResultado.Respuesta("No tengo deuda pendiente de ${consulta.replaceFirstChar { it.uppercase() }}.")
                }
                val total = coincide.fold(BigDecimal.ZERO) { a, s -> a.add(MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO) }
                val nombre = coincide.first().client.trim()
                val cuenta = if (coincide.size == 1) "1 venta fiada" else "${coincide.size} ventas fiadas"
                return VozResultado.Respuesta("${nombre.removePrefix("Cliente ")} debe ${monto(total)} USD en $cuenta.")
            }
        }

        // Cuántas ventas cobradas hoy
        if (n.contains("cuantas ventas") || n.contains("cuantos cobros")) {
            val hoy = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val ventas = db.sales().all().filter { it.isPaid && it.dateKey == hoy }
            return VozResultado.Respuesta(
                when (ventas.size) {
                    0 -> "Hoy no tienes ventas cobradas."
                    1 -> "Hoy llevas 1 venta cobrada."
                    else -> "Hoy llevas ${ventas.size} ventas cobradas."
                }
            )
        }

        // Producto más vendido del mes
        if (n.contains("producto mas vendido") || n.contains("mas vendido") ||
            n.contains("que mas vendo") || n.contains("lo mas vendido")
        ) {
            val mes = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
            val ventas = db.sales().all().filter { it.isPaid && it.dateKey.startsWith(mes) }
            val conteo = linkedMapOf<String, Int>()
            for (s in ventas) {
                var anotado = false
                if (s.lines.isNotBlank()) {
                    runCatching {
                        val arr = JSONArray(s.lines)
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            val nombre = o.optString("name").trim()
                            val cant = o.optInt("qty", 1).coerceAtLeast(1)
                            if (nombre.isNotBlank()) {
                                conteo[nombre] = (conteo[nombre] ?: 0) + cant
                                anotado = true
                            }
                        }
                    }
                }
                if (!anotado) {
                    val nombre = s.product.trim()
                    if (nombre.isNotBlank() && nombre != "Venta") conteo[nombre] = (conteo[nombre] ?: 0) + 1
                }
            }
            val top = conteo.entries.maxByOrNull { it.value }
                ?: return VozResultado.Respuesta("Todavía no tienes ventas cobradas este mes.")
            val uds = if (top.value == 1) "1 unidad" else "${top.value} unidades"
            return VozResultado.Respuesta("El más vendido este mes es ${top.key}, con $uds.")
        }

        // Tasa actual
        if (n.contains("la tasa") || n.contains("cuanto esta el dolar") ||
            n.contains("a como esta el dolar") || n.contains("valor del dolar")
        ) {
            val tasa = Demo.prefs(ctx).getString("rate", "400")?.trim().orEmpty().ifBlank { "400" }
            val limpia = BigDecimal(tasa.replace(",", ".")).stripTrailingZeros().toPlainString()
            return VozResultado.Respuesta("La tasa es $limpia CUP por 1 USD.")
        }

        if (n.contains("ayuda") || n.contains("que puedes hacer") ||
            n.contains("que sabes hacer") || n.contains("comandos")
        ) {
            return VozResultado.Respuesta(
                "Puedes decir: «Vendí, crea una venta de 300 pesos de un perfume para Ana», " +
                    "«Vendí, vende un esmalte a 5 dólares fiado para Ana», " +
                    "«Vendí, cuánto vendí hoy», «Vendí, cuántas ventas hoy», " +
                    "«Vendí, quién me debe», «Vendí, cuánto debe Ana», " +
                    "«Vendí, producto más vendido», «Vendí, cuánto está el dólar», " +
                    "«Vendí, abre clientes» o «Vendí, cierra la caja»."
            )
        }

        // Si la frase ya trae datos de venta, es una venta
        val v = VozParser.interpretar(frase)
        if (v.hayDatos) return VozResultado.Venta(v, resumenVenta(v))

        if (n.contains("abre clientes") || n.contains("abrir clientes") ||
            n.contains("ver clientes") || n == "clientes"
        ) return VozResultado.Abrir("clientes", "Abriendo clientes.")
        if (n.contains("cierra la caja") || n.contains("cierre de caja") ||
            n.contains("cerrar caja") || n == "cierre" || n.contains("abre cierre") ||
            n.contains("abrir cierre")
        ) return VozResultado.Abrir("cierre", "Abriendo el cierre de caja.")
        if (n.contains("abre el catalogo") || n.contains("abrir catalogo") ||
            n.contains("ver catalogo") || n == "catalogo"
        ) return VozResultado.Abrir("catalogo", "Abriendo el catálogo de productos.")
        if (n.contains("abre ventas") || n.contains("ver ventas") || n == "ventas") {
            return VozResultado.Abrir("ventas", "Abriendo las ventas.")
        }
        if (n.contains("abre ajustes") || n.contains("abrir ajustes") || n == "ajustes") {
            return VozResultado.Abrir("ajustes", "Abriendo los ajustes.")
        }

        return VozResultado.Respuesta(
            "No entendí. Prueba: «Vendí, crea una venta de 300 pesos de un perfume para Ana»."
        )
    }
}

/** Voz del teléfono para responder en voz alta. Respeta el interruptor de sonido de voz */
object VozHabla {
    private var tts: TextToSpeech? = null
    private var listo = false
    private var pendiente: String? = null

    private fun crear(app: Context) {
        if (tts != null) return
        tts = TextToSpeech(app) { estado ->
            val t = tts
            if (estado == TextToSpeech.SUCCESS && t != null) {
                val okEs = runCatching { t.setLanguage(Locale("es", "ES")) }
                    .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED) >= TextToSpeech.LANG_AVAILABLE
                if (!okEs) {
                    val okEs2 = runCatching { t.setLanguage(Locale("es")) }
                        .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED) >= TextToSpeech.LANG_AVAILABLE
                    if (!okEs2) runCatching { t.setLanguage(Locale.getDefault()) }
                }
                listo = true
                pendiente?.let {
                    runCatching { t.speak(it, TextToSpeech.QUEUE_FLUSH, null, "vendi_voz") }
                }
                pendiente = null
            } else {
                // Si el teléfono no tiene voz, no se queda intentando para siempre
                runCatching { tts?.shutdown() }
                tts = null
                listo = false
                pendiente = null
            }
        }
    }

    /** Prepara el motor de voz del teléfono para que la primera respuesta suene al instante */
    fun precalentar(ctx: Context) {
        if (!Sonidos.activo(ctx, Sonidos.CLAVE_VOZ)) return
        crear(ctx.applicationContext)
    }

    fun hablar(ctx: Context, texto: String) {
        if (texto.isBlank()) return
        if (!Sonidos.activo(ctx, Sonidos.CLAVE_VOZ)) return
        val actual = tts
        if (actual != null && listo) {
            runCatching { actual.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "vendi_voz") }
            return
        }
        pendiente = texto
        crear(ctx.applicationContext)
    }

    fun callar() {
        runCatching { tts?.stop() }
    }
}

/** Respuesta de Vendí a una orden dicha por voz */
@Composable
fun VozRespuestaDialog(texto: String, onCerrar: () -> Unit) {
    LaunchedEffect(texto) { VozHabla.callar() }
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text("Vendí") },
        text = { Text(texto) },
        confirmButton = { TextButton(onClick = onCerrar) { Text("Entendido") } }
    )
}
