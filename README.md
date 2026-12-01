# MojaSzkola

An independent Android school companion. The first release is focused on a reliable, private, read-only experience for school information.

## Project status

The Android app connects directly to Librus using a validated declarative protocol catalog. OAuth login, redirect-aware transport, cookie handling, encrypted session persistence, startup session validation, current-user profile loading, class metadata loading, weekly timetable loading with substitution enrichment, and standard grade loading are implemented. The authenticated screen displays the current timetable and standard grades. The authenticated screen displays the current timetable, enriches lessons from Librus substitution endpoints when available, and supports previous/next week navigation. The app is currently read-only; persistent personal-data caching and additional school-information modules remain future work.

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
