package pl.mojaszkola.app.session

import android.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class EncryptedSessionStoreTest {
    @Test
    fun saveAndLoadRoundTripUsesEncryptedValue() {
        val storage = MemoryStorage()
        val store = EncryptedSessionStore(storage, Base64TestCipher())
        val snapshot = """{"gateway":"https://synergia.librus.pl/","cookies":["synthetic"]}"""

        store.save(snapshot)

        assertFalse(storage.value!!.contains(snapshot))
        assertEquals(snapshot, store.load())
    }

    @Test
    fun loadReturnsNullWhenNoSessionWasSaved() {
        val store = EncryptedSessionStore(MemoryStorage(), Base64TestCipher())

        assertNull(store.load())
    }

    @Test
    fun clearRemovesPersistedSession() {
        val storage = MemoryStorage()
        val store = EncryptedSessionStore(storage, Base64TestCipher())
        store.save("synthetic-session")

        store.clear()

        assertNull(store.load())
        assertNull(storage.value)
    }

    @Test(expected = IllegalArgumentException::class)
    fun saveRejectsBlankSnapshot() {
        EncryptedSessionStore(MemoryStorage(), Base64TestCipher()).save(" ")
    }

    private class MemoryStorage : EncryptedValueStorage {
        var value: String? = null
        override fun write(value: String) { this.value = value }
        override fun read(): String? = value
        override fun delete() { value = null }
    }

    private class Base64TestCipher : SessionCipher {
        override fun encrypt(plaintext: String): String =
            Base64.encodeToString(plaintext.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

        override fun decrypt(ciphertext: String): String =
            String(Base64.decode(ciphertext, Base64.NO_WRAP), Charsets.UTF_8)
    }
}
