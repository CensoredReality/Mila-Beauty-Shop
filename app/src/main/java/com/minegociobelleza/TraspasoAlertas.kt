package com.minegociobelleza
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
@Composable
internal fun DialogoConfirmarReemplazo(texto: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = SuperficieT,
    titleContentColor = TextoT,
    textContentColor = TextoSecT,
    title = { Text("¿Reemplazar lo que trae el paquete?") },
    text = { Text(texto) },
    confirmButton = { TextButton(onClick = onConfirm) { Text("Reemplazar", color = ErrorT) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar", color = EsmeraldaClaroT) } }
  )
}
@Composable
internal fun DialogoExitoTraspaso(msg: String, onListo: () -> Unit) {
  AlertDialog(
    onDismissRequest = onListo,
    containerColor = SuperficieT,
    titleContentColor = TextoT,
    textContentColor = TextoSecT,
    title = { Text("Listo") },
    text = { Text(msg) },
    confirmButton = { TextButton(onClick = onListo) { Text("Listo", color = EsmeraldaClaroT) } }
  )
}
