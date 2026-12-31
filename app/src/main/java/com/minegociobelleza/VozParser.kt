package com.minegociobelleza

import java.math.BigDecimal
import java.text.Normalizer
import java.util.Locale

/** Datos que la app entiende de una frase dictada para rellenar una venta. */
data class VozVenta(
    val producto: String? = null,
    val monto: String? = null,
    val moneda: String? = null,
    val cliente: String? = null,
    val pago: String? = null,
    val cantidad: Int? = null,
    val fiado: Boolean = false,
    val abono: String? = null,
    val abonoMoneda: String? = null
) {
    val hayDatos: Boolean
        get() = producto != null || monto != null || cliente != null || pago != null ||
            fiado || abono != null
}

/**
 * Interpreta una frase corta en español dicha para una venta.
 * No inventa datos: si no reconoce un campo, lo deja en null.
 *
 * Ejemplos:
 * - «Vendí un esmalte a cinco dólares» → producto Esmalte, 5 USD.
 * - «Vendí, crea una venta de 300 pesos de un Perfume para Ana» → Perfume, 300 CUP, Ana.
 * - «Dos perfumes a 300 pesos para Ana» → producto Dos perfumes, 300 CUP, cliente Ana.
 * - «Vende un esmalte a 5 dólares fiado a Ana» → fiado, cliente Ana.
 */
internal object VozParser {
    private data class Tok(val orig: String, val norm: String)
    private data class Precio(val span: IntRange, val valor: BigDecimal, val moneda: String?)

    private val PALABRAS_MONEDA = mapOf(
        "dolar" to "USD", "dolares" to "USD", "usd" to "USD", "dls" to "USD",
        "peso" to "CUP", "pesos" to "CUP", "cup" to "CUP", "mn" to "CUP"
    )

    private val NUMEROS = mapOf(
        "cero" to 0, "un" to 1, "uno" to 1, "una" to 1, "dos" to 2, "tres" to 3,
        "cuatro" to 4, "cinco" to 5, "seis" to 6, "siete" to 7, "ocho" to 8, "nueve" to 9,
        "diez" to 10, "once" to 11, "doce" to 12, "trece" to 13, "catorce" to 14, "quince" to 15,
        "dieciseis" to 16, "diecisiete" to 17, "dieciocho" to 18, "diecinueve" to 19, "veinte" to 20,
        "veintiuno" to 21, "veintiun" to 21, "veintiuna" to 21, "veintidos" to 22, "veintitres" to 23,
        "veinticuatro" to 24, "veinticinco" to 25, "veintiseis" to 26, "veintisiete" to 27,
        "veintiocho" to 28, "veintinueve" to 29,
        "treinta" to 30, "cuarenta" to 40, "cincuenta" to 50, "sesenta" to 60,
        "setenta" to 70, "ochenta" to 80, "noventa" to 90,
        "cien" to 100, "ciento" to 100, "doscientos" to 200, "doscientas" to 200,
        "trescientos" to 300, "trescientas" to 300, "cuatrocientos" to 400, "cuatrocientas" to 400,
        "quinientos" to 500, "quinientas" to 500, "seiscientos" to 600, "seiscientas" to 600,
        "setecientos" to 700, "setecientas" to 700, "ochocientos" to 800, "ochocientas" to 800,
        "novecientos" to 900, "novecientas" to 900, "mil" to 1000
    )

    private val VERBOS_INICIO = setOf(
        "vendi", "vendo", "vende", "vendimos", "vendeme", "vender",
        "cobre", "cobro", "cobramos", "recibi", "recibimos", "cobrame", "cobra",
        "me", "le", "se", "dieron", "dio", "apunta", "apunte", "anota", "anote",
        "anotame", "apuntame", "pon", "ponme", "agrega", "agregar", "agregame",
        "registra", "registre", "registrame", "haz", "hazme", "hice",
        "crea", "crear", "creame", "nueva", "nuevo", "venta", "cobrar",
        "oye", "hola", "ey"
    )
    private val ARTICULOS = setOf("un", "una", "el", "la", "los", "las", "lo")
    private val CONECTORES = setOf(
        "a", "por", "en", "de", "del", "son", "cuesta", "vale", "sale", "que", "con", "al"
    )
    private val CONECTORES_PRECIO = setOf(
        "a", "por", "en", "de", "del", "son", "cuesta", "vale", "sale", "doy", "dieron"
    )
    private val FIADO = setOf("fiado", "fiada", "fiar", "fia")
    private val ABONO = setOf("abono", "abone", "abona", "adelanto")
    private val TOPES_CLIENTE = setOf(
        "a", "por", "en", "con", "de", "del", "el", "la", "los", "las", "que", "y",
        "para", "cliente", "fiado", "fiada", "fiar", "fia", "abono", "abone", "abona", "adelanto"
    )
    private val PAGOS = mapOf(
        "efectivo" to "Efectivo",
        "transferencia" to "Transferencia",
        "transferencias" to "Transferencia"
    )
    private val VERBOS_VENTA = setOf(
        "vendi", "vendo", "vende", "vendeme", "vender", "crea", "crear", "creame",
        "anota", "anotame", "apunta", "apuntame", "registra", "registrame",
        "agrega", "agregame", "pon", "ponme", "cobra", "cobrame", "haz", "hazme"
    )
    private val LLAMADAS = setOf("vendi")
    private val MULETILLAS = setOf("oye", "hola", "ey")
    private val SOLO_DIGITOS = Regex("^\\d+(?:[.,]\\d+)?$")

