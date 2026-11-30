# Changelog

## Unreleased

- Added TLS-backed MockWebServer integration coverage for the authentication transport, including OAuth redirect handling, domain/path-aware cookie delivery, untrusted redirect rejection, the ten-hop limit, and response-size enforcement. Tests use synthetic credentials and local test certificates only.
- Added a test-only OkHttp client injection seam while preserving production redirect, cookie-jar, timeout, and response validation settings.
