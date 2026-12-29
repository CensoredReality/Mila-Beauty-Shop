package com.minegociobelleza

import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Escritor mínimo de libros .xlsx (Office Open XML).
 *
 * No usa ninguna librería externa: arma el ZIP y los XML a mano. Así el archivo
 * abre en Excel, Google Sheets y LibreOffice, funciona sin conexión y no necesita
 * reglas de R8 ni reflexión.
 *
 * Estilos, fuentes, rellenos y bordes se guardan sin duplicados.
 */

/** Alineación horizontal de una celda */
enum class XAlign { DEFAULT, LEFT, CENTER, RIGHT }

/** Alineación vertical de una celda */
enum class XValign { DEFAULT, TOP, CENTER, BOTTOM }

/**
 * Estilo de una celda. Dos estilos con los mismos valores ocupan una sola
 * entrada dentro del archivo.
 *
 * @param numFmt formato numérico de Excel, por ejemplo [FORMATO_USD].
 * @param fill color de relleno en hexadecimal sin alfa, por ejemplo "0E6640".
 * @param border color del borde fino en hexadecimal sin alfa.
 */
data class XStyle(
    val numFmt: String? = null,
    val bold: Boolean = false,
    val size: Double = 11.0,
    val fill: String? = null,
    val textColor: String? = null,
    val align: XAlign = XAlign.DEFAULT,
    val valign: XValign = XValign.DEFAULT,
    val wrap: Boolean = false,
    val border: String? = null
)

/** Una celda del libro */
sealed class XCell {
    data class Txt(val text: String, val style: XStyle? = null) : XCell()
    data class Num(val value: Double, val style: XStyle? = null) : XCell()
    data class Formula(val expr: String, val cached: Double = 0.0, val style: XStyle? = null) : XCell()
}

/** Una fila del libro */
class XRow(val index: Int) {
    internal val cells = sortedMapOf<Int, XCell>()
    var height: Double? = null

    fun texto(col: Int, texto: String, style: XStyle? = null): XRow {
        cells[col] = XCell.Txt(texto, style); return this
    }

    fun numero(col: Int, valor: Double, style: XStyle? = null): XRow {
        cells[col] = XCell.Num(valor, style); return this
    }

    fun formula(col: Int, expr: String, cache: Double = 0.0, style: XStyle? = null): XRow {
        cells[col] = XCell.Formula(expr, cache, style); return this
    }
}

internal data class XCol(val desde: Int, val hasta: Int, val ancho: Double)

/** Una hoja del libro */
class XSheet(val nombre: String) {
    internal val rows = mutableListOf<XRow>()
    internal val cols = mutableListOf<XCol>()
    internal val merges = mutableListOf<String>()
    internal var filasCongeladas = 0
    internal var columnasCongeladas = 0
    internal var autoFiltro: String? = null
    var mostrarCuadricula: Boolean = true
    private var siguiente = 1

    /** Añade una fila (con altura opcional) y la devuelve */
    fun fila(altura: Double? = null): XRow {
        val r = XRow(siguiente++)
        r.height = altura
        rows.add(r)
        return r
    }

    /** Deja una fila vacía como separación */
    fun espacio(altura: Double? = null) {
        val r = XRow(siguiente++)
        r.height = altura
        rows.add(r)
    }

    fun ancho(col: Int, ancho: Double) { cols.add(XCol(col, col, ancho)) }

    fun combinar(fila1: Int, col1: Int, fila2: Int, col2: Int) {
        merges.add(if (fila1 == fila2 && col1 == col2) xRef(fila1, col1) else "${xRef(fila1, col1)}:${xRef(fila2, col2)}")
    }
}

/** Libro completo listo para guardar como .xlsx */
class XWorkbook(private val titulo: String, private val autor: String = "Vendí") {
    private val hojas = mutableListOf<XSheet>()

    fun hoja(nombre: String): XSheet = XSheet(nombre).also { hojas.add(it) }

