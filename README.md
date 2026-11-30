# MojaSzkola

An independent Android school companion. The first release is focused on a reliable, private, read-only experience for school information.

## Project status

The Android project and Gradle Wrapper are initialized. The app contains a client for the public FSC protocol catalog, including compatibility validation and a local cache. The Librus OAuth login request, redirect-aware transport, cookie handling, response parsing, and multi-step login orchestration are implemented and covered by synthetic tests. An Android Keystore-backed AES-GCM encrypted session snapshot store is in place; session serialization/restoration, login UI, and personal-data modules are not implemented yet.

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
