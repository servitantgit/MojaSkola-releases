package pl.mojaszkola.app.session

import android.content.Context
import android.content.SharedPreferences

/**
 * Stores an already-serialized session snapshot as authenticated ciphertext.
 * The caller is responsible for serializing only the minimum session data.
 */
class EncryptedSessionStore(
    private val storage: EncryptedValueStorage,
    private val cipher: SessionCipher
) {
    fun save(sessionSnapshot: String) {
        require(sessionSnapshot.isNotBlank()) { "Session snapshot must not be blank" }
        storage.write(cipher.encrypt(sessionSnapshot))
    }

    fun load(): String? {
        val encrypted = storage.read() ?: return null
        return cipher.decrypt(encrypted)
    }

    fun clear() {
        storage.delete()
    }
}

interface EncryptedValueStorage {
    fun write(value: String)
    fun read(): String?
    fun delete()
}

interface SessionCipher {
    fun encrypt(plaintext: String): String
    fun decrypt(ciphertext: String): String
}

class SharedPreferencesEncryptedValueStorage(
    context: Context,
    preferencesName: String = PREFERENCES_NAME
) : EncryptedValueStorage {
    private val preferences: SharedPreferences =
        context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)

    override fun write(value: String) {
        check(preferences.edit().putString(SESSION_KEY, value).commit()) {
            "Unable to persist encrypted session"
        }
    }

    override fun read(): String? = preferences.getString(SESSION_KEY, null)

    override fun delete() {
        check(preferences.edit().remove(SESSION_KEY).commit()) {
            "Unable to clear encrypted session"
        }
    }

    private companion object {
        const val PREFERENCES_NAME = "librus_session"
        const val SESSION_KEY = "encrypted_snapshot"
    }
}
