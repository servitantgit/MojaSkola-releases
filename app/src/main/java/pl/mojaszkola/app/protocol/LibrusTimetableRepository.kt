package pl.mojaszkola.app.protocol

import java.io.IOException
import java.time.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

data class LibrusTimetableLesson(
    val date: String,
    val number: Int?,
    val subject: String,
    val teacher: String,
    val room: String,
    val start: String,
    val end: String,
    val cancelled: Boolean,
    val substitution: Boolean,
    val originalSubject: String?,
    val originalTeacher: String?,
    val originalRoom: String?
)

data class LibrusTimetableWeek(
    val weekStart: String,
    val timetable: JsonObject,
    val resources: JsonObject?,
    val days: Map<String, List<LibrusTimetableLesson>>
)

sealed interface LibrusTimetableResult {
    data class Success(val week: LibrusTimetableWeek) : LibrusTimetableResult
    data object Unauthorized : LibrusTimetableResult
    data object Unavailable : LibrusTimetableResult
    data object Unknown : LibrusTimetableResult
}

/**
 * Loads and normalizes one week from GET /Timetables?weekStart=YYYY-MM-DD.
 * The normalization follows FSC's existing Librus payload handling: period
 * arrays are flattened and Subject/Teacher/Classroom references are resolved
 * through the response's Resources directory.
 */
