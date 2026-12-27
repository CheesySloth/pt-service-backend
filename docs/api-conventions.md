# API conventions

The contract is [`openapi.yaml`](../openapi.yaml). It is linted in CI (Redocly) and served by
Swagger UI at `/docs` when `SWAGGER_UI_ENABLED=true` (dev and stable; off in hosted E1).
Every endpoint story updates it as part of its definition of done.

## Success responses (PT-E01-S08)

| Method | Status | Body |
| --- | --- | --- |
| GET | 200 | the resource or list |
| POST (creates) | 201 | the created resource, plus a `Location` header |
| PUT / PATCH | 200 | the updated resource |
| DELETE | 204 | none |

Helpers: `Responses.ok`, `Responses.created`, `Responses.noContent`.

## Failure responses

Only these statuses are used. Every failure is `application/problem+json` (RFC 9457) with the
members `type` (`about:blank`), `title`, `status`, `detail`, `instance` (the path), `code`,
`traceId` and, for validation, `errors[]` (`field`, `message`).

| Status | Meaning | Codes today |
| --- | --- | --- |
| 400 | Malformed or invalid request | `MALFORMED_REQUEST`, `VALIDATION_FAILED` (with `errors[]`) |
| 401 | Not authenticated | `UNAUTHENTICATED` |
| 403 | Authenticated but not allowed (wrong role or tenant) | `FORBIDDEN`, `TENANT_MISMATCH` |
| 404 | Not found, or not accessible to the caller | `NOT_FOUND`, `TENANT_NOT_FOUND` |
| 409 | Conflict with current state | `CONFLICT`, `SLOT_TAKEN`, `EMAIL_ALREADY_REGISTERED` |
| 429 | Rate limit or account lockout; always has `Retry-After` | `TOO_MANY_REQUESTS`, `ACCOUNT_LOCKED` |
| 500 | Unexpected server error; never a stack trace | `INTERNAL_ERROR` |

Rules:
- Handlers and use cases **throw `ApiException`** (package `shared.error`). The central
  `ProblemHandler` (`shared.api`) is the only place that writes an error response.
- Framework statuses outside the agreed set are folded in: unknown route or wrong method is 404
  `NOT_FOUND`; bad JSON, oversized body or wrong media type is 400 `MALFORMED_REQUEST`; anything
  unexpected is 500. A 405 or 413 or 415 is never returned.
- `traceId` is the `X-Request-Id` request header when it is plain (8 to 64 of `A-Za-z0-9._-`),
  otherwise a generated id. It is echoed in the `X-Request-Id` response header and appears in the
  server log next to any 500, so a reported id finds the cause.
- `detail` is shown to callers. It never contains secrets, personal data or internals.
- New code goes in `ErrorCode` (status is fixed per code) and in this table.

## Other conventions
JSON `camelCase`; ids are UUID strings; timestamps ISO-8601 UTC; money is `{amountMinor,
currency}` (GBP only); enums `UPPER_CASE`; weights in kg and heights in metres on the wire.
`/ready` returns 200 when Postgres and Couchbase answer and 503 (same body, `DOWN` entries)
when not.
