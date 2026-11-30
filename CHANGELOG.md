# Changelog

## Unreleased

- Added a bounded Librus redirect resolver that accepts only trusted HTTPS Librus destinations and limits the chain to ten hops. It resolves destinations only; authentication execution remains unimplemented.
- Added an in-memory Librus cookie jar with trusted-host checks and OkHttp domain/path/expiry/Secure matching. Authentication execution and persistent cookie storage remain out of scope until the redirect-aware session transport is implemented.
- Added focused cookie-jar and redirect-policy tests.
