package pl.mojaszkola.app.data

import android.content.Context
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Persists only account hashes and display labels; never stores Librus credentials. */
class SharedPreferencesLibrusAccountRegistryStorage(
    context: Context
) : LibrusAccountRegistryStorage {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    override fun read(): LibrusAccountRegistrySnapshot {
        val encoded = preferences.getString(REGISTRY_KEY, null) ?: return LibrusAccountRegistrySnapshot()
        return runCatching { json.decodeFromString<LibrusAccountRegistrySnapshot>(encoded) }
            .getOrElse { LibrusAccountRegistrySnapshot() }
    }

    override fun write(snapshot: LibrusAccountRegistrySnapshot) {
        check(preferences.edit().putString(REGISTRY_KEY, json.encodeToString(snapshot)).commit()) {
            "Unable to persist Librus account registry"
        }
    }

    private companion object {
        const val PREFERENCES_NAME = "librus_account_registry"
        const val REGISTRY_KEY = "accounts_v1"
        val json = Json { ignoreUnknownKeys = true }
    }
}
