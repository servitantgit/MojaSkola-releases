# Changelog

## Unreleased

- Added a testable multi-step Librus login coordinator that connects the OAuth request builder, response parser, redirect-aware transport, and in-memory cookie jar.
- Login success now requires a successful final HTTP response and both required session cookies; stale cookies are cleared before each attempt.
- Added synthetic tests for destination traversal, loop rejection, credential rejection, stale-cookie isolation, and session-cookie verification.
- Added TLS-backed MockWebServer integration coverage for the authentication transport, including OAuth redirect handling, domain/path-aware cookie delivery, untrusted redirect rejection, the ten-hop limit, and response-size enforcement. Tests use synthetic credentials and local test certificates only.
- Added a test-only OkHttp client injection seam while preserving production redirect, cookie-jar, timeout, and response validation settings.

- Added an application-scoped encrypted session snapshot store using AES-256-GCM and a non-exportable Android Keystore key, with app-private SharedPreferences storage and focused unit tests. Session cookie serialization/restoration and login-flow integration remain pending.
