package pl.mojaszkola.app.protocol

import okhttp3.Request

/**
 * Builds bounded HTTP requests from validated endpoint metadata.
 *
 * This factory deliberately supports GET only. POST endpoints require an
 * explicitly modeled body contract and are rejected rather than guessed.
 * It never attaches cookies, authorization, or other credentials.
 */
class ProtocolRequestFactory(
    private val endpoints: ProtocolEndpointCatalog,
    private val urlResolver: ProtocolUrlResolver
) {
    fun endpoint(endpointId: String): ProtocolEndpoint? = endpoints[endpointId]

    fun create(
        endpointId: String,
        pathParameters: Map<String, String> = emptyMap(),
        queryParameters: Map<String, String> = emptyMap()
    ): Request {
        val endpoint = endpoints[endpointId]
            ?: throw CatalogValidationException("Unknown endpoint: $endpointId")

        if (endpoint.method != HttpMethod.GET) {
            throw CatalogValidationException(
                "Only GET requests are supported until request body contracts are implemented"
            )
        }

        val url = urlResolver.resolve(
            endpointId = endpointId,
            pathParameters = pathParameters,
            queryParameters = queryParameters
        )

        return Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .get()
            .build()
    }
}
