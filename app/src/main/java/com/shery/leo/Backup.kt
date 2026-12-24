package com.shery.leo

import org.json.JSONObject
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Backup of every setting, including the API keys, locked with a passphrase the user types
 * (PBKDF2 + AES-GCM). The passphrase is never stored: without it the file is unreadable.
 */
object Backup {
    private const val ITERATIONS = 150000

    private fun key(passphrase: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = factory.generateSecret(PBEKeySpec(passphrase.toCharArray(), salt, ITERATIONS, 256)).encoded
        return SecretKeySpec(bytes, "AES")
    }

    private fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    private fun unb64(text: String): ByteArray = Base64.getMimeDecoder().decode(text)

    /** [plain] locked with [passphrase], as the text of the backup file. */
    fun encrypt(plain: String, passphrase: String): String {
        require(passphrase.length >= 6) { "The passphrase must be at least 6 characters." }
        val random = SecureRandom()
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(passphrase, salt), GCMParameterSpec(128, iv))
        val data = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return JSONObject()
            .put("app", "RIYA")
            .put("version", 1)
            .put("salt", b64(salt))
            .put("iv", b64(iv))
            .put("data", b64(data))
            .toString(2)
    }

    /** The text inside a backup file. Throws [IllegalArgumentException] for a file that is not a backup and
     *  [javax.crypto.AEADBadTagException] for a wrong passphrase. */
    fun decrypt(text: String, passphrase: String): String {
        val j = JSONObject(text)
        require(j.optString("app") in listOf("RIYA", "SIGMA")) { "This is not a RIYA backup file." } // "SIGMA": backups made by the old app
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            key(passphrase, unb64(j.getString("salt"))),
            GCMParameterSpec(128, unb64(j.getString("iv"))),
        )
        return String(cipher.doFinal(unb64(j.getString("data"))), Charsets.UTF_8)
    }

    /** The text to write to the backup file. */
    fun export(prefs: Prefs, passphrase: String): String = encrypt(prefs.toJson().toString(), passphrase)

    /** Restores a backup. Returns null on success, or a message to show the user. */
    fun import(prefs: Prefs, text: String, passphrase: String): String? {
        return try {
            prefs.fromJson(JSONObject(decrypt(text, passphrase)))
            null
        } catch (_: javax.crypto.AEADBadTagException) {
            "Wrong passphrase. Nothing was restored."
        } catch (e: IllegalArgumentException) {
            e.message ?: "This is not a RIYA backup file."
        } catch (e: Exception) {
            "Could not read the backup: ${e.message ?: e.javaClass.simpleName}"
        }
    }
}
