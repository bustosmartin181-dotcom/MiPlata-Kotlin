package com.miplata.kotlin.ia

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/* Cifra la clave de Gemini con una llave que guarda Android (Keystore) y que nunca sale del teléfono.
   Si alguien copia los archivos de la app, ve un texto ilegible y no la clave. */
internal object ClaveSegura {
    private const val ALIAS = "miplata_clave_ia"

    private fun llave(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build())
        return gen.generateKey()
    }

    /** Devuelve "iv:cifrado" en base64, o null si el teléfono no pudo cifrar. */
    fun cifrar(texto: String): String? = runCatching {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, llave())
        val b = { a: ByteArray -> Base64.encodeToString(a, Base64.NO_WRAP) }
        b(c.iv) + ":" + b(c.doFinal(texto.toByteArray(Charsets.UTF_8)))
    }.getOrNull()

    /** null si no se pudo descifrar (por ejemplo, datos pasados de otro teléfono). */
    fun descifrar(guardado: String): String? = runCatching {
        val (iv, datos) = guardado.split(":", limit = 2).map { Base64.decode(it, Base64.NO_WRAP) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, llave(), GCMParameterSpec(128, iv))
        String(c.doFinal(datos), Charsets.UTF_8)
    }.getOrNull()
}
