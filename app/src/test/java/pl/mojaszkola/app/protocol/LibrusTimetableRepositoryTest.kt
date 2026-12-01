package pl.mojaszkola.app.protocol

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrusTimetableRepositoryTest {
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
            {
              "id":"timetables",
              "method":"GET",
              "baseUrlId":"gateway",
              "path":"/Timetables",
              "query":{"weekStart":"YYYY-MM-DD"}
            }
          ],
          "compatibility":{"engineApiLevel":1,"catalogExecutable":false,"arbitraryRemoteCode":false}
        }
        """.trimIndent()
    )
    private val endpoints = ProtocolEndpointCatalog.from(catalog)
    private val factory = ProtocolRequestFactory(endpoints, ProtocolUrlResolver(catalog, endpoints))

    private fun repository(
        status: Int = 200,
        body: String? = """{"Timetable":{"2026-11-30":[[],[{"Subject":{"Name":"Mathematics"}}]]},"Resources":{"Subjects":[]}}""",
        contentType: String? = "application/json",
        failure: IOException? = null
    ) = LibrusTimetableRepository(factory, LibrusAuthenticationExecutor { request ->
        failure?.let { throw it }
        assertEquals("/gateway/api/2.0/Timetables", request.url.encodedPath)
        assertEquals("2026-11-30", request.url.queryParameter("weekStart"))
        LibrusAuthenticationHttpResponse(status, body, contentType, null, request.url)
    })

    @Test fun requestsTheDeclaredWeekStartAndPreservesTimetableAndResources() {
        val result = repository().load("2026-11-30") as LibrusTimetableResult.Success
        assertEquals("2026-11-30", result.week.weekStart)
        assertTrue(result.week.timetable.containsKey("2026-11-30"))
        assertTrue(result.week.resources?.containsKey("Subjects") == true)
    }

    @Test fun acceptsLowercaseAndRootDateKeyPayloadForms() {
        val lowercase = repository(
            body = """{"timetable":{"2026-11-30":[]},"Resources":{}}"""
        ).load("2026-11-30") as LibrusTimetableResult.Success
        assertTrue(lowercase.week.timetable.containsKey("2026-11-30"))

        val root = repository(body = """{"2026-11-30":[]}""")
            .load("2026-11-30") as LibrusTimetableResult.Success
        assertTrue(root.week.timetable.containsKey("2026-11-30"))
    }

    @Test fun rejectsInvalidDatesBeforeMakingARequest() {
        val result = repository().load("2026-02-30")
        assertEquals(LibrusTimetableResult.Unknown, result)
    }

    @Test fun mapsUnauthorizedAndForbiddenConservatively() {
        assertEquals(LibrusTimetableResult.Unauthorized, repository(status = 401).load("2026-11-30"))
        assertEquals(LibrusTimetableResult.Unknown, repository(status = 403).load("2026-11-30"))
    }

    @Test fun mapsServerAndNetworkFailuresToUnavailable() {
        assertEquals(LibrusTimetableResult.Unavailable, repository(status = 503).load("2026-11-30"))
        assertEquals(
            LibrusTimetableResult.Unavailable,
            repository(failure = IOException("synthetic timeout")).load("2026-11-30")
        )
    }

    @Test fun rejectsUnsupportedPayloadsAndNonJsonResponses() {
        assertEquals(LibrusTimetableResult.Unknown, repository(body = """{"Lessons":[]}""").load("2026-11-30"))
        assertEquals(LibrusTimetableResult.Unknown, repository(body = """{"Timetable":[]}""").load("2026-11-30"))
        assertEquals(LibrusTimetableResult.Unknown, repository(contentType = "text/html").load("2026-11-30"))
    }
    @Test fun normalizesNestedPeriodsAndResolvesResourceIds() {
        val result = repository(
            body = """{
              "Timetable": {
                "2026-11-30": [
                  [],
                  [{
                    "Subject":{"Id":10},
                    "Teacher":{"Id":20},
                    "Classroom":{"Id":30},
                    "HourFrom":"8:00:00",
                    "HourTo":"08:45",
                    "LessonNo":2
                  }]
                ]
              },
              "Resources": {
                "Subjects":[{"Id":10,"Name":"Mathematics"}],
                "Users":[{"Id":20,"FirstName":"Jan","LastName":"Kowalski"}],
                "Classrooms":[{"Id":30,"Symbol":"B12"}]
              }
            }"""
        ).load("2026-11-30") as LibrusTimetableResult.Success

        val lesson = result.week.days.getValue("2026-11-30").single()
        assertEquals(2, lesson.number)
        assertEquals("Mathematics", lesson.subject)
        assertEquals("Jan Kowalski", lesson.teacher)
        assertEquals("B12", lesson.room)
        assertEquals("08:00", lesson.start)
        assertEquals("08:45", lesson.end)
    }

    @Test fun preservesCancellationAndSubstitutionInformation() {
        val result = repository(
            body = """{
              "Timetable": {
                "2026-11-30": [[{
                  "Subject":{"Name":"Physics"},
                  "Teacher":{"Name":"Anna Nowak"},
                  "OrgTeacher":{"Name":"Jan Kowalski"},
                  "IsSubstitutionClass":true,
                  "IsCanceled":false,
                  "HourFrom":"09:00",
                  "HourTo":"09:45"
                }]]
              }
            }"""
        ).load("2026-11-30") as LibrusTimetableResult.Success

        val lesson = result.week.days.getValue("2026-11-30").single()
        assertTrue(lesson.substitution)
        assertEquals("Jan Kowalski", lesson.originalTeacher)
        assertFalse(lesson.cancelled)
    }

    @Test fun skipsEntriesWithoutAResolvableSubject() {
        val result = repository(
            body = """{"Timetable":{"2026-11-30":[[{"Teacher":{"Name":"Jan Kowalski"}}]]}}"""
        ).load("2026-11-30") as LibrusTimetableResult.Success
        assertTrue(result.week.days.getValue("2026-11-30").isEmpty())
    }

}
