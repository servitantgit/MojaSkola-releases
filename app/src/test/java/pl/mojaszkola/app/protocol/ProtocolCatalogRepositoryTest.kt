package pl.mojaszkola.app.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolCatalogRepositoryTest {
    @Test
    fun loadsAndValidatesBundledCatalogWithoutNetworkOrDiskCache() {
        var sourceReads = 0
        val repository = ProtocolCatalogRepository {
            sourceReads++
            validCatalog
        }

        val first = repository.refresh()
        val second = repository.cached()

        assertTrue(first is CatalogLoadResult.Cached)
        assertTrue(second is CatalogLoadResult.Cached)
        assertEquals(1, sourceReads)
        val catalog = (first as CatalogLoadResult.Cached).catalog
        assertEquals("librus-synergia", catalog.protocolId)
        assertEquals("https://synergia.librus.pl/gateway/api/2.0", catalog.baseUrls["gateway"])
        assertEquals(1, catalog.engineApiLevel)
        val endpoints = ProtocolEndpointCatalog.from(catalog)
        assertEquals("/Me", endpoints["me"]?.path)
        assertEquals("/Classes", endpoints["class"]?.path)
    }

    @Test
    fun reportsFailureForInvalidBundledCatalog() {
        val repository = ProtocolCatalogRepository { "{not-json}" }

        val result = repository.refresh()

        assertTrue(result is CatalogLoadResult.Failed)
    }

    @Test
    fun doesNotRetryAssetReadAfterInitialLoad() {
        var sourceReads = 0
        val repository = ProtocolCatalogRepository {
            sourceReads++
            if (sourceReads == 1) validCatalog else error("Unexpected second read")
        }

        repository.refresh()
        repository.refresh()
        repository.cached()

        assertEquals(1, sourceReads)
    }

    companion object {
        private val validCatalog = """
            {
              "catalogFormatVersion": "1.0",
              "protocolId": "librus-synergia",
              "protocolVersion": "1.0.0",
              "minimumEngineVersion": "1.0.0",
              "baseUrls": {
                "api": "https://api.librus.pl",
                "synergia": "https://synergia.librus.pl",
                "gateway": "https://synergia.librus.pl/gateway/api/2.0"
              },
              "security": {"httpsOnly": true},
              "endpoints": [
                {"id": "me", "method": "GET", "baseUrlId": "gateway", "path": "/Me"},
                {"id": "class", "method": "GET", "baseUrlId": "gateway", "path": "/Classes"}
              ],
              "compatibility": {
                "engineApiLevel": 1,
                "catalogExecutable": false,
                "arbitraryRemoteCode": false
              }
            }
        """.trimIndent()
    }
}
