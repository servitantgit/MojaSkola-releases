# Changelog

## Unreleased

- Add a bounded upstream HTTP executor for credential-free GET requests, with trusted-host checks, redirects/cookies disabled, and a 2 MiB response limit.

- Added bounded GET request construction from validated protocol endpoint descriptors. POST requests remain blocked until request-body contracts are modeled.

- Added safe URL resolution for catalog endpoints, with encoded path parameters, declared query-parameter allowlists, and trusted-host revalidation.
- Added unit tests for endpoint URL resolution and rejection of undeclared parameters.
- Added typed, non-executable endpoint descriptors for validated protocol catalog entries, with strict method, path, identifier, and pagination checks.
- Added unit tests for endpoint descriptor parsing and rejection of unsupported catalog instructions.
- Added bounded streaming reads and MockWebServer tests for the protocol catalog HTTP transport.
- Added the Android protocol catalog client with ETag/304 support, compatibility validation, trusted URL checks, and an app-private cache.
- Added unit tests for catalog validation and refresh behavior.
- Added the Gradle Wrapper for Gradle 9.8.2 and switched CI to use it.
- Initialized the MojaSzkola Android project and documented the approved architecture.
