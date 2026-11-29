package pl.mojaszkola.app.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolCatalogRepositoryTest {
    @Test
    fun downloadsValidCatalogAndStoresEtag() {
        val cache = MemoryCatalogCache()
        val transport = FakeCatalogTransport(CatalogHttpResponse(200, catalogBody, "\"v1\""))

        val result = ProtocolCatalogRepository(transport, cache).refresh()

        assertTrue(result is CatalogLoadResult.Updated)
        assertTrue((result as CatalogLoadResult.Updated).cached)
        assertEquals("\"v1\"", cache.entry?.etag)
        assertEquals(catalogBody, cache.entry?.body)
    }

    @Test
    fun sendsCachedEtagAndUsesCacheOnNotModified() {
        val cache = MemoryCatalogCache(CachedCatalog(catalogBody, "\"v1\""))
        val transport = FakeCatalogTransport(CatalogHttpResponse(304, null, "\"v1\""))

        val result = ProtocolCatalogRepository(transport, cache).refresh()

        assertEquals("\"v1\"", transport.receivedEtag)
        assertTrue(result is CatalogLoadResult.NotModified)
    }

    @Test
    fun preservesValidCacheWhenNetworkFails() {
        val cache = MemoryCatalogCache(CachedCatalog(catalogBody, "\"v1\""))
        val transport = FakeCatalogTransport(failure = java.io.IOException("offline"))

        val result = ProtocolCatalogRepository(transport, cache).refresh()

        assertTrue(result is CatalogLoadResult.Cached)
        assertEquals(catalogBody, cache.entry?.body)
    }

    @Test
    fun doesNotReplaceCacheWithInvalidCatalog() {
        val cache = MemoryCatalogCache(CachedCatalog(catalogBody, "\"v1\""))
        val transport = FakeCatalogTransport(CatalogHttpResponse(200, "{not-json}", "\"v2\""))

        val result = ProtocolCatalogRepository(transport, cache).refresh()

        assertTrue(result is CatalogLoadResult.Cached)
        assertEquals(catalogBody, cache.entry?.body)
        assertEquals("\"v1\"", cache.entry?.etag)
    }

    @Test
    fun reportsFailureWhenNoCacheAndServerFails() {
        val cache = MemoryCatalogCache()
        val transport = FakeCatalogTransport(CatalogHttpResponse(503, null, null))

        val result = ProtocolCatalogRepository(transport, cache).refresh()

        assertTrue(result is CatalogLoadResult.Failed)
        assertFalse(cache.entry != null)
    }

    private class MemoryCatalogCache(var entry: CachedCatalog? = null) : CatalogCache {
        override fun read(): CachedCatalog? = entry
        override fun write(catalog: CachedCatalog) {
            entry = catalog
        }
    }

    private class FakeCatalogTransport(
        private val response: CatalogHttpResponse? = null,
        private val failure: java.io.IOException? = null
    ) : CatalogTransport {
        var receivedEtag: String? = null

        override fun fetch(etag: String?): CatalogHttpResponse {
            receivedEtag = etag
            failure?.let { throw it }
            return requireNotNull(response)
        }
    }

    companion object {
        private val catalogBody = """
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
              "endpoints": [],
              "compatibility": {
                "engineApiLevel": 1,
                "catalogExecutable": false,
                "arbitraryRemoteCode": false
              }
            }
        """.trimIndent()
    }
}
