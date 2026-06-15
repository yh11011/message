package com.example.data

import android.util.Base64
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import javax.crypto.spec.IvParameterSpec

object EncryptionHelper {
    private const val ALGORITHM = "AES/CBC/PKCS5Padding"

    /**
     * Derives a 256-bit AES key from a shared seed phrase/secret.
     */
    fun deriveKey(seedSeed: String): SecretKeySpec {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(seedSeed.toByteArray(Charsets.UTF_8))
        return SecretKeySpec(bytes, "AES")
    }

    /**
     * Encrypts plain text using the derived AES key.
     */
    fun encrypt(plainText: String, secretKey: SecretKeySpec): String {
        return try {
            val cipher = Cipher.getInstance(ALGORITHM)
            // A local static IV is fine for deterministic demonstration of local stored ciphertext.
            val iv = ByteArray(16) { index -> (index * 3).toByte() }
            val ivSpec = IvParameterSpec(iv)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, ivSpec)
            val encryptedBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)
        } catch (e: java.lang.Exception) {
            "ENCRYPTION_ERROR: ${e.localizedMessage}"
        }
    }

    /**
     * Decrypts encrypted cipher text using the derived AES key.
     */
    fun decrypt(encryptedText: String, secretKey: SecretKeySpec): String {
        if (encryptedText.startsWith("ENCRYPTION_ERROR")) return encryptedText
        return try {
            val cipher = Cipher.getInstance(ALGORITHM)
            val iv = ByteArray(16) { index -> (index * 3).toByte() }
            val ivSpec = IvParameterSpec(iv)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, ivSpec)
            val decodedBytes = Base64.decode(encryptedText, Base64.NO_WRAP)
            val decryptedBytes = cipher.doFinal(decodedBytes)
            String(decryptedBytes, Charsets.UTF_8)
        } catch (e: java.lang.Exception) {
            "DECRYPTION_ERROR_BAD_KEY"
        }
    }

    /**
     * Computes SHA-256 fingerprint of the key for beautiful visual security inspectors (e.g. key verification code).
     */
    fun getFingerprint(key: SecretKeySpec): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(key.encoded)
        return hash.drop(20).joinToString(":") { String.format("%02X", it) }
    }
}
