package com.minegociobelleza

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import androidx.core.app.NotificationCompat
import org.json.JSONArray

object AlarmHelper {
    private const val CHANNEL_ID = "vendi_recordatorios"

    /** Acción del botón «Cobrar venta» de la notificación de un recordatorio de cobro */
    const val ACCION_COBRO_HECHO = "com.minegociobelleza.COBRO_HECHO"

    /** Código de la notificación (y del PendingIntent principal) para un recordatorio */
    fun codigoAviso(id: Long): Int {
        val code = (id xor (id ushr 32)).toInt()
        return if (code == 0) 1 else code and Int.MAX_VALUE
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Recordatorios Vendí",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alertas de cobros, entregas y compras"
                enableVibration(true)
            }
            nm.createNotificationChannel(channel)
        }
    }

    fun schedule(
        context: Context,
        id: Long,
        title: String,
        category: String,
        triggerAtMillis: Long,
        client: String = "",
        saleId: Long = 0L
    ): Boolean {
        // En modo demo no se programan alarmas reales del sistema
        if (Demo.activo) return false
        if (triggerAtMillis <= System.currentTimeMillis()) return false
        ensureChannel(context)
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            putExtra("id", id)
            putExtra("title", title)
            putExtra("category", category)
            putExtra("client", client)
            putExtra("saleId", saleId)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            codigoAviso(id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
        return true
    }

    fun cancel(context: Context, id: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderAlarmReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            codigoAviso(id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
    }

    fun rescheduleAll(context: Context) {
        if (Demo.activo) return
        val prefs = Demo.prefs(context)
        val raw = prefs.getString("reminders_json", "[]") ?: "[]"
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val isDone = o.optBoolean("isDone", false)
                val triggerAt = o.optLong("triggerAtMillis", 0L)
                if (!isDone && triggerAt > System.currentTimeMillis()) {
                    schedule(
                        context,
                        o.getLong("id"),
                        o.getString("title"),
                        o.getString("category"),
                        triggerAt,
                        client = o.optString("client", ""),
                        saleId = o.optLong("saleId", 0L)
                    )
                }
            }
        }
    }
}

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Demo.activo) return
        AlarmHelper.ensureChannel(context)
        val id = intent.getLongExtra("id", System.currentTimeMillis())
        val reqCode = AlarmHelper.codigoAviso(id)
        val title = intent.getStringExtra("title") ?: "Recordatorio"
        val category = intent.getStringExtra("category") ?: "Vendí"
        val client = intent.getStringExtra("client") ?: ""
        val saleId = intent.getLongExtra("saleId", 0L)

        // Tocar el aviso abre la app en la cuenta del cliente si el recordatorio lo nombra
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (client.isNotBlank()) {
                putExtra("accion", "cobro")
                putExtra("cliente", client)
            }
        }
        val contentPi = PendingIntent.getActivity(
            context,
            reqCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, "vendi_recordatorios")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("$category · Vendí")
            .setContentText(title)
            .setStyle(NotificationCompat.BigTextStyle().bigText(title))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(contentPi)

        // Solo una venta fiada concreta se puede saldar desde el aviso
        if (saleId > 0L) {
            val actionIntent = Intent(context, ReminderActionReceiver::class.java).apply {
                action = AlarmHelper.ACCION_COBRO_HECHO
                putExtra("id", id)
                putExtra("saleId", saleId)
                putExtra("client", client)
            }
            val actionPi = PendingIntent.getBroadcast(
                context,
                reqCode xor 0x5A5A5A,
                actionIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Cobrar venta", actionPi)
        }
        if (client.isNotBlank()) {
            builder.setSubText("Toca para abrir la cuenta de $client")
        }

        val notification = builder.build()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(reqCode, notification)
    }
}

