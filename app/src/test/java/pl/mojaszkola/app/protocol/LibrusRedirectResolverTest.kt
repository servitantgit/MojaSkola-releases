package pl.mojaszkola.app.protocol

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LibrusRedirectResolverTest {
    private val resolver = LibrusRedirectResolver()
    private val source = "https://api.librus.pl/OAuth/Authorization".toHttpUrl()

    @Test
    fun resolvesRelativeLocationAgainstSourceUrl() {
        val target = resolver.resolve(source, "../OAuth/Authorization/2FA")
        assertEquals("https://api.librus.pl/OAuth/Authorization/2FA", target.toString())
    }

    @Test
    fun acceptsAbsoluteAndProtocolRelativeTrustedLocations() {
        val absolute = resolver.resolve(source, "https://synergia.librus.pl/gateway/")
        val protocolRelative = resolver.resolve(source, "//portal.librus.pl/loguj/")
        assertEquals("synergia.librus.pl", absolute.host)
        assertEquals("portal.librus.pl", protocolRelative.host)
        assertEquals("https", protocolRelative.scheme)
    }

    @Test
    fun rejectsMissingOrInvalidLocations() {
        assertThrows(CatalogValidationException::class.java) { resolver.resolve(source, null) }
        assertThrows(CatalogValidationException::class.java) { resolver.resolve(source, "   ") }
        assertThrows(CatalogValidationException::class.java) { resolver.resolve(source, "http://[invalid") }
    }

    @Test
    fun rejectsUntrustedOrInsecureDestinations() {
        listOf(
            "https://example.com/",
            "http://api.librus.pl/",
            "https://api.librus.pl:444/",
            "https://user@api.librus.pl/",
            "https://api.librus.pl/path#fragment"
        ).forEach { location ->
            assertThrows(CatalogValidationException::class.java) { resolver.resolve(source, location) }
        }
    }

    @Test
    fun rejectsAnUntrustedSourceUrl() {
        assertThrows(CatalogValidationException::class.java) {
            resolver.resolve("https://example.com/start".toHttpUrl(), "/next")
        }
    }

    @Test
    fun allowsAtMostTenRedirectHops() {
        resolver.resolve(source, "/next", followedRedirects = 9)
        assertThrows(CatalogValidationException::class.java) {
            resolver.resolve(source, "/next", followedRedirects = 10)
        }
    }
}
