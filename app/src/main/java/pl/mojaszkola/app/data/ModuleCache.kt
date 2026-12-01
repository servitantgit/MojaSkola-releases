package pl.mojaszkola.app.data

/**
 * A module cache stores only encrypted payloads. Keys identify a logical
 * module item (for example a timetable week), never a full request URL.
 */
data class ModuleCacheRecord(
    val module: String,
    val cacheKey: String,
    val encryptedPayload: String,
    val updatedAtEpochMillis: Long
)

interface ModuleCacheStorage {
    fun read(module: String, cacheKey: String): ModuleCacheRecord?
    fun write(record: ModuleCacheRecord)
    fun delete(module: String, cacheKey: String)
    fun deleteModule(module: String)
}

/** Encrypts personal school data before it reaches persistent storage. */
class EncryptedModuleCache(
    private val storage: ModuleCacheStorage,
    private val cipher: CacheCipher,
    private val now: () -> Long = System::currentTimeMillis
) {
    fun save(module: String, cacheKey: String, payload: String) {
        require(module.matches(KEY_PATTERN)) { "Invalid cache module" }
        require(cacheKey.isNotBlank() && cacheKey.length <= MAX_KEY_LENGTH) { "Invalid cache key" }
        require(payload.isNotBlank() && payload.toByteArray(Charsets.UTF_8).size <= MAX_PAYLOAD_BYTES) {
            "Cache payload is empty or too large"
        }
        storage.write(
            ModuleCacheRecord(
                module = module,
                cacheKey = cacheKey,
                encryptedPayload = cipher.encrypt(payload),
                updatedAtEpochMillis = now()
            )
        )
    }

    /** Corrupt or undecryptable records are discarded; callers can then use network data. */
    fun read(module: String, cacheKey: String): String? {
        val record = storage.read(module, cacheKey) ?: return null
        return try {
            cipher.decrypt(record.encryptedPayload).takeIf { it.isNotBlank() }
                ?: run { storage.delete(module, cacheKey); null }
        } catch (_: Exception) {
            storage.delete(module, cacheKey)
            null
        }
    }

    fun updatedAt(module: String, cacheKey: String): Long? = storage.read(module, cacheKey)?.updatedAtEpochMillis

    fun delete(module: String, cacheKey: String) = storage.delete(module, cacheKey)
    fun clearModule(module: String) = storage.deleteModule(module)

    companion object {
        const val MAX_PAYLOAD_BYTES = 2 * 1024 * 1024
        private const val MAX_KEY_LENGTH = 160
        private val KEY_PATTERN = Regex("[a-z][a-z0-9_-]{0,39}")
    }
}

interface CacheCipher {
    fun encrypt(plaintext: String): String
    fun decrypt(ciphertext: String): String
}
