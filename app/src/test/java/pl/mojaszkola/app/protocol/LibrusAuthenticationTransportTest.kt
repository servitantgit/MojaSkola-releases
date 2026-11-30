package pl.mojaszkola.app.protocol

import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class LibrusAuthenticationTransportTest {
    private val transport = LibrusAuthenticationTransport(LibrusCookieJar())

    @Test
    fun redirectRequestUsesGetAndDoesNotForwardOriginalHeadersOrBody() {
        val original = Request.Builder()
            .url("https://api.librus.pl/OAuth/Authorization?client_id=46")
            .header("Accept", "application/json")
            .header("Origin", "https://api.librus.pl")
            .header("Referer", "https://api.librus.pl/login")
            .header("X-Requested-With", "XMLHttpRequest")
            .post(okhttp3.FormBody.Builder().add("pass", "synthetic").build())
            .build()

        val redirected = transport.createRedirectRequest(
            "https://synergia.librus.pl/gateway/".toHttpUrl()
        )

        assertEquals("GET", redirected.method)
        assertNull(redirected.body)
        assertEquals("https://synergia.librus.pl/gateway/", redirected.url.toString())
        assertEquals(0, redirected.headers.size)
        assertEquals("POST", original.method)
    }

    @Test
    fun rejectsPostRequestsOutsideTheExplicitOAuthLoginEndpoint() {
        val request = Request.Builder()
            .url("https://api.librus.pl/other?client_id=46")
            .post(okhttp3.FormBody.Builder().add("field", "value").build())
            .build()

        assertThrows(CatalogValidationException::class.java) {
            transport.execute(request)
        }
    }

    @Test
    fun rejectsCredentialAndCookieHeadersBeforeNetworkAccess() {
        val request = Request.Builder()
            .url("https://api.librus.pl/OAuth/Authorization?client_id=46")
            .header("Authorization", "Bearer synthetic")
            .post(okhttp3.FormBody.Builder().add("action", "login").build())
            .build()

        assertThrows(CatalogValidationException::class.java) {
            transport.execute(request)
        }
    }

    @Test
    fun rejectsUntrustedInitialDestinationBeforeNetworkAccess() {
        val request = Request.Builder()
            .url("https://example.com/")
            .get()
            .build()

        assertThrows(CatalogValidationException::class.java) {
            transport.execute(request)
        }
    }
}
