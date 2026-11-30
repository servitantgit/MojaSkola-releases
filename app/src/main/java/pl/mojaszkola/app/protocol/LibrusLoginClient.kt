package pl.mojaszkola.app.protocol

import java.io.IOException
import okhttp3.HttpUrl
import okhttp3.Request

data class LibrusLoginSession(
    val gatewayUrl: HttpUrl
)

class LibrusSessionNotEstablishedException(
    val lastStatusCode: Int
) : Exception("Librus did not establish a complete session")

/**
 * Coordinates the modeled OAuth login request, response destination, and
 * in-memory session-cookie verification. It never persists credentials.
 */
class LibrusLoginClient(
    private val requestFactory: ProtocolAuthenticationRequestFactory,
    private val transport: LibrusAuthenticationExecutor,
    private val cookieJar: LibrusCookieJar,
    private val responseParser: LibrusLoginResponseParser = LibrusLoginResponseParser()
) {
    @Throws(
        IOException::class,
        LibrusLoginRejectedException::class,
        LibrusSessionNotEstablishedException::class
    )
    fun login(login: String, password: String): LibrusLoginSession {
        // Do not let cookies from an earlier attempt make a failed login look successful.
        cookieJar.clear()

        var response = transport.execute(requestFactory.createLoginRequest(login, password))
        val visitedDestinations = linkedSetOf(response.finalUrl.toString())
        var destinationHops = 0

        while (true) {
            val parsed = responseParser.parse(response.body, response.location)
            val destination = parsed.destination

            if (destination == null || destination == response.finalUrl) {
                if (response.statusCode in SUCCESS_STATUS_RANGE &&
                    cookieJar.hasRequiredSessionCookies(response.finalUrl)
                ) {
                    return LibrusLoginSession(response.finalUrl)
                }
                throw LibrusSessionNotEstablishedException(response.statusCode)
            }

            if (!visitedDestinations.add(destination.toString())) {
                throw CatalogValidationException("Librus login destination loop detected")
            }
            if (destinationHops >= MAX_DESTINATION_HOPS) {
                throw CatalogValidationException("Librus login destination limit exceeded")
            }

            destinationHops++
            response = transport.execute(
                Request.Builder()
                    .url(destination)
                    .get()
                    .build()
            )
        }
    }

    private companion object {
        val SUCCESS_STATUS_RANGE = 200..299
        const val MAX_DESTINATION_HOPS = 10
    }
}
