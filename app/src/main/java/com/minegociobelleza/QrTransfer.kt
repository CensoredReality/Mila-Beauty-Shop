package com.minegociobelleza

import android.Manifest
import android.graphics.Bitmap
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import android.content.pm.PackageManager

private const val QR_CHUNK_SIZE = 1200
private const val QR_MAX_CHUNKS = 10_000

internal data class QrChunk(val transferId: String, val index: Int, val total: Int, val data: String)

internal fun dividirEnChunks(texto: String, transferId: String = UUID.randomUUID().toString()): List<String> {
    require(texto.isNotEmpty()) { "No hay datos que enviar por QR." }
    require(runCatching { UUID.fromString(transferId).toString() == transferId }.getOrDefault(false)) {
        "El identificador de transferencia no es válido."
    }
    val bytes = texto.toByteArray(Charsets.UTF_8)
    val total = (bytes.size + QR_CHUNK_SIZE - 1) / QR_CHUNK_SIZE
    require(total in 1..QR_MAX_CHUNKS) {
        "El paquete es demasiado grande para enviarlo por QR. Usa la opción de archivo."
    }
    return (0 until total).map { index ->
        val start = index * QR_CHUNK_SIZE
        val end = minOf(start + QR_CHUNK_SIZE, bytes.size)
        val b64 = android.util.Base64.encodeToString(
            bytes.copyOfRange(start, end),
            android.util.Base64.NO_WRAP
        )
        "VENDI:$transferId:$index:$total:$b64"
    }
}

internal fun parseQrChunk(raw: String): QrChunk? {
    if (!raw.startsWith("VENDI:")) return null
    val parts = raw.split(":", limit = 5)
    if (parts.size != 5) return null
    val transferId = parts[1]
    if (runCatching { UUID.fromString(transferId).toString() == transferId }.getOrDefault(false).not()) return null
    val index = parts[2].toIntOrNull() ?: return null
    val total = parts[3].toIntOrNull() ?: return null
    if (total !in 1..QR_MAX_CHUNKS || index !in 0 until total || parts[4].isEmpty()) return null
    return QrChunk(transferId, index, total, parts[4])
}

internal class QrChunkAssembler {
    private val parts = mutableMapOf<Int, String>()
    private var transferId: String? = null
    var total: Int = 0
        private set
    var isComplete: Boolean = false
        private set

    val received: Int get() = parts.size

    fun accept(raw: String): String? {
        val chunk = parseQrChunk(raw) ?: return null
        if (isComplete) return null
        if (transferId == null) {
            transferId = chunk.transferId
            total = chunk.total
        }
        if (chunk.transferId != transferId || chunk.total != total) return null

        val previous = parts[chunk.index]
        if (previous != null && previous != chunk.data) return null
        parts[chunk.index] = chunk.data
        if (parts.size != total) return null

        val encoded = (0 until total).joinToString("") { index -> parts.getValue(index) }
        val bytes = try {
            android.util.Base64.decode(encoded, android.util.Base64.NO_WRAP)
        } catch (_: IllegalArgumentException) {
            reset()
            return null
        }
        val text = try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (_: Exception) {
            reset()
            return null
        }
        isComplete = true
        return text
    }

    private fun reset() {
        parts.clear()
        transferId = null
        total = 0
        isComplete = false
    }
}

