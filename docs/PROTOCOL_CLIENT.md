# Protocol catalog client

The Android app downloads the public catalog from:

`https://dzvinok.pages.dev/api/v1/librus/protocol`

## Current implementation

- Uses HTTPS and OkHttp with automatic redirects disabled.
- Sends `If-None-Match` when a valid cached ETag exists.
- Handles HTTP 200 and 304 explicitly. A 304 without a valid local catalog is an error.
- Limits the downloaded response to 1 MiB. The transport rejects a declared oversized body before reading and caps streaming reads at 1 MiB + 1 byte when the response length is unknown.
- Parses JSON and validates the catalog format, protocol identifier, semantic versions, engine API level, security flags, base URLs, and endpoint destinations.
- Accepts only HTTPS URLs on `librus.pl` or its subdomains, without URL credentials or non-default ports.
- Rejects catalogs that require a newer engine or declare executable/remote-code support.
- Stores the raw validated catalog and ETag in an app-private file using an atomic replacement where supported.
- Preserves the last valid catalog when refresh fails or a new catalog is invalid.

Unknown optional JSON fields are retained in the raw catalog and ignored by this validation layer. No remote field is executed.

## Endpoint descriptors

`ProtocolEndpointCatalog` converts the validated catalog's endpoint array into typed descriptors:

- Endpoint IDs must be unique and match the built-in identifier format.
- Only GET and POST are accepted as method values.
- Each endpoint must use either an absolute URL or a known `baseUrlId` plus a safe path.
- Query definitions remain JSON data; they are not evaluated.
- Pagination is accepted only for `Pages.Next` with a maximum of 100 pages and mandatory same-origin, same-path, HTTPS, and loop-detection restrictions.
- Unsupported methods, malformed endpoint definitions, duplicate IDs, unsafe paths, and relaxed pagination policies are rejected.

## URL resolution

`ProtocolUrlResolver` resolves a known endpoint ID without sending a request:

- Absolute endpoint URLs are used as supplied by the validated catalog; relative endpoints are resolved against their declared catalog base URL.
- Path placeholders must be supplied exactly, and each value is encoded as one path segment rather than interpreted as a path.
- Query parameters are accepted only when their names are declared as string-valued fields in that endpoint's query definition.
- The final URL is rechecked for HTTPS, an allowed `librus.pl` host, the default port, and absence of URL credentials or fragments.
- Unknown endpoint IDs, missing/extra path parameters, and undeclared query parameters are rejected.

The resolver returns an OkHttp `HttpUrl`. `ProtocolRequestFactory` builds an OkHttp GET request from a known endpoint and its validated URL. It adds only the fixed `Accept: application/json` header, does not attach cookies or credentials, and does not execute the request. POST is rejected until the catalog's body contract can be modeled and validated. Redirect handling, session handling, and pagination remain separate components.

## HTTP transport tests

MockWebServer tests cover the conditional ETag request, HTTP 304, disabled redirects, oversized responses with and without a declared content length, and server-error responses.

## Application integration

`MojaSzkolaApplication` creates an application-scoped `AppContainer`. The container lazily constructs the catalog repository and stores its cache under the app-private files directory at `protocol/catalog-cache.json`.

Creating the container does not contact FSC. The app must explicitly request a refresh from a background dispatcher or worker. This avoids doing synchronous network work during application startup or on the main thread.

## Boundaries

This client only downloads and validates the protocol description. It does not authenticate to Librus, send credentials, create a Librus session, or request personal school data. Capability status values such as `verified-in-fsc-reference` describe FSC reference verification and do not mean the Android engine already implements those capabilities.

## Calling the repository

Call `ProtocolCatalogRepository.refresh()` from a background dispatcher or worker. It performs a synchronous OkHttp request and must not run on the Android main thread.

## Bounded request construction

`ProtocolRequestFactory` currently supports GET endpoints only. It rejects POST endpoints rather than constructing an empty or guessed request body. The caller may supply path and query values, which are validated by `ProtocolUrlResolver`. The resulting request has a fixed JSON Accept header and no Cookie, Authorization, or Proxy-Authorization header. Creating a request does not perform network I/O.

## Bounded upstream HTTP execution

`ProtocolHttpExecutor` executes requests produced by the bounded request layer. It accepts only bodyless GET requests to HTTPS `librus.pl` hosts on the default port. The only permitted request header is `Accept: application/json`. Automatic redirects and cookies are disabled, and response bodies are capped at 2 MiB. The executor returns the status, bounded body, content type, Location, and ETag without following redirects or interpreting response content. It does not authenticate or attach session credentials. Execute it only from a background dispatcher or worker.
