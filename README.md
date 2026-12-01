# MojaSzkola

An independent Android school companion. The first release is focused on a reliable, private, read-only experience for school information.

## Project status

The Android app connects directly to Librus using a validated declarative protocol catalog. OAuth login, redirect-aware transport, cookie handling, encrypted session persistence, startup session validation, profile and class metadata, timetable with substitution enrichment, standard and optional grades, and homework assignments are implemented. An encrypted Room cache persists timetable, homework, grades, profile, and class data with fallback on network failures and HTTP 5xx.

The app now supports up to three independent Librus accounts. Each account has its own cookie jar, encrypted session snapshot, and encrypted cache namespace. The account list and active selection are stored locally without raw logins or passwords. Users can add another account and switch between saved accounts. Removing an account clears only that account's session and cached data. Existing single-account sessions remain available through a compatibility fallback.

Multi-account behavior is covered by synthetic registry/cache tests and Android CI. Verification against multiple real Librus accounts is still pending.

## Build

With JDK 17 installed, run:

```sh
./gradlew assembleDebug testDebugUnitTest
```

## Privacy and architecture

- The Android app communicates directly with Librus.
- FSC provides only a public, versioned, declarative protocol catalog.
- Credentials, session cookies, tokens, and personal school data stay on the device.
- The remote catalog is data, never executable code.

See [the architecture document](docs/ARCHITECTURE.md) and [protocol client notes](docs/PROTOCOL_CLIENT.md).
