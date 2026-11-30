package pl.mojaszkola.app.protocol

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

/**
 * In-memory cookie storage for the Librus authentication/session flow.
 *
 * OkHttp applies cookie domain, path, expiry, and Secure matching when loading
 * cookies. This jar adds an explicit Librus host boundary around that behavior.
 */
class LibrusCookieJar : CookieJar {
    private val cookies = mutableListOf<Cookie>()

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (!isTrustedLibrusUrl(url)) return

        val now = System.currentTimeMillis()
        this.cookies.removeAll { it.expiresAt <= now }

        cookies.forEach { cookie ->
            if (!isTrustedCookieDomain(cookie.domain) || !cookieMatchesResponseHost(cookie, url)) {
                return@forEach
            }

            this.cookies.removeAll {
                it.name == cookie.name &&
                    it.domain == cookie.domain &&
                    it.path == cookie.path
            }
            if (cookie.expiresAt > now) {
                this.cookies.add(cookie)
            }
        }
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        if (!isTrustedLibrusUrl(url)) return emptyList()

        val now = System.currentTimeMillis()
        cookies.removeAll { it.expiresAt <= now }
        return cookies.filter { it.matches(url) }
    }

    @Synchronized
    fun hasRequiredSessionCookies(url: HttpUrl): Boolean {
        val names = loadForRequest(url).mapTo(mutableSetOf()) { it.name }
        return REQUIRED_SESSION_COOKIES.all { it in names }
    }

    @Synchronized
    fun clear() {
        cookies.clear()
    }

    @Synchronized
    fun storedCookieCount(): Int {
        cookies.removeAll { it.expiresAt <= System.currentTimeMillis() }
        return cookies.size
    }

    private fun cookieMatchesResponseHost(cookie: Cookie, url: HttpUrl): Boolean =
        if (cookie.hostOnly) {
            cookie.domain == url.host
        } else {
            url.host == cookie.domain || url.host.endsWith(".${cookie.domain}")
        }

    private fun isTrustedLibrusUrl(url: HttpUrl): Boolean =
        url.scheme == "https" &&
            url.port == 443 &&
            isTrustedHost(url.host) &&
            url.username.isEmpty() &&
            url.password.isEmpty() &&
            url.fragment == null

    private fun isTrustedCookieDomain(domain: String): Boolean {
        val normalized = domain.lowercase()
        return normalized == "librus.pl" || normalized.endsWith(".librus.pl")
    }

    private fun isTrustedHost(host: String): Boolean {
        val normalized = host.lowercase()
        return normalized == "librus.pl" || normalized.endsWith(".librus.pl")
    }

    companion object {
        val REQUIRED_SESSION_COOKIES = setOf("DZIENNIKSID", "SDZIENNIKSID")
    }
}
