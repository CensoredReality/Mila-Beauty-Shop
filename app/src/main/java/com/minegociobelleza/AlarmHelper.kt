package com.minegociobelleza

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import org.json.JSONArray

object AlarmHelper {
    private const val CHANNEL_ID = "vendi_recordatorios"

    private fun safeRequestCode(id: Long): Int {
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

    fun schedule(context: Context, id: Long, title: String, category: String, triggerAtMillis: Long): Boolean {
        // En modo demo no se programan alarmas reales del sistema
        if (Demo.activo) return false
        if (triggerAtMillis <= System.currentTimeMillis()) return false
        ensureChannel(context)
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            putExtra("id", id)
            putExtra("title", title)
            putExtra("category", category)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            safeRequestCode(id),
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
            safeRequestCode(id),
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
                    schedule(context, o.getLong("id"), o.getString("title"), o.getString("category"), triggerAt)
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
        val reqCode = ((id xor (id ushr 32)).toInt() and Int.MAX_VALUE).let { if (it == 0) 1 else it }
        val title = intent.getStringExtra("title") ?: "Recordatorio"
        val category = intent.getStringExtra("category") ?: "Vendí"

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            context,
            reqCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, "vendi_recordatorios")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("$category · Vendí")
            .setContentText(title)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(reqCode, notification)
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
            // Vuelve a poner el aviso de acceso rápido si el usuario lo tenía activado
            AccesoRapido.sincronizar(context)
        }
    }
}
