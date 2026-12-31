package com.minegociobelleza

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Escucha «Vendí» cuando la app está en segundo plano.
 *
 * Android 14 o más nuevo no deja abrir un servicio de micrófono desde el fondo.
 * Por eso el servicio se arranca siempre con la app visible y queda en espera;
 * al salir de la app se reanuda la escucha y al volver se pausa. Así nunca hay
 * dos micrófonos abiertos y no hay cierres inesperados.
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

    /** Arranca el servicio con la app visible. Queda en espera, sin abrir el micrófono */
    fun asegurarServicio(ctx: Context) {
        if (Demo.activo) return
        if (!activo(ctx) || !puede(ctx)) return
        runCatching {
            ContextCompat.startForegroundService(
                ctx.applicationContext,
                Intent(ctx.applicationContext, VozFondoServicio::class.java)
            )
        }
    }

    /** La app salió a segundo plano: empieza a escuchar si el servicio ya está activo */
    fun reanudarSiActivo(ctx: Context) {
        if (Demo.activo) return
        if (!activo(ctx) || !puede(ctx)) return
        runCatching {
            ctx.applicationContext.startService(
                Intent(ctx.applicationContext, VozFondoServicio::class.java)
                    .setAction(VozFondoServicio.ACCION_REANUDAR)
            )
        }
    }

    /** La app volvió al frente: pausa el micrófono y deja el servicio listo */
    fun pausar(ctx: Context) {
        if (!activo(ctx) || !puede(ctx)) return
        runCatching {
            ctx.applicationContext.startService(
                Intent(ctx.applicationContext, VozFondoServicio::class.java)
                    .setAction(VozFondoServicio.ACCION_PAUSAR)
            )
        }
    }

    fun detener(ctx: Context) {
        runCatching {
            ctx.applicationContext.stopService(Intent(ctx.applicationContext, VozFondoServicio::class.java))
        }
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
    private var trabajo: Job? = null
    private var temporizador: Job? = null
    private var escuchando = false
    private var iniciado = false

    override fun onCreate() {
        super.onCreate()
        crearCanales()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val accion = intent?.action
        // «Apagar» desde el aviso: no vuelve a escuchar hasta que el usuario lo encienda
        if (accion == ACCION_APAGAR) {
            VozFondo.fijarActivo(applicationContext, false)
            pausarEscucha()
            stopSelf()
            return START_NOT_STICKY
        }
        // El primer arranque siempre ocurre con la app visible. Android exige
        // llamar a startForeground en los primeros segundos y con el tipo declarado.
        if (!iniciado) {
            val ok = runCatching {
                ServiceCompat.startForeground(
                    this,
                    ID_ESCUCHA,
                    aviso(escuchando = false),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            }.isSuccess
            if (!ok) {
                stopSelf()
                return START_NOT_STICKY
            }
            iniciado = true
        }
        when (accion) {
            ACCION_REANUDAR -> {
                if (VozFondo.activo(this) && VozFondo.puede(this)) empezarEscucha()
                else stopSelf()
            }
            ACCION_PAUSAR -> pausarEscucha()
            else -> {
                // arranque normal: queda listo, sin abrir el micrófono
                pausarEscucha()
                // Carga el modelo desde ahora: al salir de la app escucha sin espera
                VozModelo.precalentar(applicationContext)
            }
        }
        return START_NOT_STICKY
    }

    private fun empezarEscucha() {
        if (escuchando) return
        escuchando = true
        actualizarAviso()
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
                // Sigue escuchando: si la app no pasa al frente, se pueden dar más órdenes
                reiniciarTemporizador()
            }
        }
        m.onError = { stopSelf() }
        trabajo = scope.launch { m.ejecutar() }
        reiniciarTemporizador()
    }

    /** Ahorro de batería: si nadie llama a Vendí en 15 minutos, deja de escuchar */
    private fun reiniciarTemporizador() {
        temporizador?.cancel()
        temporizador = scope.launch {
            delay(IDLE_MS)
            stopSelf()
        }
    }

    private fun pausarEscucha() {
        temporizador?.cancel()
        temporizador = null
        motor?.detener = true
        motor = null
        trabajo = null
        if (escuchando) {
            escuchando = false
            actualizarAviso()
        }
    }

    override fun onDestroy() {
        motor?.detener = true
        motor = null
        trabajo = null
        temporizador = null
        scope.cancel()
        iniciado = false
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

    /** Actualiza el aviso sin volver a pedir el primer plano */
    private fun actualizarAviso() {
        if (!iniciado) return
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(ID_ESCUCHA, aviso(escuchando))
        }
    }

    private fun aviso(escuchando: Boolean): Notification {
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
            .setContentTitle(if (escuchando) "Vendí escucha" else "Vendí voz lista")
            .setContentText(
                if (escuchando) "Di «Vendí» para dictar una venta. Se apaga solo en 15 minutos."
                else "Se activa cuando sales de la app."
            )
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
        const val ACCION_REANUDAR = "reanudar"
        const val ACCION_PAUSAR = "pausar"
        private const val ACCION_APAGAR = "apagar"
        private const val CANAL_ESCUCHA = "vendi_voz_fondo"
        private const val CANAL_ORDEN = "vendi_voz_orden"
        private const val ID_ESCUCHA = 4111
        private const val ID_ORDEN = 4112
        private const val IDLE_MS = 15L * 60L * 1000L
    }
}
