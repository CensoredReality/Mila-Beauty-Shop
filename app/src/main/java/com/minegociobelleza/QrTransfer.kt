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
