package com.minegociobelleza

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.app.TimePickerDialog
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** Busca la Activity detrás del Context (Android 13 pide una Activity para el mosaico) */
private fun Context.actividad(): Activity? {
    var actual: Context = this
    while (actual is ContextWrapper) {
        if (actual is Activity) return actual
        actual = actual.baseContext
    }
    return actual as? Activity
}

private val OPCIONES_ESPERA = listOf(0 to "Al instante", 60 to "1 minuto", 300 to "5 minutos")

/** Fila con un texto a la izquierda y un interruptor a la derecha */
@Composable
private fun FilaSwitch(
    titulo: String,
    detalle: String,
    marcado: Boolean,
    activado: Boolean = true,
    onCambio: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = marcado, enabled = activado, role = Role.Switch, onValueChange = onCambio)
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(titulo, color = MaterialTheme.colorScheme.onSurface)
            Text(detalle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = marcado, onCheckedChange = null, enabled = activado)
    }
}

/** Fila que abre un grupo de ajustes */
@Composable
private fun FilaGrupo(titulo: String, detalle: String, onAbrir: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onAbrir() }
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(titulo, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
            Text(detalle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            Icons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun AjustesDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { Demo.prefs(context) }
    val alcanceDemo = rememberCoroutineScope()
    val secure = (context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceSecure
    var lock by remember { mutableStateOf(prefs.getBoolean("lock", false)) }
    var espera by remember { mutableIntStateOf(prefs.getInt("lock_timeout", 60)) }
    var privacy by remember { mutableStateOf(prefs.getBoolean("privacy", false)) }
    var capturas by remember { mutableStateOf(prefs.getBoolean("bloquear_capturas", true)) }
    var pedirPrivacidad by remember { mutableStateOf(false) }
    var pedirCapturas by remember { mutableStateOf(false) }
    var sonidos by remember { mutableStateOf(prefs.getBoolean(Sonidos.CLAVE_GENERAL, true)) }
    var sonidoEntrada by remember { mutableStateOf(prefs.getBoolean(Sonidos.CLAVE_ENTRADA, true)) }
    var sonidoVenta by remember { mutableStateOf(prefs.getBoolean(Sonidos.CLAVE_VENTA, true)) }
    var sonidoVoz by remember { mutableStateOf(prefs.getBoolean(Sonidos.CLAVE_VOZ, true)) }
    var avisoVenta by remember { mutableStateOf(AccesoRapido.activo(context)) }
    var avisoCierre by remember { mutableStateOf(CierreAviso.activo(prefs)) }
    var horaCierre by remember { mutableIntStateOf(CierreAviso.hora(prefs)) }
    var minutoCierre by remember { mutableIntStateOf(CierreAviso.minuto(prefs)) }
    var umbral by remember { mutableIntStateOf(umbralTasaPct(prefs)) }
    var vozFondo by remember { mutableStateOf(VozFondo.activo(context)) }
    var modeloVozListo by remember { mutableStateOf(VozModelo.listo(context)) }
    var descargandoVoz by remember { mutableStateOf(false) }
    var progresoVoz by remember { mutableStateOf(0f) }
    var statsVoz by remember { mutableStateOf(VozStats.leer(context)) }
    val alcanceVoz = rememberCoroutineScope()

    // 0 = lista de grupos, 1 = sonidos, 2 = seguridad, 3 = registrar venta sin abrir la app, 4 = avisos, 5 = voz
    var seccion by remember { mutableIntStateOf(0) }

    val permisoAviso = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { concedido ->
        if (concedido) {
            avisoVenta = true
            prefs.edit().putBoolean(AccesoRapido.CLAVE_AVISO, true).apply()
            AccesoRapido.mostrar(context)
            Toast.makeText(context, "Notificación activada", Toast.LENGTH_SHORT).show()
        } else {
            avisoVenta = false
            Toast.makeText(context, "Sin permiso de notificaciones no se puede mostrar el aviso", Toast.LENGTH_LONG).show()
        }
    }

    lateinit var activarFondo: (Boolean) -> Unit
    val permisoMicroVoz = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { ok ->
        if (ok) activarFondo(true)
        else {
            vozFondo = false
            Toast.makeText(context, "Sin permiso del micrófono no se puede usar la voz", Toast.LENGTH_LONG).show()
        }
    }
    val permisoNotifVoz = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { ok ->
        if (ok) activarFondo(true)
        else {
            vozFondo = false
            Toast.makeText(context, "Sin permiso de notificaciones no se puede avisar en segundo plano", Toast.LENGTH_LONG).show()
        }
    }
    activarFondo = { on ->
        if (!on) {
            vozFondo = false
            VozFondo.apagar(context)
        } else when {
            !VozModelo.soportado() -> {
                vozFondo = false
                Toast.makeText(context, "Este teléfono no admite la voz local", Toast.LENGTH_LONG).show()
            }
            !modeloVozListo -> {
                vozFondo = false
                Toast.makeText(context, "Descarga el modelo de voz primero", Toast.LENGTH_LONG).show()
            }
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
                PackageManager.PERMISSION_GRANTED -> {
                vozFondo = false
                permisoMicroVoz.launch(Manifest.permission.RECORD_AUDIO)
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED -> {
                vozFondo = false
                permisoNotifVoz.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            else -> {
                vozFondo = true
                VozFondo.fijarActivo(context, true)
                // Se arranca ahora, con la app visible; queda listo y escucha al salir
                VozFondo.asegurarServicio(context)
                Toast.makeText(context, "Vendí escuchará «Vendí» al salir de la app", Toast.LENGTH_LONG).show()
            }
        }
    }

    val permisoCierre = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { concedido ->
        if (concedido) {
            avisoCierre = true
            prefs.edit().putBoolean(CierreAviso.CLAVE_ACTIVO, true).apply()
            CierreAviso.programar(context)
        } else {
            avisoCierre = false
            Toast.makeText(context, "Sin permiso de notificaciones no se puede mostrar el aviso de cierre", Toast.LENGTH_LONG).show()
        }
    }

    fun activarAvisoCierre(activar: Boolean) {
        when {
            !activar -> {
                avisoCierre = false
                prefs.edit().putBoolean(CierreAviso.CLAVE_ACTIVO, false).apply()
                CierreAviso.programar(context)
                CierreAviso.cancelarNotificacion(context)
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED -> permisoCierre.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> {
                avisoCierre = true
                prefs.edit().putBoolean(CierreAviso.CLAVE_ACTIVO, true).apply()
                CierreAviso.programar(context)
            }
        }
    }

    fun activarAviso(activar: Boolean) {
        when {
            !activar -> {
                avisoVenta = false
                prefs.edit().putBoolean(AccesoRapido.CLAVE_AVISO, false).apply()
                AccesoRapido.ocultar(context)
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED -> permisoAviso.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> {
                avisoVenta = true
                prefs.edit().putBoolean(AccesoRapido.CLAVE_AVISO, true).apply()
                AccesoRapido.mostrar(context)
            }
        }
    }

    val titulo = when (seccion) {
        1 -> "Sonidos"
        2 -> "Seguridad y privacidad"
        3 -> "Registrar venta"
        4 -> "Avisos inteligentes"
        5 -> "Voz"
        else -> "Ajustes"
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                // Cabecera: vuelta atrás en los grupos, X siempre para cerrar
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 8.dp + margenLectura(), end = 8.dp + margenLectura(), top = 12.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (seccion != 0) IconButton(onClick = { seccion = 0 }) {
                        Icon(
                            Icons.Default.ArrowBack,
                            contentDescription = "Volver",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Spacer(Modifier.size(48.dp))
                    }
                    Text(
                        titulo,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 20.dp + margenLectura(), end = 20.dp + margenLectura(), top = 8.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (seccion) {
                        0 -> {
                            FilaGrupo("Sonidos", "Entrada y venta guardada.") { seccion = 1 }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            FilaGrupo("Seguridad y privacidad", "Bloqueo, modo privacidad y capturas.") { seccion = 2 }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            FilaGrupo("Registrar venta sin abrir la app", "Aviso fijo y mosaico de Ajustes rápidos.") { seccion = 3 }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            FilaGrupo("Avisos inteligentes", "Salto de la tasa, cobros repetidos y cierre de caja.") { seccion = 4 }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            FilaGrupo("Voz", "Modelo, segundo plano y aprendizaje.") { seccion = 5 }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            FilaSwitch(
                                "Modo demostración",
                                "Prueba la app con datos falsos. Tus ventas reales no cambian.",
                                Demo.activo
                            ) { on ->
                                if (on) alcanceDemo.launch { Demo.entrar(context) }
                                else Demo.salir(context)
                            }
                            if (Demo.activo) Text(
                                "Al salir se borran los datos de prueba y vuelven los tuyos.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        1 -> {
                            FilaSwitch(
                                "Sonidos de la app", "Entrada y venta guardada.", sonidos
                            ) { on ->
                                sonidos = on
                                prefs.edit().putBoolean(Sonidos.CLAVE_GENERAL, on).apply()
                            }
                            FilaSwitch(
                                "Entrada", "Al abrir la app.", sonidoEntrada, sonidos
                            ) { on ->
                                sonidoEntrada = on
                                prefs.edit().putBoolean(Sonidos.CLAVE_ENTRADA, on).apply()
                            }
                            FilaSwitch(
                                "Venta guardada", "Sonido de impresora al guardar una venta.", sonidoVenta, sonidos
                            ) { on ->
                                sonidoVenta = on
                                prefs.edit().putBoolean(Sonidos.CLAVE_VENTA, on).apply()
                            }
                            FilaSwitch(
                                "Voz", "Aviso cuando dices «Vendí» y la app empieza a escuchar.", sonidoVoz, sonidos
                            ) { on ->
                                sonidoVoz = on
                                prefs.edit().putBoolean(Sonidos.CLAVE_VOZ, on).apply()
                            }
                        }

                        2 -> {
                            FilaSwitch(
                                "Pedir el bloqueo del teléfono al abrir", "Usa tu PIN, patrón o huella.", lock && secure, secure
                            ) { on ->
                                lock = on
                                prefs.edit().putBoolean("lock", on).apply()
                            }
                            if (lock && secure) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Al salir y volver a la app, pedir bloqueo:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    OPCIONES_ESPERA.forEach { (valor, texto) ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth().selectable(
                                                selected = espera == valor,
                                                onClick = {
                                                    espera = valor
                                                    prefs.edit().putInt("lock_timeout", valor).apply()
                                                }
                                            )
                                        ) {
                                            RadioButton(selected = espera == valor, onClick = null)
                                            Text(texto, color = MaterialTheme.colorScheme.onSurface)
                                        }
                                    }
                                }
                            }
                            FilaSwitch(
                                "Modo privacidad",
                                "Cubre con un velo las ventas, el cierre, las tarjetas y las notas.",
                                privacy && secure, secure
                            ) { on ->
                                if (on) pedirPrivacidad = true
                                else {
                                    privacy = false
                                    prefs.edit().putBoolean("privacy", false).apply()
                                    Privacidad.oculto = false
                                    Privacidad.velado = false
                                }
                            }
                            FilaSwitch(
                                "Impedir capturas de pantalla",
                                "Bloquea las capturas y grabaciones dentro de Vendí.",
                                capturas
                            ) { on ->
                                if (on) pedirCapturas = true
                                else {
                                    capturas = false
                                    prefs.edit().putBoolean("bloquear_capturas", false).apply()
                                    aplicarBloqueoCapturas(context, false)
                                }
                            }
                            if (!secure) Text(
                                "Para el bloqueo y el modo privacidad, primero pon un PIN, patrón o huella en tu teléfono.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        4 -> {
                            Text(
                                "Avisar cuando la tasa salte más de:",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            listOf(10, 20, 30, 50).forEach { pct ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .selectable(
                                            selected = umbral == pct,
                                            onClick = { umbral = pct; fijarUmbralTasaPct(prefs, pct) }
                                        ),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(selected = umbral == pct, onClick = null)
                                    Text("$pct %", color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                            Text(
                                "El aviso no bloquea: al editar la tasa aparece una nota y puedes guardarla con un toque más.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                "Cobros repetidos",
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "Si guardas un cobro con el mismo monto y concepto que otro de los últimos 3 minutos, Vendí pregunta si fue otro cliente o un toque doble. Puedes guardarlo igual.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                "Cierre de caja",
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            FilaSwitch(
                                "Aviso de cierre de caja",
                                "Si a la hora elegida aún no cerraste la caja del día, te llega una notificación.",
                                avisoCierre
                            ) { activarAvisoCierre(it) }
                            if (avisoCierre) {
                                val horaTexto = String.format(Locale.US, "%02d:%02d", horaCierre, minutoCierre)
                                OutlinedButton(
                                    onClick = {
                                        TimePickerDialog(context, { _, h, m ->
                                            horaCierre = h
                                            minutoCierre = m
                                            prefs.edit()
                                                .putInt(CierreAviso.CLAVE_HORA, h)
                                                .putInt(CierreAviso.CLAVE_MINUTO, m)
                                                .apply()
                                            CierreAviso.programar(context)
                                        }, horaCierre, minutoCierre, true).show()
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Hora del aviso: $horaTexto") }
                            }
                        }

                        3 -> {
                            FilaSwitch(
                                "Aviso fijo en la pantalla de bloqueo",
                                "Se ve con el teléfono bloqueado y abre el registro de ventas. No muestra montos.",
                                avisoVenta
                            ) { activarAviso(it) }
                            VendiCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        "Mosaico en Ajustes rápidos",
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        "Baja la cortina de notificaciones y toca Vendí. Un toque y pide el desbloqueo.",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            val actividad = context.actividad()
                                            if (actividad == null) return@OutlinedButton
                                            AccesoRapido.pedirMosaico(actividad, voz = false) { ok ->
                                                val texto = if (ok) "Mosaico listo. Baja la cortina y toca Vendí."
                                                else "Baja la cortina, toca el lápiz y arrastra Vendí a la primera fila."
                                                Toast.makeText(context, texto, Toast.LENGTH_LONG).show()
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("Añadir mosaico") }
                                    OutlinedButton(
                                        onClick = {
                                            val actividad = context.actividad()
                                            if (actividad == null) return@OutlinedButton
                                            AccesoRapido.pedirMosaico(actividad, voz = true) { ok ->
                                                val texto = if (ok) "Mosaico de voz listo. Baja la cortina y toca «Vendí voz»."
                                                else "Baja la cortina, toca el lápiz y arrastra «Vendí voz» a la primera fila."
                                                Toast.makeText(context, texto, Toast.LENGTH_LONG).show()
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("Añadir mosaico «Vendí voz»") }
                                }
                            }
                        }

                        5 -> {
                            if (!VozModelo.soportado()) {
                                Text(
                                    "Este teléfono no admite el reconocimiento de voz local (solo teléfonos arm64).",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Text(
                                    if (modeloVozListo) "Modelo de español: listo. La voz funciona sin internet."
                                    else "Modelo de español: falta descargarlo (unos 34 MB, mejor con wifi).",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (descargandoVoz) {
                                    LinearProgressIndicator(
                                        progress = { progresoVoz },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text(
                                        "Descargando… ${(progresoVoz * 100).toInt()} %",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else if (!modeloVozListo) {
                                    Button(
                                        onClick = {
                                            descargandoVoz = true
                                            progresoVoz = 0f
                                            alcanceVoz.launch {
                                                runCatching {
                                                    withContext(Dispatchers.IO) {
                                                        VozModelo.descargar(context.applicationContext) { p ->
                                                            alcanceVoz.launch { progresoVoz = p }
                                                        }
                                                    }
                                                }.onSuccess {
                                                    modeloVozListo = true
                                                    descargandoVoz = false
                                                    progresoVoz = 1f
                                                    Toast.makeText(context, "Modelo de voz listo", Toast.LENGTH_SHORT).show()
                                                }.onFailure { e ->
                                                    descargandoVoz = false
                                                    Toast.makeText(
                                                        context,
                                                        "No se pudo descargar: ${e.message ?: "error de red"}",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("Descargar modelo") }
                                } else {
                                    OutlinedButton(
                                        onClick = {
                                            VozModelo.borrar(context.applicationContext)
                                            modeloVozListo = false
                                            vozFondo = false
                                            VozFondo.apagar(context)
                                            Toast.makeText(context, "Modelo de voz borrado", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("Borrar modelo") }
                                }

                                FilaSwitch(
                                    "Escuchar «Vendí» en segundo plano",
                                    "Se activa al salir de la app y se apaga al volver. Se apaga solo a los 15 minutos sin uso.",
                                    vozFondo,
                                    activado = modeloVozListo
                                ) { on -> activarFondo(on) }
                                if (!modeloVozListo) Text(
                                    "Primero descarga el modelo para activar el segundo plano.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                "Privacidad",
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "La voz se reconoce en el teléfono con TinyASR. El audio no se envía a internet. Solo se descarga el modelo una vez.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                "Aprendizaje",
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                remember(statsVoz) { VozStats.resumen(context) },
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Cuando corriges un campo antes de guardar, Vendí lo cuenta para mejorar el parser y las pistas. Los datos se quedan en el teléfono.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = {
                                    VozStats.reiniciar(context)
                                    VozAlias.limpiar(context)
                                    statsVoz = VozStats.leer(context)
                                }
                            ) { Text("Borrar estadísticas y aprendizajes de voz", fontSize = 12.sp) }
                        }
                    }
                }
            }
        }
    }

    if (pedirPrivacidad) AlertDialog(
        onDismissRequest = { pedirPrivacidad = false },
        title = { Text("¿Activar modo privacidad?") },
        text = {
            Text(
                "Qué hace: cubre con un velo las ventas, el cierre de caja, las tarjetas y las notas, " +
                "para que el cliente no las vea.\n\n" +
                "Usar la app: sigues pudiendo usar todo con normalidad.\n\n" +
                "Mostrar u ocultar: toca el ojo que aparece arriba al centro.\n\n" +
                "Para quitar el modo: apágalo aquí."
            )
        },
        confirmButton = {
            TextButton({
                privacy = true
                prefs.edit().putBoolean("privacy", true).apply()
                Privacidad.oculto = true
                Privacidad.velado = true
                pedirPrivacidad = false
                onClose()
            }) { Text("Activar") }
        },
        dismissButton = { TextButton({ pedirPrivacidad = false }) { Text("Volver atrás") } }
    )

    if (pedirCapturas) AlertDialog(
        onDismissRequest = { pedirCapturas = false },
        title = { Text("¿Impedir capturas de pantalla?") },
        text = {
            Text(
                "Qué hace: Android bloquea las capturas y las grabaciones de pantalla mientras usas Vendí.\n\n" +
                "Por qué: la app maneja información sensible de tu negocio: ventas, datos de clientes y " +
                "números completos de tarjetas. Una captura puede quedar en la galería o enviarse sin querer, " +
                "y esos datos pueden llegar a otras manos.\n\n" +
                "Al intentar una captura: la imagen no se guarda o sale en negro, y el teléfono avisa que la " +
                "captura no está permitida. Android bloquea la captura antes de que Vendí pueda mostrar su " +
                "propio aviso.\n\n" +
                "Para quitar el bloqueo: apaga esta opción aquí."
            )
        },
        confirmButton = {
            TextButton({
                capturas = true
                prefs.edit().putBoolean("bloquear_capturas", true).apply()
                aplicarBloqueoCapturas(context, true)
                pedirCapturas = false
            }) { Text("Activar") }
        },
        dismissButton = { TextButton({ pedirCapturas = false }) { Text("Volver atrás") } }
    )
}
