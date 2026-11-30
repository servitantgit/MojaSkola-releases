package pl.mojaszkola.app.protocol

import java.io.IOException
import pl.mojaszkola.app.session.LibrusSessionPersistence

fun interface LibrusLoginAction {
    fun login(catalog: ProtocolCatalog, login: String, password: String): LibrusLoginSession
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

    fun logout() {
        sessionPersistence.clear()
    }
}