class LibrusTimetableRepository(
    private val requestFactory: ProtocolRequestFactory,
    private val executor: LibrusAuthenticationExecutor
) {
    fun load(weekStart: String): LibrusTimetableResult {
        if (!DATE_PATTERN.matches(weekStart) || runCatching { LocalDate.parse(weekStart) }.isFailure) {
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
        val resources = (root["Resources"] ?: root["resources"]) as? JsonObject
        val maps = ResourceMaps.from(resources)
        val days = timetable.entries
            .filter { (date, _) -> DATE_KEY_PATTERN.matches(date) }
            .associate { (date, entries) -> date to normalizeDay(date, entries, maps) }
        return LibrusTimetableWeek(weekStart, timetable, resources, days)
    }

    private fun normalizeDay(
        date: String,
        entries: JsonElement,
        maps: ResourceMaps
    ): List<LibrusTimetableLesson> {
        val flattened = mutableListOf<Pair<JsonObject, Int?>>()
        when (entries) {
            is JsonArray -> {
                val nested = entries.any { it is JsonArray }
                val sparse = entries.any { it == kotlinx.serialization.json.JsonNull }
                entries.forEachIndexed { index, slot ->
                    val period = index + 1
                    when (slot) {
                        is JsonArray -> slot.forEach { item ->
                            (item as? JsonObject)?.let { flattened += it to if (nested) period else null }
                        }
                        is JsonObject -> flattened += slot to if (nested || sparse) period else null
                        else -> Unit
                    }
                }
            }
            is JsonObject -> entries.forEach { (key, slot) ->
                val period = key.toIntOrNull()?.takeIf { it > 0 }
                when (slot) {
                    is JsonArray -> slot.forEach { (it as? JsonObject)?.let { item -> flattened += item to period } }
                    is JsonObject -> flattened += slot to period
                    else -> Unit
                }
            }
            else -> Unit
        }
        return flattened.mapNotNull { (entry, period) -> entry.toLesson(date, period, maps) }
    }

    private fun JsonObject.toLesson(date: String, period: Int?, maps: ResourceMaps): LibrusTimetableLesson? {
        val currentSubject = maps.subjectName(this["Subject"])
            ?: stringAt("subject", "name")
            ?: maps.subjectName(this["VirtualClass"])
            ?: primitiveString("VirtualClassName")
            ?: ""
        val currentTeacher = maps.personName(this["Teacher"]) ?: stringAt("Teacher", "Name") ?: ""
        val currentRoom = maps.roomName(this["Classroom"] ?: this["Room"]) ?: ""

        val originalSubject = maps.subjectName(this["OrgSubject"]) ?: stringAt("OrgSubject", "Name")
        val originalTeacher = maps.personName(this["OrgTeacher"]) ?: stringAt("OrgTeacher", "Name")
        val originalRoom = maps.roomName(this["OrgClassroom"] ?: this["OrgRoom"])

        val cancelled = boolean("IsCanceled", "isCanceled", "canceled", "cancelled", "IsCancelled")
        val substitutionFlag = boolean("IsSubstitutionClass", "isSubstitution", "substitution")
        val substitution = substitutionFlag ||
            (originalTeacher != null && currentTeacher.isNotEmpty() && originalTeacher != currentTeacher) ||
            (originalSubject != null && currentSubject.isNotEmpty() && originalSubject != currentSubject) ||
            differentIds("OrgTeacher", "Teacher")

        var subject = currentSubject
        var teacher = currentTeacher
        var room = currentRoom
        if (cancelled && subject.isBlank()) subject = originalSubject.orEmpty()
        if (cancelled && teacher.isBlank()) teacher = originalTeacher.orEmpty()
        if (subject.isBlank()) subject = originalSubject.orEmpty()
        if (teacher.isBlank()) teacher = originalTeacher.orEmpty()
        if (room.isBlank()) room = originalRoom.orEmpty()
        if (subject.isBlank()) return null

        val number = int("LessonNo", "lessonNo", "OrgLessonNo")
            ?: (this["Lesson"] as? JsonObject)?.get("Number").asJsonInt()
            ?: period
        val start = time("HourFrom", "OrgHourFrom", "TimeFrom", "start")
        val end = time("HourTo", "OrgHourTo", "TimeTo", "end")

        val hasSubstitutionDifference =
            (originalSubject != null && originalSubject != subject) ||
            (originalTeacher != null && originalTeacher != teacher) ||
            (originalRoom != null && originalRoom != room)
        return LibrusTimetableLesson(
            date = date,
            number = number,
            subject = subject.trim(),
            teacher = teacher.trim(),
            room = room.trim(),
            start = start,
            end = end,
            cancelled = cancelled,
            substitution = substitution && (hasSubstitutionDifference || primitiveString("SubstitutionNote")?.isNotBlank() == true),
            originalSubject = originalSubject?.takeIf { it.isNotBlank() },
            originalTeacher = originalTeacher?.takeIf { it.isNotBlank() },
            originalRoom = originalRoom?.takeIf { it.isNotBlank() }
        )
    }

    private fun JsonObject.boolean(vararg keys: String): Boolean =
        keys.any { key -> (this[key] as? JsonPrimitive)?.content?.toBooleanStrictOrNull() == true }

    private fun JsonObject.int(vararg keys: String): Int? =
        keys.firstNotNullOfOrNull { key -> (this[key] as? JsonPrimitive)?.content?.toIntOrNull() }

    private fun JsonObject.time(vararg keys: String): String {
        val raw = keys.firstNotNullOfOrNull { key -> (this[key] as? JsonPrimitive)?.content }
            ?: return ""
        val match = TIME_PATTERN.find(raw) ?: return raw.take(5)
        return match.groupValues[1].padStart(2, '0') + ":" + match.groupValues[2]
    }

    private fun JsonObject.primitiveString(key: String): String? =
        (this[key] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }

    private fun JsonObject.stringAt(vararg keys: String): String? {
        var current: JsonElement? = this
        keys.forEach { key -> current = (current as? JsonObject)?.get(key) }
        return (current as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
    }

    private fun JsonObject.differentIds(original: String, current: String): Boolean {
        val originalId = (this[original] as? JsonObject)?.get("Id").asJsonString()
        val currentId = (this[current] as? JsonObject)?.get("Id").asJsonString()
        return originalId != null && currentId != null && originalId != currentId
    }

        private fun isJson(value: String?): Boolean =
        value?.substringBefore(';')?.trim()?.equals("application/json", ignoreCase = true) == true

    private data class ResourceMaps(
        val subjects: Map<String, String>,
        val users: Map<String, String>,
        val classrooms: Map<String, String>
    ) {
        fun subjectName(ref: JsonElement?): String? =
            resolve(ref, subjects, "Name", "name", "Short")

        fun personName(ref: JsonElement?): String? {
            val objectRef = ref as? JsonObject
            val first = objectRef?.get("FirstName").asJsonString()
            val last = objectRef?.get("LastName").asJsonString()
            val direct = listOfNotNull(first, last).joinToString(" ").takeIf { it.isNotBlank() }
            return direct ?: resolve(ref, users, "Name", "name")
        }

        fun roomName(ref: JsonElement?): String? =
            resolve(ref, classrooms, "Name", "name", "Symbol", "symbol", "Number")

        private fun resolve(ref: JsonElement?, index: Map<String, String>, vararg nameKeys: String): String? {
            when (ref) {
                is JsonPrimitive -> return ref.content.takeIf { it.isNotBlank() }
                is JsonObject -> {
                    nameKeys.forEach { key ->
                        (ref[key] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }?.let { return it }
                    }
                    val id = (ref["Id"] ?: ref["id"]).asJsonString()
                    if (id != null) return index[id]
                }
                else -> Unit
            }
            return null
        }

        companion object {
            fun from(resources: JsonObject?): ResourceMaps {
                if (resources == null) return ResourceMaps(emptyMap(), emptyMap(), emptyMap())
                return ResourceMaps(
                    subjects = index(resources["Subjects"] ?: resources["subjects"], "Name", "name", "Short"),
                    users = index(resources["Users"] ?: resources["users"] ?: resources["Teachers"], "FirstName", "LastName", "Name", "name"),
                    classrooms = index(resources["Classrooms"] ?: resources["classrooms"], "Name", "name", "Symbol", "symbol", "Number")
                )
            }

            private fun index(bucket: JsonElement?, vararg nameKeys: String): Map<String, String> {
                val result = mutableMapOf<String, String>()
                val items = when (bucket) {
                    is JsonArray -> bucket.toList()
                    is JsonObject -> bucket.values.toList()
                    else -> emptyList()
                }
                items.forEach { item ->
                    val objects = when (item) {
                        is JsonObject -> listOf(item) + item.values.filterIsInstance<JsonObject>()
                        else -> emptyList()
                    }
                    objects.forEach { resource ->
                        val id = (resource["Id"] ?: resource["id"]).asJsonString() ?: return@forEach
                        val name = if ("FirstName" in nameKeys || "LastName" in nameKeys) {
                            listOfNotNull(
                                (resource["FirstName"] as? JsonPrimitive)?.content,
                                (resource["LastName"] as? JsonPrimitive)?.content
                            ).joinToString(" ").takeIf { it.isNotBlank() }
                                ?: nameKeys.firstNotNullOfOrNull { key ->
                                    (resource[key] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
                                }
                        } else {
                            nameKeys.firstNotNullOfOrNull { key ->
                                (resource[key] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
                            }
                        }
                        if (name != null) result[id] = name
                    }
                }
                return result
            }
        }
    }

    companion object {
        const val ENDPOINT_ID = "timetables"
        const val WEEK_START_PARAMETER = "weekStart"
        private val DATE_PATTERN = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        private val DATE_KEY_PATTERN = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        private val TIME_PATTERN = Regex("(\\d{1,2}):(\\d{2})")
    }
}

private fun JsonElement?.asJsonString(): String? = (this as? JsonPrimitive)?.content
private fun JsonElement?.asJsonInt(): Int? = (this as? JsonPrimitive)?.content?.toIntOrNull()
