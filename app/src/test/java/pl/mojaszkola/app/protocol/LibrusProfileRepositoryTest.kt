package pl.mojaszkola.app.protocol

import java.io.IOException
import okhttp3.HttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibrusProfileRepositoryTest {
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
    private val endpoints = ProtocolEndpointCatalog.from(catalog)
    private val factory = ProtocolRequestFactory(endpoints, ProtocolUrlResolver(catalog, endpoints))

    private fun repository(
        status: Int = 200,
        body: String? = """{"Me":{"Account":{"Id":1},"Class":null,"Refresh":false,"User":{"Id":2}}}""",
        contentType: String? = "application/json",
        failure: IOException? = null
    ) = LibrusProfileRepository(factory, LibrusAuthenticationExecutor { request ->
        failure?.let { throw it }
        LibrusAuthenticationHttpResponse(status, body, contentType, null, request.url)
    })

    @Test fun parsesCurrentUserEnvelopeAndNullableClass() {
        val result = repository().load() as LibrusProfileResult.Success
        assertEquals("""{"Id":1}""", result.profile.account.toString())
        assertEquals("""{"Id":2}""", result.profile.user.toString())
        assertNull(result.profile.schoolClass)
        assertEquals("false", result.profile.refresh.content)
        assertNull(result.profile.displayName)
    }

    @Test fun parsesClassWhenPresent() {
        val result = repository(body = """{"Me":{"Account":{"Id":1},"Class":{"Id":7},"Refresh":"0","User":{"Id":2}}}""")
            .load() as LibrusProfileResult.Success
        assertEquals("""{"Id":7}""", result.profile.schoolClass.toString())
        assertEquals("0", result.profile.refresh.content)
        assertNull(result.profile.displayName)
    }


    @Test fun extractsCurrentUserDisplayName() {
        val result = repository(
            body = """{"Me":{"Account":{"Id":1},"Class":null,"Refresh":false,"User":{"FirstName":"Jan","LastName":"Kowalski"}}}"""
        ).load() as LibrusProfileResult.Success
        assertEquals("Jan Kowalski", result.profile.displayName)
    }

    @Test fun trimsAndOmitsIncompleteDisplayName() {
        val trimmed = repository(
            body = """{"Me":{"Account":{},"Class":null,"Refresh":0,"User":{"FirstName":"  Anna ","LastName":" Nowak "}}}"""
        ).load() as LibrusProfileResult.Success
        assertEquals("Anna Nowak", trimmed.profile.displayName)

        val incomplete = repository(
            body = """{"Me":{"Account":{},"Class":null,"Refresh":0,"User":{"FirstName":"Anna","LastName":""}}}"""
        ).load() as LibrusProfileResult.Success
        assertEquals("Anna", incomplete.profile.displayName)
    }

    @Test fun unauthorizedIsDistinct() {
        assertEquals(LibrusProfileResult.Unauthorized, repository(status = 401).load())
    }

    @Test fun forbiddenIsUnknown() {
        assertEquals(LibrusProfileResult.Unknown, repository(status = 403).load())
    }

    @Test fun serverErrorAndIoAreUnavailable() {
        assertEquals(LibrusProfileResult.Unavailable, repository(status = 503).load())
        assertEquals(LibrusProfileResult.Unavailable, repository(failure = IOException("synthetic timeout")).load())
    }

    @Test fun malformedOrIncompletePayloadIsUnknown() {
        assertEquals(LibrusProfileResult.Unknown, repository(body = """{"Me":{"User":{}}}""").load())
        assertEquals(LibrusProfileResult.Unknown, repository(body = """{"Me":""").load())
        assertEquals(LibrusProfileResult.Unknown, repository(body = """{"Me":{"Account":{},"Class":null,"Refresh":{},"User":{}}}""").load())
    }


    @Test fun persistsProfileAndRestoresItOnlyForNetworkFailuresOrServerErrors() {
        var stored: LibrusProfile? = null
        val cache = object : LibrusProfileCache {
            override fun read(): LibrusProfile? = stored
            override fun write(profile: LibrusProfile) { stored = profile }
        }
        val fresh = LibrusProfileRepository(factory, LibrusAuthenticationExecutor { request ->
            LibrusAuthenticationHttpResponse(200,
                """{"Me":{"Account":{"Id":1},"Class":null,"Refresh":false,"User":{"FirstName":"Jan","LastName":"Kowalski"}}}""",
                "application/json", null, request.url)
        }, cache).load() as LibrusProfileResult.Success
        assertEquals(fresh.profile, stored)
        val offline = LibrusProfileRepository(factory, LibrusAuthenticationExecutor {
            throw IOException("offline")
        }, cache).load() as LibrusProfileResult.Success
        assertEquals(fresh.profile, offline.profile)
        val server = LibrusProfileRepository(factory, LibrusAuthenticationExecutor { request ->
            LibrusAuthenticationHttpResponse(503, null, "application/json", null, request.url)
        }, cache).load() as LibrusProfileResult.Success
        assertEquals(fresh.profile, server.profile)
    }

    @Test fun profileCacheDoesNotMaskUnauthorizedOrMalformedResponses() {
        val cached = LibrusProfile(
            kotlinx.serialization.json.buildJsonObject { put("Id", kotlinx.serialization.json.JsonPrimitive(1)) },
            kotlinx.serialization.json.buildJsonObject { put("FirstName", kotlinx.serialization.json.JsonPrimitive("Cached")) },
            null, kotlinx.serialization.json.JsonPrimitive(false), "Cached"
        )
        val cache = object : LibrusProfileCache {
            override fun read() = cached
            override fun write(profile: LibrusProfile) = Unit
        }
        assertEquals(LibrusProfileResult.Unauthorized, LibrusProfileRepository(factory,
            LibrusAuthenticationExecutor { request ->
                LibrusAuthenticationHttpResponse(401, null, "application/json", null, request.url)
            }, cache).load())
        assertEquals(LibrusProfileResult.Unknown, LibrusProfileRepository(factory,
            LibrusAuthenticationExecutor { request ->
                LibrusAuthenticationHttpResponse(200, """{"Me":[]}""", "application/json", null, request.url)
            }, cache).load())
    }

    @Test fun nonJsonIsUnknown() {
        assertEquals(LibrusProfileResult.Unknown, repository(contentType = "text/html").load())
    }
}
