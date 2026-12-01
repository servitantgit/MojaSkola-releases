# Librus grades

The Android grades module currently implements the standard `GET /Grades` collection.

- Preserves grade values as strings, including symbolic values such as `+` and `5-`.
- Resolves subject references from response `Resources.Subjects`.
- Normalizes date, category, semester, teacher and comment fields.
- Follows only `Pages.Next` links on the original HTTPS Librus origin and exact collection path.
- Uses the catalog pagination maximum (bounded to 100 pages); detects repeated URLs.
- HTTP 401 expires the authenticated session; 403 and unknown payloads do not clear it; 5xx/network errors are unavailable.
- Standard grades are loaded after successful login or validated session restore and displayed in the authenticated screen. Grade responses are currently held in memory and are not persisted.

## Remaining grade sources

The FSC implementation also handles point grades, descriptive grades, free-text grades and behaviour grades, including school module flags, categories, comments and type labels. These sources are not yet implemented in the Android repository and must be added separately with synthetic fixtures. No claim of full FSC parity is made at this stage.
