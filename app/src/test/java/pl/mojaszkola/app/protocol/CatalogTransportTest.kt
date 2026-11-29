package pl.mojaszkola.app.protocol

import java.io.IOException
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test

class CatalogTransportTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun sendsIfNoneMatchAndReadsSuccessfulCatalog() {
        server.enqueue(
            MockResponse.Builder()
                .addHeader("ETag", "\"catalog-v1\"")
                .body("""{"catalogFormatVersion":"1.0"}""")
                .build()
        )

        val response = transport().fetch("\"catalog-v1\"")
        val request = server.takeRequest()

        assertEquals("application/json", request.headers["Accept"])
        assertEquals("\"catalog-v1\"", request.headers["If-None-Match"])
        assertEquals(200, response.statusCode)
        assertEquals("""{"catalogFormatVersion":"1.0"}""", response.body)
        assertEquals("\"catalog-v1\"", response.etag)
    }

    @Test
    fun handlesNotModifiedWithoutReadingABody() {
        server.enqueue(
            MockResponse.Builder()
                .code(304)
                .addHeader("ETag", "\"catalog-v1\"")
                .build()
        )

        val response = transport().fetch("\"catalog-v1\"")

        assertEquals(304, response.statusCode)
        assertNull(response.body)
        assertEquals("\"catalog-v1\"", response.etag)
    }

    @Test
    fun doesNotFollowRedirects() {
        server.enqueue(
            MockResponse.Builder()
                .code(302)
                .addHeader("Location", server.url("/redirect-target"))
                .build()
        )
        server.enqueue(MockResponse(code = 200, body = "unexpected"))

        val response = transport().fetch(null)

        assertEquals(302, response.statusCode)
        assertNull(response.body)
        assertEquals(1, server.requestCount)
        assertEquals("/catalog", server.takeRequest().target)
    }

    @Test
    fun rejectsOversizedResponseWithContentLength() {
        server.enqueue(
            MockResponse.Builder()
                .body("x".repeat(OkHttpCatalogTransport.MAX_CATALOG_BYTES + 1))
                .build()
        )

        assertThrows(IOException::class.java) {
            transport().fetch(null)
        }
    }

    @Test
    fun rejectsOversizedChunkedResponseWithoutContentLength() {
        server.enqueue(
            MockResponse.Builder()
                .clearHeaders()
                .chunkedBody("x".repeat(OkHttpCatalogTransport.MAX_CATALOG_BYTES + 1), 8192)
                .build()
        )

        assertThrows(IOException::class.java) {
            transport().fetch(null)
        }
    }

    @Test
    fun returnsServerErrorStatusWithoutTreatingItsBodyAsCatalog() {
        server.enqueue(MockResponse(code = 503, body = "temporary failure"))

        val response = transport().fetch(null)

        assertEquals(503, response.statusCode)
        assertNull(response.body)
    }

    private fun transport() = OkHttpCatalogTransport(
        catalogUrl = server.url("/catalog").toString()
    )
}
