package com.minegociobelleza

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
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
    val prefs = remember { context.getSharedPreferences("belleza_prefs", Context.MODE_PRIVATE) }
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
    fun ask() {
        @Suppress("DEPRECATION")
        val intent = keyguard.createConfirmDeviceCredentialIntent("Vendí", "Confirma que eres tú")
        if (intent != null) unlock.launch(intent)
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
    if (loaded && !splashActivo) Box(Modifier.then(if (Privacidad.oculto && Privacidad.velado) Modifier.blur(24.dp) else Modifier)) { content() }
    CapaPrivacidad()

    // Mientras corre la entrada animada no se muestra el bloqueo,
    // para que la animación se vea completa antes de pedir la clave.
    if (locked && !splashActivo) Dialog({ activity.moveTaskToBack(true) }, DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Text("Mi Negocio está protegido", fontSize = 20.sp, fontWeight = FontWeight.Bold)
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
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().padding(28.dp), Arrangement.Center) {
            Text("¡Bienvenido!", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text("Anota tus ventas en segundos. Solo dos datos para empezar.")
            Spacer(Modifier.height(24.dp))
            OutlinedTextField(name, { name = it }, label = { Text("Nombre de tu negocio") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(rate, { rate = it }, label = { Text("Tasa: 1 USD en CUP") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            Spacer(Modifier.height(24.dp))
            Button({ onDone(name.trim(), rate.trim().replace(",", ".")) }, Modifier.fillMaxWidth(),
                enabled = value != null && value > BigDecimal.ZERO) { Text("Empezar") }
        }
    }
}
