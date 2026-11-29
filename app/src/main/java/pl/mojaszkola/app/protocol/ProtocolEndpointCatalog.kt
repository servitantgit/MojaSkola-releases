package pl.mojaszkola.app.protocol

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

enum class HttpMethod {
    GET,
    POST
}

data class PaginationPolicy(
    val nextLink: String,
    val maxPages: Int,
    val sameOrigin: Boolean,
    val samePath: Boolean,
    val httpsOnly: Boolean,
    val detectLoops: Boolean
)

data class ProtocolEndpoint(
    val id: String,
    val method: HttpMethod,
    val absoluteUrl: String?,
    val baseUrlId: String?,
    val path: String?,
    val query: JsonObject?,
    val pagination: PaginationPolicy?
)

/**
 * Converts already-validated catalog endpoint data into typed, inert descriptors.
 * This class does not construct requests, resolve URLs, or execute catalog instructions.
 */
class ProtocolEndpointCatalog private constructor(
    val endpoints: Map<String, ProtocolEndpoint>
) {
    operator fun get(id: String): ProtocolEndpoint? = endpoints[id]

    companion object {
        fun from(catalog: ProtocolCatalog): ProtocolEndpointCatalog {
            val rawEndpoints = catalog.raw["endpoints"] as? kotlinx.serialization.json.JsonArray
                ?: throw CatalogValidationException("Missing endpoint definitions")
            val result = linkedMapOf<String, ProtocolEndpoint>()

            rawEndpoints.forEach { raw ->
                val item = runCatching { raw.jsonObject }.getOrNull()
                    ?: throw CatalogValidationException("Invalid endpoint definition")
                val id = item.string("id")
                if (!ENDPOINT_ID.matches(id) || id in result) {
                    throw CatalogValidationException("Invalid or duplicate endpoint id")
                }

                val method = when (item.string("method")) {
                    "GET" -> HttpMethod.GET
                    "POST" -> HttpMethod.POST
                    else -> throw CatalogValidationException("Unsupported HTTP method")
                }

                val absoluteUrl = item.optionalString("url")
                val baseUrlId = item.optionalString("baseUrlId")
                val path = item.optionalString("path")
                val absoluteDefinition = absoluteUrl != null && baseUrlId == null && path == null
                val relativeDefinition = absoluteUrl == null && baseUrlId != null && path != null
                if (!absoluteDefinition && !relativeDefinition) {
                    throw CatalogValidationException("Endpoint must define either url or baseUrlId and path")
                }
                if (baseUrlId != null && baseUrlId !in catalog.baseUrls) {
                    throw CatalogValidationException("Endpoint references an unknown base URL")
                }
                if (path != null && !isSafePath(path)) {
                    throw CatalogValidationException("Endpoint path is not allowed")
                }

                val query = item["query"]?.let { rawQuery ->
                    runCatching { rawQuery.jsonObject }.getOrNull()
                        ?: throw CatalogValidationException("Invalid endpoint query definition")
                }
                val pagination = item["pagination"]?.let { rawPagination ->
                    val value = runCatching { rawPagination.jsonObject }.getOrNull()
                        ?: throw CatalogValidationException("Invalid pagination policy")
                    val nextLink = value.string("nextLink")
                    val maxPages = value.int("maxPages")
                    val sameOrigin = value.boolean("sameOrigin")
                    val samePath = value.boolean("samePath")
                    val httpsOnly = value.boolean("httpsOnly")
                    val detectLoops = value.boolean("detectLoops")
                    if (nextLink != "Pages.Next" || maxPages !in 1..100 ||
                        !sameOrigin || !samePath || !httpsOnly || !detectLoops
                    ) {
                        throw CatalogValidationException("Unsupported pagination policy")
                    }
                    PaginationPolicy(nextLink, maxPages, sameOrigin, samePath, httpsOnly, detectLoops)
                }

                result[id] = ProtocolEndpoint(
                    id = id,
                    method = method,
                    absoluteUrl = absoluteUrl,
                    baseUrlId = baseUrlId,
                    path = path,
                    query = query,
                    pagination = pagination
                )
            }

            return ProtocolEndpointCatalog(result)
        }

        private val ENDPOINT_ID = Regex("^[a-z0-9][a-z0-9-]{0,63}$")

        private fun isSafePath(path: String): Boolean {
            if (!path.startsWith("/") || path.startsWith("//") || path.any { it.code == 92 } ||
                '?' in path || '#' in path || '%' in path
            ) return false
            return path.split('/').none { it == "." || it == ".." }
        }

        private fun JsonObject.string(key: String): String =
            this[key]?.jsonPrimitive?.contentOrNull
                ?: throw CatalogValidationException("Missing endpoint field: $key")

        private fun JsonObject.optionalString(key: String): String? =
            this[key]?.jsonPrimitive?.contentOrNull

        private fun JsonObject.int(key: String): Int =
            this[key]?.jsonPrimitive?.intOrNull
                ?: throw CatalogValidationException("Missing pagination field: $key")

        private fun JsonObject.boolean(key: String): Boolean =
            this[key]?.jsonPrimitive?.booleanOrNull
                ?: throw CatalogValidationException("Missing pagination field: $key")
    }
}
