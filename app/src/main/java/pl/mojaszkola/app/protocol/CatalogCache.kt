package pl.mojaszkola.app.protocol

import java.io.File
import java.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class CachedCatalog(
    val body: String,
    val etag: String?
)

interface CatalogCache {
    @Throws(IOException::class)
    fun read(): CachedCatalog?

    @Throws(IOException::class)
    fun write(catalog: CachedCatalog)
}

class FileCatalogCache(private val file: File) : CatalogCache {
    override fun read(): CachedCatalog? {
        if (!file.isFile) return null
        return try {
            val envelope = Json.parseToJsonElement(file.readText()).jsonObject
            val body = envelope["body"]?.jsonPrimitive?.contentOrNull ?: return null
            val etag = envelope["etag"]?.jsonPrimitive?.contentOrNull
            CachedCatalog(body = body, etag = etag)
        } catch (_: Exception) {
            null
        }
    }

    override fun write(catalog: CachedCatalog) {
        file.parentFile?.let {
            if (!it.exists() && !it.mkdirs()) throw IOException("Cannot create catalog cache directory")
        }
        val envelope = JsonObject(
            mapOf(
                "body" to JsonPrimitive(catalog.body),
                "etag" to (catalog.etag?.let { JsonPrimitive(it) } ?: kotlinx.serialization.json.JsonNull)
            )
        ).toString()
        val temporary = File(file.parentFile, file.name + ".tmp")
        try {
            temporary.writeText(envelope)
            try {
                java.nio.file.Files.move(
                    temporary.toPath(),
                    file.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE
                )
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                java.nio.file.Files.move(
                    temporary.toPath(),
                    file.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING
                )
            }
        } catch (error: Exception) {
            temporary.delete()
            throw IOException("Cannot persist protocol catalog cache", error)
        }
    }
}
