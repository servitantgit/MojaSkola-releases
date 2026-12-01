# Librus timetable

## Current implementation

`LibrusTimetableRepository` loads a requested week through the FSC catalog endpoint `timetables`:

- `GET /Timetables?weekStart=YYYY-MM-DD`
- The request uses the existing authenticated Librus transport and app-scoped cookie jar.
- Invalid dates are rejected before network access.
- HTTP 401 is reported as unauthorized; 403 and unsupported responses remain unknown; server/network failures are unavailable.
- The raw `Timetable` object and `Resources` directory are retained in `LibrusTimetableWeek`.

## Normalized lesson data

The repository also creates `days: Map<String, List<LibrusTimetableLesson>>` keyed by ISO date. It supports the observed FSC input forms: nested period arrays, sparse period arrays, flat lesson arrays, and numeric-keyed period objects.

Resource IDs are resolved against `Resources.Subjects`, `Resources.Users`/`Teachers`, and `Resources.Classrooms`. Lesson values include number, subject, teacher, room, start/end time, cancellation, substitution, and available original subject/teacher/room values.

The normalization follows the existing FSC implementation in `functions/lib/librus.js` (`parseTimetable`, `buildResourceMaps`, `flattenDayEntries`, and `entryToLesson`). It does not infer a class name or any undocumented timetable fields.

## Compose UI and week navigation

After a validated login or restored session, the app loads the current Monday-to-Sunday week and groups lessons by date. Available lesson number, subject, time, teacher, room, cancellation, and substitution details are displayed.

The week controls request the previous or next Monday-based week, or return to the current week. Controls are disabled while a request is running, and the previous week's lessons are cleared when switching so they cannot be mistaken for the newly selected week. Requests continue to use the authenticated Librus transport.

## Not implemented yet

- Bell schedule enrichment.
- Substitution enrichment from a separate endpoint.
- Persistent timetable caching and offline refresh.

These are separate steps and should be implemented only against confirmed API response data.
