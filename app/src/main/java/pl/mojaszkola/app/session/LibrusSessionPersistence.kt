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
    @Volatile
    private var gatewayUrl: HttpUrl? = null

    private val persistenceLock = Any()
    private var lastPersistedSnapshot: String? = null

    init {
        cookieJar.setSessionCookieChangeListener {
            persistChangedSessionCookies()
        }
    }

    fun persistEstablishedSession(gatewayUrl: HttpUrl) {
        synchronized(persistenceLock) {
            this.gatewayUrl = gatewayUrl
            check(cookieJar.hasRequiredSessionCookies(gatewayUrl)) {
                "Cannot persist an incomplete Librus session"
            }
            val snapshot = codec.encode(cookieJar.snapshotCookies())
            store.save(snapshot)
            lastPersistedSnapshot = snapshot
        }
    }

    /**
     * Persists a changed session-cookie set only when both required cookies
     * still match the last known trusted gateway. Unrelated response cookies
     * and ordinary 2xx responses never trigger a snapshot write.
     */
    private fun persistChangedSessionCookies(): Boolean = synchronized(persistenceLock) {
        val gateway = gatewayUrl ?: return@synchronized false
        if (!cookieJar.hasRequiredSessionCookies(gateway)) return@synchronized false
        val snapshot = codec.encode(cookieJar.snapshotCookies())
        if (snapshot == lastPersistedSnapshot) return@synchronized false
        store.save(snapshot)
        lastPersistedSnapshot = snapshot
        true
    }

    /** Kept for explicit callers and tests; normal updates are change-driven by the jar. */
    fun persistIfEstablishedSession(gatewayUrl: HttpUrl): Boolean {
        synchronized(persistenceLock) {
            this.gatewayUrl = gatewayUrl
            if (!cookieJar.hasRequiredSessionCookies(gatewayUrl)) return false
            val snapshot = codec.encode(cookieJar.snapshotCookies())
            if (snapshot == lastPersistedSnapshot) return false
            store.save(snapshot)
            lastPersistedSnapshot = snapshot
            return true
        }
    }

    /**
     * Restores a complete session atomically. Invalid, expired, corrupt, or
     * incomplete snapshots are discarded rather than partially installed.
     */
    fun restoreSession(gatewayUrl: HttpUrl): Boolean {
        this.gatewayUrl = gatewayUrl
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
            lastPersistedSnapshot = snapshot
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
        synchronized(persistenceLock) {
            gatewayUrl = null
            lastPersistedSnapshot = null
            cookieJar.clear()
            store.clear()
        }
    }
}
