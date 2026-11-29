package pl.mojaszkola.app.protocol

import kotlinx.serialization.json.JsonObject

data class ProtocolCatalog(
    val raw: JsonObject,
    val catalogFormatVersion: String,
    val protocolId: String,
    val protocolVersion: SemanticVersion,
    val minimumEngineVersion: SemanticVersion,
    val engineApiLevel: Int,
    val baseUrls: Map<String, String>
)

data class SemanticVersion(
    val major: Int,
    val minor: Int,
    val patch: Int
) : Comparable<SemanticVersion> {
    override fun compareTo(other: SemanticVersion): Int =
        compareValuesBy(this, other, SemanticVersion::major, SemanticVersion::minor, SemanticVersion::patch)

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        private val pattern = Regex("^(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)$")

        fun parse(value: String): SemanticVersion {
            require(pattern.matches(value)) { "Invalid semantic version" }
            val parts = value.split('.')
            return SemanticVersion(
                major = parts[0].toInt(),
                minor = parts[1].toInt(),
                patch = parts[2].toInt()
            )
        }
    }
}

class CatalogValidationException(message: String) : IllegalArgumentException(message)
