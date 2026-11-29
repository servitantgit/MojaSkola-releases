package pl.mojaszkola.app.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class ProtocolRequestFactoryTest {
    private val validator = ProtocolCatalogValidator()

    @Test
    fun createsGetRequestUsingResolvedEndpointAndDeclaredQuery() {
        val catalog = validator.validate(catalogJson())
        val endpoints = ProtocolEndpointCatalog.from(catalog)
        val factory = ProtocolRequestFactory(
            endpoints,
            ProtocolUrlResolver(catalog, endpoints)
        )

        val request = factory.create(
            endpointId = "timetables",
            queryParameters = mapOf("weekStart" to "2026-11-30")
        )

        assertEquals("GET", request.method)
        assertEquals(
            "https://synergia.librus.pl/gateway/api/2.0/Timetables?weekStart=2026-11-30",
            request.url.toString()
        )
        assertEquals("application/json", request.header("Accept"))
        assertNull(request.body)
    }

    @Test
    fun doesNotAttachCredentialsOrCookies() {
        val catalog = validator.validate(catalogJson())
        val endpoints = ProtocolEndpointCatalog.from(catalog)
        val factory = ProtocolRequestFactory(
            endpoints,
            ProtocolUrlResolver(catalog, endpoints)
        )

        val request = factory.create("api-root")

        assertNull(request.header("Authorization"))
        assertNull(request.header("Cookie"))
        assertNull(request.header("Proxy-Authorization"))
    }

    @Test
    fun rejectsPostUntilDedicatedBodyContractIsUsed() {
        val catalog = validator.validate(catalogJson())
        val endpoints = ProtocolEndpointCatalog.from(catalog)
        val factory = ProtocolRequestFactory(
            endpoints,
            ProtocolUrlResolver(catalog, endpoints)
        )

        assertThrows(CatalogValidationException::class.java) {
            factory.create("oauth-login")
        }
    }

    @Test
    fun rejectsUnknownEndpoint() {
        val catalog = validator.validate(catalogJson())
        val endpoints = ProtocolEndpointCatalog.from(catalog)
        val factory = ProtocolRequestFactory(
            endpoints,
            ProtocolUrlResolver(catalog, endpoints)
        )

        assertThrows(CatalogValidationException::class.java) {
            factory.create("unknown")
        }
    }

    private fun catalogJson(): String = """
        {
          "catalogFormatVersion": "1.0",
          "protocolId": "librus-synergia",
          "protocolVersion": "1.0.0",
          "minimumEngineVersion": "1.0.0",
          "baseUrls": {
            "api": "https://api.librus.pl",
            "gateway": "https://synergia.librus.pl/gateway/api/2.0"
          },
          "security": {"httpsOnly": true},
          "endpoints": [
            {"id": "api-root", "method": "GET", "url": "https://api.librus.pl/"},
            {
              "id": "timetables",
              "method": "GET",
              "baseUrlId": "gateway",
              "path": "/Timetables",
              "query": {"weekStart": "YYYY-MM-DD"}
            },
            {
              "id": "oauth-login",
              "method": "POST",
              "url": "https://api.librus.pl/OAuth/Authorization?client_id=46",
              "body": "application/x-www-form-urlencoded"
            }
          ],
          "compatibility": {
            "engineApiLevel": 1,
            "catalogExecutable": false,
            "arbitraryRemoteCode": false
          }
        }
    """.trimIndent()
}
