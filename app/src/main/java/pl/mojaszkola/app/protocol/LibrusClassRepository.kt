package pl.mojaszkola.app.protocol

import java.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

data class LibrusClassMetadata(val fields: JsonObject)

sealed interface LibrusClassResult {
    data class Success(val metadata: LibrusClassMetadata) : LibrusClassResult
    data object Unauthorized : LibrusClassResult
    data object Unavailable : LibrusClassResult
    data object Unknown : LibrusClassResult
}

/**
 * Loads the current authenticated class metadata from GET /Classes.
 * The upstream schema exposes an open record, so this repository deliberately
 * does not assign meanings to undocumented properties.
 */
class LibrusClassRepository(
    private val requestFactory: ProtocolRequestFactory,
    private val executor: LibrusAuthenticationExecutor
) {
    fun load(): LibrusClassResult {
        val request = try {
            requestFactory.create(ENDPOINT_ID)
        } catch (_: CatalogValidationException) {
            return LibrusClassResult.Unknown
        }
        val response = try {
            executor.execute(request)
        } catch (_: IOException) {
            return LibrusClassResult.Unavailable
        } catch (_: CatalogValidationException) {
            return LibrusClassResult.Unknown
        }

        return when {
            response.statusCode == 401 -> LibrusClassResult.Unauthorized
            response.statusCode == 403 -> LibrusClassResult.Unknown
            response.statusCode in 500..599 -> LibrusClassResult.Unavailable
            response.statusCode !in 200..299 -> LibrusClassResult.Unknown
            !isJson(response.contentType) -> LibrusClassResult.Unknown
            else -> parseClass(response.body)?.let { fields ->
                LibrusClassResult.Success(LibrusClassMetadata(fields))
            } ?: LibrusClassResult.Unknown
        }
    }

    private fun isJson(value: String?): Boolean =
        value?.substringBefore(';')?.trim()?.equals("application/json", ignoreCase = true) == true

    private fun parseClass(body: String?): JsonObject? {
        if (body.isNullOrBlank()) return null
        val root = runCatching { Json.parseToJsonElement(body) }.getOrNull() as? JsonObject ?: return null
        return root["Class"] as? JsonObject
    }

    companion object {
        const val ENDPOINT_ID = "class"
    }
}
