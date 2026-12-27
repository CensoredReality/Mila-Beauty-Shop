package com.minegociobelleza

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WpsInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** Enlace directo entre teléfonos con Wi-Fi Direct (sin internet ni datos móviles) */
internal class P2PTraspaso(contexto: Context) {
    private val context = contexto.applicationContext
    private val manager: WifiP2pManager? = context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private val canal: WifiP2pManager.Channel? = manager?.initialize(context, Looper.getMainLooper(), null)
    private val handler = Handler(Looper.getMainLooper())
    private val grupoGen = AtomicInteger(0)
    private var receptor: BroadcastReceiver? = null
    var onPeers: ((List<WifiP2pDevice>) -> Unit)? = null
    var onConexion: ((WifiP2pInfo) -> Unit)? = null

    fun registrar() {
        if (manager == null || canal == null || receptor != null) return
        val filtro = IntentFilter().apply {
            addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
        }
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                when (intent?.action) {
                    WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                        @Suppress("DEPRECATION")
                        manager?.requestPeers(canal) { lista -> onPeers?.invoke(lista.deviceList.toList()) }
                    }
                    WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                        @Suppress("DEPRECATION")
                        manager?.requestConnectionInfo(canal) { info -> if (info.groupFormed) onConexion?.invoke(info) }
                    }
                }
            }
        }
        receptor = r
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(r, filtro, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(r, filtro)
        }
    }

    fun liberar() {
        receptor?.let { runCatching { context.unregisterReceiver(it) } }
        receptor = null
        detener()
    }

    fun cancelarEsperaGrupo() {
        grupoGen.incrementAndGet()
        handler.removeCallbacksAndMessages(null)
    }

    fun detener() {
        cancelarEsperaGrupo()
        runCatching { manager?.stopPeerDiscovery(canal, null) }
        runCatching { manager?.cancelConnect(canal, null) }
        runCatching { manager?.removeGroup(canal, null) }
    }

    @Suppress("DEPRECATION")
    fun descubrir(onError: (String) -> Unit) {
        val m = manager ?: return onError("Este teléfono no tiene Wi-Fi Direct")
        val c = canal ?: return onError("No se pudo iniciar el enlace local")
        runCatching {
            m.discoverPeers(c, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {}
                override fun onFailure(reason: Int) { onError("No se pudo buscar dispositivos (código $reason)") }
            })
        }.onFailure { onError(it.message ?: "No se pudo buscar dispositivos") }
    }

    @Suppress("DEPRECATION")
    fun conectar(mac: String, onError: (String) -> Unit) {
        val m = manager ?: return onError("Este teléfono no tiene Wi-Fi Direct")
        val c = canal ?: return onError("No se pudo iniciar el enlace local")
        val config = WifiP2pConfig().apply {
            deviceAddress = mac
            wps.setup = WpsInfo.PBC
            groupOwnerIntent = 0
        }
        runCatching {
            m.connect(c, config, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {}
                override fun onFailure(reason: Int) { onError("No se pudo conectar con el otro teléfono (código $reason)") }
            })
        }.onFailure { onError(it.message ?: "No se pudo conectar") }
    }

    @Suppress("DEPRECATION")
    fun crearGrupo(onListo: (String?) -> Unit) {
        val m = manager
        val c = canal
        if (m == null || c == null) { onListo(null); return }
        cancelarEsperaGrupo()
        val gen = grupoGen.get()
        val crear = object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                if (gen == grupoGen.get()) esperarGrupo(m, c, 0, gen, onListo)
            }
            override fun onFailure(reason: Int) {
                if (gen == grupoGen.get()) onListo(null)
            }
        }
        m.removeGroup(c, object : WifiP2pManager.ActionListener {
            override fun onSuccess() { if (gen == grupoGen.get()) m.createGroup(c, crear) }
            override fun onFailure(reason: Int) { if (gen == grupoGen.get()) m.createGroup(c, crear) }
        })
    }

    @Suppress("DEPRECATION")
    private fun esperarGrupo(
        m: WifiP2pManager,
        c: WifiP2pManager.Channel,
        intento: Int,
        gen: Int,
        onListo: (String?) -> Unit
    ) {
        if (gen != grupoGen.get()) return
        m.requestConnectionInfo(c) { info ->
            if (gen != grupoGen.get()) return@requestConnectionInfo
            if (info.groupFormed) {
                onListo(info.groupOwnerAddress?.hostAddress ?: "")
            } else if (intento < 24) {
                handler.postDelayed(
                    { esperarGrupo(m, c, intento + 1, gen, onListo) },
                    250
                )
            } else {
                onListo(null)
            }
        }
    }
}

internal suspend fun P2PTraspaso.crearGrupoSusp(): String? = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { cancelarEsperaGrupo() }
    crearGrupo { ip -> if (cont.isActive) cont.resume(ip) }
}
