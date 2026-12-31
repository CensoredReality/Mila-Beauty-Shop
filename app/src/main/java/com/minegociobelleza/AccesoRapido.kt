package com.minegociobelleza

import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.toBitmap

/**
 * Acceso rápido a "Nueva venta" con el teléfono bloqueado.
 *
 * Dos caminos, los dos sin datos de ventas a la vista:
 * 1. Mosaico en Ajustes rápidos: se baja la cortina y se toca Vendí.
 * 2. Notificación fija con el botón "Registrar venta".
 *
 * Los dos abren la app pidiendo el desbloqueo del teléfono.
 */
object AccesoRapido {

    /** Clave de preferencias: el aviso está activado */
    const val CLAVE_AVISO = "acceso_aviso"

    private const val CANAL = "vendi_acceso_rapido_2"
    private const val CANAL_VIEJO = "vendi_acceso_rapido"
    private const val AVISO_ID = 4101

    fun intentVenta(context: Context): Intent =
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("accion", "nueva_venta")
        }

    fun pendienteVenta(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            AVISO_ID,
            intentVenta(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    /** Abre la app con el panel de voz listo para escuchar «Vendí» */
    fun intentVoz(context: Context): Intent =
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("accion", "voz")
        }

    fun pendienteVoz(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            AVISO_ID + 1,
            intentVoz(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    /** Abre la app con una orden ya entendida en segundo plano */
    fun intentVozOrden(context: Context, texto: String): Intent =
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("accion", "voz_orden")
            putExtra("voz_texto", texto)
        }

    fun pendienteVozOrden(context: Context, texto: String): PendingIntent =
        PendingIntent.getActivity(
            context,
            AVISO_ID + 2,
            intentVozOrden(context, texto),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    fun activo(context: Context): Boolean =
        Demo.prefs(context)
            .getBoolean(CLAVE_AVISO, false)

    private fun canal(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            // El canal anterior era de importancia baja y el teléfono lo ocultaba en la pantalla
            // de bloqueo. Se borra y se crea uno nuevo, sin sonido pero visible al bloquear.
            runCatching { nm.deleteNotificationChannel(CANAL_VIEJO) }
            if (nm.getNotificationChannel(CANAL) == null) {
                val ch = NotificationChannel(
                    CANAL,
                    "Registrar venta",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Acceso rápido al registro de ventas"
                    setShowBadge(false)
                    enableVibration(false)
                    setSound(null, null)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    /** Pone o quita el aviso según lo que el usuario eligió en Ajustes */
    fun sincronizar(context: Context) {
        // En modo demo no se tocan notificaciones reales
        if (Demo.activo) return
        if (activo(context)) mostrar(context) else ocultar(context)
    }

    fun mostrar(context: Context) {
        // En modo demo no se publican avisos del sistema
        if (Demo.activo) return
        if (!activo(context)) return
        canal(context)
        val pi = pendienteVenta(context)
        val aviso = NotificationCompat.Builder(context, CANAL)
            .setSmallIcon(R.drawable.ic_mosaico)
            .setLargeIcon(
                Icon.createWithResource(context, R.drawable.ic_logo)
                    .loadDrawable(context)
                    ?.toBitmap()
            )
            .setContentTitle("Vendí · Registrar venta")
            .setContentText("Toca para abrir el registro de ventas.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(pi)
            .addAction(0, "Registrar venta", pi)
            .addAction(0, "Hablar con Vendí", pendienteVoz(context))
            .build()
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(AVISO_ID, aviso)
        }
    }

    fun ocultar(context: Context) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(AVISO_ID)
        }
    }

    /**
     * Pide a Android que añada el mosaico de Vendí a Ajustes rápidos.
     * En Android 13 o más nuevo aparece una ventana del sistema para confirmarlo.
     * Antes de esa versión se devuelve false y se explica cómo hacerlo a mano.
     */
    fun pedirMosaico(activity: Activity, voz: Boolean = false, resultado: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            resultado(false)
            return
        }
        val barra = activity.getSystemService(StatusBarManager::class.java)
        if (barra == null) {
            resultado(false)
            return
        }
        val comp = if (voz) ComponentName(activity, MosaicoVoz::class.java)
        else ComponentName(activity, MosaicoVendi::class.java)
        val icono = Icon.createWithResource(activity, if (voz) R.drawable.ic_mosaico_voz else R.drawable.ic_mosaico)
        try {
            barra.requestAddTileService(comp, if (voz) "Vendí voz" else "Vendí", icono, activity.mainExecutor) { codigo ->
                val ok = codigo == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                    codigo == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
                resultado(ok)
            }
        } catch (_: Exception) {
            resultado(false)
        }
    }
}

/** Mosaico "Vendí" de Ajustes rápidos: un toque y abre el registro de ventas */
class MosaicoVendi : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            label = "Vendí"
            icon = Icon.createWithResource(this@MosaicoVendi, R.drawable.ic_mosaico)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) subtitle = "Registrar venta"
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(AccesoRapido.pendienteVenta(this))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(AccesoRapido.intentVenta(this))
        }
    }
}

/** Mosaico "Vendí voz" de Ajustes rápidos: un toque y pide el desbloqueo para dictar */
class MosaicoVoz : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            label = "Vendí voz"
            icon = Icon.createWithResource(this@MosaicoVoz, R.drawable.ic_mosaico_voz)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) subtitle = "Hablar con Vendí"
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(AccesoRapido.pendienteVoz(this))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(AccesoRapido.intentVoz(this))
        }
    }
}
