package pl.mojaszkola.app.session

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Cookie

/**
 * Versioned, bounded serialization for the minimum cookie fields needed to
 * rebuild OkHttp cookies. The returned JSON must be encrypted before storage.
 */
class LibrusCookieSnapshotCodec {
    fun encode(cookies: List<Cookie>): String {
        require(cookies.size <= MAX_COOKIES) { "Too many cookies in session snapshot" }
        val payload = buildJsonObject {
            put("version", SNAPSHOT_VERSION)
            put("cookies", buildJsonArray {
                cookies.forEach { cookie ->
                    add(buildJsonObject {
                        put("name", cookie.name)
                        put("value", cookie.value)
                        put("domain", cookie.domain)
                        put("hostOnly", cookie.hostOnly)
                        put("path", cookie.path)
                        put("secure", cookie.secure)
                        put("httpOnly", cookie.httpOnly)
                        put("persistent", cookie.persistent)
                        if (cookie.persistent) put("expiresAt", cookie.expiresAt)
                    })
                }
            })
        }
        return payload.toString().also {
            require(it.length <= MAX_SNAPSHOT_CHARS) { "Session snapshot is too large" }
        }
    }

    fun decode(snapshot: String, nowMillis: Long = System.currentTimeMillis()): List<Cookie> {
        require(snapshot.length <= MAX_SNAPSHOT_CHARS) { "Session snapshot is too large" }
        val root = Json.parseToJsonElement(snapshot).jsonObject
        require(root.requiredInt("version") == SNAPSHOT_VERSION) {
            "Unsupported session snapshot version"
        }
        val entries = root["cookies"]?.jsonArray
            ?: throw IllegalArgumentException("Session snapshot cookies are missing")
        require(entries.size <= MAX_COOKIES) { "Too many cookies in session snapshot" }

        return entries.mapNotNull { element ->
            val item = element.jsonObject
            val name = item.requiredString("name")
            val value = item.requiredString("value")
            val domain = item.requiredString("domain").lowercase()
            val hostOnly = item.requiredBoolean("hostOnly")
            val path = item.requiredString("path")
            val secure = item.requiredBoolean("secure")
            val httpOnly = item.requiredBoolean("httpOnly")
            val persistent = item.requiredBoolean("persistent")
            val expiresAt = if (persistent) item.requiredLong("expiresAt") else null

            require(name.isNotBlank() && name.length <= MAX_FIELD_CHARS)
            require(value.length <= MAX_FIELD_CHARS)
            require(domain == "librus.pl" || domain.endsWith(".librus.pl"))
            require(path.startsWith("/") && path.length <= MAX_FIELD_CHARS)
            if (expiresAt != null && expiresAt <= nowMillis) return@mapNotNull null

            Cookie.Builder().name(name).value(value).apply {
                if (hostOnly) hostOnlyDomain(domain) else domain(domain)
                path(path)
                if (secure) secure()
                if (httpOnly) httpOnly()
                if (expiresAt != null) expiresAt(expiresAt)
            }.build()
        }
    }

    /** Describes cookie names and remaining lifetime only; never values, domains, or paths. */
    fun describe(snapshot: String, nowMillis: Long = System.currentTimeMillis()): String = try {
        require(snapshot.length <= MAX_SNAPSHOT_CHARS)
        val root = Json.parseToJsonElement(snapshot).jsonObject
        require(root.requiredInt("version") == SNAPSHOT_VERSION)
        val entries = root["cookies"]?.jsonArray ?: throw IllegalArgumentException()
        require(entries.size <= MAX_COOKIES)
        entries.map { element ->
            val item = element.jsonObject
            val name = item.requiredString("name")
            require(name.matches(Regex("[A-Za-z0-9!#\\$%&'*+.^_`|~-]+")))
            if (!item.requiredBoolean("persistent")) "$name:session"
            else {
                val remainingSeconds = Math.floorDiv(item.requiredLong("expiresAt") - nowMillis, 1_000L)
                "$name:${if (remainingSeconds >= 0) "+" else ""}${remainingSeconds}s"
            }
        }.joinToString(",").ifBlank { "no_cookies" }
    } catch (_: Exception) {
        "unparseable"
    }

    private fun kotlinx.serialization.json.JsonObject.requiredString(name: String): String =
        this[name]?.jsonPrimitive?.takeIf { it.isString }?.contentOrNull
            ?: throw IllegalArgumentException("Session snapshot field '$name' is invalid")

    private fun kotlinx.serialization.json.JsonObject.requiredBoolean(name: String): Boolean =
        this[name]?.jsonPrimitive?.booleanOrNull
            ?: throw IllegalArgumentException("Session snapshot field '$name' is invalid")

    private fun kotlinx.serialization.json.JsonObject.requiredInt(name: String): Int =
        this[name]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
            ?: throw IllegalArgumentException("Session snapshot field '$name' is invalid")

    private fun kotlinx.serialization.json.JsonObject.requiredLong(name: String): Long =
        this[name]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
            ?: throw IllegalArgumentException("Session snapshot field '$name' is invalid")

    private companion object {
        const val SNAPSHOT_VERSION = 1
        const val MAX_COOKIES = 100
        const val MAX_FIELD_CHARS = 4096
        const val MAX_SNAPSHOT_CHARS = 64 * 1024
    }
}
