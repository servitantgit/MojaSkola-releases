package pl.mojaszkola.app.protocol

import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.Buffer

data class ProtocolHttpResponse(
    val statusCode: Int,
    val body: String?,
    val contentType: String?,
    val location: String?,
    val etag: String?
)

/**
 * Executes only bounded, credential-free GET requests to trusted Librus hosts.
 *
 * Redirects and cookies are disabled. Authentication/session transport is a
 * separate layer and must not be added here implicitly.
 */
class ProtocolHttpExecutor {
    private val client: OkHttpClient = defaultClient()
    @Throws(IOException::class)
    fun execute(request: Request): ProtocolHttpResponse {
        validateRequest(request)

        client.newCall(request).execute().use { response ->
            val responseBody = response.body
            val body = if (responseBody == null) {
                null
            } else {
                val declaredLength = responseBody.contentLength()
                if (declaredLength > MAX_RESPONSE_BYTES) {
                    throw IOException("Protocol response is too large")
                }

                val buffer = Buffer()
                val source = responseBody.source()
                while (buffer.size <= MAX_RESPONSE_BYTES.toLong()) {
                    val remaining = MAX_RESPONSE_BYTES.toLong() + 1 - buffer.size
                    if (source.read(buffer, remaining) == -1L) break
                }
                if (buffer.size > MAX_RESPONSE_BYTES) {
                    throw IOException("Protocol response is too large")
                }
                buffer.readByteArray().toString(Charsets.UTF_8)
            }

            return ProtocolHttpResponse(
                statusCode = response.code,
                body = body,
                contentType = response.header("Content-Type"),
                location = response.header("Location"),
                etag = response.header("ETag")
            )
        }
    }

    private fun validateRequest(request: Request) {
        val url = request.url
        val host = url.host.lowercase()
        val trustedHost = host == "librus.pl" || host.endsWith(".librus.pl")
        if (url.scheme != "https" || !trustedHost || url.port != 443 ||
            url.encodedUsername.isNotEmpty() || url.encodedPassword.isNotEmpty() ||
            url.fragment != null
        ) {
            throw CatalogValidationException("Protocol request URL is not trusted")
        }

        if (request.method != "GET" || request.body != null) {
            throw CatalogValidationException("Only bodyless GET requests are supported")
        }

        if (request.headers.names().any { !it.equals("Accept", ignoreCase = true) } ||
            request.header("Accept") != "application/json"
        ) {
            throw CatalogValidationException("Protocol request contains unsupported headers")
        }
    }

    companion object {
        const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .cookieJar(CookieJar.NO_COOKIES)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}
