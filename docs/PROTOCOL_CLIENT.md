# Protocol catalog client

The Android app downloads the public catalog from:

`https://dzvinok.pages.dev/api/v1/librus/protocol`

## Current implementation

- Uses HTTPS and OkHttp with automatic redirects disabled.
- Sends `If-None-Match` when a valid cached ETag exists.
- Handles HTTP 200 and 304 explicitly. A 304 without a valid local catalog is an error.
- Limits the downloaded response to 1 MiB and caps streaming reads at 1 MiB + 1 byte.
- Parses JSON and validates the catalog format, protocol identifier, semantic versions, engine API level, security flags, base URLs, and endpoint destinations.
- Accepts only HTTPS URLs on `librus.pl` or its subdomains, without URL credentials or non-default ports.
- Rejects catalogs that require a newer engine or declare executable/remote-code support.
- Stores the raw validated catalog and ETag in an app-private file using atomic replacement where supported.
- Preserves the last valid catalog when refresh fails or a new catalog is invalid.

Unknown optional JSON fields are retained in the raw catalog and ignored by this validation layer. No remote field is executed.

## Endpoint descriptors and URL resolution

`ProtocolEndpointCatalog` converts validated endpoint entries into typed inert descriptors. IDs must be unique; methods are limited to built-in GET/POST values; each endpoint uses either an absolute URL or a known base URL plus a safe path. Pagination is limited to the supported `Pages.Next` policy with same-origin, same-path, HTTPS, and loop-detection requirements.

`ProtocolUrlResolver` resolves known endpoint IDs. Path placeholders are encoded as individual path segments. Query parameters are accepted only when declared as string-valued fields for that endpoint. Resolved destinations are revalidated for HTTPS and trusted Librus hosts. No network request is performed by the resolver.

`ProtocolRequestFactory` builds GET requests with a fixed JSON Accept header. It does not attach credentials or cookies and does not execute requests. General POST endpoints remain rejected.

## OAuth login request and orchestration

`ProtocolAuthenticationRequestFactory` is a narrow builder for the modeled `oauth-login` endpoint. It requires the exact API host, path, and client ID, and encodes the login fields as an OkHttp form body. It does not execute requests or persist credentials.

`LibrusLoginClient` coordinates that request with `LibrusAuthenticationTransport` and `LibrusLoginResponseParser`. It clears the in-memory cookie jar before an attempt, follows a validated JSON `goTo` destination when the transport has not already followed an HTTP redirect, and detects loops and excessive destination hops. A login is considered established only when the final response is successful and both required session cookies match the final URL. Credential rejection is surfaced as a distinct error; missing session cookies do not count as a successful login.

The login client and transport do not persist credentials or cookies directly. `LibrusSessionPersistence` stores the cookie snapshot only after both required session cookies match the gateway URL. It encrypts the versioned snapshot using the app-scoped AES-256-GCM store backed by Android Keystore and private SharedPreferences. Restoration decodes and validates the complete snapshot before atomically installing cookies, then verifies that both required cookies match the supplied gateway URL. Invalid or incomplete snapshots are cleared; `clear()` removes both in-memory and encrypted session state. The app container exposes a shared cookie jar, persistence service, and `LibrusAuthenticationCoordinator`. The coordinator refreshes or reuses the validated catalog, constructs the modeled login request/transport, performs login, and persists the established cookie snapshot. The Compose login screen calls it on an IO dispatcher. Credentials are not retained after the attempt; the password field is cleared after success. Startup restoration is now invoked by the Compose screen on an IO dispatcher. The coordinator obtains the gateway URL from the validated catalog, restores the encrypted cookie snapshot, and reports local restoration only. If the catalog is unavailable, the snapshot is retained and the UI reports that restoration could not be checked. Logout clears both in-memory and encrypted session state. On startup, after local restoration, `LibrusSessionValidator` requests the catalog-declared `me` endpoint using the same in-memory cookie jar. A 2xx `application/json` response must contain an supported `Me` envelope with `Account` and `User` objects and an optional `Class` object before the session is marked valid. HTTP 401 is treated as an expired session and clears both memory and encrypted storage. HTTP 403, non-JSON or malformed responses, unsupported shapes, and other ambiguous statuses remain unknown; IO and 5xx failures are unavailable. Unknown/unavailable outcomes preserve the encrypted snapshot. `Auth/TokenInfo/` is deliberately not used as proof because FSC documents it as an optional soft check where HTTP 401 is non-fatal.

## Cookie snapshot format and restoration

`LibrusCookieSnapshotCodec` encodes a version-1 JSON snapshot containing only cookie name/value, domain, host-only flag, path, Secure, HttpOnly, persistence, and expiry for persistent cookies. It caps snapshots at 100 cookies and 64 KiB, rejects unknown versions, malformed required fields, non-Librus domains, invalid paths, and expired persistent cookies. Session cookies remain session cookies when reconstructed; persistent cookies retain their expiry.

The codec produces plaintext and must be passed to `EncryptedSessionStore`, never written directly to disk. `LibrusCookieJar.snapshotCookies()` returns a defensive copy. `restoreCookies()` validates the entire candidate collection before replacing the live jar, so a bad cookie cannot partially mutate an existing session. OkHttp continues to enforce host-only/domain, path, expiry, and Secure matching when cookies are sent.

