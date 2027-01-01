package com.minegociobelleza

import java.math.BigDecimal

/**
 * Exportar e importar el catálogo en CSV.
 * Columnas: Categoria, Subcategoria, Nombre, Precio USD, Precio CUP.
 * Funciones puras: no tocan disco ni base de datos.
 */

internal const val CABECERA_CSV_CATALOGO = "Categoria,Subcategoria,Nombre,Precio USD,Precio CUP"

private fun csvCampo(v: String): String {
    val t = v.trim()
    return if (t.contains(",") || t.contains("\"") || t.contains("\n")) "\"${t.replace("\"", "\"\"")}\"" else t
}

/** Todo el catálogo como texto CSV, con cabecera y una fila por producto */
internal fun catalogoACsv(products: List<Product>): String = buildString {
    appendLine(CABECERA_CSV_CATALOGO)
    products.forEach { p ->
        appendLine(
            listOf(
                csvCampo(p.category),
                csvCampo(p.subcategory),
                csvCampo(p.name),
                csvCampo(p.priceUsd),
                csvCampo(p.priceCup)
            ).joinToString(",")
        )
    }
}

/** Separa una línea CSV en columnas; respeta comillas dobles y comas dentro de ellas */
private fun partesCsv(linea: String): List<String> {
    val out = mutableListOf<String>()
    val cur = StringBuilder()
    var enComillas = false
    var i = 0
    while (i < linea.length) {
        val c = linea[i]
        when {
            enComillas && c == '"' && i + 1 < linea.length && linea[i + 1] == '"' -> { cur.append('"'); i++ }
            c == '"' -> enComillas = !enComillas
            c == ',' && !enComillas -> { out.add(cur.toString()); cur.clear() }
            else -> cur.append(c)
        }
        i++
    }
    out.add(cur.toString())
    return out
}

/** Precio limpio: positivo, sin ceros de sobra al final; vacío si no sirve */
private fun precioCsv(v: String): String {
    val n = MoneyHelper.parse(v.trim()) ?: return ""
    return if (n.signum() > 0) n.stripTrailingZeros().toPlainString() else ""
}

internal data class ResultadoImportacion(
    val guardar: List<Product>,
    val nuevos: Int,
    val actualizados: Int,
    val omitidos: Int
)

/**
 * Lee un CSV de catálogo y arma la lista de productos para guardar.
 * Si el nombre ya existe, actualiza ese producto y conserva su id.
 * Las filas sin nombre o sin precio válido se omiten y se cuentan.
 */
internal fun productosDesdeCsv(
    texto: String,
    existentes: List<Product>,
    idBase: Long = System.currentTimeMillis()
): ResultadoImportacion {
    val porNombre = existentes.associateBy { it.name.trim().lowercase() }.toMutableMap()
    val guardar = LinkedHashMap<String, Product>()
    var nuevos = 0
    var actualizados = 0
    var omitidos = 0
    var siguiente = 0L
    texto.removePrefix("\uFEFF").lineSequence().forEachIndexed { index, cruda ->
        val linea = cruda.trim()
        if (linea.isEmpty()) return@forEachIndexed
        val cols = partesCsv(linea).map { it.trim() }
        // Cabecera: la primera fila que nombra las columnas no es un producto
        if (index == 0 && cols.any { it.lowercase() == "nombre" }) return@forEachIndexed
        val categoria = cols.getOrElse(0) { "" }
        val subcategoria = cols.getOrElse(1) { "" }
        val nombre = cols.getOrElse(2) { "" }
        val usd = precioCsv(cols.getOrElse(3) { "" })
        val cup = precioCsv(cols.getOrElse(4) { "" })
        if (nombre.isBlank() || (usd.isEmpty() && cup.isEmpty())) {
            omitidos++
            return@forEachIndexed
        }
        val clave = nombre.lowercase()
        val previo = guardar[clave] ?: porNombre[clave]
        if (previo != null) {
            guardar[clave] = previo.copy(
                category = categoria,
                subcategory = subcategoria,
                name = nombre,
                priceUsd = usd,
                priceCup = cup
            )
            actualizados++
        } else {
            val nuevo = Product(
                id = idBase + siguiente++,
                category = categoria,
                name = nombre,
                priceUsd = usd,
                priceCup = cup,
                subcategory = subcategoria
            )
            guardar[clave] = nuevo
            nuevos++
        }
    }
    return ResultadoImportacion(guardar.values.toList(), nuevos, actualizados, omitidos)
}

/** Suma legible de lo importado para el aviso al usuario */
internal fun resumenImportacion(r: ResultadoImportacion): String =
    "${r.nuevos} nuevos, ${r.actualizados} actualizados, ${r.omitidos} omitidos"
