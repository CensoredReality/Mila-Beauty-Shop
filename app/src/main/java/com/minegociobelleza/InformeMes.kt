package com.minegociobelleza

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Todo lo que necesita el informe de un mes */
data class ResumenMes(
    val anio: Int,
    val mes: Int,
    val ventas: Int,
    val cobradas: Int,
    val porCobrar: Int,
    val totalUsd: BigDecimal,
    val clientes: Int,
    val mayoristas: Int,
    val mejorDia: String?,
    val mejorDiaUsd: BigDecimal?,
    val topProductos: List<Pair<String, Int>>,
    val comparacion: String? = null
) {
    val hayVentas: Boolean get() = ventas > 0
}

private val MESES = listOf(
    "enero", "febrero", "marzo", "abril", "mayo", "junio",
    "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"
)

/** Nombre del mes en minúscula; 1 = enero */
internal fun nombreMes(mes: Int): String = MESES[(mes - 1).coerceIn(0, 11)]

/** Frase corta que compara lo cobrado del mes con el mes anterior; null si no hay nada que comparar */
internal fun comparacionMes(actual: BigDecimal, previo: BigDecimal): String? {
    if (previo.signum() <= 0) return if (actual.signum() > 0) "Sin ventas el mes anterior" else null
    val pct = actual.subtract(previo)
        .divide(previo, 4, RoundingMode.HALF_UP)
        .multiply(BigDecimal(100))
        .setScale(1, RoundingMode.HALF_UP)
    return when {
        pct.compareTo(BigDecimal.ZERO) == 0 -> "Igual que el mes anterior"
        pct > BigDecimal.ZERO -> "Subió ${catalogMoney(pct)} % vs mes anterior"
        else -> "Bajó ${catalogMoney(pct.abs())} % vs mes anterior"
    }
}

/**
 * Resumen de un mes a partir de la lista completa de ventas.
 * [mes] va de 1 a 12 y [anio] es el año completo, por ejemplo 2026.
 */
fun resumenDelMes(sales: List<LocalSale>, anio: Int, mes: Int): ResumenMes {
    val prefijo = String.format(Locale.US, "%04d-%02d", anio, mes)
    val delMes = sales.filter { it.dateKey.startsWith(prefijo) }
    val pagadas = delMes.filter { it.isPaid }

    val porDia = pagadas.groupBy { it.dateKey }
        .mapValues { (_, lista) -> totalUsd(lista) }
    val mejorDia = porDia.entries.maxByOrNull { it.value }

    val top = pagadas
        .groupingBy { it.product.trim().ifBlank { "Sin producto" } }
        .eachCount()
        .entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        .take(3)
        .map { it.key to it.value }

    val clientes = delMes
        .map { it.client.trim() }
        .filter { !esClienteGenerico(it) }
        .distinctBy { it.lowercase(Locale.US) }
        .size

    // Mes anterior: para comparar lo cobrado
    val (anioPrevio, mesPrevio) = if (mes == 1) (anio - 1) to 12 else anio to (mes - 1)
    val prefijoPrevio = String.format(Locale.US, "%04d-%02d", anioPrevio, mesPrevio)
    val totalPrevio = totalUsd(sales.filter { it.dateKey.startsWith(prefijoPrevio) })
    val totalDelMes = totalUsd(delMes)

    return ResumenMes(
        anio = anio,
        mes = mes,
        ventas = delMes.size,
        cobradas = pagadas.size,
        porCobrar = delMes.size - pagadas.size,
        totalUsd = totalDelMes,
        clientes = clientes,
        mayoristas = delMes.count { it.wholesale },
        mejorDia = mejorDia?.key,
        mejorDiaUsd = mejorDia?.value,
        topProductos = top,
        comparacion = comparacionMes(totalDelMes, totalPrevio)
    )
}

// ---------- Imagen del informe ----------

