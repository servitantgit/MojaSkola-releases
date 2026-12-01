package pl.mojaszkola.app.protocol

import java.io.IOException
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrusGradesRepositoryTest {
    private val catalog = ProtocolCatalogValidator().validate(
        """
        {
          "catalogFormatVersion":"1.0",
          "protocolId":"librus-synergia",
          "protocolVersion":"1.0.0",
          "minimumEngineVersion":"1.0.0",
          "baseUrls":{"gateway":"https://synergia.librus.pl/gateway/api/2.0"},
          "security":{"httpsOnly":true},
          "endpoints":[{
            "id":"grades-standard","method":"GET","baseUrlId":"gateway","path":"/Grades",
            "pagination":{"nextLink":"Pages.Next","maxPages":10,"sameOrigin":true,"samePath":true,"httpsOnly":true,"detectLoops":true}
          }],
          "compatibility":{"engineApiLevel":1,"catalogExecutable":false,"arbitraryRemoteCode":false}
        }
        """.trimIndent()
    )
    private val endpoints = ProtocolEndpointCatalog.from(catalog)
    private val factory = ProtocolRequestFactory(endpoints, ProtocolUrlResolver(catalog, endpoints))

    private fun repository(
        handler: (okhttp3.Request) -> LibrusAuthenticationHttpResponse
    ) = LibrusGradesRepository(factory, LibrusAuthenticationExecutor(handler))

    @Test fun parsesStandardGradesAndResolvesSubjectResources() {
        val result = repository { request ->
            LibrusAuthenticationHttpResponse(200, """
              {"Grades":[
                {"Id":7,"Grade":"5-","Subject":{"Id":12},"Category":{"Name":"Test"},
                 "Date":"01.12.2026","Semester":{"Name":"I"},"Teacher":{"FirstName":"Jan","LastName":"Kowalski"},
                 "Comment":"Poprawna praca"},
                {"Id":8,"Grade":"+","Subject":{"Name":"Mathematics"}}
              ],"Resources":{"Subjects":[{"Id":12,"Name":"Physics"}]}}
            """.trimIndent(), "application/json", null, request.url)
        }.load() as LibrusGradesResult.Success

        assertEquals(1, result.pageCount)
        assertEquals(2, result.grades.size)
        assertEquals("5-", result.grades[0].value)
        assertEquals("Physics", result.grades[0].subject)
        assertEquals("2026-12-01", result.grades[0].date)
        assertEquals("Jan Kowalski", result.grades[0].teacher)
        assertEquals("+", result.grades[1].value)
    }

    @Test fun followsOnlySameOriginSamePathPages() {
        val requested = mutableListOf<String>()
        val result = repository { request ->
            requested += request.url.toString()
            if (request.url.queryParameter("cursor") == null) {
                LibrusAuthenticationHttpResponse(200, """
                  {"Grades":[{"Id":1,"Grade":"4","SubjectName":"Math"}],
                   "Pages":{"Next":{"Url":"?cursor=next"}}}
                """.trimIndent(), "application/json", null, request.url)
            } else {
                LibrusAuthenticationHttpResponse(200, """{"Grades":[{"Id":2,"Grade":"6"}]}""",
                    "application/json", null, request.url)
            }
        }.load() as LibrusGradesResult.Success
        assertEquals(2, result.pageCount)
        assertEquals(2, result.grades.size)
        assertEquals(2, requested.size)
    }

    @Test fun rejectsUntrustedPaginationAndRepeatedLinks() {
        val external = repository { request ->
            LibrusAuthenticationHttpResponse(200, """
              {"Grades":[],"Pages":{"Next":"https://example.com/Grades?page=2"}}
            """.trimIndent(), "application/json", null, request.url)
        }.load()
        assertEquals(LibrusGradesResult.Unknown, external)
    }

    @Test fun mapsAuthenticationServerAndNetworkFailures() {
        assertEquals(LibrusGradesResult.Unauthorized, repository { request ->
            LibrusAuthenticationHttpResponse(401, null, "application/json", null, request.url)
        }.load())
        assertEquals(LibrusGradesResult.Unknown, repository { request ->
            LibrusAuthenticationHttpResponse(403, null, "application/json", null, request.url)
        }.load())
        assertEquals(LibrusGradesResult.Unavailable, repository { request ->
            LibrusAuthenticationHttpResponse(503, null, "application/json", null, request.url)
        }.load())
        assertEquals(LibrusGradesResult.Unavailable,
            LibrusGradesRepository(factory, LibrusAuthenticationExecutor { throw IOException("offline") }).load())
    }

    @Test fun rejectsUnknownPayloadAndNonJsonContent() {
        assertEquals(LibrusGradesResult.Unknown, repository { request ->
            LibrusAuthenticationHttpResponse(200, """{"ItemsUnknown":[]}""", "application/json", null, request.url)
        }.load())
        assertEquals(LibrusGradesResult.Unknown, repository { request ->
            LibrusAuthenticationHttpResponse(200, """{"Grades":[]}""", "text/html", null, request.url)
        }.load())
    }
}
