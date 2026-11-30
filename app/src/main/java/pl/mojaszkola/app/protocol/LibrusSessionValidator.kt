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
        val request = requestFactory.create(ME_ENDPOINT_ID)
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
            isSupportedMePayload(response.body) -> LibrusSessionValidationResult.Valid
            else -> LibrusSessionValidationResult.Unknown
        }
    }

    private fun isJsonContentType(value: String?): Boolean =
        value?.substringBefore(';')?.trim()?.equals("application/json", ignoreCase = true) == true

    private fun isSupportedMePayload(body: String?): Boolean {
        if (body.isNullOrBlank()) return false
        val root = runCatching { Json.parseToJsonElement(body) }.getOrNull() ?: return false
        val objectRoot = root as? JsonObject ?: return false
        val me = objectRoot["Me"] as? JsonObject ?: return false
        val account = me["Account"] as? JsonObject ?: return false
        val user = me["User"] as? JsonObject ?: return false
        val schoolClass = me["Class"]
        return account.isNotEmpty() && user.isNotEmpty() &&
            (schoolClass == null || schoolClass is JsonObject || schoolClass.toString() == "null")
    }

    companion object {
        const val ME_ENDPOINT_ID = "me"
    }
}
