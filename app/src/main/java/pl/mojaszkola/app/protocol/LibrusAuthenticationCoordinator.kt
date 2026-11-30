package pl.mojaszkola.app.protocol

import java.io.IOException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import pl.mojaszkola.app.session.LibrusSessionPersistence

fun interface LibrusLoginAction {
    fun login(catalog: ProtocolCatalog, login: String, password: String): LibrusLoginSession
}

sealed interface SessionRestoreResult {
    data object RestoredLocally : SessionRestoreResult
    data object NoSavedSession : SessionRestoreResult
    data object CatalogUnavailable : SessionRestoreResult
}

/** Joins catalog validation, the modeled login flow, and encrypted session storage. */
class LibrusAuthenticationCoordinator(
    private val loadCatalog: () -> CatalogLoadResult,
    private val loginAction: LibrusLoginAction,
    private val sessionPersistence: LibrusSessionPersistence
) {
    @Throws(IOException::class, LibrusLoginRejectedException::class, LibrusSessionNotEstablishedException::class)
    fun login(login: String, password: String): LibrusLoginSession {
        require(login.isNotBlank()) { "Login must not be empty" }
        require(password.isNotEmpty()) { "Password must not be empty" }

        val catalog = when (val result = loadCatalog()) {
            is CatalogLoadResult.Updated -> result.catalog
            is CatalogLoadResult.NotModified -> result.catalog
            is CatalogLoadResult.Cached -> result.catalog
            is CatalogLoadResult.Failed -> throw IOException(result.reason)
        }
        val session = loginAction.login(catalog, login, password)
        try {
            sessionPersistence.persistEstablishedSession(session.gatewayUrl)
        } catch (error: Exception) {
            sessionPersistence.clear()
            throw error
        }
        return session
    }

    /**
     * Restores the device-local cookie snapshot using the gateway URL from the
     * validated catalog. This does not verify that Librus still accepts it.
     */
    fun restoreSession(): SessionRestoreResult {
        val catalog = when (val result = loadCatalog()) {
            is CatalogLoadResult.Updated -> result.catalog
            is CatalogLoadResult.NotModified -> result.catalog
            is CatalogLoadResult.Cached -> result.catalog
            is CatalogLoadResult.Failed -> return SessionRestoreResult.CatalogUnavailable
        }
        val gateway = catalog.baseUrls["gateway"]?.toHttpUrlOrNull()
            ?: return SessionRestoreResult.NoSavedSession
        val host = gateway.host.lowercase()
        if (gateway.scheme != "https" || gateway.port != 443 ||
            (host != "librus.pl" && !host.endsWith(".librus.pl")) ||
            gateway.encodedUsername.isNotEmpty() || gateway.encodedPassword.isNotEmpty() ||
            gateway.fragment != null
        ) {
            return SessionRestoreResult.NoSavedSession
        }
        return if (sessionPersistence.restoreSession(gateway)) {
            SessionRestoreResult.RestoredLocally
        } else {
            SessionRestoreResult.NoSavedSession
        }
    }

    fun logout() {
        sessionPersistence.clear()
    }
}
