package pl.mojaszkola.app.protocol

import okhttp3.FormBody
import okhttp3.Request

/**
 * Builds the one explicitly modeled Librus password-login request.
 *
 * Credentials are placed only in the form body. This factory does not execute
 * the request, persist credentials, or attach cookies.
 */
class ProtocolAuthenticationRequestFactory(
    private val endpoints: ProtocolEndpointCatalog,
    private val urlResolver: ProtocolUrlResolver
) {
    fun createLoginRequest(login: String, password: String): Request {
        if (login.isBlank() || password.isEmpty()) {
            throw CatalogValidationException("Login and password must not be empty")
        }

        val endpoint = endpoints[LOGIN_ENDPOINT_ID]
            ?: throw CatalogValidationException("Missing Librus login endpoint")
        if (endpoint.method != HttpMethod.POST) {
            throw CatalogValidationException("Librus login endpoint must use POST")
        }

        val url = urlResolver.resolve(LOGIN_ENDPOINT_ID)
        if (url.host != LOGIN_HOST || url.encodedPath != LOGIN_PATH ||
            url.queryParameterNames != setOf(CLIENT_ID_PARAMETER) ||
            url.queryParameter(CLIENT_ID_PARAMETER) != CLIENT_ID
        ) {
            throw CatalogValidationException("Librus login endpoint does not match the supported contract")
        }

        val body = FormBody.Builder()
            .add("action", "login")
            .add("login", login)
            .add("pass", password)
            .build()

        return Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Origin", "https://api.librus.pl")
            .header("Referer", url.toString())
            .post(body)
            .build()
    }

    private companion object {
        const val LOGIN_ENDPOINT_ID = "oauth-login"
        const val LOGIN_HOST = "api.librus.pl"
        const val LOGIN_PATH = "/OAuth/Authorization"
        const val CLIENT_ID_PARAMETER = "client_id"
        const val CLIENT_ID = "46"
    }
}
