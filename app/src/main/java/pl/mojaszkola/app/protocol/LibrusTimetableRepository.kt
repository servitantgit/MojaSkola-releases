package pl.mojaszkola.app.protocol

import java.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl

data class LibrusTimetableWeek(
    val weekStart: String,
    val timetable: JsonObject,
    val resources: JsonObject?
)

sealed interface LibrusTimetableResult {
    data class Success(val week: LibrusTimetableWeek) : LibrusTimetableResult
    data object Unauthorized : LibrusTimetableResult
    data object Unavailable : LibrusTimetableResult
    data object Unknown : LibrusTimetableResult
}

/**
 * Loads one week from GET /Timetables?weekStart=YYYY-MM-DD.
 * The upstream lesson structure is retained as JSON until its fields are
 * normalized against the directory resources supplied by Librus.
 */
class LibrusTimetableRepository(
    private val requestFactory: ProtocolRequestFactory,
    private val executor: LibrusAuthenticationExecutor
) {
    fun load(weekStart: String): LibrusTimetableResult {
        if (!DATE_PATTERN.matches(weekStart) || !isValidDate(weekStart)) {
            return LibrusTimetableResult.Unknown
        }

        val request = try {
            requestFactory.create(
                endpointId = ENDPOINT_ID,
                queryParameters = mapOf(WEEK_START_PARAMETER to weekStart)
            )
        } catch (_: CatalogValidationException) {
            return LibrusTimetableResult.Unknown
        }

        val response = try {
            executor.execute(request)
        } catch (_: IOException) {
            return LibrusTimetableResult.Unavailable
        } catch (_: CatalogValidationException) {
            return LibrusTimetableResult.Unknown
        }

        return when {
            response.statusCode == 401 -> LibrusTimetableResult.Unauthorized
            response.statusCode == 403 -> LibrusTimetableResult.Unknown
            response.statusCode in 500..599 -> LibrusTimetableResult.Unavailable
            response.statusCode !in 200..299 -> LibrusTimetableResult.Unknown
            !isJson(response.contentType) -> LibrusTimetableResult.Unknown
            else -> parseWeek(weekStart, response.body)?.let(LibrusTimetableResult::Success)
                ?: LibrusTimetableResult.Unknown
        }
    }

    private fun parseWeek(weekStart: String, body: String?): LibrusTimetableWeek? {
        if (body.isNullOrBlank()) return null
        val root = runCatching { Json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
        val timetable = when (val value = root["Timetable"] ?: root["timetable"]) {
            is JsonObject -> value
            null -> root.takeIf { candidate -> candidate.keys.any(DATE_KEY_PATTERN::matches) }
            else -> null
        } ?: return null
        val resources = root["Resources"] as? JsonObject
        return LibrusTimetableWeek(weekStart, timetable, resources)
    }

    private fun isJson(value: String?): Boolean =
        value?.substringBefore(';')?.trim()?.equals("application/json", ignoreCase = true) == true

    private fun isValidDate(value: String): Boolean =
        runCatching { java.time.LocalDate.parse(value) }.isSuccess

    companion object {
        const val ENDPOINT_ID = "timetables"
        const val WEEK_START_PARAMETER = "weekStart"
        private val DATE_PATTERN = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        private val DATE_KEY_PATTERN = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    }
}
