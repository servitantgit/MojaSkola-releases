package pl.mojaszkola.app.session

import android.util.Log
import okhttp3.HttpUrl
import pl.mojaszkola.app.protocol.LibrusCookieJar

/**
 * Connects the encrypted snapshot store to the in-memory Librus cookie jar.
 * Only an established session can be persisted, and restored cookies are
 * accepted only when they still form a complete session for the gateway.
 */
class LibrusSessionPersistence(
    private val store: EncryptedSessionStore,
    private val codec: LibrusCookieSnapshotCodec,
    private val cookieJar: LibrusCookieJar
) {
    fun persistEstablishedSession(gatewayUrl: HttpUrl) {
        check(cookieJar.hasRequiredSessionCookies(gatewayUrl)) {
            "Cannot persist an incomplete Librus session"
        }
        store.save(codec.encode(cookieJar.snapshotCookies()))
    }

    /** Saves refreshed cookies after an authenticated response without treating a partial jar as a session. */
    fun persistIfEstablishedSession(gatewayUrl: HttpUrl): Boolean {
        if (!cookieJar.hasRequiredSessionCookies(gatewayUrl)) return false
        store.save(codec.encode(cookieJar.snapshotCookies()))
        return true
    }

    /**
     * Restores a complete session atomically. Invalid, expired, corrupt, or
     * incomplete snapshots are discarded rather than partially installed.
     */
    fun restoreSession(gatewayUrl: HttpUrl): Boolean {
        return try {
            val snapshot = store.load() ?: run {
                // The application-scoped account runtime can still hold a valid session
                // after an Activity recreation or a failed snapshot write.
                if (cookieJar.hasRequiredSessionCookies(gatewayUrl)) {
                    try {
                        persistEstablishedSession(gatewayUrl)
                        logWarning("Session snapshot recovered from in-memory account session")
                    } catch (error: Exception) {
                        logWarning("Session snapshot recovery write failed: " + error::class.simpleName)
                    }
                    return true
                }
                logWarning("Session snapshot missing")
                return false
            }
            val cookies = codec.decode(snapshot)
            cookieJar.restoreCookies(cookies)
            if (cookieJar.hasRequiredSessionCookies(gatewayUrl)) {
                true
            } else {
                logWarning("Session snapshot does not contain a complete session")
                clear()
                false
            }
        } catch (error: Exception) {
            logWarning("Session snapshot restore failed: " + error::class.simpleName)
            clear()
            false
        }
    }

    private fun logWarning(message: String) {
        // android.util.Log is unavailable in local JVM unit tests; diagnostics
        // must never change session restore behavior if the logger is unavailable.
        runCatching { Log.w("MojaSzkolaAuth", message) }
    }

    fun clear() {
        cookieJar.clear()
        store.clear()
    }
}