    /** ¿La frase llama a Vendí por su nombre? Acepta «Vendí», «vendi» y con puntuación. */
    fun contieneLlamada(frase: String): Boolean =
        tokenizar(frase).any { it.norm in LLAMADAS }

    /** ¿La frase solo llama a Vendí, sin ninguna orden después? */
    fun soloLlamada(frase: String): Boolean {
        val t = tokenizar(frase).filter { it.norm !in MULETILLAS }
        return t.isNotEmpty() && t.all { it.norm in LLAMADAS }
    }

    fun interpretar(frase: String): VozVenta {
        val t = tokenizar(frase)
        if (t.isEmpty()) return VozVenta()
        val n = t.size

        // 0. Fiado y pago parcial: «fiado», «abonó 100 pesos»
        val fiado = t.any { it.norm in FIADO }
        var rangoAbono: IntRange? = null
        var abono: String? = null
        var abonoMoneda: String? = null
        for (i in 0 until n) {
            if (t[i].norm !in ABONO) continue
            var j = i + 1
            if (j < n && t[j].norm == "de") j++
            val (valor, fin) = leerNumero(t, j)
            if (valor != null) {
                val mon = if (fin < n) PALABRAS_MONEDA[t[fin].norm] else null
                abono = montoTexto(valor)
                abonoMoneda = mon
                rangoAbono = i..(if (mon != null) fin else fin - 1)
                break
            }
        }

        // 1. Cliente: «para Ana», «cliente Ana», «a nombre de Ana»
        var cliente: String? = null
        var rangoCliente: IntRange? = null
        for (i in 0 until n) {
            val nombreIni: Int = when {
                t[i].norm == "para" || t[i].norm == "cliente" -> i + 1
                i + 1 < n && t[i].norm in FIADO && t[i + 1].norm == "a" -> i + 2
                i + 2 < n && t[i].norm == "a" && t[i + 1].norm == "nombre" && t[i + 2].norm == "de" -> i + 3
                // «un perfume a Ana por 300 pesos», «de 300 pesos a Ana»
                i + 1 < n && t[i].norm == "a" &&
                    t[i + 1].norm !in TOPES_CLIENTE && t[i + 1].norm !in PALABRAS_MONEDA &&
                    t[i + 1].norm !in PAGOS && t[i + 1].norm !in ARTICULOS &&
                    t[i + 1].norm !in CONECTORES && t[i + 1].norm !in VERBOS_VENTA &&
                    leerNumero(t, i + 1).first == null -> i + 1
                else -> -1
            }
            if (nombreIni < 0) continue
            val nombres = mutableListOf<String>()
            var j = nombreIni
            while (j < n && nombres.size < 4) {
                val w = t[j].norm
                if (w in TOPES_CLIENTE || w in PALABRAS_MONEDA || w in PAGOS) break
                if (leerNumero(t, j).first != null) break
                nombres += t[j].orig
                j++
            }
            if (nombres.isNotEmpty()) {
                cliente = capitalizarCadaPalabra(nombres.joinToString(" "))
                rangoCliente = i..(j - 1)
                break
            }
        }

        fun esRuido(i: Int): Boolean {
            val w = t[i].norm
            return rangoCliente?.contains(i) == true || rangoAbono?.contains(i) == true ||
                w in FIADO || w in ABONO
        }

        // 2. Precio: el último número con moneda; si no hay moneda, el último número válido
        var mejor: Precio? = null
        var conMoneda: Precio? = null
        var i = 0
        while (i < n) {
            if (esRuido(i)) {
                i++
                continue
            }
            val (valor, fin) = leerNumero(t, i)
            if (valor == null || fin <= i) {
                i++
                continue
            }
            // Si el número cae dentro del abono o del cliente, no es el precio
            if ((i..(fin - 1)).any { esRuido(it) }) {
                i++
                continue
            }
            val moneda = if (fin < n) PALABRAS_MONEDA[t[fin].norm] else null
            val valido = moneda != null || SOLO_DIGITOS.matches(t[i].norm) ||
                (i > 0 && t[i - 1].norm in CONECTORES_PRECIO)
            if (valido) {
                val span = i..(if (moneda != null) fin else fin - 1)
                val p = Precio(span, valor, moneda)
                mejor = p
                if (moneda != null) conMoneda = p
                i = if (moneda != null) fin + 1 else maxOf(fin, i + 1)
            } else {
                i++
            }
        }
        val precio = conMoneda ?: mejor

        // 3. Producto: lo dicho antes del precio; si no queda, lo dicho justo después.
        // Sin precio también se toma si hay cliente, pago, fiado o un verbo de venta:
        // así «dos perfumes para Ana» usa el precio del catálogo.
        var producto: String? = null
        var cantidad: Int? = null
        val haySenalDeVenta = precio != null || cliente != null || t.any { it.norm in PAGOS } ||
            fiado || abono != null || t.firstOrNull()?.norm in VERBOS_VENTA
        if (haySenalDeVenta) {
            fun limpiarBordes(lista: MutableList<Pair<String, String>>) {
                while (lista.isNotEmpty() && (
                        lista.first().second in VERBOS_INICIO ||
                            lista.first().second in ARTICULOS ||
                            lista.first().second in CONECTORES
                        )
                ) {
                    lista.removeAt(0)
                }
                while (lista.isNotEmpty() && (
                        lista.last().second in CONECTORES || lista.last().second in PAGOS
                        )
                ) {
                    lista.removeAt(lista.size - 1)
                }
            }
            val limiteAntes = precio?.span?.first ?: n
            val antes = (0 until limiteAntes)
                .filterNot { esRuido(it) }
                .map { t[it].orig to t[it].norm }
                .toMutableList()
            limpiarBordes(antes)
            antes.removeAll { it.second in PAGOS || it.second in FIADO || it.second in ABONO }
            var texto = antes.joinToString(" ") { it.first }
            if (texto.isBlank() && precio != null) {
                val despues = ((precio.span.last + 1) until n)
                    .filterNot { esRuido(it) }
                    .map { t[it].orig to t[it].norm }
                    .filter { it.second !in PAGOS }
                    .toMutableList()
                limpiarBordes(despues)
                texto = despues.joinToString(" ") { it.first }
            }
            if (texto.isNotBlank()) {
                cantidad = cantidadDeTexto(texto)
                producto = capitalizar(texto)
            }
        }

        // 4. Forma de pago
        val pago = t.withIndex()
            .firstOrNull { it.value.norm in PAGOS && rangoCliente?.contains(it.index) != true }
            ?.let { PAGOS[it.value.norm] }

        return VozVenta(
            producto = producto,
            monto = precio?.let { montoTexto(it.valor) },
            moneda = precio?.moneda,
            cliente = cliente,
            pago = pago,
            cantidad = cantidad,
            fiado = fiado,
            abono = abono,
            abonoMoneda = abonoMoneda
        )
    }

