package com.minegociobelleza

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class VozFase { INICIO, DESCARGANDO, ESPERANDO, ESCUCHANDO, RESULTADO, RESPUESTA, ERROR }

/**
 * Hoja de voz de Vendí. Se abre desde Inicio, el mosaico, el widget o el aviso.
 *
 * Empieza a escuchar sola: espera «Vendí», entiende la orden (venta, consulta o
 * abrir una pantalla) y responde en voz alta. Si es una venta, «Aplicar» abre
 * Nueva venta con los datos ya puestos para revisar y guardar.
 * El modelo se comparte y precarga: no se vuelve a cargar en cada frase.
 */
@Composable
fun VozGlobalSheet(
    onCerrar: () -> Unit,
    onVenta: (String) -> Unit,
    onAbrir: (String) -> Unit
) {
    VendiSheet(title = "Vendí voz", onDismiss = onCerrar) {
        VozPanel(onCerrar = onCerrar, onVenta = onVenta, onAbrir = onAbrir)
    }
}

@Composable
private fun VozPanel(
    onCerrar: () -> Unit,
    onVenta: (String) -> Unit,
    onAbrir: (String) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    val soporte = remember { VozModelo.soportado() }
    var modeloListo by remember { mutableStateOf(VozModelo.listo(ctx)) }
    var permiso by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var fase by remember { mutableStateOf(if (soporte && modeloListo && permiso) VozFase.ESPERANDO else VozFase.INICIO) }
    var progreso by remember { mutableStateOf(0f) }
    var parcial by remember { mutableStateOf("") }
    var transcripcion by remember { mutableStateOf("") }
    var resultado by remember { mutableStateOf<VozVenta?>(null) }
    var respuesta by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var motor by remember { mutableStateOf<VozMotor?>(null) }
    var trabajo by remember { mutableStateOf<Job?>(null) }

    // El modelo se carga en cuanto se abre la hoja: el primer «Vendí» llega antes
    LaunchedEffect(Unit) {
        if (soporte && modeloListo) VozModelo.precalentar(ctx)
        VozHabla.precalentar(ctx)
    }

    fun iniciar() {
        if (!soporte || !modeloListo || !permiso) return
        VozHabla.callar()
        parcial = ""
        transcripcion = ""
        resultado = null
        respuesta = ""
        error = null
        fase = VozFase.ESPERANDO
        val m = VozMotor(ctx)
        motor?.detener = true
        motor = m
        val anterior = trabajo
        m.onEscucha = {
            scope.launch(Dispatchers.Main) { if (motor === m) fase = VozFase.ESPERANDO }
        }
        m.onPalabra = { texto ->
            val yaTieneDatos = VozParser.interpretar(texto).hayDatos
            scope.launch(Dispatchers.Main) {
                if (motor !== m) return@launch
                if (!yaTieneDatos) sonidoEscucha(ctx)
                VozHabla.callar()
                parcial = ""
                fase = VozFase.ESCUCHANDO
            }
        }
        m.onParcial = { texto ->
            scope.launch(Dispatchers.Main) { if (motor === m) parcial = texto }
        }
        m.onFin = { texto ->
            scope.launch(Dispatchers.IO) {
                if (motor !== m) return@launch
                // Solo dijo «Vendí» (o no llegó la orden): vuelve a esperar la llamada
                if (texto.isBlank() || VozParser.soloLlamada(texto)) {
                    withContext(Dispatchers.Main) { if (motor === m) iniciar() }
                    return@launch
                }
                val res = VozOrdenes.ejecutar(ctx, texto)
                withContext(Dispatchers.Main) {
                    if (motor !== m) return@withContext
                    transcripcion = texto
                    parcial = ""
                    when (res) {
                        is VozResultado.Venta -> {
                            resultado = res.datos
                            fase = VozFase.RESULTADO
                            VozHabla.hablar(ctx, res.respuesta)
                        }
                        is VozResultado.Respuesta -> {
                            respuesta = res.texto
                            fase = VozFase.RESPUESTA
                            VozHabla.hablar(ctx, res.texto)
                        }
                        is VozResultado.Abrir -> {
                            VozHabla.hablar(ctx, res.texto)
                            m.detener = true
                            motor = null
                            onAbrir(res.destino)
                        }
                    }
                }
            }
        }
        m.onError = { msg ->
            scope.launch(Dispatchers.Main) {
                if (motor !== m) return@launch
                error = msg
                fase = VozFase.ERROR
            }
        }
        // Espera a que termine el motor anterior para no abrir dos micrófonos a la vez
        trabajo = scope.launch(Dispatchers.IO) {
            anterior?.join()
            m.ejecutar()
        }
    }

    fun terminar() {
        motor?.detener = true
    }

    fun cancelar() {
        motor?.detener = true
        motor = null
    }

    fun descargar() {
        error = null
        fase = VozFase.DESCARGANDO
        progreso = 0f
        scope.launch(Dispatchers.IO) {
            runCatching {
                VozModelo.descargar(ctx) { p ->
                    scope.launch(Dispatchers.Main) { progreso = p }
                }
            }.onSuccess {
                withContext(Dispatchers.Main) {
                    modeloListo = true
                    progreso = 1f
                    fase = VozFase.INICIO
                }
            }.onFailure { e ->
                withContext(Dispatchers.Main) {
                    error = "No se pudo descargar el modelo: ${e.message ?: "error de red"}"
                    fase = VozFase.ERROR
                }
            }
        }
    }

    val pedirPermiso = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { ok ->
        permiso = ok
        if (!ok) error = "Sin permiso del micrófono no se puede usar la voz."
    }

    // Al abrir la hoja con modelo y permiso listos, escucha de una vez
    LaunchedEffect(modeloListo, permiso) {
        if (fase == VozFase.INICIO && modeloListo && permiso) {
            iniciar()
        }
    }
    LaunchedEffect(Unit) {
        if (soporte && modeloListo && permiso && motor == null) iniciar()
    }

    DisposableEffect(Unit) {
        onDispose { motor?.detener = true; motor = null }
    }

    // Si sales de la app con la hoja abierta, este micrófono se cierra y escucha
    // el servicio en segundo plano (nunca dos micrófonos a la vez). Al volver,
    // el servicio se pausa y la hoja retoma la escucha.
    val actividad = ctx as? androidx.activity.ComponentActivity
    DisposableEffect(actividad) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                motor?.detener = true
                motor = null
                trabajo = null
            } else if (event == Lifecycle.Event.ON_START) {
                if (permiso && modeloListo && motor == null &&
                    (fase == VozFase.ESPERANDO || fase == VozFase.ESCUCHANDO || fase == VozFase.INICIO)
                ) iniciar()
            }
        }
        actividad?.lifecycle?.addObserver(obs)
        onDispose { actividad?.lifecycle?.removeObserver(obs) }
    }

    if (!soporte) {
        Text(
            "Tu teléfono no admite el reconocimiento de voz local.",
            fontSize = 14.sp,
            color = c.onSurfaceVariant
        )
        return
    }

    if (!modeloListo) {
        val descargando = fase == VozFase.DESCARGANDO
        Text(
            "La voz funciona sin internet. La primera vez se descarga el modelo de español (unos 34 MB, mejor con wifi).",
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = c.onSurfaceVariant
        )
        if (descargando) {
            Text(
                "Descargando modelo de voz… ${(progreso * 100).toInt()} %",
                fontSize = 13.sp,
                color = c.onSurface
            )
            LinearProgressIndicator(
                progress = { progreso },
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            error?.let { Text(it, fontSize = 13.sp, color = c.error) }
            Button(
                onClick = { descargar() },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Descargar modelo") }
        }
        return
    }

    if (!permiso) {
        Text(
            "Permite el micrófono para hablar con Vendí.",
            fontSize = 14.sp,
            color = c.onSurfaceVariant
        )
        error?.let { Text(it, fontSize = 13.sp, color = c.error) }
        Button(
            onClick = { pedirPermiso.launch(Manifest.permission.RECORD_AUDIO) },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Permitir micrófono") }
        return
    }

    when (fase) {
        VozFase.DESCARGANDO -> {
            Text(
                "Descargando modelo de voz… ${(progreso * 100).toInt()} %",
                fontSize = 13.sp,
                color = c.onSurface
            )
            LinearProgressIndicator(
                progress = { progreso },
                modifier = Modifier.fillMaxWidth()
            )
        }

        VozFase.INICIO, VozFase.ESPERANDO -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = c.primaryContainer
                ) {
                    Icon(
                        Icons.Default.Mic,
                        contentDescription = null,
                        tint = c.onPrimaryContainer,
                        modifier = Modifier.padding(10.dp).size(22.dp)
                    )
                }
                Column(
                    modifier = Modifier.padding(start = 12.dp).weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        "Di «Vendí»",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.onSurface
                    )
                    Text(
                        "Después di la venta o la pregunta. Ejemplo: «crea una venta de 300 pesos de un perfume para Ana».",
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = c.onSurfaceVariant
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { cancelar(); onCerrar() },
                    modifier = Modifier.weight(1f)
                ) { Text("Cerrar") }
            }
        }

        VozFase.ESCUCHANDO -> {
            Text(
                "Te escucho…",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = c.onSurface
            )
            Text(
                if (parcial.isBlank()) "Di la venta o la pregunta." else "«$parcial»",
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = c.onSurfaceVariant,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { cancelar(); fase = VozFase.INICIO; onCerrar() },
                    modifier = Modifier.weight(1f)
                ) { Text("Cancelar") }
                Button(
                    onClick = { terminar() },
                    modifier = Modifier.weight(1f)
                ) { Text("Terminar") }
            }
        }

        VozFase.RESULTADO -> {
            val r = resultado
            Text(
                "Esto entendí:",
                fontSize = 12.sp,
                color = c.onSurfaceVariant
            )
            if (r != null && r.hayDatos) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        r.producto?.let { Text("Producto: $it", fontSize = 14.sp, color = c.onSurface) }
                        r.monto?.let {
                            val m = listOfNotNull(it, r.moneda).joinToString(" ")
                            Text("Monto: $m", fontSize = 14.sp, color = c.onSurface)
                        }
                        r.cliente?.let { Text("Cliente: $it", fontSize = 14.sp, color = c.onSurface) }
                        r.pago?.let { Text("Pago: $it", fontSize = 14.sp, color = c.onSurface) }
                        r.abono?.let {
                            Text("Pago parcial: $it ${r.abonoMoneda ?: ""}".trim(), fontSize = 14.sp, color = c.onSurface)
                        }
                        if (r.fiado) Text("Fiado: sí", fontSize = 14.sp, color = c.onSurface)
                    }
                }
            } else {
                Text(
                    "No entendí los datos. Prueba con una frase como «Vendí, crea una venta de 300 pesos de un perfume para Ana».",
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = c.onSurfaceVariant
                )
            }
            if (transcripcion.isNotBlank()) {
                Text(
                    "Escuché: «$transcripcion»",
                    fontSize = 12.sp,
                    color = c.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { iniciar() },
                    modifier = Modifier.weight(1f)
                ) { Text("Hablar de nuevo") }
                PrimaryActionButton(
                    text = "Aplicar",
                    enabled = r?.hayDatos == true && transcripcion.isNotBlank(),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val texto = transcripcion
                        cancelar()
                        onVenta(texto)
                    }
                )
            }
        }

        VozFase.RESPUESTA -> {
            Text(
                respuesta.ifBlank { "Listo." },
                fontSize = 15.sp,
                lineHeight = 22.sp,
                color = c.onSurface
            )
            if (transcripcion.isNotBlank()) {
                Text(
                    "Escuché: «$transcripcion»",
                    fontSize = 12.sp,
                    color = c.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { cancelar(); onCerrar() },
                    modifier = Modifier.weight(1f)
                ) { Text("Cerrar") }
                Button(
                    onClick = { iniciar() },
                    modifier = Modifier.weight(1f)
                ) { Text("Hablar de nuevo") }
            }
        }

        VozFase.ERROR -> {
            Text(
                error ?: "Ocurrió un error con la voz.",
                fontSize = 14.sp,
                color = c.error
            )
            OutlinedButton(
                onClick = {
                    error = null
                    fase = VozFase.INICIO
                    iniciar()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Volver a intentar") }
        }
    }
}
