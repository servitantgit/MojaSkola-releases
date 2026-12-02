# Repository instructions

Read this file completely before making changes. Then read `docs/ARCHITECTURE.md` and the relevant implementation notes before touching code.

## Working rules

- The current repository state and approved architecture are authoritative.
- Make the smallest targeted change that solves the identified problem.
- Do not replace working behavior or perform broad refactors without an explicit reason.
- Explain the root cause before changing behavior when fixing a defect.
- Keep Android credentials, session cookies, tokens, and personal school data on the device.
- The Android app connects directly to Librus. Its declarative protocol catalog is bundled in the APK; runtime behavior must not depend on another project or hosted catalog service.
- Never execute remote code from the protocol catalog. The catalog is data interpreted by a bounded, built-in Kotlin engine.
- Do not add real credentials, personal records, or identifying school data to source, fixtures, logs, screenshots, or tests.
- Add focused unit tests for domain and protocol behavior, and instrumentation/UI tests where platform behavior is involved.
- Run the relevant tests and build before claiming a change is verified. Report commands and results accurately.
- Update architecture or user-facing documentation when behavior or contracts change.
- Keep TODOs and future ideas separate from implemented behavior.
- Do not introduce external hosted services or paid dependencies without explicit approval.

## Before each task

1. Read this file fully.
2. Read `docs/ARCHITECTURE.md`.
3. Inspect the current implementation and tests.
4. State the smallest safe plan if the task has architectural impact.
5. Implement, test, review the diff, and update docs as needed.
