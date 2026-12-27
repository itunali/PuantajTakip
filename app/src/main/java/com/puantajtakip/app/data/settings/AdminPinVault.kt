package com.puantajtakip.app.data.settings

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class SealedSecret(
    val ciphertextBase64: String,
    val ivBase64: String
)

/**
 * Hardware-backed Android Keystore vault that seals the Admin PIN with a non-exportable
 * AES-256-GCM key so the app can encrypt outgoing monthly report attachments with the
 * Admin PIN without ever storing the plaintext PIN on disk.
 */
object AdminPinVault {

    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "puantaj_admin_pin_vault_aes256"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    fun seal(pin: String): SealedSecret {
        val secretKey = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val ciphertext = cipher.doFinal(pin.toByteArray(Charsets.UTF_8))
        val iv = cipher.iv
        return SealedSecret(
            ciphertextBase64 = Base64.getEncoder().encodeToString(ciphertext),
            ivBase64 = Base64.getEncoder().encodeToString(iv)
        )
    }

    /**
     * Unseals the Admin PIN exclusively into a mutable [CharArray] in RAM so the caller
     * can wipe it immediately after creating the encrypted report archive.
     */
    fun unsealToCharArray(ciphertextBase64: String, ivBase64: String): CharArray? {
        if (ciphertextBase64.isBlank() || ivBase64.isBlank()) return null
        return runCatching {
            val secretKey = getExistingSecretKey() ?: return null
            val ciphertext = Base64.getDecoder().decode(ciphertextBase64)
            val iv = Base64.getDecoder().decode(ivBase64)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plainBytes = cipher.doFinal(ciphertext)
            try {
                String(plainBytes, Charsets.UTF_8).toCharArray()
            } finally {
                plainBytes.fill(0)
            }
        }.getOrNull()
    }

    private fun getExistingSecretKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        return keyStore.getKey(KEY_ALIAS, null) as? SecretKey
    }

    private fun getOrCreateSecretKey(): SecretKey {
        getExistingSecretKey()?.let { return it }
        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }
}
