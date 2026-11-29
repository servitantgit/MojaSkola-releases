package pl.mojaszkola.app.protocol

import java.net.URI
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class ProtocolCatalogValidator(
    private val supportedCatalogFormat: String = SUPPORTED_CATALOG_FORMAT,
    private val engineVersion: SemanticVersion = ENGINE_VERSION,
    private val engineApiLevel: Int = ENGINE_API_LEVEL
) {
    fun validate(source: String): ProtocolCatalog {
        val root = try {
            Json.parseToJsonElement(source).jsonObject
        } catch (_: SerializationException) {
            throw CatalogValidationException("Catalog is not a valid JSON object")
        } catch (_: IllegalArgumentException) {
            throw CatalogValidationException("Catalog is not a valid JSON object")
        }

        val format = root.string("catalogFormatVersion")
        if (format != supportedCatalogFormat) {
            throw CatalogValidationException("Unsupported catalog format")
        }

        val protocolId = root.string("protocolId")
        if (protocolId != SUPPORTED_PROTOCOL_ID) {
            throw CatalogValidationException("Unsupported protocol")
        }

        val protocolVersion = parseVersion(root.string("protocolVersion"), "protocolVersion")
        val minimumEngineVersion = parseVersion(root.string("minimumEngineVersion"), "minimumEngineVersion")
        if (minimumEngineVersion > engineVersion) {
            throw CatalogValidationException("Catalog requires a newer application version")
        }

        val compatibility = root.objectOrNull("compatibility")
            ?: throw CatalogValidationException("Missing compatibility policy")
        val apiLevel = compatibility["engineApiLevel"]?.jsonPrimitive?.intOrNull
            ?: throw CatalogValidationException("Missing engine API level")
        if (apiLevel != engineApiLevel) {
            throw CatalogValidationException("Unsupported engine API level")
        }
        if (compatibility["catalogExecutable"]?.jsonPrimitive?.booleanOrNull != false ||
            compatibility["arbitraryRemoteCode"]?.jsonPrimitive?.booleanOrNull != false
        ) {
            throw CatalogValidationException("Executable catalog content is not allowed")
        }

        val security = root.objectOrNull("security")
            ?: throw CatalogValidationException("Missing security policy")
        if (security["httpsOnly"]?.jsonPrimitive?.booleanOrNull != true) {
            throw CatalogValidationException("Catalog does not require HTTPS")
        }

        val baseUrlObject = root.objectOrNull("baseUrls")
            ?: throw CatalogValidationException("Missing base URLs")
        val baseUrls = baseUrlObject.mapValues { (key, value) ->
            val url = value.jsonPrimitive.content
            validateTrustedUrl(url, "baseUrls.$key")
            url
        }
        if (baseUrls.isEmpty()) {
            throw CatalogValidationException("Catalog has no base URLs")
        }

        val endpoints = root["endpoints"]?.let {
            runCatching { it as kotlinx.serialization.json.JsonArray }.getOrNull()
        } ?: throw CatalogValidationException("Missing endpoint definitions")
        endpoints.forEach { element ->
            val endpoint = runCatching { element.jsonObject }.getOrNull()
                ?: throw CatalogValidationException("Invalid endpoint definition")
            endpoint["url"]?.jsonPrimitive?.contentOrNull?.let {
                validateTrustedUrl(it, "endpoint URL")
            }
            endpoint["baseUrlId"]?.jsonPrimitive?.contentOrNull?.let { baseUrlId ->
                if (baseUrlId !in baseUrls) {
                    throw CatalogValidationException("Endpoint references an unknown base URL")
                }
                val path = endpoint["path"]?.jsonPrimitive?.contentOrNull
                if (path != null && (!path.startsWith("/") || path.split('/').any { it == ".." })) {
                    throw CatalogValidationException("Endpoint path is not allowed")
                }
            }
        }

        return ProtocolCatalog(
            raw = root,
            catalogFormatVersion = format,
            protocolId = protocolId,
            protocolVersion = protocolVersion,
            minimumEngineVersion = minimumEngineVersion,
            engineApiLevel = apiLevel,
            baseUrls = baseUrls
        )
    }

    private fun validateTrustedUrl(value: String, field: String) {
        val uri = try {
            URI(value)
        } catch (_: Exception) {
            throw CatalogValidationException("Invalid URL in $field")
        }
        val host = uri.host?.lowercase()
        val trustedHost = host == "librus.pl" || host?.endsWith(".librus.pl") == true
        if (uri.scheme != "https" || !trustedHost || uri.userInfo != null ||
            (uri.port != -1 && uri.port != 443)
        ) {
            throw CatalogValidationException("Untrusted URL in $field")
        }
    }

    private fun parseVersion(value: String, field: String): SemanticVersion =
        try {
            SemanticVersion.parse(value)
        } catch (_: IllegalArgumentException) {
            throw CatalogValidationException("Invalid $field")
        }

    private fun kotlinx.serialization.json.JsonObject.string(key: String): String =
        this[key]?.jsonPrimitive?.contentOrNull
            ?: throw CatalogValidationException("Missing $key")

    private fun kotlinx.serialization.json.JsonObject.objectOrNull(key: String) =
        this[key]?.let { runCatching { it.jsonObject }.getOrNull() }

    companion object {
        const val SUPPORTED_CATALOG_FORMAT = "1.0"
        const val SUPPORTED_PROTOCOL_ID = "librus-synergia"
        const val ENGINE_API_LEVEL = 1
        val ENGINE_VERSION = SemanticVersion(1, 0, 0)
    }
}
