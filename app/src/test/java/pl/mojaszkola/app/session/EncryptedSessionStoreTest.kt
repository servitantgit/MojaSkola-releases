package pl.mojaszkola.app.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class EncryptedSessionStoreTest {
    @Test
    fun saveAndLoadRoundTripUsesEncryptedValue() {
        val storage = MemoryStorage()
        val store = EncryptedSessionStore(storage, PrefixCipher())
        val snapshot = """{"gateway":"https://synergia.librus.pl/","cookies":["synthetic"]}"""

        store.save(snapshot)

        assertFalse(storage.value!!.contains(snapshot))
        assertEquals(snapshot, store.load())
    }

    @Test
    fun loadReturnsNullWhenNoSessionWasSaved() {
        val store = EncryptedSessionStore(MemoryStorage(), PrefixCipher())

        assertNull(store.load())
    }

    @Test
    fun clearRemovesPersistedSession() {
        val storage = MemoryStorage()
        val store = EncryptedSessionStore(storage, PrefixCipher())
        store.save("synthetic-session")

        store.clear()

        assertNull(store.load())
        assertNull(storage.value)
    }

    @Test(expected = IllegalArgumentException::class)
    fun saveRejectsBlankSnapshot() {
        EncryptedSessionStore(MemoryStorage(), PrefixCipher()).save(" ")
    }

    private class MemoryStorage : EncryptedValueStorage {
        var value: String? = null
        override fun write(value: String) { this.value = value }
        override fun read(): String? = value
        override fun delete() { value = null }
    }

    private class PrefixCipher : SessionCipher {
        override fun encrypt(plaintext: String): String = "encrypted:$plaintext"
        override fun decrypt(ciphertext: String): String {
            require(ciphertext.startsWith("encrypted:"))
            return ciphertext.removePrefix("encrypted:")
        }
    }
}
