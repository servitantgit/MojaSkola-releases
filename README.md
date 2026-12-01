# MojaSzkola

An independent Android school companion. The first release is focused on a reliable, private, read-only experience for school information.

## Project status

The Android app connects directly to Librus using a validated declarative protocol catalog. OAuth login, redirect-aware transport, cookie handling, encrypted session persistence, startup session validation, current-user profile loading, class metadata loading, weekly timetable loading with substitution enrichment, and grade loading are implemented. The authenticated screen displays the current timetable and grades from the standard, point, descriptive, free-text, and behaviour collections when those sources are available and enabled by the school. Optional grade collections are loaded according to the FSC protocol rules; unsupported or unavailable optional sources do not invalidate a successful standard-grade response. The app remains read-only. Homework assignments are now loaded from the dedicated `HomeWorkAssignments` feed and displayed in the authenticated screen. An encrypted Room-backed cache now persists timetable weeks, homework assignments, grades, profile, and class metadata, with fallback on network failures and HTTP 5xx. Logging out clears the session and all five user-specific cache modules; real-account end-to-end verification remains pending.

## Build

The repository includes the Gradle Wrapper. With JDK 17 installed, build and run unit tests using:

```sh
./gradlew assembleDebug testDebugUnitTest
```

On Windows, use `gradlew.bat assembleDebug testDebugUnitTest`.

## Privacy and architecture

- The Android app communicates directly with the school platform.
- The FSC service provides only a public, versioned, declarative protocol catalog.
- Credentials, session cookies, tokens, and personal school data stay on the device.
- The catalog client validates versions and trusted HTTPS destinations and stores the last valid catalog locally.
- The remote catalog is data, never executable code.

See [the architecture document](docs/ARCHITECTURE.md) and [protocol client notes](docs/PROTOCOL_CLIENT.md).
