# Changelog

## Unreleased
- Persist the three-account registry locally without raw logins or passwords, and add an account session factory with independent cookie jars, preferences files, and AES-GCM ciphertext bound to each account ID. Login/repository routing and UI switching remain in progress.
- Add account-scoped encrypted cache namespaces and stable SHA-256 account identifiers.
- Clear all user-specific encrypted cache modules together with the active Librus cookie session on logout.
- Persist profile, class, timetable, homework, and grade snapshots in the encrypted Room cache with conservative network-failure fallback.
- Add the Room-backed module cache foundation using a dedicated Android Keystore AES-GCM key.
- Add read-only homework assignments from `/HomeWorkAssignments`; the general `/HomeWorks` agenda is not treated as homework.
- Add standard and optional Librus grade collections, including point, descriptive, free-text, and behaviour grades when available.
- Add timetable substitution enrichment and previous/current/next week navigation.
- Add encrypted session persistence, bounded cookie snapshots, trusted redirect handling, and synthetic authentication tests.
