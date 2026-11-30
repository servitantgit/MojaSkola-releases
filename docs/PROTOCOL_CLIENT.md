# Protocol catalog client

The Android app downloads the public catalog from:

`https://dzvinok.pages.dev/api/v1/librus/protocol`

## Current implementation

- Uses HTTPS and OkHttp with automatic redirects disabled.
- Sends `If-None-Match` when a valid cached ETag exists.
- Handles HTTP 200 and 304 explicitly. A 304 without a valid local catalog is an error.
- Limits the downloaded response to 1 MiB and caps streaming reads at 1 MiB + 1 byte.
- Parses JSON and validates the catalog format, protocol identifier, semantic versions, engine API level, security flags, base URLs, and endpoint destinations.
- Accepts only HTTPS URLs on `librus.pl` or its subdomains, without URL credentials or non-default ports.
- Rejects catalogs that require a newer engine or declare executable/remote-code support.
- Stores the raw validated catalog and ETag in an app-private file using atomic replacement where supported.
- Preserves the last valid catalog when refresh fails or a new catalog is invalid.

Unknown optional JSON fields are retained in the raw catalog and ignored by this validation layer. No remote field is executed.

## Endpoint descriptors and URL resolution

`ProtocolEndpointCatalog` converts validated endpoint entries into typed inert descriptors. IDs must be unique; methods are limited to built-in GET/POST values; each endpoint uses either an absolute URL or a known base URL plus a safe path. Pagination is limited to the supported `Pages.Next` policy with same-origin, same-path, HTTPS, and loop-detection requirements.

`ProtocolUrlResolver` resolves known endpoint IDs. Path placeholders are encoded as individual path segments. Query parameters are accepted only when declared as string-valued fields for that endpoint. Resolved destinations are revalidated for HTTPS and trusted Librus hosts. No network request is performed by the resolver.

`ProtocolRequestFactory` builds GET requests with a fixed JSON Accept header. It does not attach credentials or cookies and does not execute requests. General POST endpoints remain rejected.

## OAuth login request

`ProtocolAuthenticationRequestFactory` is a narrow builder for the modeled `oauth-login` endpoint. It requires the exact API host, path, and client ID, and encodes the login fields as an OkHttp form body. It does not execute requests or persist credentials.

## Authentication transport

`LibrusCookieJar` stores cookies in memory, accepts them only from trusted HTTPS Librus hosts, and relies on OkHttp for domain, path, expiry, and Secure matching. A session is considered established only when both required Synergia cookies match the gateway URL.

`LibrusRedirectResolver` accepts relative and absolute redirects only when the resulting URL remains on HTTPS `librus.pl` or a subdomain at port 443, without URL credentials or fragments. It permits at most ten hops.

`LibrusAuthenticationTransport` accepts trusted GET requests and the exact modeled OAuth form POST. It disables automatic redirects, uses the in-memory cookie jar, validates each redirect before following it, converts redirects to header-free GET requests, and caps response bodies at 2 MiB. It rejects undeclared initial request headers, including Authorization and Cookie.

TLS-backed MockWebServer integration tests exercise the actual OkHttp transport with synthetic certificates and credentials. They verify that an OAuth POST redirect is followed as GET, a domain/path-matching session cookie is sent to the Synergia gateway, an untrusted redirect is rejected before a second request, redirect chains stop at ten hops, and oversized response bodies are rejected. No test contacts Librus.

The complete multi-step login orchestration, encrypted session persistence, and UI login remain unimplemented. `ProtocolHttpExecutor` remains a separate credential-free GET-only path.

## Application integration

`MojaSzkolaApplication` creates an application-scoped `AppContainer`. The container lazily constructs the catalog repository and stores its cache under the app-private files directory at `protocol/catalog-cache.json`. Container creation does not contact FSC; refresh must run on a background dispatcher or worker.

## Boundaries

This client downloads and validates the protocol description. It does not yet orchestrate the complete Librus login flow or request personal school data. Capability status values such as `verified-in-fsc-reference` describe FSC reference verification and do not mean the Android engine already implements those capabilities.
