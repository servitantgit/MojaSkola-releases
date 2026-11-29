# MojaSzkola

An independent Android school companion. The first release is focused on a reliable, private, read-only experience for school information.

## Project status

The repository is being initialized. The Android application and protocol engine are not implemented yet.

## Architecture

- The Android app communicates directly with the school platform.
- The FSC service provides only a public, versioned, declarative protocol catalog.
- Credentials, session cookies, tokens, and personal school data stay on the device.
- The app uses a local database for cached data and offline viewing.
- The remote catalog is data, never executable code.

See [the architecture document](docs/ARCHITECTURE.md) for the approved boundaries and implementation plan.
