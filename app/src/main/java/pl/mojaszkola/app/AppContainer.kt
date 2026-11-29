package pl.mojaszkola.app

import java.io.File
import pl.mojaszkola.app.protocol.FileCatalogCache
import pl.mojaszkola.app.protocol.OkHttpCatalogTransport
import pl.mojaszkola.app.protocol.ProtocolCatalogRepository

/**
 * Application-scoped dependencies.
 *
 * Creating the container does not perform network requests. Callers must run
 * repository refreshes off the Android main thread.
 */
class AppContainer(filesDirectory: File) {
    val protocolCatalogRepository: ProtocolCatalogRepository by lazy {
        ProtocolCatalogRepository(
            transport = OkHttpCatalogTransport(),
            cache = FileCatalogCache(File(filesDirectory, "protocol/catalog-cache.json"))
        )
    }
}
