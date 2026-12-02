package pl.mojaszkola.app.protocol

import java.io.IOException
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request

sealed interface LibrusSessionRefreshResult {
    data object Refreshed : LibrusSessionRefreshResult
    data object NotRefreshed : LibrusSessionRefreshResult
    data object Unavailable : LibrusSessionRefreshResult
}

/**
 * Renews the short-lived Synergia OAuth session cookie using Librus's own
 * refresh endpoint. A 200 alone is insufficient: Librus must set a fresh
 * oauth_token cookie that is valid for the protected gateway URL.
 */
class LibrusSessionRefresher(
    private val cookieJar: LibrusCookieJar,
    private val executor: LibrusAuthenticationExecutor
) {
    fun refresh(gatewayUrl: HttpUrl): LibrusSessionRefreshResult {
        if (!cookieJar.hasRequiredSessionCookies(gatewayUrl)) {
            return LibrusSessionRefreshResult.NotRefreshed
        }

        val request = Request.Builder()
            .url(REFRESH_URL)
            .get()
            .header("Accept", "application/json")
            .build()

        val response = try {
            executor.execute(request)
        } catch (_: IOException) {
            return LibrusSessionRefreshResult.Unavailable
        }

        if (response.statusCode != 200 ||
            "oauth_token" !in response.setCookieNames ||
            !cookieJar.hasCookie(gatewayUrl, "oauth_token") ||
            !cookieJar.hasRequiredSessionCookies(gatewayUrl)
        ) {
            return LibrusSessionRefreshResult.NotRefreshed
        }

        return LibrusSessionRefreshResult.Refreshed
    }

    companion object {
        val REFRESH_URL: HttpUrl = "https://synergia.librus.pl/refreshToken".toHttpUrl()
    }
}
