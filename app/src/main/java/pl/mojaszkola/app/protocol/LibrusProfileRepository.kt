package pl.mojaszkola.app.protocol

import java.io.IOException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class LibrusProfile(
    val account: JsonObject,
    val user: JsonObject,
    val schoolClass: JsonObject?,
    val refresh: JsonPrimitive,
    val displayName: String?
)

interface LibrusProfileCache {
    fun read(): LibrusProfile?
    fun write(profile: LibrusProfile)
}

sealed interface LibrusProfileResult {
    data class Success(val profile: LibrusProfile, val fromCache: Boolean = false) : LibrusProfileResult
    data object Unauthorized : LibrusProfileResult
    data object Unavailable : LibrusProfileResult
    data object Unknown : LibrusProfileResult
}

/** Reads the current account profile without guessing undocumented inner fields. */
class LibrusProfileRepository(
    private val requestFactory: ProtocolRequestFactory,
    private val executor: LibrusAuthenticationExecutor,
    private val cache: LibrusProfileCache? = null
) {
    fun load(): LibrusProfileResult {
        val request = try {
            requestFactory.create(ENDPOINT_ID)
        } catch (_: CatalogValidationException) {
            return LibrusProfileResult.Unknown
        }
        val response = try {
            executor.execute(request)
        } catch (_: IOException) {
            return cachedOrUnavailable()
        } catch (_: CatalogValidationException) {
            return LibrusProfileResult.Unknown
        }

        return when {
            response.statusCode == 401 -> LibrusProfileResult.Unauthorized
            response.statusCode == 403 -> LibrusProfileResult.Unknown
            response.statusCode in 500..599 -> cachedOrUnavailable()
            response.statusCode !in 200..299 -> LibrusProfileResult.Unknown
            !isJson(response.contentType) -> LibrusProfileResult.Unknown
            else -> parseProfile(response.body)?.let { profile ->
                runCatching { cache?.write(profile) }
                LibrusProfileResult.Success(profile)
            } ?: LibrusProfileResult.Unknown
        }
    }

    private fun cachedOrUnavailable(): LibrusProfileResult {
        val profile = runCatching { cache?.read() }.getOrNull()
            ?: return LibrusProfileResult.Unavailable
        return LibrusProfileResult.Success(profile, fromCache = true)
    }

    private fun isJson(value: String?): Boolean =
        value?.substringBefore(';')?.trim()?.equals("application/json", ignoreCase = true) == true

    private fun parseProfile(body: String?): LibrusProfile? {
        if (body.isNullOrBlank()) return null
        val root = runCatching { Json.parseToJsonElement(body) }.getOrNull() as? JsonObject ?: return null
        val me = root["Me"] as? JsonObject ?: return null
        val account = me["Account"] as? JsonObject ?: return null
        val user = me["User"] as? JsonObject ?: return null
        val schoolClass = when (val value = me["Class"]) {
            null -> return null
            kotlinx.serialization.json.JsonNull -> null
            is JsonObject -> value
            else -> return null
        }
        val refresh = me["Refresh"] as? JsonPrimitive ?: return null
        if (!refresh.isString && refresh.content.toBooleanStrictOrNull() == null &&
            refresh.content.toLongOrNull() == null && refresh.content.toDoubleOrNull() == null
        ) return null
        val firstName = user.stringField("FirstName")
        val lastName = user.stringField("LastName")
        val displayName = listOfNotNull(firstName, lastName).joinToString(" ").takeIf { it.isNotBlank() }
        return LibrusProfile(account, user, schoolClass, refresh, displayName)
    }

    private fun JsonObject.stringField(name: String): String? =
        (this[name] as? JsonPrimitive)
            ?.takeIf { it.isString }
            ?.content
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    companion object {
        const val ENDPOINT_ID = "me"
    }
}