fun generarQrBitmap(texto: String, size: Int = 512): Bitmap {
    require(size > 0) { "El tamaño del QR debe ser mayor que cero." }
    val bitMatrix = QRCodeWriter().encode(texto, BarcodeFormat.QR_CODE, size, size)
    return Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565).apply {
        for (x in 0 until size) {
            for (y in 0 until size) {
                setPixel(x, y, if (bitMatrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
            }
        }
    }
}

@Composable
fun QrEmisorSheet(texto: String, onDismiss: () -> Unit) {
    val chunks = remember(texto) { dividirEnChunks(texto) }
    var index by remember(chunks) { mutableIntStateOf(0) }

    LaunchedEffect(chunks) {
        while (true) {
            delay(1500)
            index = (index + 1) % chunks.size
        }
    }

    VendiSheet(title = "Enviar por QR", onDismiss = onDismiss) {
        Text("Muestra estos QR al receptor; el orden no importa.")
        Spacer(Modifier.height(8.dp))
        Text("QR ${index + 1} de ${chunks.size}", fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        val bitmap = remember(chunks[index]) { generarQrBitmap(chunks[index]) }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Código QR ${index + 1} de ${chunks.size}",
                modifier = Modifier.size(280.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Text("Mantén abierta esta pantalla hasta que el otro teléfono reciba todos los códigos.")
    }
}

@Composable
fun QrReceptorSheet(onResult: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember { BarcodeScanning.getClient() }
    val assembler = remember { QrChunkAssembler() }
    var total by remember { mutableIntStateOf(0) }
    var received by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    val cameraProvider = remember { AtomicReference<ProcessCameraProvider?>(null) }
    var disposed by remember { mutableStateOf(false) }
    var hasCameraPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val requestCameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPermission = granted
        if (!granted) error = "Para recibir el QR debes permitir el acceso a la cámara."
    }

    DisposableEffect(lifecycleOwner) {
        onDispose {
            disposed = true
            cameraProvider.getAndSet(null)?.unbindAll()
            scanner.close()
            executor.shutdown()
        }
    }

    VendiSheet(title = "Recibir por QR", onDismiss = onDismiss) {
        Text("Apunta la cámara a los QR del emisor. Puedes recibirlos en cualquier orden.")
        Spacer(Modifier.height(8.dp))
        if (total > 0) {
            Text("Recibidos: $received / $total", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { received.toFloat() / total },
                modifier = Modifier.fillMaxWidth()
            )
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (!hasCameraPermission) {
            Spacer(Modifier.height(8.dp))
            Text("Se necesita permiso de cámara para leer los códigos.")
            PrimaryActionButton(
                text = "Permitir cámara",
                onClick = { requestCameraPermission.launch(Manifest.permission.CAMERA) },
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Spacer(Modifier.height(8.dp))
            AndroidView(
                factory = { ctx ->
                    val previewView = PreviewView(ctx)
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                    cameraProviderFuture.addListener({
                        try {
                            if (disposed) return@addListener
                            val provider = cameraProviderFuture.get()
                            cameraProvider.set(provider)
                            val preview = Preview.Builder().build().also {
                                it.setSurfaceProvider(previewView.surfaceProvider)
                            }
                            val imageAnalysis = ImageAnalysis.Builder()
                                .setTargetResolution(Size(1280, 720))
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                            imageAnalysis.setAnalyzer(executor) { imageProxy ->
                                val mediaImage = imageProxy.image
                                if (mediaImage == null) {
                                    imageProxy.close()
                                } else {
                                    val inputImage = InputImage.fromMediaImage(
                                        mediaImage,
                                        imageProxy.imageInfo.rotationDegrees
                                    )
                                    scanner.process(inputImage)
                                        .addOnSuccessListener { barcodes ->
                                            barcodes.forEach { barcode ->
                                                val payload = barcode.rawValue ?: return@forEach
                                                val chunk = parseQrChunk(payload) ?: return@forEach
                                                if (assembler.total == 0) total = chunk.total
                                                val complete = assembler.accept(payload)
                                                received = assembler.received
                                                if (complete != null) onResult(complete)
                                            }
                                        }
                                        .addOnFailureListener { failure ->
                                            error = failure.message ?: "No se pudo leer el código QR."
                                        }
                                        .addOnCompleteListener { imageProxy.close() }
                                }
                            }
                            provider.unbindAll()
                            provider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                imageAnalysis
                            )
                        } catch (failure: Exception) {
                            error = "No se pudo iniciar la cámara: ${failure.message ?: "error desconocido"}"
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                },
                modifier = Modifier.fillMaxWidth().height(300.dp)
            )
        }
    }
}
