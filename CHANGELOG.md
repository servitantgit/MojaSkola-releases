# Changelog

## Unreleased
- Connect timetable weeks to the encrypted Room cache. Validated, substitution-enriched weeks are restored on network I/O and HTTP 5xx failures; HTTP 401 is never hidden by cached data.

## Unreleased

- Added the Room-backed module cache foundation. Cache payloads are encrypted with a dedicated Android Keystore AES-GCM key before database writes; corrupt records are discarded. Network repositories and offline UI are not connected yet.


- Added read-only homework assignment loading from the dedicated `/HomeWorkAssignments` collection, including subject/teacher resource resolution, synthetic tests, and authenticated-screen display. The general `/HomeWorks` agenda is deliberately not treated as homework.

- Added optional Librus grade collections: point and descriptive grades are requested only when enabled by the `Units` flags; free-text and behaviour grades use their catalog-declared collections. Related categories, skills, behaviour labels, and comments are resolved when available. Standard grades remain the required core source; failures in optional sources do not discard a valid standard-grade result.
- Connected the standard `/Grades` repository to the authenticated app flow. Standard grades load after profile, class and timetable data, display value, subject, category, date, semester, teacher and comment, and report unauthorized sessions without silently retaining stale grades.

- Added optional timetable substitution enrichment from `/Substitutions` with the catalog-declared `/Calendars/Substitutions` fallback. Matching uses date and lesson number; original values and notes are retained and displayed. A substitution-source failure does not discard a valid timetable, while HTTP 401 expires the session.

- Added previous-week, next-week, and current-week navigation to the authenticated timetable screen. Week requests clear stale lesson data and disable navigation while loading.

- Connected the encrypted session store, versioned cookie codec, and in-memory Librus cookie jar through an app-scoped session persistence service. Only complete sessions can be saved; invalid or incomplete snapshots are discarded, and logout clears both memory and encrypted storage.

- Added a versioned, bounded cookie snapshot codec that preserves host-only/domain, path, Secure, HttpOnly, session/persistent, and expiry attributes without storing credentials.
- Added atomic cookie-jar restoration with trusted Librus domain, path, expiry, and cookie-count validation.
- Added synthetic round-trip, malformed-version, expired-cookie, and untrusted-domain tests for session snapshots.
- Added a testable multi-step Librus login coordinator that connects the OAuth request builder, response parser, redirect-aware transport, and in-memory cookie jar.
- Login success now requires a successful final HTTP response and both required session cookies; stale cookies are cleared before each attempt.
- Added synthetic tests for destination traversal, loop rejection, credential rejection, stale-cookie isolation, and session-cookie verification.
- Added TLS-backed MockWebServer integration coverage for the authentication transport, including OAuth redirect handling, domain/path-aware cookie delivery, untrusted redirect rejection, the ten-hop limit, and response-size enforcement. Tests use synthetic credentials and local test certificates only.
- Added a test-only OkHttp client injection seam while preserving production redirect, cookie-jar, timeout, and response validation settings.
- Added an application-scoped encrypted session snapshot store using AES-256-GCM and a non-exportable Android Keystore key, with app-private SharedPreferences storage and focused unit tests. Encrypted snapshot persistence is not yet connected to the login flow.
