package com.minegociobelleza

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.math.BigDecimal

/** Bloquea o permite capturas y grabación de pantalla en toda la app */
fun aplicarBloqueoCapturas(context: Context, bloquear: Boolean) {
    var c = context
    while (c is ContextWrapper) {
        if (c is Activity) {
            if (bloquear) c.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            else c.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            return
        }
        c = c.baseContext
    }
}

/** Se mantiene mientras la app siga abierta */
private object Candado {
    var open = false
    var leftAt = 0L
}

@Composable
fun Puerta(splashActivo: Boolean = false, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { Demo.prefs(context) }
    var welcome by remember {
        mutableStateOf(!prefs.getBoolean("welcomed", false) &&
            !prefs.getBoolean("room_migrated", false) && prefs.getString("biz_name", "").isNullOrEmpty())
    }
    if (welcome) {
        Bienvenida { name, rate ->
            prefs.edit().putBoolean("welcomed", true).putString("biz_name", name).putString("rate", rate).apply()
            welcome = false
        }
        return
    }

    val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    fun mustLock() = prefs.getBoolean("lock", false) && keyguard.isDeviceSecure
    var locked by remember { mutableStateOf(mustLock() && !Candado.open) }

    val unlock = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) {
            Candado.open = true
            Candado.leftAt = 0L
            locked = false
        }
    }
    fun askKeyguard() {
        @Suppress("DEPRECATION")
        val intent = keyguard.createConfirmDeviceCredentialIntent("Vendí", "Confirma que eres tú")
        if (intent != null) unlock.launch(intent)
    }
    fun ask() {
        // Android 9 o más nuevo: ventana del sistema con huella, rostro o PIN/patrón
        val act = context as? Activity ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            askKeyguard()
            return
        }
        val abierta = runCatching {
            val callback = object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    Candado.open = true
                    Candado.leftAt = 0L
                    locked = false
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    // Si el teléfono no tiene huella ni rostro configurado, pide la clave del teléfono
                    // 11 = no hay huella ni rostro configurado; BIOMETRIC_ERROR_HW_UNAVAILABLE = hardware no disponible
                    if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_HW_UNAVAILABLE || errorCode == 11) {
                        askKeyguard()
                    }
                }
            }
            val builder = BiometricPrompt.Builder(act)
                .setTitle("Vendí")
                .setSubtitle("Confirma que eres tú")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setAllowedAuthenticators(
                    android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
            } else {
                @Suppress("DEPRECATION")
                builder.setDeviceCredentialAllowed(true)
            }
            builder.build().authenticate(CancellationSignal(), act.mainExecutor, callback)
        }
        if (abierta.isFailure) askKeyguard()
    }

    // Se vuelve a bloquear si pasas fuera el tiempo elegido en Ajustes (un minuto si no se eligió)
    val activity = context as ComponentActivity
    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !activity.isChangingConfigurations) {
                Candado.leftAt = SystemClock.elapsedRealtime()
            }
            if (event == Lifecycle.Event.ON_START && Candado.leftAt > 0 && mustLock()) {
                val espera = prefs.getInt("lock_timeout", 60) * 1000L
                if (SystemClock.elapsedRealtime() - Candado.leftAt > espera) {
                    Candado.open = false
                    locked = true
                }
            }
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }

    // Bloqueada al arrancar: no se carga nada hasta confirmar.
    // Mientras corre la entrada animada tampoco se carga el menú: si se carga
    // a la vez, la animación se traba al inicio y el sonido se adelanta.
    var loaded by remember { mutableStateOf(!locked) }
    if (!locked) loaded = true
    if (loaded && !splashActivo) Box(Modifier.privacidadBlur()) { content() }
    CapaPrivacidad()

    // Mientras corre la entrada animada no se muestra el bloqueo,
    // para que la animación se vea completa antes de pedir la clave.
    if (locked && !splashActivo) Dialog({ activity.moveTaskToBack(true) }, DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Text("Vendí está protegido", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Confirma tu PIN, patrón o huella para entrar.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Spacer(Modifier.height(20.dp))
                Button({ ask() }, Modifier.fillMaxWidth()) { Text("Desbloquear") }
            }
        }
    }
}

@Composable
private fun Bienvenida(onDone: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var rate by remember { mutableStateOf("400") }
    val value = MoneyHelper.parse(rate)
    val rateValida = value != null && value > BigDecimal.ZERO
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(28.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("¡Bienvenido!", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text("Anota tus ventas en segundos. Solo dos datos para empezar.", color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    name, { name = it }, label = { Text("Nombre de tu negocio") }, singleLine = true,
                    shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()
                )
                AmountField(
                    value = rate,
                    onValueChange = { rate = it },
                    label = "Tasa: 1 USD en CUP",
                    error = if (rate.isNotBlank() && !rateValida) "Escribe una tasa mayor que cero" else null
                )
                Spacer(Modifier.height(8.dp))
                PrimaryActionButton(
                    text = "Empezar",
                    onClick = { onDone(name.trim(), rate.trim().replace(",", ".")) },
                    enabled = rateValida,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
