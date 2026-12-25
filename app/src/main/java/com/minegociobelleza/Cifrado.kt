package com.minegociobelleza

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Cifrado AES-256 con una clave derivada de la contraseña (PBKDF2). Sin la contraseña no se puede abrir */

@OptIn(ExperimentalEncodingApi::class)
private fun b64(x: ByteArray): String = Base64.encode(x)

@OptIn(ExperimentalEncodingApi::class)
private fun unb64(x: String): ByteArray = Base64.decode(x)

private fun clave(password: String, salt: ByteArray): SecretKeySpec {
    val spec = PBEKeySpec(password.toCharArray(), salt, 120_000, 256)
    val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    return SecretKeySpec(bytes, "AES")
}

/** Devuelve el JSON cifrado que se guarda en el archivo */
fun cifrarTexto(texto: String, password: String): String {
    val rnd = SecureRandom()
    val salt = ByteArray(16).also { rnd.nextBytes(it) }
    val iv = ByteArray(12).also { rnd.nextBytes(it) }
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, clave(password, salt), GCMParameterSpec(128, iv))
    val datos = cipher.doFinal(texto.toByteArray(Charsets.UTF_8))
    return JSONObject()
        .put("app", "MiNegocioBelleza")
        .put("cifrado", true)
        .put("salt", b64(salt))
        .put("iv", b64(iv))
        .put("datos", b64(datos))
        .toString()
}

/** Abre el contenido cifrado. Lanza una excepción si la contraseña no es la correcta */
fun descifrarTexto(raw: JSONObject, password: String): String {
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(
        Cipher.DECRYPT_MODE,
        clave(password, unb64(raw.getString("salt"))),
        GCMParameterSpec(128, unb64(raw.getString("iv")))
    )
    return String(cipher.doFinal(unb64(raw.getString("datos"))), Charsets.UTF_8)
}