/**
 * Botón «Cobrar venta» del aviso: marca el recordatorio como hecho y, si tiene
 * una venta fiada asociada, la marca como pagada. Trabaja fuera del hilo principal.
 */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AlarmHelper.ACCION_COBRO_HECHO) return
        val app = context.applicationContext
        val pending = goAsync()
        Thread {
            try {
                val id = intent.getLongExtra("id", -1L)
                val saleId = intent.getLongExtra("saleId", 0L)
                val prefs = Demo.prefs(app)
                val raw = prefs.getString("reminders_json", "[]") ?: "[]"
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    if (o.optLong("id", -1L) == id) o.put("isDone", true)
                }
                prefs.edit().putString("reminders_json", arr.toString()).apply()
                if (saleId > 0L) {
                    val db = AppDatabase.get(app)
                    val cambio = kotlinx.coroutines.runBlocking {
                        val venta = db.sales().all().firstOrNull { it.id == saleId }
                        if (venta != null && !venta.isPaid) {
                            db.sales().upsertAll(listOf(venta.copy(isPaid = true)))
                            val ahora = System.currentTimeMillis()
                            val fecha = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(ahora))
                            val abono = AbonoDeuda(
                                id = ahora,
                                saleId = venta.id,
                                cliente = venta.client.trim().ifBlank { "Cliente" },
                                fecha = fecha,
                                monto = venta.amountUsd,
                                moneda = "USD",
                                montoUsd = venta.amountUsd,
                                ts = ahora
                            )
                            val prefs = Demo.prefs(app)
                            val lista = leerAbonos(prefs) + abono
                            prefs.edit().putString(CLAVE_ABONOS, abonosAJson(lista)).apply()
                            true
                        } else false
                    }
                    if (cambio) VentasWidget.actualizar(app)
                }
                val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(AlarmHelper.codigoAviso(id))
            } catch (_: Exception) {
                // Un aviso que no se pudo actualizar no debe tumbar la app
            } finally {
                pending.finish()
            }
        }.start()
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            AlarmHelper.rescheduleAll(context)
            CierreAviso.programar(context)
            // Vuelve a poner el aviso de acceso rápido si el usuario lo tenía activado
            AccesoRapido.sincronizar(context)
        }
    }
}

/** Aviso diario de cierre de caja pendiente: se activa y ajusta en Ajustes */
object CierreAviso {
    const val CLAVE_ACTIVO = "cierre_aviso_activo"
    const val CLAVE_HORA = "cierre_aviso_hora"
    const val CLAVE_MINUTO = "cierre_aviso_minuto"
    const val HORA_DEFECTO = 20
    internal const val CODIGO_AVISO = 770001
    private const val REQ_ALARMA = 770001

    fun activo(prefs: SharedPreferences): Boolean = prefs.getBoolean(CLAVE_ACTIVO, false)

    fun hora(prefs: SharedPreferences): Int = prefs.getInt(CLAVE_HORA, HORA_DEFECTO).coerceIn(0, 23)

    fun minuto(prefs: SharedPreferences): Int = prefs.getInt(CLAVE_MINUTO, 0).coerceIn(0, 59)

    /** Programa el aviso del día si está activo; si no, cancela el que hubiera */
    fun programar(context: Context) {
        if (Demo.activo) return
        val prefs = Demo.prefs(context)
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, CierreAvisoReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context, REQ_ALARMA, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (!activo(prefs)) {
            am.cancel(pi)
            return
        }
        val cuando = siguienteAvisoCierre(hora(prefs), minuto(prefs), System.currentTimeMillis())
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando, pi)
        }
    }

    fun cancelarNotificacion(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(CODIGO_AVISO)
    }
}

/** Al sonar, avisa solo si la caja de hoy sigue sin cerrar y deja el aviso de mañana */
class CierreAvisoReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Demo.activo) return
        val prefs = Demo.prefs(context)
        if (!CierreAviso.activo(prefs)) return
        AlarmHelper.ensureChannel(context)
        if (!cerradaHoy(prefs)) {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("accion", "cierre")
            }
            val contentPi = PendingIntent.getActivity(
                context, CierreAviso.CODIGO_AVISO, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val builder = NotificationCompat.Builder(context, "vendi_recordatorios")
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Cierre de caja pendiente")
                .setContentText("Aún no cerraste la caja de hoy. Toca para hacerlo.")
                .setStyle(NotificationCompat.BigTextStyle().bigText("Aún no cerraste la caja de hoy. Toca para revisar el cierre."))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(contentPi)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(CierreAviso.CODIGO_AVISO, builder.build())
        }
        CierreAviso.programar(context)
    }
}