private const val ANCHO = 1080
private const val ALTO = 1440
private val VERDE = 0xFF145A43.toInt()
private val DORADO = 0xFFF6C344.toInt()
private val FONDO = 0xFFF5F8F6.toInt()
private val TARJETA = 0xFFFFFFFF.toInt()
private val TINTA = 0xFF10201A.toInt()
private val TINTA_SUAVE = 0xFF566B63.toInt()
private val BORDE = 0xFFDCE6E1.toInt()

private fun textoPaint(tamano: Float, color: Int, negrita: Boolean = false): Paint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = tamano
        this.color = color
        typeface = Typeface.create(Typeface.DEFAULT, if (negrita) Typeface.BOLD else Typeface.NORMAL)
    }

/** Recorta un texto con puntos suspensivos si no cabe en el ancho dado */
private fun Paint.recortar(texto: String, anchoMax: Float): String {
    if (measureText(texto) <= anchoMax) return texto
    var fin = texto.length
    while (fin > 1 && measureText(texto.substring(0, fin) + "…") > anchoMax) fin--
    return texto.substring(0, fin).trimEnd() + "…"
}

private fun Canvas.caja(arriba: Float, abajo: Float, relleno: Int, borde: Int? = null) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = relleno }
    val rect = RectF(60f, arriba, (ANCHO - 60).toFloat(), abajo)
    drawRoundRect(rect, 44f, 44f, paint)
    if (borde != null) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = borde
        drawRoundRect(rect, 44f, 44f, paint)
    }
}

