package com.minegociobelleza

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import org.json.JSONObject
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Cifrado AES-256 con una clave derivada de la contraseña (PBKDF2). Sin la contraseña no se puede abrir */

@OptIn(ExperimentalEncodingApi::class)
private fun b64(x: ByteArray): String = Base64.encode(x)

@OptIn(ExperimentalEncodingApi::class)
private fun unb64(x: String): ByteArray = Base64.decode(x)

private const val ITERACIONES_LEGACY = 120_000
private const val ITERACIONES_NUEVAS = 600_000

private fun clave(password: String, salt: ByteArray, iteraciones: Int): SecretKeySpec {
    val spec = PBEKeySpec(password.toCharArray(), salt, iteraciones, 256)
    val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    return SecretKeySpec(bytes, "AES")
}

/** Devuelve el JSON cifrado que se guarda en el archivo */
fun cifrarTexto(texto: String, password: String): String {
    val rnd = SecureRandom()
    val salt = ByteArray(16).also { rnd.nextBytes(it) }
    val iv = ByteArray(12).also { rnd.nextBytes(it) }
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, clave(password, salt, ITERACIONES_NUEVAS), GCMParameterSpec(128, iv))
    val datos = cipher.doFinal(texto.toByteArray(Charsets.UTF_8))
    return JSONObject()
        .put("app", "MiNegocioBelleza")
        .put("cifrado", true)
        .put("iteraciones", ITERACIONES_NUEVAS)
        .put("salt", b64(salt))
        .put("iv", b64(iv))
        .put("datos", b64(datos))
        .toString()
}

/** Abre el contenido cifrado. Lanza una excepción si la contraseña no es la correcta */
fun descifrarTexto(raw: JSONObject, password: String): String {
    val iteraciones = raw.optInt("iteraciones", ITERACIONES_LEGACY)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(
        Cipher.DECRYPT_MODE,
        clave(password, unb64(raw.getString("salt")), iteraciones),
        GCMParameterSpec(128, unb64(raw.getString("iv")))
    )
    return String(cipher.doFinal(unb64(raw.getString("datos"))), Charsets.UTF_8)
}

// ---------- Cifrado con una clave que no sale del teléfono ----------
// La clave vive en el almacén de claves de Android (AndroidKeyStore).
// Ninguna app puede leerla, ni siquiera esta. Sirve para los datos que
// la app necesita abrir sola, sin pedir contraseña (por ejemplo, las tarjetas).

private const val ALIAS_CLAVE_DISPOSITIVO = "vendi_clave_dispositivo"

private fun claveDispositivo(): SecretKey {
    val almacen = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (almacen.getEntry(ALIAS_CLAVE_DISPOSITIVO, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
    val generador = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
    generador.init(
        KeyGenParameterSpec.Builder(
            ALIAS_CLAVE_DISPOSITIVO,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
    )
    return generador.generateKey()
}

/** Cifra un texto con la clave del teléfono. Devuelve null si el teléfono no pudo cifrar */
fun cifrarEnDispositivo(texto: String): String? = runCatching {
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, claveDispositivo())
    val datos = cipher.doFinal(texto.toByteArray(Charsets.UTF_8))
    JSONObject()
        .put("dispositivo", true)
        .put("iv", b64(cipher.iv))
        .put("datos", b64(datos))
        .toString()
}.getOrNull()

/** Abre un texto cifrado con la clave del teléfono. Devuelve null si no se puede abrir */
fun descifrarEnDispositivo(texto: String): String? = runCatching {
    val o = JSONObject(texto)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(
        Cipher.DECRYPT_MODE,
        claveDispositivo(),
        GCMParameterSpec(128, unb64(o.getString("iv")))
    )
    String(cipher.doFinal(unb64(o.getString("datos"))), Charsets.UTF_8)
}.getOrNull()
