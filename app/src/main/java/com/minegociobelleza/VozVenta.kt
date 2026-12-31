package com.minegociobelleza

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class VozFase { INICIO, DESCARGANDO, ESPERANDO, ESCUCHANDO, RESULTADO, RESPUESTA, ERROR }

/**
 * Panel de voz para Nueva venta.
 *
 * Flujo: se abre y espera a que digas «Vendí». Al oírlo suena un aviso y pasa a
 * escuchar la orden («crea una venta de 300 pesos de un perfume para Ana»).
 * También responde consultas («cuánto vendí hoy»). Muestra lo que entendió y
 * solo aplica la venta al formulario cuando pulsas «Aplicar».
 */
@Composable
fun VozVentaPanel(onCerrar: () -> Unit, onAplicar: (VozVenta) -> Unit) {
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
    var fase by remember { mutableStateOf(VozFase.INICIO) }
    var progreso by remember { mutableStateOf(0f) }
    var parcial by remember { mutableStateOf("") }
    var transcripcion by remember { mutableStateOf("") }
    var resultado by remember { mutableStateOf<VozVenta?>(null) }
    var respuesta by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var motor by remember { mutableStateOf<VozMotor?>(null) }
    var trabajo by remember { mutableStateOf<Job?>(null) }

    fun iniciar() {
        if (!soporte || !modeloListo || !permiso) return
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
        m.onPalabra = { texto ->
            // Si la frase ya trae la orden completa, no hace falta el aviso de escucha
            val yaTieneDatos = VozParser.interpretar(texto).hayDatos
            scope.launch(Dispatchers.Main) {
                if (motor !== m) return@launch
                if (!yaTieneDatos) sonidoEscucha(ctx)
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
                            respuesta = res.texto + " Cierra esta ventana y ábrelo desde el menú."
                            fase = VozFase.RESPUESTA
                            VozHabla.hablar(ctx, res.texto)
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

    LaunchedEffect(modeloListo, permiso) {
        if (fase == VozFase.INICIO && modeloListo && permiso) iniciar()
    }

    DisposableEffect(Unit) {
        onDispose {
            motor?.detener = true
            motor = null
            VozHabla.callar()
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = c.surfaceContainerLow,
        border = BorderStroke(1.dp, c.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Mic,
                    contentDescription = null,
                    tint = c.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Hablar con Vendí",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.primary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { cancelar(); onCerrar() },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Cerrar voz",
                        tint = c.onSurfaceVariant
                    )
                }
            }

            if (!soporte) {
                Text(
                    "Tu teléfono no admite el reconocimiento de voz local.",
                    fontSize = 13.sp,
                    color = c.onSurfaceVariant
                )
            } else when (fase) {
                VozFase.INICIO -> {
                    if (!modeloListo) {
                        Text(
                            "La primera vez se descarga el modelo de español (unos 34 MB, mejor con wifi). Después la voz funciona sin internet.",
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = c.onSurfaceVariant
                        )
                        Button(
                            onClick = { descargar() },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Descargar modelo") }
                    } else if (!permiso) {
                        Text(
                            "Permite el micrófono para hablar con Vendí.",
                            fontSize = 13.sp,
                            color = c.onSurfaceVariant
                        )
                        error?.let { Text(it, fontSize = 12.sp, color = c.error) }
                        Button(
                            onClick = { pedirPermiso.launch(Manifest.permission.RECORD_AUDIO) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Permitir micrófono") }
                    } else {
                        Text(
                            "Di «Vendí» y luego la venta en una frase. Por ejemplo: «Vendí, crea una venta de 300 pesos de un perfume para Ana».",
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = c.onSurfaceVariant
                        )
                        Button(
                            onClick = { iniciar() },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Empezar a escuchar") }
                    }
                }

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
                    Text(
                        "No cierres la app. Puedes seguir escribiendo la venta mientras termina.",
                        fontSize = 12.sp,
                        color = c.onSurfaceVariant
                    )
                }

                VozFase.ESPERANDO -> {
                    Text(
                        "Di «Vendí» para empezar.",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.onSurface
                    )
                    Text(
                        "Cuando suene el aviso, di la venta: «crea una venta de 300 pesos de un perfume para Ana». También puedes preguntar «cuánto vendí hoy» o «quién me debe».",
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = c.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { cancelar(); fase = VozFase.INICIO },
                            modifier = Modifier.weight(1f)
                        ) { Text("Cancelar") }
                    }
                }

                VozFase.ESCUCHANDO -> {
                    Text(
                        "Te escucho… di la venta.",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.onSurface
                    )
                    Text(
                        if (parcial.isBlank()) "…" else "«$parcial»",
                        fontSize = 14.sp,
                        color = c.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { cancelar(); fase = VozFase.INICIO },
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
                    if (r != null && r.hayDatos) {
                        Text(
                            "Esto entendí:",
                            fontSize = 12.sp,
                            color = c.onSurfaceVariant
                        )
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
                            enabled = r?.hayDatos == true,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                r?.let(onAplicar)
                                cancelar()
                                onCerrar()
                            }
                        )
                    }
                }

                VozFase.RESPUESTA -> {
                    Text(
                        respuesta.ifBlank { "Listo." },
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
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
                            onClick = { onCerrar() },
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
                        fontSize = 13.sp,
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
    }
}
