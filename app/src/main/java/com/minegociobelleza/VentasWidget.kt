package com.minegociobelleza

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.RemoteViews
import kotlinx.coroutines.runBlocking
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/** Widget de inicio: dibujado a medida con lo cobrado hoy, la semana y tres accesos rápidos */
class VentasWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        val app = context.applicationContext
        // Un solo hilo: si llegan varios avisos seguidos, se dibujan en orden sin choques
        ejecutor.execute {
            try { pintar(app, appWidgetIds) } finally { pending.finish() }
        }
    }

    companion object {
        private val ejecutor = Executors.newSingleThreadExecutor()

        /** Se llama cuando cambian las ventas o los pedidos */
        fun actualizar(context: Context) {
            // En modo demo el widget real no se toca
            if (Demo.activo) return
            val app = context.applicationContext
            ejecutor.execute { runCatching { pintar(app, null) } }
        }

        private fun pintar(context: Context, ids: IntArray?) {
            val manager = AppWidgetManager.getInstance(context)
            val todos = ids ?: manager.getAppWidgetIds(ComponentName(context, VentasWidget::class.java))
            if (todos.isEmpty()) return
            val datos = recopilar(context)
            val densidad = context.resources.displayMetrics.density
            todos.forEach { id ->
                // Tamaño real de la celda en este teléfono (en dp), menos el espacio de los botones
                val opciones = manager.getAppWidgetOptions(id)
                val anchoDp = opciones.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
                val altoDp = opciones.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 180)
                // El bitmap debe medir igual que el espacio de la imagen: al alto total se le
                // quita el relleno (16dp), el margen (6dp) y la fila de botones (44dp + 6dp)
                val wPx = ((anchoDp - 16) * densidad).toInt().coerceAtLeast(120)
                val hPx = ((altoDp - 72) * densidad).toInt().coerceAtLeast(72)
                val bmp = dibujarWidget(datos, wPx, hPx, densidad)
                manager.updateAppWidget(id, vista(context, bmp, id, datos))
            }
        }

        private fun recopilar(context: Context): DatosWidget {
            val prefs = Demo.prefs(context)
            val tasa = MoneyHelper.parse(prefs.getString("rate", "") ?: "") ?: BigDecimal.ZERO
            val db = AppDatabase.get(context)
            val todas = runCatching { runBlocking { db.sales().all() } }.getOrDefault(emptyList())
            val pedidos = runCatching { runBlocking { db.pedidos().all() }.size }.getOrDefault(0)
            val pagadas = todas.filter { it.isPaid }

            // USD y CUP (neto de vuelto) de una venta; las antiguas solo tienen el total en USD
            fun usdDe(s: LocalSale): BigDecimal {
                val antigua = s.paidUsd.isEmpty() && s.paidCup.isEmpty() && s.otherAmt.isEmpty()
                return if (antigua) MoneyHelper.parse(s.amountUsd) ?: BigDecimal.ZERO
                else MoneyHelper.parse(s.paidUsd) ?: BigDecimal.ZERO
            }
            fun cupDe(s: LocalSale): BigDecimal {
                val antigua = s.paidUsd.isEmpty() && s.paidCup.isEmpty() && s.otherAmt.isEmpty()
                if (antigua) return BigDecimal.ZERO
                return (MoneyHelper.parse(s.paidCup) ?: BigDecimal.ZERO)
                    .subtract(MoneyHelper.parse(s.vueltoCup) ?: BigDecimal.ZERO)
            }
            fun aUsd(cup: BigDecimal): BigDecimal =
                if (tasa.signum() > 0) cup.divide(tasa, 4, RoundingMode.HALF_UP) else BigDecimal.ZERO

            val fmtKey = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val hoy = fmtKey.format(Date())
            val hoyV = pagadas.filter { it.dateKey == hoy }
            val usdHoy = hoyV.fold(BigDecimal.ZERO) { a, s -> a.add(usdDe(s)) }
            val cupHoy = hoyV.fold(BigDecimal.ZERO) { a, s -> a.add(cupDe(s)) }
            val totalHoy = usdHoy.add(aUsd(cupHoy))
            val parteUsd = if (totalHoy.signum() > 0) usdHoy.divide(totalHoy, 4, RoundingMode.HALF_UP).toFloat() else 0f

            // Últimos 7 días (en USD equivalentes)
            val cal = Calendar.getInstance()
            val dias = (6 downTo 0).map { diff ->
                Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -diff) }
            }
            val claves = dias.map { fmtKey.format(it.time) }
            val semana = claves.map { k ->
                pagadas.filter { it.dateKey == k }
                    .fold(BigDecimal.ZERO) { a, s -> a.add(usdDe(s)).add(aUsd(cupDe(s))) }.toFloat()
            }
            val letras = dias.map {
                SimpleDateFormat("EEE", Locale("es")).format(it.time).take(1).uppercase()
            }

            val fecha = SimpleDateFormat("EEE d MMM", Locale("es")).format(cal.time).replace(".", "")
            val ultima = hoyV.maxByOrNull { it.id }?.let { SimpleDateFormat("HH:mm", Locale.US).format(Date(it.id)) } ?: "—"

            return DatosWidget(
                hayVentas = hoyV.isNotEmpty(),
                fecha = fecha,
                textoUsd = "${catalogMoney(usdHoy)} USD",
                textoCup = if (cupHoy.signum() > 0) "+ ${catalogMoney(cupHoy)} CUP" else "",
                ventas = hoyV.size,
                ultima = ultima,
                pedidos = pedidos,
                parteUsd = parteUsd,
                semana = semana,
                letrasSemana = letras
            )
        }

        private fun vista(context: Context, bmp: Bitmap, id: Int, datos: DatosWidget): RemoteViews {
            val v = RemoteViews(context.packageName, R.layout.widget_ventas)
            v.setImageViewBitmap(R.id.w_imagen, bmp)
            // Las cifras están en el mapa de bits: se leen por el lector de pantalla
            v.setContentDescription(R.id.w_imagen, descripcionWidget(datos))
            fun acceso(numero: Int, accion: String): PendingIntent {
                val codigo = id * 10 + numero
                val intent = Intent(context, MainActivity::class.java)
                    .putExtra("accion", accion)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                return PendingIntent.getActivity(
                    context, codigo, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            }
            v.setOnClickPendingIntent(R.id.w_btn_venta, acceso(1, "nueva_venta"))
            v.setOnClickPendingIntent(R.id.w_btn_cierre, acceso(2, "cierre"))
            v.setOnClickPendingIntent(R.id.w_btn_pedidos, acceso(3, "pedidos"))
            v.setOnClickPendingIntent(R.id.w_btn_voz, acceso(5, "voz"))
            v.setOnClickPendingIntent(R.id.w_imagen, acceso(4, ""))
            return v
        }
    }
}
