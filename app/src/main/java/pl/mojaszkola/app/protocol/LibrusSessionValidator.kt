package pl.mojaszkola.app.protocol

import java.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

sealed interface LibrusSessionValidationResult {
    data object Valid : LibrusSessionValidationResult
    data object Unauthorized : LibrusSessionValidationResult
    data object Unavailable : LibrusSessionValidationResult
    data object Unknown : LibrusSessionValidationResult
}

/** Checks a restored session using a protected gateway collection, not optional TokenInfo. */
class LibrusSessionValidator(
    private val requestFactory: ProtocolRequestFactory,
    private val executor: LibrusAuthenticationExecutor
) {
    fun validate(): LibrusSessionValidationResult {
        val request = requestFactory.create(USERS_ENDPOINT_ID)
        val response = try {
            executor.execute(request)
        } catch (_: IOException) {
            return LibrusSessionValidationResult.Unavailable
        } catch (_: CatalogValidationException) {
            return LibrusSessionValidationResult.Unknown
        }

        return when {
            response.statusCode == 401 -> LibrusSessionValidationResult.Unauthorized
            response.statusCode == 403 -> LibrusSessionValidationResult.Unknown
            response.statusCode in 500..599 -> LibrusSessionValidationResult.Unavailable
            response.statusCode !in 200..299 -> LibrusSessionValidationResult.Unknown
            !isJsonContentType(response.contentType) -> LibrusSessionValidationResult.Unknown
            isSupportedUsersPayload(response.body) -> LibrusSessionValidationResult.Valid
            else -> LibrusSessionValidationResult.Unknown
        }
    }

    private fun isJsonContentType(value: String?): Boolean =
        value?.substringBefore(';')?.trim()?.equals("application/json", ignoreCase = true) == true

    private fun isSupportedUsersPayload(body: String?): Boolean {
        if (body.isNullOrBlank()) return false
        val root = runCatching { Json.parseToJsonElement(body) }.getOrNull() ?: return false
        if (root is JsonArray) return true
        val objectRoot = root as? JsonObject ?: return false
        return listOf("Users", "User", "Items").any { objectRoot[it] is JsonArray }
    }

    companion object {
        const val USERS_ENDPOINT_ID = "users"
    }
}
