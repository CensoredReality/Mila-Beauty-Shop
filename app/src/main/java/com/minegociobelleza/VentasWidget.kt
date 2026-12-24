package com.minegociobelleza

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.runBlocking

/** Widget de inicio: muestra lo cobrado hoy. Al tocarlo abre una nueva venta */
class VentasWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        Thread {
            try { pintar(context, appWidgetIds) } finally { pending.finish() }
        }.start()
    }

    companion object {
        /** Se llama cuando cambian las ventas, para que el widget se actualice */
        fun actualizar(context: Context) {
            Thread { pintar(context, null) }.start()
        }

        private fun pintar(context: Context, ids: IntArray?) {
            val manager = AppWidgetManager.getInstance(context)
            val hoy = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val ventas = runCatching {
                runBlocking { AppDatabase.get(context).sales().all() }.filter { it.dateKey == hoy && it.isPaid }
            }.getOrDefault(emptyList())
            val total = if (ventas.isEmpty()) "Sin ventas hoy" else cobrado(ventas)
            val todos = ids ?: manager.getAppWidgetIds(ComponentName(context, VentasWidget::class.java))
            todos.forEach { manager.updateAppWidget(it, vista(context, total, ventas.size)) }
        }

        private fun vista(context: Context, total: String, cantidad: Int): RemoteViews {
            val v = RemoteViews(context.packageName, R.layout.widget_ventas)
            v.setTextViewText(R.id.w_total, total)
            v.setTextViewText(R.id.w_ventas, "$cantidad ${if (cantidad == 1) "venta" else "ventas"} hoy")
            val intent = Intent(context, MainActivity::class.java)
                .putExtra("accion", "nueva_venta")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pi = PendingIntent.getActivity(
                context, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            v.setOnClickPendingIntent(R.id.w_root, pi)
            return v
        }
    }
}
