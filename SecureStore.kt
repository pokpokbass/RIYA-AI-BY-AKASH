package com.shery.leo

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Locks RIYA's own data (API keys, chats, the secretary log, the owner's face data and intruder
 * photos) with a key that lives in the phone's secure hardware and never leaves it. Other apps and
 * file managers then see only scrambled bytes. If the phone cannot do this, data is kept as before.
 */
object SecureStore {
    private const val ALIAS = "sigma_data_key"
    private const val PREFIX = "enc:"

    private fun key(): SecretKey? = try {
        val ks = KeyStore.getInstance("AndroidKeyStore")
        ks.load(null)
        (ks.getKey(ALIAS, null) as? SecretKey) ?: generate()
    } catch (_: Exception) {
        null
    }

    private fun generate(): SecretKey {
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    /** iv (12 bytes) followed by the encrypted bytes, or null if encryption is unavailable. */
    fun encryptBytes(plain: ByteArray): ByteArray? = try {
        val k = key() ?: return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, k)
        cipher.iv + cipher.doFinal(plain)
    } catch (_: Exception) {
        null
    }

    fun decryptBytes(data: ByteArray): ByteArray? = try {
        if (data.size < 13) {
            null
        } else {
            val k = key() ?: return null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, data, 0, 12))
            cipher.doFinal(data, 12, data.size - 12)
        }
    } catch (_: Exception) {
        null
    }

    /** "enc:..." text, or the original text when encryption is not available. */
    fun encryptString(text: String): String {
        if (text.isEmpty()) return text
        val enc = encryptBytes(text.toByteArray(Charsets.UTF_8)) ?: return text
        return PREFIX + Base64.encodeToString(enc, Base64.NO_WRAP)
    }

    /** Opens "enc:..." text; anything else (older, unlocked data) comes back unchanged. */
    fun decryptString(text: String): String {
        if (!text.startsWith(PREFIX)) return text
        val bytes = try {
            Base64.decode(text.removePrefix(PREFIX), Base64.NO_WRAP)
        } catch (_: Exception) {
            return ""
        }
        return decryptBytes(bytes)?.toString(Charsets.UTF_8) ?: ""
    }
}
