package pl.mojaszkola.app.data

import java.util.Base64
import org.junit.Assert.*
import org.junit.Test

class AccountScopedModuleCacheTest {
    private class Storage : ModuleCacheStorage {
        val records = mutableMapOf<Pair<String, String>, ModuleCacheRecord>()
        override fun read(module: String, cacheKey: String) = records[module to cacheKey]
        override fun write(record: ModuleCacheRecord) { records[record.module to record.cacheKey] = record }
        override fun delete(module: String, cacheKey: String) { records.remove(module to cacheKey) }
        override fun deleteModule(module: String) { records.keys.removeAll { it.first == module } }
    }
    private class Cipher : CacheCipher {
        override fun encrypt(plaintext: String) = Base64.getEncoder().encodeToString(plaintext.toByteArray())
        override fun decrypt(ciphertext: String) = Base64.getDecoder().decode(ciphertext).toString(Charsets.UTF_8)
    }

    @Test fun accountIdIsStableAndDoesNotExposeLogin() {
        val first = LibrusAccountId.fromLogin(" Student.Login ")
        assertEquals(first, LibrusAccountId.fromLogin("student.login"))
        assertNotEquals(first, LibrusAccountId.fromLogin("another.login"))
        assertEquals(64, first.value.length)
        assertFalse(first.sessionPreferencesName.contains("student"))
    }

    @Test fun accountIdCanBeRestoredFromValidatedOpaqueValue() {
        val id = LibrusAccountId.fromLogin("child")
        assertEquals(id, LibrusAccountId.fromValue(id.value))
        assertThrows(IllegalArgumentException::class.java) { LibrusAccountId.fromValue("raw-login") }
    }

    @Test fun cacheDataIsIsolatedBetweenAccounts() {
        val base = EncryptedModuleCache(Storage(), Cipher())
        val first = AccountScopedModuleCache(base, LibrusAccountId.fromLogin("child.one"))
        val second = AccountScopedModuleCache(base, LibrusAccountId.fromLogin("child.two"))
        first.save("grades", "current", "first")
        second.save("grades", "current", "second")
        assertEquals("first", first.read("grades", "current"))
        assertEquals("second", second.read("grades", "current"))
    }

    @Test fun clearingOneAccountDoesNotDeleteAnother() {
        val base = EncryptedModuleCache(Storage(), Cipher())
        val first = AccountScopedModuleCache(base, LibrusAccountId.fromLogin("child.one"))
        val second = AccountScopedModuleCache(base, LibrusAccountId.fromLogin("child.two"))
        first.save("timetable", "week", "first")
        second.save("timetable", "week", "second")
        first.clearModule("timetable")
        assertNull(first.read("timetable", "week"))
        assertEquals("second", second.read("timetable", "week"))
    }

    @Test fun scopedModuleNamesRespectRoomCacheValidationLimit() {
        val id = LibrusAccountId.fromLogin("child")
        assertTrue(id.moduleName("timetable").length <= 40)
        assertThrows(IllegalArgumentException::class.java) { id.moduleName("a".repeat(25)) }
    }
}
