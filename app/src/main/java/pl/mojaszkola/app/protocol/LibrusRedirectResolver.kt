package pl.mojaszkola.app.protocol

import okhttp3.HttpUrl

/**
 * Resolves a server-provided redirect target without performing network I/O.
 *
 * Redirect destinations are accepted only on trusted HTTPS Librus hosts. The
 * caller remains responsible for issuing the next request as GET and for
 * counting each followed redirect.
 */
class LibrusRedirectResolver {
    fun resolve(
        sourceUrl: HttpUrl,
        location: String?,
        followedRedirects: Int = 0
    ): HttpUrl {
        if (followedRedirects !in 0 until MAX_REDIRECTS) {
            throw CatalogValidationException("Maximum redirect count exceeded")
        }
        validateTrustedUrl(sourceUrl)

        val targetLocation = location?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: throw CatalogValidationException("Redirect location is missing")
        val target = sourceUrl.resolve(targetLocation)
            ?: throw CatalogValidationException("Redirect location is invalid")

        validateTrustedUrl(target)
        return target
    }

    private fun validateTrustedUrl(url: HttpUrl) {
        val host = url.host.lowercase()
        val trustedHost = host == "librus.pl" || host.endsWith(".librus.pl")
        if (url.scheme != "https" || !trustedHost || url.port != 443 ||
            url.encodedUsername.isNotEmpty() || url.encodedPassword.isNotEmpty() ||
            url.fragment != null
        ) {
            throw CatalogValidationException("Redirect URL is not trusted")
        }
    }

    companion object {
        const val MAX_REDIRECTS = 10
    }
}
