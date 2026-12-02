package pl.mojaszkola.app.session

import java.util.Base64
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.mojaszkola.app.protocol.LibrusCookieJar

class LibrusSessionPersistenceTest {
    private val gateway = "https://synergia.librus.pl/".toHttpUrl()

    @Test
    fun persistsAndRestoresOnlyAnEstablishedSession() {
        val sourceJar = LibrusCookieJar().apply { restoreCookies(requiredCookies()) }
        val sourceStore = memoryStore()
        val persistence = LibrusSessionPersistence(
            sourceStore,
            LibrusCookieSnapshotCodec(),
            sourceJar
        )

        persistence.persistEstablishedSession(gateway)

        val restoredJar = LibrusCookieJar()
        val restored = LibrusSessionPersistence(
            sourceStore,
            LibrusCookieSnapshotCodec(),
            restoredJar
        )
        assertTrue(restored.restoreSession(gateway))
        assertTrue(restoredJar.hasRequiredSessionCookies(gateway))
        assertEquals(2, restoredJar.storedCookieCount())
    }

    @Test
    fun recoversMissingSnapshotFromCompleteInMemoryAccountSession() {
        val store = memoryStore()
        val jar = LibrusCookieJar().apply { restoreCookies(requiredCookies()) }
        val persistence = LibrusSessionPersistence(store, LibrusCookieSnapshotCodec(), jar)

        assertTrue(persistence.restoreSession(gateway))

        jar.clear()
        assertTrue(persistence.restoreSession(gateway))
        assertTrue(jar.hasRequiredSessionCookies(gateway))
    }

    @Test
    fun persistsRotatedSessionCookiesAfterAuthenticatedResponses() {
        val store = memoryStore()
        val jar = LibrusCookieJar().apply { restoreCookies(requiredCookies()) }
        val persistence = LibrusSessionPersistence(store, LibrusCookieSnapshotCodec(), jar)
        persistence.persistEstablishedSession(gateway)

        jar.saveFromResponse(gateway, listOf(
            Cookie.Builder().name("DZIENNIKSID").value("rotated-session")
                .hostOnlyDomain("synergia.librus.pl").path("/").secure().httpOnly().build()
        ))
        assertTrue(persistence.persistIfEstablishedSession(gateway))

        jar.clear()
        assertTrue(persistence.restoreSession(gateway))
        assertEquals("rotated-session", jar.loadForRequest(gateway).first { it.name == "DZIENNIKSID" }.value)
    }

    @Test
    fun refusesToPersistIncompleteSession() {
        val jar = LibrusCookieJar().apply {
            restoreCookies(listOf(sessionCookie("DZIENNIKSID")))
        }
        val persistence = LibrusSessionPersistence(
            memoryStore(),
            LibrusCookieSnapshotCodec(),
            jar
        )

        val error = runCatching { persistence.persistEstablishedSession(gateway) }.exceptionOrNull()

        assertTrue(error is IllegalStateException)
    }

    @Test
    fun invalidSnapshotIsDiscardedAndExistingCookiesAreCleared() {
        val store = memoryStore().apply { save("not-a-cookie-snapshot") }
        val jar = LibrusCookieJar().apply { restoreCookies(requiredCookies()) }
        val persistence = LibrusSessionPersistence(store, LibrusCookieSnapshotCodec(), jar)

        assertFalse(persistence.restoreSession(gateway))
        assertEquals(0, jar.storedCookieCount())
        assertEquals(null, store.load())
    }

    @Test
    fun undecryptableSnapshotIsDiscardedWithoutKeepingMemoryCookies() {
        val storage = MemoryStorage().apply { value = "corrupt-ciphertext" }
        val store = EncryptedSessionStore(storage, object : SessionCipher {
            override fun encrypt(plaintext: String): String = plaintext
            override fun decrypt(ciphertext: String): String = error("synthetic decryption failure")
        })
        val jar = LibrusCookieJar().apply { restoreCookies(requiredCookies()) }
        val persistence = LibrusSessionPersistence(store, LibrusCookieSnapshotCodec(), jar)

        assertFalse(persistence.restoreSession(gateway))
        assertEquals(0, jar.storedCookieCount())
        assertEquals(null, storage.value)
    }

    @Test
    fun clearRemovesPersistedAndInMemorySession() {
        val store = memoryStore()
        val jar = LibrusCookieJar().apply { restoreCookies(requiredCookies()) }
        val persistence = LibrusSessionPersistence(store, LibrusCookieSnapshotCodec(), jar)
        persistence.persistEstablishedSession(gateway)

        persistence.clear()

        assertEquals(0, jar.storedCookieCount())
        assertEquals(null, store.load())
    }

    private fun requiredCookies(): List<Cookie> =
        listOf(sessionCookie("DZIENNIKSID"), sessionCookie("SDZIENNIKSID"))

    private fun sessionCookie(name: String): Cookie =
        Cookie.Builder().name(name).value("synthetic-session").hostOnlyDomain("synergia.librus.pl")
            .path("/").secure().httpOnly().build()

    private fun memoryStore(): EncryptedSessionStore =
        EncryptedSessionStore(MemoryStorage(), Base64TestCipher())

    private class MemoryStorage : EncryptedValueStorage {
        var value: String? = null
        override fun write(value: String) { this.value = value }
        override fun read(): String? = value
        override fun delete() { value = null }
    }

    private class Base64TestCipher : SessionCipher {
        override fun encrypt(plaintext: String): String =
            Base64.getEncoder().encodeToString(plaintext.toByteArray(Charsets.UTF_8))

        override fun decrypt(ciphertext: String): String =
            String(Base64.getDecoder().decode(ciphertext), Charsets.UTF_8)
    }
}
