package pl.mojaszkola.app.protocol

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

class LibrusSessionValidatorTest {
    private val catalog = ProtocolCatalogValidator().validate(
        """
        {
          "catalogFormatVersion":"1.0",
          "protocolId":"librus-synergia",
          "protocolVersion":"1.0.0",
          "minimumEngineVersion":"1.0.0",
          "baseUrls":{"gateway":"https://synergia.librus.pl/gateway/api/2.0"},
          "security":{"httpsOnly":true},
          "endpoints":[{"id":"me","method":"GET","baseUrlId":"gateway","path":"/Me"}],
          "compatibility":{"engineApiLevel":1,"catalogExecutable":false,"arbitraryRemoteCode":false}
        }
        """.trimIndent()
    )

    private fun validator(
        status: Int = 200,
        body: String? = """{"Me":{"Account":{"Id":1},"Class":null,"Refresh":false,"User":{"Id":1}}}""",
        contentType: String? = "application/json",
        failure: IOException? = null
    ): LibrusSessionValidator {
        val endpoints = ProtocolEndpointCatalog.from(catalog)
        val factory = ProtocolRequestFactory(endpoints, ProtocolUrlResolver(catalog, endpoints))
        val executor = LibrusAuthenticationExecutor { request ->
            failure?.let { throw it }
            LibrusAuthenticationHttpResponse(status, body, contentType, null, request.url)
        }
        return LibrusSessionValidator(factory, executor)
    }

    @Test fun acceptsCurrentUserEnvelope() {
        assertEquals(LibrusSessionValidationResult.Valid, validator().validate())
        assertEquals(LibrusSessionValidationResult.Valid, validator(body = """{"Me":{"Account":{"Id":1},"Class":{"Id":7},"Refresh":false,"User":{"Id":1}}}""").validate())
    }

    @Test fun unauthorizedMeansExpired() {
        assertEquals(LibrusSessionValidationResult.Unauthorized, validator(status = 401).validate())
    }

    @Test fun forbiddenDoesNotMeanExpired() {
        assertEquals(LibrusSessionValidationResult.Unknown, validator(status = 403).validate())
    }

    @Test fun serverErrorMeansUnavailable() {
        assertEquals(LibrusSessionValidationResult.Unavailable, validator(status = 503).validate())
    }

    @Test fun malformedOrIncompleteMeDoesNotConfirmSession() {
        assertEquals(LibrusSessionValidationResult.Unknown, validator(body = """{"Me":{"User":{}}}""").validate())
        assertEquals(LibrusSessionValidationResult.Unknown, validator(body = """{"Me":""").validate())
    }

    @Test fun nonJsonResponseIsUnknown() {
        assertEquals(LibrusSessionValidationResult.Unknown, validator(contentType = "text/html").validate())
    }

    @Test fun networkFailureMeansUnavailable() {
        assertEquals(
            LibrusSessionValidationResult.Unavailable,
            validator(failure = IOException("synthetic timeout")).validate()
        )
    }
}