    fun bytes(): ByteArray {
        val indices = HashMap<XStyle, Int>()
        val fuentes = mutableListOf<String>()
        val rellenos = mutableListOf(
            "<fill><patternFill patternType=\"none\"/></fill>",
            "<fill><patternFill patternType=\"gray125\"/></fill>"
        )
        val bordes = mutableListOf("<border><left/><right/><top/><bottom/><diagonal/></border>")
        val formatos = mutableListOf<String>()
        val xfs = mutableListOf<String>()

        fun idDe(estilo: XStyle?): Int {
            val s = estilo ?: XStyle()
            indices[s]?.let { return it }

            val fuente = buildString {
                append("<font>")
                if (s.bold) append("<b/>")
                append("<sz val=\"").append(decimal(s.size)).append("\"/>")
                append("<color rgb=\"FF").append(s.textColor ?: COLOR_TEXTO).append("\"/>")
                append("<name val=\"Calibri\"/><family val=\"2\"/>")
                append("</font>")
            }
            var i = fuentes.indexOf(fuente)
            if (i < 0) { fuentes.add(fuente); i = fuentes.size - 1 }
            val fuenteId = i

            var rellenoId = 0
            if (s.fill != null) {
                val relleno = "<fill><patternFill patternType=\"solid\">" +
                    "<fgColor rgb=\"FF${s.fill}\"/><bgColor indexed=\"64\"/></patternFill></fill>"
                var j = rellenos.indexOf(relleno)
                if (j < 0) { rellenos.add(relleno); j = rellenos.size - 1 }
                rellenoId = j
            }

            var formatoId = 0
            if (s.numFmt != null) {
                var k = formatos.indexOf(s.numFmt)
                if (k < 0) { formatos.add(s.numFmt); k = formatos.size - 1 }
                formatoId = 164 + k
            }

            var bordeId = 0
            if (s.border != null) {
                val c = "<color rgb=\"FF${s.border}\"/>"
                val borde = "<border><left style=\"thin\">$c</left><right style=\"thin\">$c</right>" +
                    "<top style=\"thin\">$c</top><bottom style=\"thin\">$c</bottom><diagonal/></border>"
                var m = bordes.indexOf(borde)
                if (m < 0) { bordes.add(borde); m = bordes.size - 1 }
                bordeId = m
            }

            val alineacion = buildString {
                if (s.align != XAlign.DEFAULT || s.valign != XValign.DEFAULT || s.wrap) {
                    append("<alignment")
                    if (s.align != XAlign.DEFAULT) append(" horizontal=\"").append(s.align.name.lowercase()).append("\"")
                    if (s.valign != XValign.DEFAULT) append(" vertical=\"").append(s.valign.name.lowercase()).append("\"")
                    if (s.wrap) append(" wrapText=\"1\"")
                    append("/>")
                }
            }
            val xf = buildString {
                append("<xf numFmtId=\"").append(formatoId).append("\" fontId=\"").append(fuenteId)
                append("\" fillId=\"").append(rellenoId).append("\" borderId=\"").append(bordeId)
                append("\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\"")
                append(" applyNumberFormat=\"").append(if (formatoId > 0) 1 else 0).append("\"")
                append(" applyAlignment=\"").append(if (alineacion.isEmpty()) 0 else 1).append("\">")
                append(alineacion).append("</xf>")
            }
            var n = xfs.indexOf(xf)
            if (n < 0) { xfs.add(xf); n = xfs.size - 1 }
            indices[s] = n
            return n
        }

        // El estilo 0 es el normal del libro
        idDe(XStyle())

        val hojasXml = hojas.mapIndexed { i, h -> hojaXml(h, i == 0, ::idDe) }

        val salida = ByteArrayOutputStream()
        ZipOutputStream(salida).use { zip ->
            fun add(nombre: String, texto: String) {
                zip.putNextEntry(ZipEntry(nombre))
                zip.write(texto.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            add("[Content_Types].xml", contentTypes())
            add("_rels/.rels", relsLibro())
            add("docProps/core.xml", coreXml())
            add("docProps/app.xml", appXml())
            add("xl/workbook.xml", workbookXml())
            add("xl/_rels/workbook.xml.rels", workbookRels())
            add("xl/styles.xml", stylesXml(fuentes, rellenos, bordes, formatos, xfs))
            hojasXml.forEachIndexed { i, xml -> add("xl/worksheets/sheet${i + 1}.xml", xml) }
        }
        return salida.toByteArray()
    }

    private fun contentTypes(): String = buildString {
        append(CABECERA)
        append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
        append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
        append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>")
        append("<Override PartName=\"/xl/workbook.xml\" ")
        append("ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>")
        append("<Override PartName=\"/xl/styles.xml\" ")
        append("ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>")
        hojas.indices.forEach {
            append("<Override PartName=\"/xl/worksheets/sheet${it + 1}.xml\" ")
            append("ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>")
        }
        append("<Override PartName=\"/docProps/core.xml\" ")
        append("ContentType=\"application/vnd.openxmlformats-package.core-properties+xml\"/>")
        append("<Override PartName=\"/docProps/app.xml\" ")
        append("ContentType=\"application/vnd.openxmlformats-officedocument.extended-properties+xml\"/>")
        append("</Types>")
    }

    private fun relsLibro(): String = buildString {
        append(CABECERA)
        append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
        append("<Relationship Id=\"rId1\" ")
        append("Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" ")
        append("Target=\"xl/workbook.xml\"/>")
        append("<Relationship Id=\"rId2\" ")
        append("Type=\"http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties\" ")
        append("Target=\"docProps/core.xml\"/>")
        append("<Relationship Id=\"rId3\" ")
        append("Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/extended-properties\" ")
        append("Target=\"docProps/app.xml\"/>")
        append("</Relationships>")
    }

    private fun workbookXml(): String = buildString {
        append(CABECERA)
        append("<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" ")
        append("xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">")
        append("<workbookPr/>")
        append("<sheets>")
        hojas.forEachIndexed { i, h ->
            append("<sheet name=\"").append(xmlAtributo(h.nombre)).append("\" sheetId=\"").append(i + 1)
            append("\" r:id=\"rId").append(i + 1).append("\"/>")
        }
        append("</sheets>")
        // fullCalcOnLoad: Excel y Sheets recalculan las fórmulas al abrir
        append("<calcPr calcId=\"191029\" fullCalcOnLoad=\"1\"/>")
        append("</workbook>")
    }

    private fun workbookRels(): String = buildString {
        append(CABECERA)
        append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
        hojas.indices.forEach {
            append("<Relationship Id=\"rId").append(it + 1).append("\" ")
            append("Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" ")
            append("Target=\"worksheets/sheet").append(it + 1).append(".xml\"/>")
        }
        append("<Relationship Id=\"rId").append(hojas.size + 1).append("\" ")
        append("Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" ")
        append("Target=\"styles.xml\"/>")
        append("</Relationships>")
    }

    private fun stylesXml(
        fuentes: List<String>,
        rellenos: List<String>,
        bordes: List<String>,
        formatos: List<String>,
        xfs: List<String>
    ): String = buildString {
        append(CABECERA)
        append("<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
        if (formatos.isNotEmpty()) {
            append("<numFmts count=\"").append(formatos.size).append("\">")
            formatos.forEachIndexed { i, f ->
                append("<numFmt numFmtId=\"").append(164 + i).append("\" formatCode=\"")
                append(xmlAtributo(f)).append("\"/>")
            }
            append("</numFmts>")
        }
        append("<fonts count=\"").append(fuentes.size).append("\">")
        fuentes.forEach { append(it) }
        append("</fonts>")
        append("<fills count=\"").append(rellenos.size).append("\">")
        rellenos.forEach { append(it) }
        append("</fills>")
        append("<borders count=\"").append(bordes.size).append("\">")
        bordes.forEach { append(it) }
        append("</borders>")
        append("<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>")
        append("<cellXfs count=\"").append(xfs.size).append("\">")
        xfs.forEach { append(it) }
        append("</cellXfs>")
        append("<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles>")
        append("<dxfs count=\"0\"/>")
        append("<tableStyles count=\"0\" defaultTableStyle=\"TableStyleMedium2\" defaultPivotStyle=\"PivotStyleLight16\"/>")
        append("</styleSheet>")
    }

    private fun coreXml(): String = buildString {
        append(CABECERA)
        append("<cp:coreProperties ")
        append("xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/core-properties\" ")
        append("xmlns:dc=\"http://purl.org/dc/elements/1.1/\" ")
        append("xmlns:dcterms=\"http://purl.org/dc/terms/\" ")
        append("xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\">")
        append("<dc:title>").append(xmlTexto(titulo)).append("</dc:title>")
        append("<dc:creator>").append(xmlTexto(autor)).append("</dc:creator>")
        append("<cp:lastModifiedBy>").append(xmlTexto(autor)).append("</cp:lastModifiedBy>")
        append("</cp:coreProperties>")
    }

    private fun appXml(): String = buildString {
        append(CABECERA)
        append("<Properties xmlns=\"http://schemas.openxmlformats.org/officeDocument/2006/extended-properties\" ")
        append("xmlns:vt=\"http://schemas.openxmlformats.org/officeDocument/2006/docPropsVTypes\">")
        append("<Application>").append(xmlTexto(autor)).append("</Application>")
        append("</Properties>")
    }
}

private const val CABECERA = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"

private const val COLOR_TEXTO = "1F2A24"

/** Convierte un número de columna en su letra: 1 -> A, 27 -> AA */
fun letraColumna(col: Int): String {
    var n = col
    val s = StringBuilder()
    while (n > 0) {
        val m = (n - 1) % 26
        s.insert(0, ('A' + m))
        n = (n - 1) / 26
    }
    return if (s.isEmpty()) "A" else s.toString()
}

/** Referencia de celda: (2, 3) -> "C2" */
fun xRef(fila: Int, col: Int): String = letraColumna(col) + fila

/** Escapa un texto para que quepa dentro de un XML (contenido, no atributo) */
internal fun xmlTexto(valor: String): String = buildString(valor.length + 8) {
    valor.forEach { ch ->
        when {
            ch == '&' -> append("&amp;")
            ch == '<' -> append("&lt;")
            ch == '>' -> append("&gt;")
            ch.code < 0x20 && ch != '\t' && ch != '\n' -> Unit // caracteres de control fuera
            ch.code == 0xFFFE || ch.code == 0xFFFF -> Unit
            else -> append(ch)
        }
    }
}

/** Escapa un texto para un atributo entre comillas dobles */
internal fun xmlAtributo(valor: String): String =
    xmlTexto(valor).replace("\"", "&quot;").replace("'", "&apos;")

/** Número en texto plano para el XML (sin notación científica) */
internal fun numeroXml(valor: Double): String {
    if (valor.isNaN() || valor.isInfinite()) return "0"
    val bd = BigDecimal.valueOf(valor).stripTrailingZeros()
    if (bd.scale() < 0) return bd.setScale(0).toPlainString()
    return bd.toPlainString()
}

private fun decimal(valor: Double): String = numeroXml(valor)

private fun hojaXml(hoja: XSheet, primera: Boolean, idDe: (XStyle?) -> Int): String {
    val usadas = hoja.rows.filter { it.cells.isNotEmpty() }
    val maxFila = usadas.maxOfOrNull { it.index } ?: 1
    val maxCol = usadas.maxOfOrNull { r -> r.cells.keys.lastOrNull() ?: 1 } ?: 1

    val sb = StringBuilder()
    sb.append(CABECERA)
    sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" ")
    sb.append("xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">")
    sb.append("<dimension ref=\"A1:").append(xRef(maxFila, maxCol)).append("\"/>")

    sb.append("<sheetViews><sheetView")
    if (primera) sb.append(" tabSelected=\"1\"")
    if (!hoja.mostrarCuadricula) sb.append(" showGridLines=\"0\"")
    sb.append(" workbookViewId=\"0\">")
    val filas = hoja.filasCongeladas
    val columnas = hoja.columnasCongeladas
    if (filas > 0 || columnas > 0) {
        val panel = when {
            columnas > 0 && filas > 0 -> "bottomRight"
            columnas > 0 -> "topRight"
            else -> "bottomLeft"
        }
        val esquina = xRef(filas + 1, columnas + 1)
        sb.append("<pane")
        if (columnas > 0) sb.append(" xSplit=\"").append(columnas).append("\"")
        if (filas > 0) sb.append(" ySplit=\"").append(filas).append("\"")
        sb.append(" topLeftCell=\"").append(esquina).append("\" activePane=\"").append(panel)
        sb.append("\" state=\"frozen\"/>")
        sb.append("<selection pane=\"").append(panel).append("\" activeCell=\"").append(esquina)
        sb.append("\" sqref=\"").append(esquina).append("\"/>")
    }
    sb.append("</sheetView></sheetViews>")
    sb.append("<sheetFormatPr defaultRowHeight=\"15\"/>")

    if (hoja.cols.isNotEmpty()) {
        sb.append("<cols>")
        hoja.cols.forEach { c ->
            sb.append("<col min=\"").append(c.desde).append("\" max=\"").append(c.hasta)
            sb.append("\" width=\"").append(decimal(c.ancho)).append("\" customWidth=\"1\"/>")
        }
        sb.append("</cols>")
    }

    sb.append("<sheetData>")
    usadas.forEach { fila ->
        sb.append("<row r=\"").append(fila.index).append("\"")
        fila.height?.let { sb.append(" ht=\"").append(decimal(it)).append("\" customHeight=\"1\"") }
        sb.append(">")
        fila.cells.forEach { (col, cell) ->
            val ref = xRef(fila.index, col)
            val estilo = when (cell) {
                is XCell.Txt -> cell.style
                is XCell.Num -> cell.style
                is XCell.Formula -> cell.style
            }
            val s = idDe(estilo)
            when (cell) {
                is XCell.Txt -> {
                    sb.append("<c r=\"").append(ref).append("\" s=\"").append(s).append("\" t=\"inlineStr\">")
                    sb.append("<is><t xml:space=\"preserve\">").append(xmlTexto(cell.text)).append("</t></is></c>")
                }
                is XCell.Num -> {
                    sb.append("<c r=\"").append(ref).append("\" s=\"").append(s).append("\">")
                    sb.append("<v>").append(numeroXml(cell.value)).append("</v></c>")
                }
                is XCell.Formula -> {
                    sb.append("<c r=\"").append(ref).append("\" s=\"").append(s).append("\">")
                    sb.append("<f>").append(xmlTexto(cell.expr)).append("</f>")
                    sb.append("<v>").append(numeroXml(cell.cached)).append("</v></c>")
                }
            }
        }
        sb.append("</row>")
    }
    sb.append("</sheetData>")

    hoja.autoFiltro?.let { sb.append("<autoFilter ref=\"").append(it).append("\"/>") }
    if (hoja.merges.isNotEmpty()) {
        sb.append("<mergeCells count=\"").append(hoja.merges.size).append("\">")
        hoja.merges.forEach { sb.append("<mergeCell ref=\"").append(it).append("\"/>") }
        sb.append("</mergeCells>")
    }
    sb.append("<pageMargins left=\"0.5\" right=\"0.5\" top=\"0.6\" bottom=\"0.6\" header=\"0.3\" footer=\"0.3\"/>")
    sb.append("</worksheet>")
    return sb.toString()
}
