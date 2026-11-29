package pl.mojaszkola.app.protocol

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.Assert.assertThrows

class ProtocolEndpointCatalogTest {
    private val validator = ProtocolCatalogValidator()

    @Test
    fun parsesAbsoluteAndBaseUrlEndpointsWithoutExecutingThem() {
        val catalog = ProtocolEndpointCatalog.from(validator.validate(catalogJson()))

        assertEquals(HttpMethod.GET, catalog["api-root"]?.method)
        assertEquals("https://api.librus.pl/", catalog["api-root"]?.absoluteUrl)
        assertEquals("gateway", catalog["grades"]?.baseUrlId)
        assertEquals("/Grades", catalog["grades"]?.path)
        assertEquals("Pages.Next", catalog["grades"]?.pagination?.nextLink)
        assertEquals(100, catalog["grades"]?.pagination?.maxPages)
    }

    @Test
    fun preservesEndpointQueryAsData() {
        val catalog = ProtocolEndpointCatalog.from(validator.validate(catalogJson()))

        assertEquals("\"YYYY-MM-DD\"", catalog["timetables"]?.query?.get("weekStart")?.toString())
    }

    @Test
    fun rejectsDuplicateEndpointIds() {
        assertThrows(CatalogValidationException::class.java) {
            ProtocolEndpointCatalog.from(validator.validate(catalogJson().replace(
                "\"id\": \"grades\"",
                "\"id\": \"api-root\""
            )))
        }
    }

    @Test
    fun rejectsUnsupportedHttpMethod() {
        assertThrows(CatalogValidationException::class.java) {
            ProtocolEndpointCatalog.from(validator.validate(catalogJson().replace(
                "\"method\": \"GET\"",
                "\"method\": \"PUT\""
            )))
        }
    }

    @Test
    fun rejectsPathTraversal() {
        assertThrows(CatalogValidationException::class.java) {
            ProtocolEndpointCatalog.from(validator.validate(catalogJson().replace(
                "\"path\": \"/Grades\"",
                "\"path\": \"/../Grades\""
            )))
        }
    }

    @Test
    fun rejectsPaginationThatRelaxesOriginOrPathRestrictions() {
        assertThrows(CatalogValidationException::class.java) {
            ProtocolEndpointCatalog.from(validator.validate(catalogJson().replace(
                "\"sameOrigin\": true",
                "\"sameOrigin\": false"
            )))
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
              "id": "grades",
              "method": "GET",
              "baseUrlId": "gateway",
              "path": "/Grades",
              "pagination": {
                "nextLink": "Pages.Next",
                "maxPages": 100,
                "sameOrigin": true,
                "samePath": true,
                "httpsOnly": true,
                "detectLoops": true
              }
            },
            {
              "id": "timetables",
              "method": "GET",
              "baseUrlId": "gateway",
              "path": "/Timetables",
              "query": {"weekStart": "YYYY-MM-DD"}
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