/** Dibuja el informe del mes como una imagen lista para compartir; nunca devuelve null */
fun dibujarInformeMes(r: ResumenMes, negocio: String, fechaTexto: String): Bitmap {
    val bmp = Bitmap.createBitmap(ANCHO, ALTO, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(FONDO)

    val titulo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 34f
        // Verde oscuro: el dorado sobre fondo claro no se leía (contraste 1.5)
        color = VERDE
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val nombre = "${negocio.trim().ifBlank { "Mi negocio" }}"
    c.drawText(titulo.recortar(nombre, ANCHO - 160f), 104f, 148f, titulo)

    // Cabecera verde con el total del mes
    c.caja(190f, 660f, VERDE)
    val mes = textoPaint(66f, 0xFFFFFFFF.toInt(), true)
    c.drawText("${nombreMes(r.mes).replaceFirstChar { it.uppercase() }} ${r.anio}", 104f, 330f, mes)
    val etiqueta = textoPaint(34f, 0xB8FFFFFF.toInt())
    c.drawText("Cobrado en el mes", 104f, 420f, etiqueta)
    val total = textoPaint(92f, 0xFFFFFFFF.toInt(), true)
    c.drawText("≈ ${montoUsd(r.totalUsd)} USD", 104f, 530f, total)
    if (r.comparacion != null) {
        c.drawText(r.comparacion, 104f, 586f, textoPaint(32f, DORADO, true))
    }
    val resumen = textoPaint(32f, 0xC8FFFFFF.toInt())
    val linea1 = "${r.ventas} ${if (r.ventas == 1) "venta" else "ventas"} · " +
        "${r.cobradas} cobradas · ${r.porCobrar} por cobrar"
    c.drawText(linea1, 104f, if (r.comparacion != null) 634f else 612f, resumen)

    // Tarjeta de números
    c.caja(690f, 1010f, TARJETA, BORDE)
    val encabezado = textoPaint(38f, TINTA, true)
    c.drawText("Tus números", 104f, 770f, encabezado)
    val clave = textoPaint(34f, TINTA_SUAVE)
    val valor = textoPaint(34f, TINTA, true)
    val filas = buildList {
        add("Clientes distintos" to r.clientes.toString())
        add("Ventas mayoristas" to r.mayoristas.toString())
        add(
            "Mejor día" to
                if (r.mejorDia != null && r.mejorDiaUsd != null)
                    "${r.mejorDia.split("-").reversed().joinToString("/")} · ${montoUsd(r.mejorDiaUsd)} USD"
                else "—"
        )
    }
    filas.forEachIndexed { i, (k, v) ->
        val y = 850f + i * 58f
        c.drawText(k, 104f, y, clave)
        val ancho = valor.measureText(v)
        c.drawText(v, (ANCHO - 104).toFloat() - ancho, y, valor)
    }

    // Lo más vendido
    c.caja(1040f, 1310f, TARJETA, BORDE)
    c.drawText("Lo más vendido", 104f, 1114f, encabezado)
    val fila = textoPaint(33f, TINTA)
    if (r.topProductos.isEmpty()) {
        c.drawText("Sin ventas cobradas este mes.", 104f, 1186f, textoPaint(32f, TINTA_SUAVE))
    } else {
        r.topProductos.forEachIndexed { i, (producto, veces) ->
            val y = 1184f + i * 52f
            val derecha = "$veces ${if (veces == 1) "venta" else "ventas"}"
            val enMedio = textoPaint(33f, TINTA)
            val anchoDer = enMedio.measureText(derecha)
            c.drawText("${i + 1}. " + enMedio.recortar(producto, 780f), 104f, y, fila)
            c.drawText(derecha, (ANCHO - 104).toFloat() - anchoDer, y, textoPaint(33f, TINTA_SUAVE))
        }
    }

    // Pie
    val pie = textoPaint(28f, TINTA_SUAVE)
    c.drawText("Hecho con Vendí · $fechaTexto", 104f, 1392f, pie)
    return bmp
}

/** Guarda la imagen en la caché y abre el menú para compartirla */
internal fun compartirInformeMes(context: Context, bitmap: Bitmap, anio: Int, mes: Int) {
    val dir = File(context.cacheDir, "exportar").apply { mkdirs() }
    val file = File(dir, "informe-${anio}-${String.format(Locale.US, "%02d", mes)}.png")
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(context, "com.minegociobelleza.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(Intent.createChooser(send, "Compartir informe")) }
}

/** Hoja con el informe del mes en pantalla y el botón para compartirlo */
@Composable
fun InformeMesDialog(sales: List<LocalSale>, onClose: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { Demo.prefs(context) }
    val negocio = prefs.getString("biz_name", "") ?: ""
    val hoy = remember { Calendar.getInstance() }
    var desfase by remember { mutableIntStateOf(0) }

    val calendario = remember(desfase) {
        (hoy.clone() as Calendar).apply { add(Calendar.MONTH, desfase) }
    }
    val anio = calendario.get(Calendar.YEAR)
    val mes = calendario.get(Calendar.MONTH) + 1
    val resumen = remember(sales, anio, mes) { resumenDelMes(sales, anio, mes) }
    val fechaTexto = remember { SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date()) }
    val imagen = remember(resumen, negocio) { dibujarInformeMes(resumen, negocio, fechaTexto) }

    VendiFullScreen(
        title = "Informe del mes",
        onClose = onClose,
        bottomBar = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { desfase-- },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                ) { Text("‹ Mes", maxLines = 1, softWrap = false) }
                PrimaryActionButton(
                    text = "Compartir",
                    onClick = { compartirInformeMes(context, imagen, anio, mes) },
                    modifier = Modifier.weight(1.5f)
                )
                OutlinedButton(
                    onClick = { if (desfase < 0) desfase++ },
                    enabled = desfase < 0,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                ) { Text("Mes ›", maxLines = 1, softWrap = false) }
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                if (resumen.hayVentas) "Así se ve tu mes. Compártelo como imagen con quien quieras."
                else "No hay ventas en este mes. Igual puedes cambiar de mes o compartir la imagen.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Image(
                bitmap = imagen.asImageBitmap(),
                contentDescription = "Informe de ${nombreMes(mes)} de $anio",
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
