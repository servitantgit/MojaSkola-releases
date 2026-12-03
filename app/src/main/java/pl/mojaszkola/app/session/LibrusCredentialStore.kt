package pl.mojaszkola.app.session

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import pl.mojaszkola.app.data.LibrusAccountId

data class LibrusCredentials(val login: String, val password: String)

/**
 * Keeps reusable Librus credentials only on this device. The payload is encrypted
 * with an app-specific Android Keystore key and authenticated account-ID binding.
 */
class LibrusCredentialStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    fun save(accountId: LibrusAccountId, login: String, password: String) {
        require(login.isNotBlank())
        require(password.isNotEmpty())
        val serialized = Json.encodeToString(StoredCredentials(login, password))
        val encrypted = CredentialCipher(accountId).encrypt(serialized)
        check(preferences.edit().putString(key(accountId), encrypted).commit()) {
            "Unable to persist encrypted Librus credentials"
        }
    }

    fun load(accountId: LibrusAccountId): LibrusCredentials? {
        val encrypted = preferences.getString(key(accountId), null) ?: return null
        return runCatching {
            val serialized = CredentialCipher(accountId).decrypt(encrypted)
            val stored = Json.decodeFromString<StoredCredentials>(serialized)
            require(stored.login.isNotBlank() && stored.password.isNotEmpty())
            LibrusCredentials(stored.login, stored.password)
        }.getOrNull()
    }

    fun clear(accountId: LibrusAccountId) {
        check(preferences.edit().remove(key(accountId)).commit()) {
            "Unable to clear encrypted Librus credentials"
        }
    }

    private fun key(accountId: LibrusAccountId) = "account_${accountId.value}"

    @Serializable
    private data class StoredCredentials(val login: String, val password: String)

    private class CredentialCipher(private val accountId: LibrusAccountId) {
        private val associatedData =
            "MojaSzkola:LibrusCredentials:v1:${accountId.value}".toByteArray(Charsets.UTF_8)

        fun encrypt(plaintext: String): String {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            cipher.updateAAD(associatedData)
            val payload = cipher.iv + cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            return Base64.encodeToString(payload, Base64.NO_WRAP)
        }

        fun decrypt(encoded: String): String {
            val payload = Base64.decode(encoded, Base64.NO_WRAP)
            require(payload.size > IV_LENGTH) { "Encrypted credentials are invalid" }
            val iv = payload.copyOfRange(0, IV_LENGTH)
            val encrypted = payload.copyOfRange(IV_LENGTH, payload.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_LENGTH_BITS, iv))
            cipher.updateAAD(associatedData)
            return cipher.doFinal(encrypted).toString(Charsets.UTF_8)
        }

        private fun getOrCreateKey(): SecretKey {
            val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
            (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
            generator.init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(KEY_SIZE_BITS)
                    .setRandomizedEncryptionRequired(true)
                    .build()
            )
            return generator.generateKey()
        }

        private companion object {
            const val ANDROID_KEY_STORE = "AndroidKeyStore"
            const val KEY_ALIAS = "pl.mojaszkola.librus.credentials.v1"
            const val TRANSFORMATION = "AES/GCM/NoPadding"
            const val IV_LENGTH = 12
            const val TAG_LENGTH_BITS = 128
            const val KEY_SIZE_BITS = 256
        }
    }

    private companion object {
        const val PREFERENCES_NAME = "librus_credentials"
    }
}
