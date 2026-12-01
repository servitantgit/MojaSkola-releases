package pl.mojaszkola.app.protocol

import java.io.IOException
import okhttp3.HttpUrl
import okhttp3.Request
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

data class LibrusGrade(
    val id: String, val value: String, val subject: String, val category: String,
    val date: String, val semester: String, val teacher: String, val comment: String,
    val sourceType: String = "standard"
)

sealed interface LibrusGradesResult {
    data class Success(val grades: List<LibrusGrade>, val pageCount: Int) : LibrusGradesResult
    data object Unauthorized : LibrusGradesResult
    data object Unavailable : LibrusGradesResult
    data object Unknown : LibrusGradesResult
}

/** Loads standard grades and follows only bounded, same-origin Pages.Next links. */
class LibrusGradesRepository(
    private val requestFactory: ProtocolRequestFactory,
    private val executor: LibrusAuthenticationExecutor
) {
    fun load(): LibrusGradesResult {
        val endpoint = requestFactory.endpoint(ENDPOINT_ID) ?: return LibrusGradesResult.Unknown
        val first = try { requestFactory.create(ENDPOINT_ID) }
        catch (_: CatalogValidationException) { return LibrusGradesResult.Unknown }
        val origin = first.url
        val visited = mutableSetOf<String>()
        val rawGrades = mutableListOf<JsonObject>()
        val subjectNames = mutableMapOf<String, String>()
        var current = first
        var pages = 0
        val maxPages = endpoint.pagination?.maxPages ?: DEFAULT_MAX_PAGES

        while (pages < maxPages) {
            val url = current.url
            if (!isTrustedCollectionUrl(origin, url) || !visited.add(url.toString())) {
                return LibrusGradesResult.Unknown
            }
            val response = try { executor.execute(current) }
            catch (_: IOException) { return LibrusGradesResult.Unavailable }
            catch (_: CatalogValidationException) { return LibrusGradesResult.Unknown }
            when {
                response.statusCode == 401 -> return LibrusGradesResult.Unauthorized
                response.statusCode == 403 -> return LibrusGradesResult.Unknown
                response.statusCode in 500..599 -> return LibrusGradesResult.Unavailable
                response.statusCode !in 200..299 -> return LibrusGradesResult.Unknown
                response.contentType?.substringBefore(';')?.trim()
                    ?.equals("application/json", true) != true -> return LibrusGradesResult.Unknown
            }
            val root = response.body?.let { runCatching { Json.parseToJsonElement(it) }.getOrNull() }
                ?: return LibrusGradesResult.Unknown
            val collection = extractCollection(root) ?: return LibrusGradesResult.Unknown
            collection.items.forEach { raw ->
                (raw as? JsonObject)?.let(rawGrades::add)
            }
            collectSubjects(collection.resources, subjectNames)
            pages++
            val next = nextPageUrl(root)
            if (next == null) {
                return LibrusGradesResult.Success(rawGrades.mapNotNull { parseGrade(it, subjectNames) }, pages)
            }
            val nextUrl = url.resolve(next) ?: return LibrusGradesResult.Unknown
            if (!isTrustedCollectionUrl(origin, nextUrl)) return LibrusGradesResult.Unknown
            current = Request.Builder().url(nextUrl).header("Accept", "application/json").get().build()
        }
        return LibrusGradesResult.Unknown
    }

    private fun isTrustedCollectionUrl(origin: HttpUrl, candidate: HttpUrl): Boolean {
        val host = candidate.host.lowercase()
        val trusted = host == "librus.pl" || host.endsWith(".librus.pl")
        return candidate.isHttps && trusted && candidate.port == 443 &&
            candidate.username.isEmpty() && candidate.password.isEmpty() &&
            candidate.fragment == null &&
            "${candidate.scheme}://${candidate.host}:${candidate.port}" ==
                "${origin.scheme}://${origin.host}:${origin.port}" &&
            candidate.encodedPath == origin.encodedPath
    }

    private data class Collection(val items: List<JsonElement>, val resources: JsonObject?)

    private fun extractCollection(root: JsonElement): Collection? {
        if (root is JsonArray) return Collection(root, null)
        val obj = root as? JsonObject ?: return null
        val value = obj["Grades"] ?: obj["grades"] ?: obj["Items"] ?: return null
        val items = when (value) {
            is JsonArray -> value
            is JsonObject -> JsonArray(value.values.toList())
            else -> return null
        }
        return Collection(items, obj["Resources"] as? JsonObject)
    }

    private fun nextPageUrl(root: JsonElement): String? {
        val pages = (root as? JsonObject)?.get("Pages") as? JsonObject ?: return null
        return when (val next = pages["Next"]) {
            null, JsonNull -> null
            is JsonPrimitive -> next.content.takeIf(String::isNotBlank)
            is JsonObject -> (next["Url"] as? JsonPrimitive)?.content?.takeIf(String::isNotBlank)
            else -> null
        }
    }

    private fun collectSubjects(resources: JsonObject?, target: MutableMap<String, String>) {
        listOf("Subjects", "subjects").forEach { key ->
            val bucket = resources?.get(key) ?: return@forEach
            val values = when (bucket) {
                is JsonArray -> bucket.toList()
                is JsonObject -> bucket.values.toList()
                else -> emptyList()
            }
            values.forEach { value ->
                val item = value as? JsonObject ?: return@forEach
                val id = item.string("Id") ?: item.string("id") ?: return@forEach
                val name = item.string("Name") ?: item.string("name") ?: item.string("Short")
                if (!name.isNullOrBlank()) target[id] = name
            }
        }
    }

    private fun parseGrade(item: JsonObject, subjects: Map<String, String>): LibrusGrade? {
        val raw = item["Grade"] ?: item["grade"] ?: item["Value"] ?: item["value"] ?:
            item["GradeValue"] ?: item["Number"] ?: item["Symbol"] ?: item["Text"] ?: item["Name"] ?: return null
        val value = when (raw) {
            is JsonObject -> raw.string("Value") ?: raw.string("Name") ?: raw.string("Symbol") ?: raw.string("Text")
            is JsonPrimitive -> raw.content
            else -> null
        }?.trim()?.takeIf(String::isNotEmpty) ?: return null

        val subjectRef = item["Subject"] ?: item["subject"]
        val subjectObject = subjectRef as? JsonObject
        val subjectId = subjectObject?.string("Id")
        val subject = when (subjectRef) {
            is JsonPrimitive -> subjectRef.content
            is JsonObject -> subjectObject?.string("Name") ?: subjectObject?.string("name") ?:
                subjectObject?.string("Short") ?: subjectId?.let(subjects::get).orEmpty()
            else -> item.string("SubjectName") ?: item.string("subjectName").orEmpty()
        }.trim()
        val categoryValue = item["Category"] ?: item["GradeCategory"] ?: item["Type"]
        val category = when (categoryValue) {
            is JsonObject -> categoryValue.string("Name") ?: categoryValue.string("name") ?: categoryValue.string("Description").orEmpty()
            is JsonPrimitive -> categoryValue.content
            else -> ""
        }.trim()
        val teacherValue = item["Teacher"] ?: item["AddedBy"] ?: item["Author"]
        val teacher = when (teacherValue) {
            is JsonObject -> teacherValue.personName()
            is JsonPrimitive -> teacherValue.content
            else -> ""
        }.trim()
        val commentValue = item["Comment"] ?: item["Comments"] ?: item["Description"]
        val comment = when (commentValue) {
            is JsonObject -> commentValue.string("Content") ?: commentValue.string("Text") ?: commentValue.string("Name").orEmpty()
            is JsonPrimitive -> commentValue.content
            is JsonArray -> commentValue.mapNotNull { element ->
                (element as? JsonObject)?.string("Text") ?: (element as? JsonPrimitive)?.content
            }.joinToString("; ")
            else -> ""
        }.trim()
        val dateRaw = item.string("Date") ?: item.string("date") ?: item.string("AddDate") ?:
            item.string("AddedDate") ?: item.string("Created") ?: item.string("CreatedAt").orEmpty()
        val date = normalizeDate(dateRaw)
        val term = item["Semester"] ?: item["Term"] ?: item["Period"]
        val semester = when (term) {
            is JsonObject -> term.string("Name") ?: term.string("name") ?: term.string("Number").orEmpty()
            is JsonPrimitive -> term.content
            else -> ""
        }.trim()
        val id = item.string("Id")?.let { "librus-standard-$it" } ?: run {
            val stable = listOf(subject, date, value, category).joinToString("|")
            "librus-standard-" + java.net.URLEncoder.encode(stable, Charsets.UTF_8.name())
        }
        return LibrusGrade(id, value, subject, category, date, semester, teacher, comment)
    }

    private fun normalizeDate(raw: String): String {
        if (raw.isBlank()) return ""
        val match = Regex("^(\\d{1,2})[./-](\\d{1,2})[./-](\\d{4})").find(raw.trim())
            ?: return raw.trim().take(10)
        return "${match.groupValues[3]}-${match.groupValues[2].toInt().toString().padStart(2, '0')}-${match.groupValues[1].toInt().toString().padStart(2, '0')}"
    }

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.content

    private fun JsonObject.personName(): String {
        val first = string("FirstName").orEmpty()
        val last = string("LastName").orEmpty()
        return listOf(first, last).filter(String::isNotBlank).joinToString(" ")
            .ifBlank { string("Name") ?: string("name").orEmpty() }
    }

    companion object {
        const val ENDPOINT_ID = "grades-standard"
        private const val DEFAULT_MAX_PAGES = 100
    }
}
