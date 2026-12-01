# MojaSzkola

An independent Android school companion. The first release is focused on a reliable, private, read-only experience for school information.

## Project status

The Android app connects directly to Librus using a validated declarative protocol catalog. OAuth login, redirect-aware transport, cookie handling, encrypted session persistence, startup session validation, profile and class metadata, timetable with substitution enrichment, standard and optional grades, and homework assignments are implemented. An encrypted Room cache persists timetable, homework, grades, profile, and class data with fallback on network failures and HTTP 5xx. Logout clears the active session and its user-specific cache.

Multi-account groundwork now includes stable non-reversible account identifiers, account-isolated encrypted cache namespaces, and a persisted-registry model supporting up to three account references and an active selection. The registry stores only derived account IDs and display names, not Librus logins or passwords. Per-account session creation/restoration, repository routing, and the Compose account switcher are still pending. Real-account end-to-end verification remains pending.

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
