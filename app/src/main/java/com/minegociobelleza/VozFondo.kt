package com.minegociobelleza

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Escucha «Vendí» cuando la app está en segundo plano.
 *
 * Es opcional y se apaga solo cuando la app vuelve al frente: así nunca hay dos
 * micrófonos abiertos a la vez. La orden se entrega al abrir la app mediante un
 * aviso tocable; en los teléfonos que lo permiten, también la abre directamente.
 */
object VozFondo {
    const val CLAVE_ACTIVO = "voz_fondo"

    fun activo(ctx: Context): Boolean = Demo.prefs(ctx).getBoolean(CLAVE_ACTIVO, false)

    fun fijarActivo(ctx: Context, activo: Boolean) {
        Demo.prefs(ctx).edit().putBoolean(CLAVE_ACTIVO, activo).apply()
    }

    fun permisoMicrofono(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun puede(ctx: Context): Boolean =
        VozModelo.soportado() && VozModelo.listo(ctx) && permisoMicrofono(ctx)

    /** Arranca el servicio solo si el usuario lo pidió y todo está listo */
    fun iniciarSiActivo(ctx: Context) {
        if (Demo.activo) return
        if (!activo(ctx) || !puede(ctx)) return
        runCatching {
            ContextCompat.startForegroundService(ctx.applicationContext, Intent(ctx.applicationContext, VozFondoServicio::class.java))
        }
    }

    fun detener(ctx: Context) {
        runCatching { ctx.applicationContext.stopService(Intent(ctx.applicationContext, VozFondoServicio::class.java)) }
    }

    /** Detiene el servicio y borra la preferencia (borrar modelo o apagar del todo) */
    fun apagar(ctx: Context) {
        fijarActivo(ctx, false)
        detener(ctx)
    }
}

class VozFondoServicio : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var motor: VozMotor? = null

    override fun onCreate() {
        super.onCreate()
        crearCanales()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // «Apagar» desde el aviso: no vuelve a escuchar hasta que el usuario lo encienda
        if (intent?.action == ACCION_APAGAR) {
            VozFondo.fijarActivo(applicationContext, false)
            stopSelf()
            return START_NOT_STICKY
        }
        runCatching { startForeground(ID_ESCUCHA, avisoEscucha()) }
        if (motor != null) return START_NOT_STICKY
        if (!VozFondo.puede(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        val m = VozMotor(applicationContext, continuo = true)
        motor = m
        m.onPalabra = { texto ->
            // Si la frase ya trae la orden completa, no hace falta el aviso de escucha
            if (!VozParser.interpretar(texto).hayDatos) sonidoEscucha(applicationContext)
        }
        m.onOrden = { texto ->
            // En segundo plano solo se atienden órdenes útiles: así una frase
            // casual con «Vendí» no llena la barra de avisos.
            if (VozOrdenes.pareceOrden(texto)) {
                VozEvento.pendiente.value = texto
                // En Android moderno abrir la app desde el fondo puede bloquearse;
                // el aviso con la orden deja siempre un camino a un toque.
                avisarOrden(texto)
                runCatching { startActivity(AccesoRapido.intentVozOrden(applicationContext, texto)) }
                m.detener = true
                stopSelf()
            }
        }
        m.onError = { stopSelf() }
        scope.launch { m.ejecutar() }
        // Ahorro de batería: si nadie llama a Vendí en 15 minutos, deja de escuchar
        scope.launch {
            delay(IDLE_MS)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        motor?.detener = true
        motor = null
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun crearCanales() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CANAL_ESCUCHA) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CANAL_ESCUCHA, "Vendí escucha", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Micrófono activo esperando «Vendí» en segundo plano"
                    setShowBadge(false)
                    enableVibration(false)
                    setSound(null, null)
                }
            )
        }
        if (nm.getNotificationChannel(CANAL_ORDEN) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CANAL_ORDEN, "Órdenes de voz", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Aviso cuando Vendí entiende una orden con la app cerrada"
                    setShowBadge(true)
                    enableVibration(true)
                }
            )
        }
    }

    private fun avisoEscucha(): Notification {
        val pi = PendingIntent.getActivity(
            this, 4110, AccesoRapido.intentVoz(applicationContext),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val apagar = PendingIntent.getService(
            this, 4113,
            Intent(this, VozFondoServicio::class.java).setAction(ACCION_APAGAR),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CANAL_ESCUCHA)
            .setSmallIcon(R.drawable.ic_mosaico)
            .setContentTitle("Vendí escucha")
            .setContentText("Di «Vendí» para dictar una venta. Se apaga solo en 15 minutos.")
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(pi)
            .addAction(0, "Apagar", apagar)
            .build()
    }

    private fun avisarOrden(texto: String) {
        runCatching {
            val pi = AccesoRapido.pendienteVozOrden(applicationContext, texto)
            val aviso = NotificationCompat.Builder(this, CANAL_ORDEN)
                .setSmallIcon(R.drawable.ic_mosaico)
                .setContentTitle("Vendí te escuchó")
                .setContentText(texto)
                .setStyle(NotificationCompat.BigTextStyle().bigText("Toca para aplicar: $texto"))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .addAction(0, "Aplicar orden", pi)
                .build()
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(ID_ORDEN, aviso)
        }
    }

    companion object {
        private const val CANAL_ESCUCHA = "vendi_voz_fondo"
        private const val CANAL_ORDEN = "vendi_voz_orden"
        private const val ID_ESCUCHA = 4111
        private const val ID_ORDEN = 4112
        private const val ACCION_APAGAR = "apagar"
        private const val IDLE_MS = 15L * 60L * 1000L
    }
}
