package pl.mojaszkola.app.protocol

import java.io.IOException
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.Buffer

data class CatalogHttpResponse(
    val statusCode: Int,
    val body: String?,
    val etag: String?
)

fun interface CatalogTransport {
    @Throws(IOException::class)
    fun fetch(etag: String?): CatalogHttpResponse
}

class OkHttpCatalogTransport(
    private val client: OkHttpClient = defaultClient(),
    private val catalogUrl: String = CATALOG_URL
) : CatalogTransport {
    override fun fetch(etag: String?): CatalogHttpResponse {
        val requestBuilder = Request.Builder()
            .url(catalogUrl)
            .header("Accept", "application/json")
        if (!etag.isNullOrBlank()) {
            requestBuilder.header("If-None-Match", etag)
        }

        client.newCall(requestBuilder.build()).execute().use { response ->
            val body = if (response.code == 200) {
                val responseBody = response.body
                    ?: throw IOException("Catalog response body is missing")
                val declaredLength = responseBody.contentLength()
                if (declaredLength > MAX_CATALOG_BYTES) {
                    throw IOException("Catalog response is too large")
                }

                val buffer = Buffer()
                val source = responseBody.source()
                while (buffer.size <= MAX_CATALOG_BYTES.toLong()) {
                    val remaining = MAX_CATALOG_BYTES.toLong() + 1 - buffer.size
                    if (source.read(buffer, remaining) == -1L) break
                }
                if (buffer.size > MAX_CATALOG_BYTES) {
                    throw IOException("Catalog response is too large")
                }
                buffer.readByteArray().toString(Charsets.UTF_8)
            } else {
                null
            }
            return CatalogHttpResponse(
                statusCode = response.code,
                body = body,
                etag = response.header("ETag")
            )
        }
    }

    companion object {
        const val CATALOG_URL = "https://dzvinok.pages.dev/api/v1/librus/protocol"
        const val MAX_CATALOG_BYTES = 1_048_576

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }
}
