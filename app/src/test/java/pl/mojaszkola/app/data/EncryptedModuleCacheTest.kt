package pl.mojaszkola.app.data

import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EncryptedModuleCacheTest {
    private class FakeStorage : ModuleCacheStorage {
        val records = mutableMapOf<Pair<String, String>, ModuleCacheRecord>()
        override fun read(module: String, cacheKey: String) = records[module to cacheKey]
        override fun write(record: ModuleCacheRecord) {
            records[record.module to record.cacheKey] = record
        }
        override fun delete(module: String, cacheKey: String) {
            records.remove(module to cacheKey)
        }
        override fun deleteModule(module: String) {
            records.keys.removeAll { it.first == module }
        }
    }

    private class TestCipher : CacheCipher {
        override fun encrypt(plaintext: String) =
            Base64.getEncoder().encodeToString(plaintext.toByteArray())
        override fun decrypt(ciphertext: String) =
            Base64.getDecoder().decode(ciphertext).toString(Charsets.UTF_8)
    }

    @Test fun encryptsBeforeWritingAndRestoresPayload() {
        val storage = FakeStorage()
        val cache = EncryptedModuleCache(storage, TestCipher()) { 1234L }
        val payload = """{"grades":[{"value":"5"}]}"""

        cache.save("grades", "current", payload)

        val record = storage.records.getValue("grades" to "current")
        assertTrue(record.encryptedPayload != payload)
        assertEquals(1234L, record.updatedAtEpochMillis)
        assertEquals(payload, cache.read("grades", "current"))
    }

    @Test fun exposesTimestampOnlyForExistingSuccessfulCacheRecord() {
        val storage = FakeStorage()
        val cache = EncryptedModuleCache(storage, TestCipher()) { 9876L }

        assertNull(cache.updatedAt("grades", "current"))
        cache.save("grades", "current", "payload")
        assertEquals(9876L, cache.updatedAt("grades", "current"))
    }

    @Test fun corruptRecordIsDeletedAndReportedAsCacheMiss() {
        val storage = FakeStorage()
        storage.write(ModuleCacheRecord("grades", "current", "not-base64", 1L))
        val cache = EncryptedModuleCache(storage, TestCipher())

        assertNull(cache.read("grades", "current"))
        assertNull(storage.read("grades", "current"))
    }

    @Test fun clearModuleDoesNotRemoveOtherModules() {
        val storage = FakeStorage()
        val cache = EncryptedModuleCache(storage, TestCipher())
        cache.save("grades", "current", "grades")
        cache.save("homework", "current", "homework")

        cache.clearModule("grades")

        assertNull(cache.read("grades", "current"))
        assertEquals("homework", cache.read("homework", "current"))
    }

    @Test fun rejectsOversizedAndInvalidPayloads() {
        val cache = EncryptedModuleCache(FakeStorage(), TestCipher())
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            cache.save("grades", "current", " ")
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            cache.save("Grades!", "current", "payload")
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            cache.save("grades", "current", "x".repeat(EncryptedModuleCache.MAX_PAYLOAD_BYTES + 1))
        }
    }
}
