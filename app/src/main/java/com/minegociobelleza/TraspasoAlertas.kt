package com.minegociobelleza
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
@Composable
internal fun DialogoConfirmarReemplazo(onDismiss: () -> Unit, onConfirm: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = SuperficieT,
    titleContentColor = TextoT,
    textContentColor = TextoSecT,
    title = { Text("¿Reemplazar tus datos actuales?") },
    text = {
      Text("Se guardará un respaldo de tus ventas, catálogo y pedidos antes de reemplazar lo que elegiste por lo del paquete. Lo que no esté en el paquete dejará de verse. Si algo falla, se restaura el respaldo.")
    },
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
