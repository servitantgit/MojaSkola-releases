package pl.mojaszkola.app.protocol

import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ProtocolHttpExecutorTest {
    private val executor = ProtocolHttpExecutor()

    @Test
    fun rejectsNonHttpsUrlBeforeNetworkAccess() {
        val request = Request.Builder()
            .url("http://api.librus.pl/grades")
            .header("Accept", "application/json")
            .get()
            .build()

        assertThrows(CatalogValidationException::class.java) {
            executor.execute(request)
        }
    }

    @Test
    fun rejectsUntrustedHostBeforeNetworkAccess() {
        val request = Request.Builder()
            .url("https://example.com/grades")
            .header("Accept", "application/json")
            .get()
            .build()

        assertThrows(CatalogValidationException::class.java) {
            executor.execute(request)
        }
    }

    @Test
    fun rejectsAuthorizationHeaderBeforeNetworkAccess() {
        val request = Request.Builder()
            .url("https://api.librus.pl/grades")
            .header("Accept", "application/json")
            .header("Authorization", "Bearer synthetic-test-token")
            .get()
            .build()

        assertThrows(CatalogValidationException::class.java) {
            executor.execute(request)
        }
    }

    @Test
    fun rejectsCookieHeaderBeforeNetworkAccess() {
        val request = Request.Builder()
            .url("https://api.librus.pl/grades")
            .header("Accept", "application/json")
            .header("Cookie", "session=synthetic")
            .get()
            .build()

        assertThrows(CatalogValidationException::class.java) {
            executor.execute(request)
        }
    }

    @Test
    fun rejectsUnsupportedHeadersBeforeNetworkAccess() {
        val request = Request.Builder()
            .url("https://api.librus.pl/grades")
            .header("Accept", "application/json")
            .header("X-Remote-Instruction", "anything")
            .get()
            .build()

        assertThrows(CatalogValidationException::class.java) {
            executor.execute(request)
        }
    }

    @Test
    fun rejectsProxyAuthorizationHeaderBeforeNetworkAccess() {
        val request = Request.Builder()
            .url("https://api.librus.pl/grades")
            .header("Accept", "application/json")
            .header("Proxy-Authorization", "Basic synthetic")
            .get()
            .build()

        assertThrows(CatalogValidationException::class.java) {
            executor.execute(request)
        }
    }

    @Test
    fun rejectsPostRequestBeforeNetworkAccess() {
        val request = Request.Builder()
            .url("https://api.librus.pl/grades")
            .header("Accept", "application/json")
            .post("synthetic".toRequestBody())
            .build()

        assertThrows(CatalogValidationException::class.java) {
            executor.execute(request)
        }
    }

    @Test
    fun acceptsOnlyJsonAcceptHeaderPolicy() {
        val request = Request.Builder()
            .url("https://api.librus.pl/grades")
            .header("Accept", "text/html")
            .get()
            .build()

        assertThrows(CatalogValidationException::class.java) {
            executor.execute(request)
        }
    }
}
