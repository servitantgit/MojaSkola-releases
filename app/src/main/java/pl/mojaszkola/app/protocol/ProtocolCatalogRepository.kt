package pl.mojaszkola.app.protocol

import java.io.IOException

sealed interface CatalogLoadResult {
    data class Updated(val catalog: ProtocolCatalog, val cached: Boolean) : CatalogLoadResult
    data class NotModified(val catalog: ProtocolCatalog) : CatalogLoadResult
    data class Cached(val catalog: ProtocolCatalog, val reason: String) : CatalogLoadResult
    data class Failed(val reason: String) : CatalogLoadResult
}

class ProtocolCatalogRepository(
    private val transport: CatalogTransport,
    private val cache: CatalogCache,
    private val validator: ProtocolCatalogValidator = ProtocolCatalogValidator()
) {
    /** Returns the last validated local catalog without contacting the catalog server. */
    fun cached(): CatalogLoadResult =
        readValidCache()?.first?.let { CatalogLoadResult.Cached(it, "Using local catalog cache") }
            ?: CatalogLoadResult.Failed("No valid local protocol catalog")

    fun refresh(): CatalogLoadResult {
        val cached = readValidCache()
        val response = try {
            transport.fetch(cached?.second)
        } catch (_: IOException) {
            return cached?.let {
                CatalogLoadResult.Cached(it.first, "Network unavailable; using the last valid catalog")
            } ?: CatalogLoadResult.Failed("Unable to download protocol catalog")
        }

        return when (response.statusCode) {
            200 -> {
                val body = response.body
                    ?: return fallback(cached, "Catalog response body is missing")
                val catalog = try {
                    validator.validate(body)
                } catch (_: CatalogValidationException) {
                    return fallback(cached, "Downloaded catalog failed validation")
                }
                val persisted = try {
                    cache.write(CachedCatalog(body = body, etag = response.etag))
                    true
                } catch (_: IOException) {
                    false
                }
                CatalogLoadResult.Updated(catalog, cached = persisted)
            }
            304 -> cached?.let {
                CatalogLoadResult.NotModified(it.first)
            } ?: CatalogLoadResult.Failed("Server returned not-modified without a valid local catalog")
            else -> fallback(cached, "Catalog server returned HTTP ${response.statusCode}")
        }
    }

    private fun readValidCache(): Pair<ProtocolCatalog, String?>? {
        val entry = try {
            cache.read()
        } catch (_: IOException) {
            null
        } ?: return null
        val catalog = try {
            validator.validate(entry.body)
        } catch (_: CatalogValidationException) {
            return null
        }
        return catalog to entry.etag
    }

    private fun fallback(
        cached: Pair<ProtocolCatalog, String?>?,
        reason: String
    ): CatalogLoadResult = cached?.let {
        CatalogLoadResult.Cached(it.first, reason)
    } ?: CatalogLoadResult.Failed(reason)
}
