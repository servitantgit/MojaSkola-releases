package pl.mojaszkola.app.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ProtocolCatalogValidatorTest {
    private val validator = ProtocolCatalogValidator()

    @Test
    fun acceptsSupportedDeclarativeCatalog() {
        val catalog = validator.validate(validCatalog())

        assertEquals("librus-synergia", catalog.protocolId)
        assertEquals(SemanticVersion(1, 0, 0), catalog.protocolVersion)
        assertEquals(1, catalog.engineApiLevel)
        assertEquals("https://synergia.librus.pl/gateway/api/2.0", catalog.baseUrls["gateway"])
    }

    @Test
    fun rejectsUnsupportedCatalogFormat() {
        assertThrows(CatalogValidationException::class.java) {
            validator.validate(validCatalog().replace("\"catalogFormatVersion\": \"1.0\"", "\"catalogFormatVersion\": \"2.0\""))
        }
    }

    @Test
    fun rejectsCatalogRequiringNewerEngine() {
        assertThrows(CatalogValidationException::class.java) {
            validator.validate(validCatalog().replace("\"minimumEngineVersion\": \"1.0.0\"", "\"minimumEngineVersion\": \"1.0.1\""))
        }
    }

    @Test
    fun rejectsNonHttpsBaseUrl() {
        assertThrows(CatalogValidationException::class.java) {
            validator.validate(validCatalog().replace("https://api.librus.pl", "http://api.librus.pl"))
        }
    }

    @Test
    fun rejectsExecutableCatalogFlag() {
        assertThrows(CatalogValidationException::class.java) {
            validator.validate(validCatalog().replace("\"arbitraryRemoteCode\": false", "\"arbitraryRemoteCode\": true"))
        }
    }

    @Test
    fun rejectsEndpointOutsideTrustedHost() {
        assertThrows(CatalogValidationException::class.java) {
            validator.validate(validCatalog().replace("https://api.librus.pl/test", "https://example.com/test"))
        }
    }

    private fun validCatalog(): String = """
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
            {"id": "root", "method": "GET", "url": "https://api.librus.pl/test"},
            {"id": "grades", "method": "GET", "baseUrlId": "gateway", "path": "/Grades"}
          ],
          "compatibility": {
            "engineApiLevel": 1,
            "catalogExecutable": false,
            "arbitraryRemoteCode": false
          }
        }
    """.trimIndent()
}
