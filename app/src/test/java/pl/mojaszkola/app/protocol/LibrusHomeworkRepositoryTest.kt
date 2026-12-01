package pl.mojaszkola.app.protocol

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrusHomeworkRepositoryTest {
    private val catalog = ProtocolCatalogValidator().validate(
        """
        {
          "catalogFormatVersion":"1.0",
          "protocolId":"librus-synergia",
          "protocolVersion":"1.0.0",
          "minimumEngineVersion":"1.0.0",
          "baseUrls":{"gateway":"https://synergia.librus.pl/gateway/api/2.0"},
          "security":{"httpsOnly":true},
          "endpoints":[
            {"id":"homework-assignments","method":"GET","baseUrlId":"gateway","path":"/HomeWorkAssignments"},
            {"id":"homeworks-agenda","method":"GET","baseUrlId":"gateway","path":"/HomeWorks"}
          ],
          "compatibility":{"engineApiLevel":1,"catalogExecutable":false,"arbitraryRemoteCode":false}
        }
        """.trimIndent()
    )
    private val endpoints = ProtocolEndpointCatalog.from(catalog)
    private val factory = ProtocolRequestFactory(endpoints, ProtocolUrlResolver(catalog, endpoints))

    private fun repository(
        status: Int = 200,
        body: String? = """{"HomeWorkAssignments":[]}""",
        contentType: String? = "application/json",
        failure: IOException? = null
    ) = LibrusHomeworkRepository(factory, LibrusAuthenticationExecutor { request ->
        assertEquals("/gateway/api/2.0/HomeWorkAssignments", request.url.encodedPath)
        failure?.let { throw it }
        LibrusAuthenticationHttpResponse(status, body, contentType, null, request.url)
    })

    @Test fun parsesAssignmentsAndResolvesSubjectAndTeacherResources() {
        val result = repository(body = """
            {
              "HomeWorkAssignments":[
                {"Id":17,"Topic":"Read chapter 3","Text":"Answer questions",
                 "DueDate":"2026-12-03T00:00:00","Subject":{"Id":4},"Teacher":{"Id":9}},
                {"Id":18,"Topic":"Prepare","Subject":{"Name":"Physics"},
                 "Teacher":{"FirstName":"Jan","LastName":"Kowalski"}}
              ],
              "Resources":{
                "Subjects":[{"Id":4,"Name":"Biology"}],
                "Users":[{"Id":9,"FirstName":"Anna","LastName":"Nowak"}]
              }
            }
        """.trimIndent()).load() as LibrusHomeworkResult.Success

        assertEquals(2, result.sourceCount)
        assertEquals("Biology", result.items[0].subject)
        assertEquals("Anna Nowak", result.items[0].teacher)
        assertEquals("Read chapter 3 — Answer questions", result.items[0].text)
        assertEquals("2026-12-03", result.items[0].date)
        assertEquals("Physics", result.items[1].subject)
        assertEquals("Jan Kowalski", result.items[1].teacher)
    }

    @Test fun acceptsAlternateCollectionAndDoesNotTreatAgendaAsHomework() {
        val result = repository(body = """{"Resources":{"homeWorkAssignments":{"a":{"Id":1,"Text":"Task"}}}}""")
            .load() as LibrusHomeworkResult.Success
        assertEquals(1, result.items.size)
        assertEquals("Task", result.items.single().text)
    }

    @Test fun mapsUnauthorizedAndUnavailableResponses() {
        assertEquals(LibrusHomeworkResult.Unauthorized, repository(status = 401).load())
        assertEquals(LibrusHomeworkResult.Unknown, repository(status = 403).load())
        assertEquals(LibrusHomeworkResult.Unavailable, repository(status = 503).load())
        assertEquals(
            LibrusHomeworkResult.Unavailable,
            repository(failure = IOException("synthetic timeout")).load()
        )
    }

    @Test fun rejectsUnknownPayloadAndNonJson() {
        assertEquals(LibrusHomeworkResult.Unknown, repository(body = """{"HomeWorks":[]}""").load())
        assertEquals(LibrusHomeworkResult.Unknown, repository(contentType = "text/html").load())
    }

    @Test fun successfulEmptyCollectionIsNotAnError() {
        val result = repository().load() as LibrusHomeworkResult.Success
        assertTrue(result.items.isEmpty())
        assertEquals(0, result.sourceCount)
    }
}
