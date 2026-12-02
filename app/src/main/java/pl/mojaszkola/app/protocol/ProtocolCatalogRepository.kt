package pl.mojaszkola.app.protocol

sealed interface CatalogLoadResult {
    data class Updated(val catalog: ProtocolCatalog, val cached: Boolean) : CatalogLoadResult
    data class NotModified(val catalog: ProtocolCatalog) : CatalogLoadResult
    data class Cached(val catalog: ProtocolCatalog, val reason: String) : CatalogLoadResult
    data class Failed(val reason: String) : CatalogLoadResult
}

/**
 * Loads the protocol definition bundled in the APK.
 *
 * The catalog is immutable for an installed app version. Updating protocol metadata therefore
 * follows the normal application update path instead of depending on a separate service.
 */
class ProtocolCatalogRepository(
    private val validator: ProtocolCatalogValidator = ProtocolCatalogValidator(),
    private val loadBundledCatalog: () -> String
) {
    private val bundledResult: CatalogLoadResult by lazy {
        try {
            val catalog = validator.validate(loadBundledCatalog())
            CatalogLoadResult.Cached(catalog, "Using bundled protocol catalog")
        } catch (_: Exception) {
            CatalogLoadResult.Failed("Bundled protocol catalog is unavailable or invalid")
        }
    }

    /** Returns the validated catalog shipped with this APK. Performs no network or disk-cache I/O. */
    fun cached(): CatalogLoadResult = bundledResult

    /** Kept as the repository entry point for existing orchestration; only reads the APK asset. */
    fun refresh(): CatalogLoadResult = bundledResult
}
