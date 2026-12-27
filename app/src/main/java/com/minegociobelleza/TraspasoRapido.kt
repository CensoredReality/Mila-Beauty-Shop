package com.minegociobelleza
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pInfo
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.ServerSocket
@Composable
fun TraspasoRapido(onClose: () -> Unit) {
  val context = LocalContext.current
  val prefs = remember { context.getSharedPreferences(PREFS_VENDI, Context.MODE_PRIVATE) }
  val scope = rememberCoroutineScope()
  val db = remember { AppDatabase.get(context) }
  val sales by db.sales().observeAll().collectAsState(initial = emptyList())
  val p2p = remember { P2PTraspaso(context) }
  val recursos = remember { RecursosTransferencia() }
  DisposableEffect(Unit) {
    p2p.registrar()
    onDispose {
      recursos.job?.cancel()
      runCatching { recursos.socket?.close() }
      runCatching { recursos.servidor?.close() }
      p2p.liberar()
    }
  }
  var etapa by remember { mutableIntStateOf(1) }
  var rol by remember { mutableStateOf(RolTraspaso.ENVIAR) }
  var alcance by remember { mutableStateOf(AlcanceTraspaso.ULTIMO_CORTE) }
  var metodo by remember { mutableStateOf(MetodoTraspaso.P2P) }
  var codigo by remember { mutableStateOf(nuevoCodigoEnlace()) }
  var buscando by remember { mutableStateOf(false) }
  var esperando by remember { mutableStateOf(false) }
  var recibiendo by remember { mutableStateOf(false) }
  var trabajando by remember { mutableStateOf(false) }
  var dispositivos by remember { mutableStateOf<List<WifiP2pDevice>>(emptyList()) }
  var error by remember { mutableStateOf<String?>(null) }
  var qr by remember { mutableStateOf<ImageBitmap?>(null) }
  var progreso by remember { mutableStateOf(ProgresoTransferencia()) }
  var preview by remember { mutableStateOf<VistaPreviaTraspaso?>(null) }
  var aplicando by remember { mutableStateOf(false) }
  var confirmarReemplazo by remember { mutableStateOf(false) }
  var mensajeExito by remember { mutableStateOf<String?>(null) }
  var accionPendiente by remember { mutableStateOf<(() -> Unit)?>(null) }
  val corteTs = prefs.getLong(CLAVE_ULTIMO_CORTE, 0L)
  val hoy = hoyKey()
  val ventasDetectadas = remember(sales, alcance, corteTs, hoy) {
    ventasParaAlcance(sales, alcance, corteTs, hoy).size
  }
  fun limpiarEnlace() {
    recursos.job?.cancel()
    recursos.job = null
    runCatching { recursos.socket?.close() }
    runCatching { recursos.servidor?.close() }
    recursos.socket = null
    recursos.servidor = null
    runCatching { p2p.detener() }
    p2p.onPeers = null
    p2p.onConexion = null
    buscando = false
    esperando = false
    recibiendo = false
    trabajando = false
    dispositivos = emptyList()
  }
  fun cancelarYVolver() {
    limpiarEnlace()
    etapa = 1
    progreso = ProgresoTransferencia()
    qr = null
    error = null
  }
  fun cerrarPantalla() {
    limpiarEnlace()
    onClose()
  }
  suspend fun recibirPaquete(info: WifiP2pInfo) {
    try {
      val ip = info.groupOwnerAddress?.hostAddress ?: throw IllegalStateException("Sin dirección local")
      val bytes = recibirBytes(
        ip = ip,
        onSocket = { recursos.socket = it },
        onTotal = { total ->
          withContext(Dispatchers.Main) {
            buscando = false
            esperando = false
            etapa = 2
            progreso = ProgresoTransferencia(
              total = total.toLong(),
              dispositivo = "Teléfono emisor",
              paquete = "Paquete de caja · ${formatoBytes(total.toLong())}",
              enlace = "Wi-Fi Direct"
            )
          }
        },
        onProgreso = { leido, total, bps ->
          withContext(Dispatchers.Main) {
            progreso = progreso.copy(
              porcentaje = (leido * 100L / total).toInt(),
              enviados = leido,
              velocidadBps = bps
            )
          }
        }
      )
      val paquete = leerPaqueteJson(descomprimirTexto(bytes))
      val ids = AppDatabase.get(context).sales().all().map { it.id }.toSet()
      val v = calcularVistaPrevia(paquete, ids)
      withContext(Dispatchers.Main) {
        progreso = progreso.copy(porcentaje = 100, enviados = bytes.size.toLong())
        preview = v
        etapa = 3
        p2p.detener()
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (currentCoroutineContext().isActive) {
        withContext(Dispatchers.Main) {
          limpiarEnlace()
          etapa = 1
          error = e.message ?: "No se pudo recibir el paquete"
        }
      }
    } finally {
      runCatching { recursos.socket?.close() }
      recursos.socket = null
      withContext(NonCancellable + Dispatchers.Main) { recibiendo = false }
    }
  }
  fun conectarDispositivo(device: WifiP2pDevice) {
    if (esperando || trabajando) return
    error = null
    buscando = false
    esperando = true
    dispositivos = emptyList()
    p2p.onPeers = null
    p2p.onConexion = { info ->
      if (!recibiendo) {
        recibiendo = true
        recursos.job = scope.launch { recibirPaquete(info) }
      }
    }
    p2p.conectar(device.deviceAddress) { msg ->
      error = msg
      esperando = false
    }
  }
  fun iniciarRecepcionP2P() {
    error = null
    dispositivos = emptyList()
    buscando = true
    esperando = false
    p2p.onConexion = null
    p2p.onPeers = { peers -> dispositivos = peers }
    p2p.descubrir { msg ->
      error = msg
      buscando = false
    }
  }
  fun buscarParaQr(nombreEsperado: String, codigoLeido: String) {
    error = null
    dispositivos = emptyList()
    buscando = true
    esperando = false
    codigo = codigoLeido
    var intentado = false
    p2p.onConexion = null
    p2p.onPeers = { peers ->
      dispositivos = peers
      if (!intentado) {
        val match = peers.firstOrNull { it.deviceName != null && it.deviceName.contains(nombreEsperado, ignoreCase = true) }
          ?: peers.singleOrNull()
        if (match != null) {
          intentado = true
          conectarDispositivo(match)
        }
      }
    }
    p2p.descubrir { msg ->
      error = msg
      buscando = false
    }
  }
  fun iniciarEnvio() {
    if (esperando || trabajando) return
    error = null
    trabajando = true
    qr = null
    recursos.job = scope.launch {
      try {
        val p = crearPaqueteTraspaso(context, alcance)
        if (p.sales.isEmpty()) {
          error = "No hay ventas en el alcance elegido"
          trabajando = false
          return@launch
        }
        val bytes = comprimirTexto(paqueteAJson(p))
        esperando = true
        if (metodo == MetodoTraspaso.QR) {
          qr = generarQrBitmap("vendi://traspaso?codigo=$codigo&dispositivo=${Uri.encode(nombreDispositivo())}")
        }
        val server = ServerSocket().apply {
          reuseAddress = true
          bind(InetSocketAddress(PUERTO_TRASPASO))
        }
        recursos.servidor = server
        val ip = p2p.crearGrupoSusp()
        if (ip == null) {
          runCatching { server.close() }
          recursos.servidor = null
          runCatching { p2p.detener() }
          error = "No se pudo activar Wi-Fi Direct"
          esperando = false
          trabajando = false
          return@launch
        }
        enviarBytes(
          server = server,
          bytes = bytes,
          onSocket = { recursos.socket = it },
          onDispositivo = { nombre ->
            withContext(Dispatchers.Main) {
              esperando = false
              trabajando = false
              etapa = 2
              progreso = ProgresoTransferencia(
                total = bytes.size.toLong(),
                dispositivo = nombre.ifBlank { "Dispositivo conectado" },
                paquete = "${p.sales.size} ${if (p.sales.size == 1) "venta" else "ventas"} · " +
                  "${p.rangeFrom.ifBlank { "Todo" }} → ${p.rangeTo}",
                enlace = "Wi-Fi Direct"
              )
            }
          },
          onProgreso = { enviado, total, bps ->
            withContext(Dispatchers.Main) {
              progreso = progreso.copy(
                porcentaje = (enviado * 100L / total).toInt(),
                enviados = enviado,
                velocidadBps = bps
              )
            }
          }
        )
        withContext(Dispatchers.Main) {
          progreso = progreso.copy(porcentaje = 100, enviados = bytes.size.toLong(), completa = true)
          recursos.socket = null
          recursos.servidor = null
          p2p.detener()
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        if (currentCoroutineContext().isActive) {
          limpiarEnlace()
          etapa = 1
          error = e.message ?: "No se pudo enviar el paquete"
        }
      } finally {
        withContext(NonCancellable + Dispatchers.Main) {
          esperando = false
          trabajando = false
        }
      }
    }
  }
  val scanLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
    val contenido = result.contents
    if (contenido != null) {
      val datos = parsearQrTraspaso(contenido)
      if (datos == null) error = "Código QR no reconocido"
      else buscarParaQr(datos.second, datos.first)
    }
  }
  val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
    if (res.values.all { it }) {
      val accion = accionPendiente
      accionPendiente = null
      accion?.invoke()
    } else {
      accionPendiente = null
      error = "Faltan permisos para el enlace sin conexión"
      buscando = false
    }
  }
  fun conPermisos(accion: () -> Unit) {
    val faltan = permisosRequeridos(metodo, rol).filter {
      ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
    }
    if (faltan.isEmpty()) accion() else {
      accionPendiente = accion
      permLauncher.launch(faltan.toTypedArray())
    }
  }
  fun accionPrincipal() {
    if (trabajando) return
    error = null
    when (rol) {
      RolTraspaso.ENVIAR -> conPermisos { iniciarEnvio() }
      RolTraspaso.RECIBIR -> when (metodo) {
        MetodoTraspaso.P2P -> conPermisos { iniciarRecepcionP2P() }
        MetodoTraspaso.QR -> conPermisos {
          scanLauncher.launch(ScanOptions().apply {
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            setPrompt("Escanea el código QR de Vendí")
            setBeepEnabled(false)
            setOrientationLocked(true)
            setBarcodeImageEnabled(false)
          })
        }
      }
    }
  }
  fun aplicarUnion() {
    val v = preview ?: return
    aplicando = true
    scope.launch {
      val ok = runCatching { unirPaqueteEnCaja(context, v.paquete) }.getOrNull()
      aplicando = false
      if (ok != null) mensajeExito = "Se unieron ${v.paquete.sales.size} ventas. Las nuevas ya están en tu caja."
      else error = "No se pudo unir el paquete"
    }
  }
  fun aplicarReemplazo() {
    val v = preview ?: return
    aplicando = true
    scope.launch {
      val ok = reemplazarCajaConPaquete(context, v.paquete)
      aplicando = false
      if (ok) mensajeExito = "Caja reemplazada. Se guardó un respaldo de tu caja anterior."
      else error = "No se pudo reemplazar. Se restauró tu caja anterior."
    }
  }
  val estadoTexto = when {
    error != null && etapa == 1 -> error!!
    esperando -> if (rol == RolTraspaso.ENVIAR) "Esperando conexión del otro teléfono…" else "Conectando con el otro teléfono…"
    buscando -> "Buscando dispositivos cercanos…"
    dispositivos.isNotEmpty() -> "Elige un dispositivo"
    rol == RolTraspaso.ENVIAR -> "Listo para crear el enlace local"
    else -> "Listo para recibir una caja"
  }
  Dialog(
    onDismissRequest = { if (etapa == 2) cancelarYVolver() else cerrarPantalla() },
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
  ) {
    Surface(Modifier.fillMaxSize(), color = FondoT) {
      Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 10.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(Modifier.weight(1f)) {
            Text("Traspaso rápido", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextoT)
            Text("Sin conexión · Enlace local", fontSize = 12.sp, color = TextoSecT)
          }
          Text(
            "Paso $etapa de 3", fontSize = 12.sp, color = TextoSecT,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
          )
          IconButton(onClick = { if (etapa == 2) cancelarYVolver() else cerrarPantalla() }) {
            Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = TextoSecT)
          }
        }
        HorizontalDivider(color = BordeT)
        when (etapa) {
          1 -> Etapa1Traspaso(
            rol = rol,
            onRol = { if (!esperando && !buscando) { rol = it; error = null; qr = null } },
            alcance = alcance,
            onAlcance = { if (!esperando && !buscando) alcance = it },
            ventasDetectadas = ventasDetectadas,
            metodo = metodo,
            onMetodo = { if (!esperando && !buscando) { metodo = it; error = null; qr = null } },
            codigo = codigo,
            onCopiar = {
              val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
              cb.setPrimaryClip(ClipData.newPlainText("codigo", codigo))
              Toast.makeText(context, "Código copiado", Toast.LENGTH_SHORT).show()
            },
            estadoTexto = estadoTexto,
            error = error,
            buscando = buscando,
            esperando = esperando,
            trabajando = trabajando,
            qr = qr,
            dispositivos = dispositivos,
            onConectar = { conectarDispositivo(it) },
            onAccionPrincipal = { accionPrincipal() },
            onCancelar = { cancelarYVolver() }
          )
          2 -> Etapa2Traspaso(
            progreso = progreso,
            onCancelar = { cancelarYVolver() },
            onFinalizar = { cerrarPantalla() }
          )
          else -> preview?.let { v ->
            Etapa3Traspaso(
              v = v,
              hoy = hoy,
              aplicando = aplicando,
              error = error,
              onUnir = { aplicarUnion() },
              onReemplazar = { confirmarReemplazo = true }
            )
          }
        }
      }
    }
  }
  if (confirmarReemplazo) {
    DialogoConfirmarReemplazo(
      onDismiss = { confirmarReemplazo = false },
      onConfirm = {
        confirmarReemplazo = false
        aplicarReemplazo()
      }
    )
  }
  mensajeExito?.let { msg ->
    DialogoExitoTraspaso(msg) {
      mensajeExito = null
      onClose()
    }
  }
}
