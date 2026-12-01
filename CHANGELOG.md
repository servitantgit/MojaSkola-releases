# Changelog

## Unreleased
- Add multi-account login and session restoration for up to three independent Librus accounts, with a Compose account selector and add-child flow.
- Route profile, class, timetable, grades, and homework requests through the selected account's isolated cookie jar and encrypted cache namespace.
- Remove one account independently, clearing only its encrypted session and user-specific cache; retain the other accounts.
- Persist account display labels after a successful profile response while storing no raw login or password in the account registry.
- Add account-scoped encrypted cache namespaces and stable SHA-256 account identifiers.
- Clear all user-specific encrypted cache modules together with the active Librus cookie session on logout.
- Persist profile, class, timetable, homework, and grade snapshots in the encrypted Room cache with conservative network-failure fallback.
- Add the Room-backed module cache foundation using a dedicated Android Keystore AES-GCM key.
- Add read-only homework assignments from `/HomeWorkAssignments`; the general `/HomeWorks` agenda is not treated as homework.
- Add standard and optional Librus grade collections, including point, descriptive, free-text, and behaviour grades when available.
- Add timetable substitution enrichment and previous/current/next week navigation.
- Add encrypted session persistence, bounded cookie snapshots, trusted redirect handling, and synthetic authentication tests.
