package pl.mojaszkola.app

import android.content.Context
import java.io.File
import pl.mojaszkola.app.protocol.FileCatalogCache
import pl.mojaszkola.app.protocol.OkHttpCatalogTransport
import pl.mojaszkola.app.protocol.ProtocolCatalogRepository
import pl.mojaszkola.app.session.AndroidKeystoreSessionCipher
import pl.mojaszkola.app.session.EncryptedSessionStore
import pl.mojaszkola.app.session.SharedPreferencesEncryptedValueStorage

/**
 * Application-scoped dependencies.
 *
 * Creating the container does not perform network requests. Callers must run
 * repository refreshes off the Android main thread.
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
}
