# MojaSzkola architecture

Status: Android project scaffold, application-scoped dependency container, protocol catalog client/validation, and inert endpoint descriptor parsing are implemented. Librus authentication and personal-data modules are not implemented yet.

## Product

MojaSzkola is an independent Android school companion. The app name and repository name are both `MojaSzkola`. Initial Android application ID: `pl.mojaszkola.app`.

The first milestone is a private, read-only client for school information. The initial data areas are profile, timetable, and grades. Homework, tests, attendance, calendar, and messages follow after the first modules are stable.

## Trust boundaries

- The Android app performs authentication and all data requests directly to the school platform.
- FSC is not a proxy and does not receive personal school data from Android.
- FSC publishes only a public, versioned, declarative protocol catalog at `https://dzvinok.pages.dev/api/v1/librus/protocol`.
- Credentials, OAuth tokens, cookies, identifiers, grades, timetable, homework, messages, and upstream responses remain on the device.
- The catalog contains no executable code. A bounded Kotlin engine interprets only capabilities implemented in the APK.
- If the upstream protocol requires behavior unsupported by the engine, the APK must be updated. Do not claim that every upstream change can be fixed remotely.

## Runtime architecture

Logical boundaries (not necessarily separate Gradle modules):

- `protocol`: catalog download, schema/version validation, compatibility checks, and declarative interpretation.
- `transport`: HTTPS, cookie handling, redirect policy, OAuth/session flow, trusted-host enforcement.
- `domain`: stable models and normalization rules.
- `data`: repositories, Room persistence, refresh orchestration, and cache status.
- `app`: Compose UI, navigation, localization, and themes.

The `MojaSzkolaApplication` creates an application-scoped `AppContainer`. The container lazily provides `ProtocolCatalogRepository` with the app-private file cache. Container creation does not trigger a network request. Call `refresh()` only from a background dispatcher or worker, never from the Android main thread.

The protocol layer currently converts validated endpoint entries into typed, inert descriptors. It accepts only the built-in GET and POST method enum, validates endpoint identifiers and path forms, and supports only the catalog's constrained `Pages.Next` pagination policy. This parser does not resolve URLs, construct HTTP requests, or execute remote instructions. Request execution remains a separate future engine responsibility.

Recommended technologies:

- Kotlin and Jetpack Compose
- OkHttp for HTTP and cookie handling
- kotlinx.serialization for JSON
- Room for local persistence
- Coroutines and Flow
- WorkManager for controlled background refresh
- Android Keystore for protecting local secrets

Avoid splitting into many Gradle modules until there is a concrete build or ownership benefit.

## Data and offline behavior

- Room is the local source of truth for UI.
- Display the last valid cache while refresh runs.
- Update cached data transactionally only after a response is parsed and validated.
- Distinguish a successful empty response from partial failure and unavailable sources.
- A failed request must not erase the last known good data.
- Track last successful refresh per data module.
- Initial scope is offline viewing; writing data back to the school platform is out of scope.

Failures in one data module must not block other modules.

## Security and privacy

- Keep credentials, cookies, and tokens on-device.
- Protect secrets using Android Keystore-backed storage.
- Permit only HTTPS requests to explicitly trusted upstream hosts.
- Never forward cookies or authorization headers across hosts or to untrusted redirects.
- Do not log secrets, full personal responses, or message contents.
- Do not add telemetry by default. Any future anonymous diagnostics require a separate explicit product decision.
- Do not use FSC edit passwords, pairing codes, or device tokens for Android authentication.

## Compatibility workflow

1. Reproduce upstream changes in FSC using a controlled test account.
2. Verify transport, authentication, endpoint behavior, and actual response shapes.
3. Add synthetic fixtures and regression tests without personal data.
4. Publish a new catalog version if the change fits the existing engine capabilities.
5. Update the APK first if the required behavior is not supported by the engine.
6. Keep catalog and engine compatibility explicit.

Do not run frequent automated logins against the upstream service.

## Delivery sequence

1. Initialize the Android project and CI baseline.
2. Implement catalog download, parsing, version checks, and safe compatibility handling.
3. Implement local transport, cookies, redirect protections, and authentication.
4. Add local encrypted session storage.
5. Implement profile, timetable, and grades incrementally.
6. Add Room cache and offline viewing.
7. Add homework, tests, attendance, calendar, and messages.
8. Add controlled background refresh and compatibility regression tests.

## Current status

- [x] Repository created.
- [x] Initial project README and architecture documented.
- [x] Android Gradle scaffold and CI workflow added.
- [x] Gradle Wrapper added for Gradle 9.8.2.
- [x] Protocol catalog download, ETag handling, validation, compatibility checks, and app-private cache added.
- [x] Application-scoped dependency container added without automatic network activity.
- [x] Validated endpoint definitions converted into typed, non-executable descriptors with focused unit tests.
- [ ] Bounded request execution engine.
- [ ] Direct upstream authentication and transport.
- [ ] Local persistence and first data modules.