    /** Cantidad dicha al inicio del producto: «dos perfumes», «3 esmaltes». */
    private fun cantidadDeTexto(texto: String): Int? {
        val toks = tokenizar(texto)
        if (toks.isEmpty()) return null
        val first = toks[0].norm
        val v = if (SOLO_DIGITOS.matches(first)) first.toIntOrNull() else NUMEROS[first]
        return v?.takeIf { it in 2..99 }
    }

    /** Lee un número en dígitos o en palabras («cinco», «mil quinientos», «cinco con cincuenta»). */
    private fun leerNumero(t: List<Tok>, start: Int): Pair<BigDecimal?, Int> {
        if (start >= t.size) return null to start
        val primera = t[start].norm
        if (SOLO_DIGITOS.matches(primera)) {
            val v = runCatching { BigDecimal(primera.replace(',', '.')) }.getOrNull() ?: return null to start
            return v to start + 1
        }
        if (primera !in NUMEROS) return null to start

        var i = start
        var total = 0
        var actual = 0
        var hay = false
        while (i < t.size) {
            val w = t[i].norm
            if (w == "y") {
                i++
                continue
            }
            val v = NUMEROS[w] ?: break
            if (v == 1000) {
                total += (if (actual == 0) 1 else actual) * 1000
                actual = 0
            } else {
                actual += v
            }
            hay = true
            i++
        }
        if (!hay) return null to start
        var valor = BigDecimal(total + actual)
        // Centavos dichos como «cinco con cincuenta»
        if (i < t.size && t[i].norm == "con") {
            val (cent, siguiente) = leerNumero(t, i + 1)
            if (cent != null && cent >= BigDecimal.ZERO && cent < BigDecimal(100)) {
                valor = valor.add(cent.divide(BigDecimal(100)))
                i = siguiente
            }
        }
        return valor to i
    }

    private fun tokenizar(frase: String): List<Tok> =
        frase.trim().split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .map { Tok(it, normalizar(it)) }
            .filter { it.norm.isNotBlank() }

    fun normalizar(s: String): String {
        val sinAcento = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        return sinAcento.lowercase(Locale.ROOT)
            .replace("$", "")
            .replace("€", "")
            .trim('"', '“', '”', '(', ')', '¿', '?', '!', '¡', '.', ',', ';', ':', '…', '-')
    }

    private fun montoTexto(v: BigDecimal): String = v.stripTrailingZeros().toPlainString()

    private fun capitalizar(texto: String): String =
        texto.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }

    private fun capitalizarCadaPalabra(texto: String): String =
        texto.split(" ").joinToString(" ") { capitalizar(it) }
}
