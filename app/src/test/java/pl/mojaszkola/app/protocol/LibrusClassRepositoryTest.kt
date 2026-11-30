package pl.mojaszkola.app.protocol

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrusClassRepositoryTest {
    private val catalog = ProtocolCatalogValidator().validate(
        """
        {
          "catalogFormatVersion":"1.0",
          "protocolId":"librus-synergia",
          "protocolVersion":"1.0.0",
          "minimumEngineVersion":"1.0.0",
          "baseUrls":{"gateway":"https://synergia.librus.pl/gateway/api/2.0"},
          "security":{"httpsOnly":true},
          "endpoints":[{"id":"class","method":"GET","baseUrlId":"gateway","path":"/Classes"}],
          "compatibility":{"engineApiLevel":1,"catalogExecutable":false,"arbitraryRemoteCode":false}
        }
        """.trimIndent()
    )
    private val endpoints = ProtocolEndpointCatalog.from(catalog)
    private val factory = ProtocolRequestFactory(endpoints, ProtocolUrlResolver(catalog, endpoints))

    private fun repository(
        status: Int = 200,
        body: String? = """{"Class":{"Id":7},"Resources":{},"Url":"https://synergia.librus.pl/gateway/api/2.0/Classes"}""",
        contentType: String? = "application/json",
        failure: IOException? = null
    ) = LibrusClassRepository(factory, LibrusAuthenticationExecutor { request ->
        failure?.let { throw it }
        assertEquals("/gateway/api/2.0/Classes", request.url.encodedPath)
        LibrusAuthenticationHttpResponse(status, body, contentType, null, request.url)
    })

    @Test fun parsesClassEnvelopeWithoutAssumingUndocumentedFields() {
        val result = repository().load() as LibrusClassResult.Success
        assertEquals("""{"Id":7}""", result.metadata.fields.toString())
        assertTrue(result.metadata.fields.containsKey("Id"))
    }

    @Test fun mapsUnauthorizedAndForbiddenConservatively() {
        assertEquals(LibrusClassResult.Unauthorized, repository(status = 401).load())
        assertEquals(LibrusClassResult.Unknown, repository(status = 403).load())
    }

    @Test fun mapsServerAndNetworkFailuresToUnavailable() {
        assertEquals(LibrusClassResult.Unavailable, repository(status = 503).load())
        assertEquals(
            LibrusClassResult.Unavailable,
            repository(failure = IOException("synthetic timeout")).load()
        )
    }

    @Test fun rejectsUnknownResponseShapesAndNonJson() {
        assertEquals(LibrusClassResult.Unknown, repository(body = """{"Classes":[]}""").load())
        assertEquals(LibrusClassResult.Unknown, repository(body = """{"Class":[]}""").load())
        assertEquals(LibrusClassResult.Unknown, repository(contentType = "text/html").load())
    }
}
