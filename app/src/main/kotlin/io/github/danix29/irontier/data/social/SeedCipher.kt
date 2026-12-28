package io.github.danix29.irontier.data.social

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject

/** Protects the identity while it is stored. */
internal interface SeedCipher {
    fun encrypt(seed: ByteArray): ByteArray

    /** Throws a [GeneralSecurityException] when the key no longer exists or the seed is damaged. */
    fun decrypt(sealed: ByteArray): ByteArray
    fun forget()
}

/**
 * AES key that never leaves Android Keystore. The seed itself cannot live there: Keystore has no Ed25519 before
 * Android 13, and its keys can never be exported, which would rule out the recovery key.
 */
internal class KeystoreSeedCipher @Inject constructor() : SeedCipher {
    private val store: KeyStore by lazy { KeyStore.getInstance(PROVIDER).apply { load(null) } }

    override fun encrypt(seed: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key() ?: createKey()) }
        return cipher.iv + cipher.doFinal(seed)
    }

    override fun decrypt(sealed: ByteArray): ByteArray {
        if (sealed.size < IV_BYTES + TAG_BITS / 8) throw GeneralSecurityException("damaged seed")
        val key = key() ?: throw java.security.UnrecoverableKeyException("no key")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, sealed, 0, IV_BYTES))
        return cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES)
    }

    override fun forget() = store.deleteEntry(ALIAS)

    private fun key(): SecretKey? = store.getKey(ALIAS, null) as SecretKey?

    private fun createKey(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
        init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build(),
        )
        generateKey()
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "irontier_identity"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_BITS = 256
        const val TAG_BITS = 128
        const val IV_BYTES = 12
    }
}
