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
        title = { Text("¿Reemplazar tu caja actual?") },
        text = {
            Text("Se guardará un respaldo de tu caja actual antes de reemplazarla por las ventas del paquete. Las ventas que no estén en el paquete dejarán de verse en tu caja.")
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
