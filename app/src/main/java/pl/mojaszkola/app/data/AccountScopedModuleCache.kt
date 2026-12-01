package pl.mojaszkola.app.data

import java.security.MessageDigest
import java.util.Locale

/** Stable, non-reversible local identifier for one Librus login. */
data class LibrusAccountId private constructor(val value: String) {
    val sessionPreferencesName: String get() = "librus_session_$value"

    internal fun moduleName(module: String): String {
        require(module.matches(MODULE_PATTERN)) { "Invalid cache module" }
        require(module.length <= 24) { "Cache module is too long to scope" }
        return "a${value.take(12)}_$module"
    }

    companion object {
        private val MODULE_PATTERN = Regex("[a-z][a-z0-9_-]{0,39}")
        private val ACCOUNT_ID_PATTERN = Regex("[a-f0-9]{64}")

        fun fromLogin(login: String): LibrusAccountId {
            val normalized = login.trim().lowercase(Locale.ROOT)
            require(normalized.isNotEmpty()) { "Librus login must not be blank" }
            val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
            return LibrusAccountId(digest.joinToString("") { "%02x".format(it) })
        }

        fun fromValue(value: String): LibrusAccountId {
            require(value.matches(ACCOUNT_ID_PATTERN)) { "Invalid Librus account identifier" }
            return LibrusAccountId(value)
        }
    }
}

/** Namespaces every encrypted cache module by account. */
class AccountScopedModuleCache(
    private val cache: EncryptedModuleCache,
    private val accountId: LibrusAccountId
) {
    fun save(module: String, cacheKey: String, payload: String) =
        cache.save(accountId.moduleName(module), cacheKey, payload)
    fun read(module: String, cacheKey: String): String? =
        cache.read(accountId.moduleName(module), cacheKey)
    fun updatedAt(module: String, cacheKey: String): Long? =
        cache.updatedAt(accountId.moduleName(module), cacheKey)
    fun delete(module: String, cacheKey: String) =
        cache.delete(accountId.moduleName(module), cacheKey)
    fun clearModule(module: String) =
        cache.clearModule(accountId.moduleName(module))
}
