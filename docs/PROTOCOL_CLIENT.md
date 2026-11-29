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

## HTTP transport tests

MockWebServer tests cover the conditional ETag request, HTTP 304, disabled redirects, oversized responses with and without a declared content length, and server-error responses.

## Application integration

`MojaSzkolaApplication` creates an application-scoped `AppContainer`. The container lazily constructs the catalog repository and stores its cache under the app-private files directory at `protocol/catalog-cache.json`.

Creating the container does not contact FSC. The app must explicitly request a refresh from a background dispatcher or worker. This avoids doing synchronous network work during application startup or on the main thread.

## Boundaries

This client only downloads and validates the protocol description. It does not authenticate to Librus, send credentials, create a Librus session, or request personal school data. Capability status values such as `verified-in-fsc-reference` describe FSC reference verification and do not mean the Android engine already implements those capabilities.

## Calling the repository

Call `ProtocolCatalogRepository.refresh()` from a background dispatcher or worker. It performs a synchronous OkHttp request and must not run on the Android main thread.
