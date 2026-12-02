package pl.mojaszkola.app.session

import android.util.Log
import okhttp3.HttpUrl
import pl.mojaszkola.app.protocol.LibrusCookieJar

/**
 * Connects the encrypted snapshot store to the in-memory Librus cookie jar.
 * Only an established session can be persisted, and restored cookies are
 * accepted only when they still form a complete session for the gateway.
 */
enum class LibrusSessionRestoreOutcome { Missing, Corrupt, Incomplete, Restored }

class LibrusSessionPersistence(
    private val store: EncryptedSessionStore,
    private val codec: LibrusCookieSnapshotCodec,
    private val cookieJar: LibrusCookieJar
) {
    @Volatile var lastRestoreOutcome: LibrusSessionRestoreOutcome = LibrusSessionRestoreOutcome.Missing
        private set
    @Volatile var lastRestoreCookieSummary: String? = null
        private set

    fun describeStoredSnapshot(nowMillis: Long = System.currentTimeMillis()): String =
        try { store.load()?.let { codec.describe(it, nowMillis) } ?: "missing" }
        catch (_: Exception) { "unparseable" }
    @Volatile
    private var gatewayUrl: HttpUrl? = null

    private val persistenceLock = Any()
    private var lastPersistedSnapshot: String? = null

    init {
        cookieJar.setSessionCookieChangeListener {
            persistChangedSessionCookies()
        }
    }

    /** Prevents an old account gateway from persisting cookies mid-way through a new login. */
    fun beginLoginAttempt() {
        synchronized(persistenceLock) {
            gatewayUrl = null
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

    /**
     * Restores a complete session atomically. Invalid, expired, corrupt, or
     * incomplete snapshots are discarded rather than partially installed.
     */
    fun restoreSession(gatewayUrl: HttpUrl): Boolean = synchronized(persistenceLock) {
        this.gatewayUrl = gatewayUrl
        lastRestoreCookieSummary = null
        var snapshot: String? = null
        try {
            snapshot = store.load()
            if (snapshot == null) {
                if (cookieJar.hasRequiredSessionCookies(gatewayUrl)) {
                    try {
                        persistEstablishedSession(gatewayUrl)
                        logWarning("Session snapshot recovered from in-memory account session")
                    } catch (error: Exception) {
                        logWarning("Session snapshot recovery write failed: " + error::class.simpleName)
                    }
                    lastRestoreOutcome = LibrusSessionRestoreOutcome.Restored
                    lastRestoreCookieSummary = "in_memory_session"
                    return@synchronized true
                }
                lastRestoreOutcome = LibrusSessionRestoreOutcome.Missing
                lastRestoreCookieSummary = "missing"
                logWarning("Session snapshot missing")
                return@synchronized false
            }
            lastPersistedSnapshot = snapshot
            val cookies = codec.decode(snapshot)
            cookieJar.restoreCookies(cookies)
            if (cookieJar.hasRequiredSessionCookies(gatewayUrl)) {
                lastRestoreOutcome = LibrusSessionRestoreOutcome.Restored
                lastRestoreCookieSummary = codec.describe(snapshot)
                true
            } else {
                lastRestoreOutcome = LibrusSessionRestoreOutcome.Incomplete
                lastRestoreCookieSummary = codec.describe(snapshot)
                logWarning("Session snapshot does not contain a complete session")
                clear()
                false
            }
        } catch (error: Exception) {
            lastRestoreOutcome = LibrusSessionRestoreOutcome.Corrupt
            lastRestoreCookieSummary = snapshot?.let { codec.describe(it) } ?: "unparseable"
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
