# Changelog

## Unreleased

- Added a dedicated OAuth login request builder that validates the fixed Librus login endpoint and encodes credentials only as form-body fields. Request execution remains disabled until the cookie and redirect-aware authentication transport is implemented.
- Added unit tests for login request shape, form encoding, empty credentials, and unexpected endpoint destinations.
