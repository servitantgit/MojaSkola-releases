package pl.mojaszkola.app.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ProtocolUrlResolverTest {
    private val validator = ProtocolCatalogValidator()

    @Test
    fun resolvesBaseUrlAndEncodesPathParameterAsOneSegment() {
        val catalog = validator.validate(catalogJson())
        val endpoints = ProtocolEndpointCatalog.from(catalog)
        val url = ProtocolUrlResolver(catalog, endpoints).resolve(
            endpointId = "subject-by-id",
            pathParameters = mapOf("id" to "42/part")
        )

        assertEquals("synergia.librus.pl", url.host)
        assertEquals("/gateway/api/2.0/Subjects/42%2Fpart", url.encodedPath)
    }

    @Test
    fun appendsOnlyDeclaredQueryParameters() {
        val catalog = validator.validate(catalogJson())
        val endpoints = ProtocolEndpointCatalog.from(catalog)
        val url = ProtocolUrlResolver(catalog, endpoints).resolve(
            endpointId = "timetables",
            queryParameters = mapOf("weekStart" to "2026-11-30")
        )

        assertEquals("2026-11-30", url.queryParameter("weekStart"))
    }

    @Test
    fun rejectsUndeclaredQueryParameters() {
        val catalog = validator.validate(catalogJson())
        val endpoints = ProtocolEndpointCatalog.from(catalog)

        assertThrows(CatalogValidationException::class.java) {
            ProtocolUrlResolver(catalog, endpoints).resolve(
                endpointId = "timetables",
                queryParameters = mapOf("redirect" to "https://evil.example")
            )
        }
    }

    @Test
    fun rejectsMissingPathParameters() {
        val catalog = validator.validate(catalogJson())
        val endpoints = ProtocolEndpointCatalog.from(catalog)

        assertThrows(CatalogValidationException::class.java) {
            ProtocolUrlResolver(catalog, endpoints).resolve("subject-by-id")
        }
    }

    @Test
    fun rejectsPathParametersForAbsoluteEndpoints() {
        val catalog = validator.validate(catalogJson())
        val endpoints = ProtocolEndpointCatalog.from(catalog)

        assertThrows(CatalogValidationException::class.java) {
            ProtocolUrlResolver(catalog, endpoints).resolve(
                endpointId = "api-root",
                pathParameters = mapOf("id" to "1")
            )
        }
    }

    @Test
    fun rejectsUnknownEndpointIds() {
        val catalog = validator.validate(catalogJson())
        val endpoints = ProtocolEndpointCatalog.from(catalog)

        assertThrows(CatalogValidationException::class.java) {
            ProtocolUrlResolver(catalog, endpoints).resolve("arbitrary-url")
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
              "id": "subject-by-id",
              "method": "GET",
              "baseUrlId": "gateway",
              "path": "/Subjects/{id}"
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
