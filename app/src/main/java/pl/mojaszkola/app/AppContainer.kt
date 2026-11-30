package pl.mojaszkola.app

import android.content.Context
import java.io.File
import pl.mojaszkola.app.protocol.FileCatalogCache
import pl.mojaszkola.app.protocol.LibrusAuthenticationCoordinator
import pl.mojaszkola.app.protocol.LibrusAuthenticationTransport
import pl.mojaszkola.app.protocol.LibrusCookieJar
import pl.mojaszkola.app.protocol.LibrusLoginClient
import pl.mojaszkola.app.protocol.OkHttpCatalogTransport
import pl.mojaszkola.app.protocol.ProtocolAuthenticationRequestFactory
import pl.mojaszkola.app.protocol.ProtocolCatalogRepository
import pl.mojaszkola.app.protocol.ProtocolEndpointCatalog
import pl.mojaszkola.app.protocol.ProtocolUrlResolver
import pl.mojaszkola.app.session.AndroidKeystoreSessionCipher
import pl.mojaszkola.app.session.EncryptedSessionStore
import pl.mojaszkola.app.session.LibrusCookieSnapshotCodec
import pl.mojaszkola.app.session.LibrusSessionPersistence
import pl.mojaszkola.app.session.SharedPreferencesEncryptedValueStorage

/**
 * Application-scoped dependencies.
 *
 * Creating the container does not perform network requests. Network operations
 * must be invoked from a background dispatcher.
 */
class AppContainer(
    filesDirectory: File,
    applicationContext: Context
) {
    val protocolCatalogRepository: ProtocolCatalogRepository by lazy {
        ProtocolCatalogRepository(
            transport = OkHttpCatalogTransport(),
            cache = FileCatalogCache(File(filesDirectory, "protocol/catalog-cache.json"))
        )
    }

    val encryptedSessionStore: EncryptedSessionStore by lazy {
        EncryptedSessionStore(
            storage = SharedPreferencesEncryptedValueStorage(applicationContext),
            cipher = AndroidKeystoreSessionCipher()
        )
    }

    val librusCookieJar: LibrusCookieJar by lazy {
        LibrusCookieJar()
    }

    val librusSessionPersistence: LibrusSessionPersistence by lazy {
        LibrusSessionPersistence(
            store = encryptedSessionStore,
            codec = LibrusCookieSnapshotCodec(),
            cookieJar = librusCookieJar
        )
    }

    val librusAuthenticationCoordinator: LibrusAuthenticationCoordinator by lazy {
        LibrusAuthenticationCoordinator(
            loadCatalog = protocolCatalogRepository::refresh,
            loginAction = { catalog, login, password ->
                val endpoints = ProtocolEndpointCatalog.from(catalog)
                val urlResolver = ProtocolUrlResolver(catalog, endpoints)
                val requestFactory = ProtocolAuthenticationRequestFactory(endpoints, urlResolver)
                val transport = LibrusAuthenticationTransport(librusCookieJar)
                LibrusLoginClient(requestFactory, transport, librusCookieJar)
                    .login(login, password)
            },
            sessionPersistence = librusSessionPersistence
        )
    }
}
