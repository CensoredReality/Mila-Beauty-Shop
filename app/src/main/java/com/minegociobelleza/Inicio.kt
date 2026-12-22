package com.minegociobelleza

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal

@Composable
fun PantallaBienvenida(
    onFinish: (businessName: String, initialRate: String) -> Unit
) {
    var businessName by remember { mutableStateOf("") }
    var rateInput by remember { mutableStateOf("") }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_logo),
                contentDescription = "Logo Vendí",
                modifier = Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(22.dp))
            )

            Spacer(Modifier.height(16.dp))

            Text(
                text = "Bienvenido a Vendí",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = "Tu negocio en orden, sin internet y en un solo lugar.",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.secondary,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(28.dp))

            OutlinedTextField(
                value = businessName,
                onValueChange = { businessName = it },
                label = { Text("Nombre de tu negocio (opcional)") },
                placeholder = { Text("Ej: Mi Tienda, Café Central...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = rateInput,
                onValueChange = { rateInput = it },
                label = { Text("Tasa USD → CUP (opcional)") },
                placeholder = { Text("Puedes ponerla ahora o más tarde") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = "No es obligatorio definir la tasa ahora; podrás editarla cuando quieras en Inicio.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.secondary,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(24.dp))

            Button(
                onClick = {
                    val cleanName = businessName.trim().ifBlank { "Vendí" }
                    val parsed = MoneyHelper.parse(rateInput)
                    val cleanRate = if (parsed != null && parsed > BigDecimal.ZERO) {
                        rateInput.trim().replace(",", ".")
                    } else {
                        "400"
                    }
                    onFinish(cleanName, cleanRate)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Empezar", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }

            Spacer(Modifier.height(6.dp))

            TextButton(
                onClick = {
                    val cleanName = businessName.trim().ifBlank { "Vendí" }
                    onFinish(cleanName, "400")
                }
            ) {
                Text(
                    "Omitir tasa por ahora",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

@Composable
fun Cabecera(
    titulo: String,
    subtitulo: String = "",
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = titulo,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        if (subtitulo.isNotBlank()) {
            Text(
                text = subtitulo,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

@Composable
fun Accesos(
    onNavigate: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = { onNavigate(1) },
            modifier = Modifier.weight(1f)
        ) {
            Text("Cálculo", fontSize = 13.sp)
        }
        OutlinedButton(
            onClick = { onNavigate(2) },
            modifier = Modifier.weight(1f)
        ) {
            Text("Ventas", fontSize = 13.sp)
        }
        OutlinedButton(
            onClick = { onNavigate(3) },
            modifier = Modifier.weight(1f)
        ) {
            Text("Alarmas", fontSize = 13.sp)
        }
    }
}
