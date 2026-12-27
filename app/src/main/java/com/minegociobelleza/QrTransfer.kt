package com.minegociobelleza

import android.content.Context
import android.graphics.Bitmap
import android.util.Size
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

fun generarQrBitmap(texto: String, size: Int = 512): Bitmap {
    val writer = QRCodeWriter()
    val bitMatrix = writer.encode(texto, BarcodeFormat.QR_CODE, size, size)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
    for (x in 0 until size) {
        for (y in 0 until size) {
            bitmap.setPixel(x, y, if (bitMatrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
        }
    }
    return bitmap
}

private const val QR_CHUNK_SIZE = 1200

private fun dividirEnChunks(texto: String): List<String> {
    val bytes = texto.toByteArray(Charsets.UTF_8)
    val total = (bytes.size + QR_CHUNK_SIZE - 1) / QR_CHUNK_SIZE
    val chunks = mutableListOf<String>()
    for (i in 0 until total) {
        val start = i * QR_CHUNK_SIZE
        val end = minOf(start + QR_CHUNK_SIZE, bytes.size)
        val chunk = bytes.copyOfRange(start, end)
        val b64 = android.util.Base64.encodeToString(chunk, android.util.Base64.NO_WRAP)
        chunks.add("VENDI:$i:$total:$b64")
    }
    return chunks
}

@Composable
fun QrEmisorSheet(texto: String, onDismiss: () -> Unit) {
    val chunks = remember { dividirEnChunks(texto) }
    var index by remember { mutableStateOf(0) }

    LaunchedEffect(chunks) {
        while (true) {
            delay(1500)
            index = (index + 1) % chunks.size
        }
    }

    VendiSheet(title = "Enviar por QR", onDismiss = onDismiss) {
        Text("Muestra estos QR al receptor.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Text("QR ${index + 1} de ${chunks.size}", fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Image(
                bitmap = generarQrBitmap(chunks[index]).asImageBitmap(),
                contentDescription = "QR",
                modifier = Modifier.size(280.dp)
            )
        }
    }
}

@Composable
fun QrReceptorSheet(onResult: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val chunks = remember { mutableStateListOf<String>() }
    var total by remember { mutableStateOf(0) }
    var received by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    val executor = remember { Executors.newSingleThreadExecutor() }

    fun procesarBarcode(barcode: Barcode) {
        val raw = barcode.rawValue ?: return
        if (!raw.startsWith("VENDI:")) return
        val parts = raw.split(":", limit = 4)
        if (parts.size < 4) return
        val idx = parts[1].toIntOrNull() ?: return
        val tot = parts[2].toIntOrNull() ?: return
        val b64 = parts[3]
        if (total == 0) total = tot
        if (tot != total) return
        if (chunks.size <= idx) chunks.addAll(List(idx + 1 - chunks.size) { "" })
        if (chunks[idx].isEmpty()) {
            chunks[idx] = b64
            received = chunks.count { it.isNotEmpty() }
        }
        if (received == total) {
            val allBytes = chunks.flatMap { c ->
                android.util.Base64.decode(c, android.util.Base64.NO_WRAP).toList()
            }.toByteArray()
            val texto = String(allBytes, Charsets.UTF_8)
            scope.launch { onResult(texto) }
        }
    }

    VendiSheet(title = "Recibir por QR", onDismiss = onDismiss) {
        Text("Apunta la camara a los QR del emisor.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        if (total > 0) {
            Text("Recibidos: $received / $total", fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(progress = { if (total > 0) received.toFloat() / total else 0f }, modifier = Modifier.fillMaxWidth())
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Spacer(Modifier.height(8.dp))
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    val imageAnalysis = ImageAnalysis.Builder()
                        .setTargetResolution(Size(1280, 720))
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_LATEST)
                        .build()
                    val scanner = BarcodeScanning.getClient()
                    imageAnalysis.setAnalyzer(executor) { imageProxy ->
                        val mediaImage = imageProxy.image
                        if (mediaImage != null) {
                            val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                            scanner.process(inputImage)
                                .addOnSuccessListener { barcodes ->
                                    barcodes.forEach { procesarBarcode(it) }
                                }
                                .addOnCompleteListener { imageProxy.close() }
                        } else {
                            imageProxy.close()
                        }
                    }
                    val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
                    try {
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(lifecycleOwner, cameraSelector, preview, imageAnalysis)
                    } catch (e: Exception) {
                        error = "Error de camara: ${e.message}"
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
            modifier = Modifier.fillMaxWidth().height(300.dp)
        )
    }
}
