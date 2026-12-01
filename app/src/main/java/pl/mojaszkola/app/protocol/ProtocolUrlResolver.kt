package pl.mojaszkola.app.protocol

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlinx.serialization.json.JsonPrimitive

/**
 * Resolves catalog endpoint metadata into a validated URL.
 *
 * It does not create or execute an HTTP request and never adds credentials or cookies.
 */
class ProtocolUrlResolver(
    private val catalog: ProtocolCatalog,
    private val endpoints: ProtocolEndpointCatalog
) {
    fun resolve(
        endpointId: String,
        pathParameters: Map<String, String> = emptyMap(),
        queryParameters: Map<String, String> = emptyMap()
    ): HttpUrl {
        val endpoint = endpoints[endpointId]
            ?: throw CatalogValidationException("Unknown endpoint: $endpointId")

        val url = when {
            endpoint.absoluteUrl != null -> {
                if (pathParameters.isNotEmpty()) {
                    throw CatalogValidationException("Absolute endpoints do not accept path parameters")
                }
                endpoint.absoluteUrl.toHttpUrlOrNull()
                    ?: throw CatalogValidationException("Invalid absolute endpoint URL")
            }

            endpoint.baseUrlId != null && endpoint.path != null -> {
                val baseValue = catalog.baseUrls[endpoint.baseUrlId]
                    ?: throw CatalogValidationException("Unknown endpoint base URL")
                val base = baseValue.toHttpUrlOrNull()
                    ?: throw CatalogValidationException("Invalid endpoint base URL")
                if (base.query != null || base.fragment != null || base.encodedUsername.isNotEmpty() ||
                    base.encodedPassword.isNotEmpty()
                ) {
                    throw CatalogValidationException("Endpoint base URL contains unsupported components")
                }

                appendPath(base, endpoint.path, pathParameters)
            }

            else -> throw CatalogValidationException("Incomplete endpoint definition")
        }

        validateTrustedUrl(url)
        appendQuery(url, endpoint, queryParameters)?.let { return it }
        return url
    }

    private fun appendPath(
        base: HttpUrl,
        path: String,
        parameters: Map<String, String>
    ): HttpUrl {
        val segments = path.removePrefix("/").split('/')
        val placeholders = segments.mapNotNull { segment ->
            PLACEHOLDER.matchEntire(segment)?.groupValues?.get(1)
        }.toSet()

        if (parameters.keys != placeholders) {
            throw CatalogValidationException("Path parameters do not match endpoint template")
        }

        val builder = base.newBuilder()
        segments.forEach { segment ->
            val match = PLACEHOLDER.matchEntire(segment)
            if (match != null) {
                val value = parameters[match.groupValues[1]]
                    ?: throw CatalogValidationException("Missing path parameter")
                if (value.isEmpty()) {
                    throw CatalogValidationException("Path parameter must not be empty")
                }
                builder.addPathSegment(value)
            } else {
                if ('{' in segment || '}' in segment) {
                    throw CatalogValidationException("Invalid path placeholder")
                }
                builder.addPathSegment(segment)
            }
        }
        return builder.build()
    }

    private fun appendQuery(
        url: HttpUrl,
        endpoint: ProtocolEndpoint,
        parameters: Map<String, String>
    ): HttpUrl? {
        if (parameters.isEmpty()) return null
        val definitions = endpoint.query
            ?: throw CatalogValidationException("Endpoint does not define query parameters")

        val allowed = definitions.mapNotNull { (key, value) ->
            val primitive = value as? JsonPrimitive
            if (primitive?.isString == true && QUERY_KEY.matches(key)) key else null
        }.toSet()

        if (parameters.keys.any { it !in allowed }) {
            throw CatalogValidationException("Query parameter is not declared by endpoint")
        }

        val builder = url.newBuilder()
        parameters.forEach { (key, value) ->
            builder.addQueryParameter(key, value)
        }
        return builder.build()
    }

    private fun validateTrustedUrl(url: HttpUrl) {
        val host = url.host.lowercase()
        val trustedHost = host == "librus.pl" || host.endsWith(".librus.pl")
        if (url.scheme != "https" || !trustedHost || url.port != 443 ||
            url.encodedUsername.isNotEmpty() || url.encodedPassword.isNotEmpty() ||
            url.fragment != null
        ) {
            throw CatalogValidationException("Resolved endpoint URL is not trusted")
        }
    }

    companion object {
        private val PLACEHOLDER = Regex("^\\{([A-Za-z][A-Za-z0-9]*)\\}$")
        private val QUERY_KEY = Regex("^[A-Za-z][A-Za-z0-9_-]{0,63}$")
    }
}
