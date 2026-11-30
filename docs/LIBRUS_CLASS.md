# Current class metadata

The FSC protocol catalog declares the authenticated Gateway API 2.0 endpoint
`GET /Classes` as endpoint ID `class`. An independent Gateway API 2.0
OpenAPI description identifies this as the current class metadata operation
(`getClass`) and defines a response envelope containing `Class`, `Resources`
and `Url`.

The schema for `Class` is an open JSON object with no documented properties.
The Android repository therefore validates and retains only the `Class`
object in memory. It does not guess a display-name field, infer the class name
from an identifier, or expose raw JSON in the UI.

The request uses the existing authenticated transport and app-scoped cookie
jar. HTTP 401 is unauthorized; HTTP 403 and unsupported responses remain
unknown; IO and 5xx failures are unavailable. No personal response is logged
or persisted. Tests use synthetic responses and do not contact Librus.

References:
- https://github.com/andrewkoltsov/librus-sdk/blob/master/openapi/gateway_api_20_openapi.json
- https://github.com/andrewkoltsov/librus-sdk/blob/master/src/sdk/synergia/SynergiaApiClient.ts
