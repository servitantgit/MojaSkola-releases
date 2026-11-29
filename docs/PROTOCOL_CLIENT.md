# Protocol catalog client

The Android app downloads the public catalog from:

`https://dzvinok.pages.dev/api/v1/librus/protocol`

## Current implementation

- Uses HTTPS and OkHttp with automatic redirects disabled.
- Sends `If-None-Match` when a valid cached ETag exists.
- Handles HTTP 200 and 304 explicitly. A 304 without a valid local catalog is an error.
- Limits the downloaded response to 1 MiB.
- Parses JSON and validates the catalog format, protocol identifier, semantic versions, engine API level, security flags, base URLs, and endpoint destinations.
- Accepts only HTTPS URLs on `librus.pl` or its subdomains, without URL credentials or non-default ports.
- Rejects catalogs that require a newer engine or declare executable/remote-code support.
- Stores the raw validated catalog and ETag in an app-private file using an atomic replacement where supported.
- Preserves the last valid catalog when refresh fails or a new catalog is invalid.

Unknown optional JSON fields are retained in the raw catalog and ignored by this validation layer. No remote field is executed.

## Boundaries

This client only downloads and validates the protocol description. It does not authenticate to Librus, send credentials, create a Librus session, or request personal school data. Capability status values such as `verified-in-fsc-reference` describe FSC reference verification and do not mean the Android engine already implements those capabilities.

## Calling the repository

Call `ProtocolCatalogRepository.refresh()` from a background dispatcher or worker. It performs a synchronous OkHttp request and must not run on the Android main thread.

The app-private cache can be created with:

```kotlin
FileCatalogCache(File(context.filesDir, "protocol/catalog-cache.json"))
```
