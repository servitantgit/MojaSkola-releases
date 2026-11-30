package pl.mojaszkola.app.protocol

import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class LibrusLoginClientTest {
    private val apiUrl = "https://api.librus.pl/OAuth/Authorization?client_id=46".toHttpUrl()
    private val gatewayUrl = "https://synergia.librus.pl/gateway/".toHttpUrl()

    @Test
    fun followsJsonGoToAndReturnsOnlyAfterBothSessionCookiesMatch() {
        val jar = LibrusCookieJar()
        val executor = RecordingExecutor { request ->
            if (request.method == "POST") {
                jar.saveFromResponse(apiUrl, sessionCookies())
                LibrusAuthenticationHttpResponse(
                    statusCode = 200,
                    body = """{"goTo":"https://synergia.librus.pl/gateway/"}""",
                    contentType = "application/json",
                    location = null,
                    finalUrl = apiUrl
                )
            } else {
                assertEquals("GET", request.method)
                assertEquals(gatewayUrl, request.url)
                assertEquals(0, request.headers.size)
                LibrusAuthenticationHttpResponse(
                    statusCode = 200,
                    body = """{"status":"ok"}""",
                    contentType = "application/json",
                    location = null,
                    finalUrl = gatewayUrl
                )
            }
        }

        val result = client(jar, executor).login("synthetic-user", "synthetic-password")

        assertEquals(gatewayUrl, result.gatewayUrl)
        assertEquals(2, executor.requests.size)
        assertEquals("POST", executor.requests.first().method)
        assertEquals("GET", executor.requests.last().method)
        assertFalse(executor.requests.last().headers.names().any {
            it.equals("Authorization", ignoreCase = true) ||
                it.equals("Cookie", ignoreCase = true)
        })
    }

    @Test
    fun rejectsLoginWhenRequiredSessionCookiesAreMissing() {
        val jar = LibrusCookieJar()
        val executor = RecordingExecutor { request ->
            if (request.method == "POST") {
                LibrusAuthenticationHttpResponse(
                    statusCode = 200,
                    body = """{"goTo":"https://synergia.librus.pl/gateway/"}""",
                    contentType = "application/json",
                    location = null,
                    finalUrl = apiUrl
                )
            } else {
                LibrusAuthenticationHttpResponse(
                    statusCode = 200,
                    body = """{"status":"ok"}""",
                    contentType = "application/json",
                    location = null,
                    finalUrl = gatewayUrl
                )
            }
        }

        assertThrows(LibrusSessionNotEstablishedException::class.java) {
            client(jar, executor).login("synthetic-user", "synthetic-password")
        }
        assertEquals(2, executor.requests.size)
    }

    @Test
    fun doesNotAcceptCookiesFromAnEarlierLoginAttempt() {
        val jar = LibrusCookieJar()
        jar.saveFromResponse(apiUrl, sessionCookies())
        val executor = RecordingExecutor { _ ->
            LibrusAuthenticationHttpResponse(
                statusCode = 200,
                body = null,
                contentType = null,
                location = null,
                finalUrl = gatewayUrl
            )
        }

        assertThrows(LibrusSessionNotEstablishedException::class.java) {
            client(jar, executor).login("synthetic-user", "synthetic-password")
        }
        assertEquals(0, jar.storedCookieCount())
    }

    @Test
    fun surfacesExplicitCredentialRejectionWithoutFollowingDestination() {
        val jar = LibrusCookieJar()
        val executor = RecordingExecutor { _ ->
            LibrusAuthenticationHttpResponse(
                statusCode = 200,
                body = """{"status":"error","errors":[{"message":"Invalid credentials"}]}""",
                contentType = "application/json",
                location = "https://synergia.librus.pl/gateway/",
                finalUrl = apiUrl
            )
        }

        val error = assertThrows(LibrusLoginRejectedException::class.java) {
            client(jar, executor).login("synthetic-user", "synthetic-password")
        }

        assertEquals("Invalid credentials", error.message)
        assertEquals(1, executor.requests.size)
    }

    @Test
    fun rejectsDestinationLoops() {
        val jar = LibrusCookieJar()
        val executor = RecordingExecutor { request ->
            if (request.method == "POST") {
                LibrusAuthenticationHttpResponse(
                    statusCode = 200,
                    body = """{"goTo":"https://synergia.librus.pl/gateway/"}""",
                    contentType = "application/json",
                    location = null,
                    finalUrl = apiUrl
                )
            } else {
                LibrusAuthenticationHttpResponse(
                    statusCode = 200,
                    body = """{"goTo":"$apiUrl"}""",
                    contentType = "application/json",
                    location = null,
                    finalUrl = gatewayUrl
                )
            }
        }

        assertThrows(CatalogValidationException::class.java) {
            client(jar, executor).login("synthetic-user", "synthetic-password")
        }
        assertEquals(2, executor.requests.size)
    }

    private fun client(
        jar: LibrusCookieJar,
        executor: RecordingExecutor
    ): LibrusLoginClient = LibrusLoginClient(
        requestFactory = loginRequestFactory(),
        transport = executor,
        cookieJar = jar
    )

    private fun loginRequestFactory(): ProtocolAuthenticationRequestFactory {
        val catalog = ProtocolCatalogValidator().validate(
            """
            {
              "catalogFormatVersion": "1.0",
              "protocolId": "librus-synergia",
              "protocolVersion": "1.0.0",
              "minimumEngineVersion": "1.0.0",
              "baseUrls": {"api": "https://api.librus.pl"},
              "security": {"httpsOnly": true},
              "endpoints": [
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
        )
        val endpoints = ProtocolEndpointCatalog.from(catalog)
        return ProtocolAuthenticationRequestFactory(
            endpoints,
            ProtocolUrlResolver(catalog, endpoints)
        )
    }

    private fun sessionCookies(): List<Cookie> = listOf(
        Cookie.Builder().name("DZIENNIKSID").value("synthetic-a")
            .domain("librus.pl").path("/gateway").secure().build(),
        Cookie.Builder().name("SDZIENNIKSID").value("synthetic-b")
            .domain("librus.pl").path("/gateway").secure().build()
    )

    private class RecordingExecutor(
        private val responder: (Request) -> LibrusAuthenticationHttpResponse
    ) : LibrusAuthenticationExecutor {
        val requests = mutableListOf<Request>()

        override fun execute(request: Request): LibrusAuthenticationHttpResponse {
            requests += request
            return responder(request)
        }
    }
}
