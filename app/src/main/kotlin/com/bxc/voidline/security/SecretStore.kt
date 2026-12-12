package com.bxc.voidline.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypts/decrypts secrets. The key material never leaves the Android Keystore. */
interface SecretCipher {
    fun encrypt(plain: String): String
    fun decrypt(blob: String): String
}

/** AES-256-GCM with a non-exportable key in the Android Keystore. Output: base64(iv | ciphertext). */
class KeystoreCipher(private val alias: String = "bxc_api_keys") : SecretCipher {
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    override fun encrypt(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val out = c.iv + c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    override fun decrypt(blob: String): String {
        val raw = Base64.decode(blob, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12)) }
        return String(c.doFinal(raw, 12, raw.size - 12), Charsets.UTF_8)
    }
}

/**
 * API keys per provider. Only ciphertext is stored (in the local settings table).
 * Keys are never logged, exported or shown back in the UI.
 */
class SecretStore(
    private val cipher: SecretCipher,
    private val read: suspend (String) -> String?,
    private val write: suspend (String, String) -> Unit,
) {
    private fun slot(providerId: String) = "secret:$providerId"

    suspend fun put(providerId: String, secret: String) = write(slot(providerId), cipher.encrypt(secret))

    suspend fun has(providerId: String): Boolean = !read(slot(providerId)).isNullOrEmpty()

    /** For adapters only. Returns null if missing or if the keystore key was invalidated. */
    suspend fun get(providerId: String): String? = read(slot(providerId))?.takeIf { it.isNotEmpty() }?.let { runCatching { cipher.decrypt(it) }.getOrNull() }

    suspend fun remove(providerId: String) = write(slot(providerId), "")
}