The persistence service is account-scoped. `LibrusAuthenticationCoordinator` writes the initial snapshot after `LibrusLoginClient` confirms both required session cookies against the final gateway URL; subsequent writes are triggered only by a change to the required session cookies in `LibrusCookieJar`. The current UI reports successful authentication only after encrypted persistence returns successfully. On launch it invokes local snapshot restoration and distinguishes restored, absent, and catalog-unavailable states. The restored state is not represented as server-validated. Logout clears the cookie jar and encrypted snapshot. No credentials are included in the snapshot.

## Authentication transport

`LibrusCookieJar` stores cookies in memory, accepts them only from trusted HTTPS Librus hosts, verifies cookie-domain matching against the response host, and relies on OkHttp for domain, path, expiry, and Secure matching when loading them. A session is considered established only when both required Synergia cookies match the gateway host.

`LibrusRedirectResolver` accepts relative and absolute redirects only when the resulting URL remains on HTTPS `librus.pl` or a subdomain at port 443, without URL credentials or fragments. It permits at most ten hops.

`LibrusAuthenticationTransport` accepts trusted GET requests and the exact modeled OAuth form POST. It disables automatic redirects, uses the in-memory cookie jar, validates each redirect before following it, converts redirects to header-free GET requests, and caps response bodies at 2 MiB.

TLS-backed MockWebServer integration tests exercise the actual OkHttp transport with synthetic certificates and credentials. They verify that an OAuth POST redirect is followed as GET, a domain/path-matching session cookie is sent to the Synergia gateway, an untrusted redirect is rejected before a second request, redirect chains stop at ten hops, and oversized response bodies are rejected. Orchestration tests use synthetic responses and cookies to verify the multi-step flow, credential rejection, stale-cookie clearing, destination loop detection, and required-cookie checks. No test contacts Librus.

## Application integration

`MojaSzkolaApplication` creates an application-scoped `AppContainer`. The container lazily constructs the catalog repository and stores its cache under the app-private files directory at `protocol/catalog-cache.json`. Container creation does not contact FSC; refresh must run on a background dispatcher or worker.

## Boundaries

This client downloads and validates the protocol description and contains a testable login orchestration layer. It persists an authenticated session across app restarts and exposes the login/logout UI. Personal school data requests and upstream validation of a restored session are not implemented yet. Capability status values such as `verified-in-fsc-reference` describe FSC reference verification and do not mean the Android engine already implements those capabilities.


## Restored-session validation

The validator uses only the catalog-declared `me` GET endpoint and the existing authentication transport, so cookies remain in the app-scoped trusted cookie jar and redirects retain the existing per-hop host validation. The general credential-free `ProtocolHttpExecutor` is unchanged.

Validation outcomes are conservative:
- 2xx + `application/json` + supported collection envelope: valid session.
- HTTP 401: expired session; clear the in-memory jar and encrypted snapshot.
- HTTP 403 or any ambiguous/non-conforming response: unknown; preserve the snapshot.
- IO or HTTP 5xx: unavailable; preserve the snapshot.

The validator reads only enough structure to establish that the protected directory endpoint returned its documented collection form. It does not retain or log user records. Unit tests use synthetic responses and never contact Librus.


## Current-user profile response

`LibrusProfileRepository` uses the declared `me` endpoint and the authenticated cookie transport. The supported response shape is `{ "Me": { "Account": { ... }, "Class": { ... } | null, "Refresh": boolean | number | string, "User": { ... } } }`. `Account`, `User`, and `Class` are retained as JSON objects without guessing undocumented inner fields. HTTP 401 is unauthorized; IO/5xx are unavailable; malformed or unsupported response bodies remain unknown. Profile data is held only in memory and is not logged or persisted.


## Profile integration

After a successful login or a restored session that has been validated by the protected `me` endpoint, the Compose screen requests the current profile on `Dispatchers.IO`. `AppContainer.loadLibrusProfile()` refreshes or reuses the validated protocol catalog, builds the declared `me` request, and executes it through the same application-scoped cookie jar and bounded authentication transport. The UI displays only the optional `User.FirstName` + `User.LastName` combination and never renders raw JSON or undocumented account fields. HTTP 401 triggers local logout; unavailable and unknown outcomes preserve the saved session. The response is held in memory only; local profile caching is not implemented.


## Session cookie snapshot refresh

The in-memory `LibrusCookieJar` compares the required `DZIENNIKSID` and `SDZIENNIKSID` cookie state before and after each trusted Librus response. A change is detected by cookie identity (name, domain, path) and value, host-only flag, expiry, Secure, and HttpOnly attributes. The jar notifies its account-scoped `LibrusSessionPersistence` listener once per response, after releasing the jar monitor. The persistence service writes an encrypted snapshot only when both required cookies still match the known trusted gateway. Identical session cookies, unrelated cookies, and ordinary successful responses do not cause writes. Restoring a snapshot establishes the gateway for subsequent change-driven updates; restoring cookies itself does not trigger a write. A validation HTTP 401 still clears the session, while network, ambiguous, and HTTP 5xx validation outcomes preserve the snapshot. Module cache behavior is unchanged.


## Account logout and removal

The **Log out** action clears the selected account's cookie jar and encrypted session snapshot only. It retains the account registry entry and that account's offline module cache. **Remove account** is a separate, explicitly confirmed action that also clears the account-scoped module cache and removes the registry entry. Operations are isolated to the selected account. A fresh installation has no local account/session state and uses the ordinary Librus login flow; no session migration is required.
