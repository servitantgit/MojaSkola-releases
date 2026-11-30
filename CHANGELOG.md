# Changelog

## Unreleased

- Added an in-memory Librus cookie jar with trusted-host checks and OkHttp domain/path/expiry/Secure matching. Authentication execution and persistent cookie storage remain out of scope until the redirect-aware session transport is implemented.
- Added focused cookie-jar tests for domain isolation, session cookie matching, and clearing.
