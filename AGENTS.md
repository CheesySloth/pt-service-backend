# AGENTS.md: guide for AI agents and new engineers

Purpose: the single source of project rules. Tool-specific files (CLAUDE.md) point here
rather than copying it. Keep it short and correct; update it with the code.

## What this is
Backend for a personal-training web application: a trainer's site where clients book
sessions, follow workouts and pay by Stripe subscription. Phase 1 is one trainer; the
roadmap is a multi-trainer marketplace, so tenancy is built in from the start.

## Stack
Java 25, Vert.x 5, Gradle (Kotlin DSL, version catalog), PostgreSQL (users, auth, payment
status, scheduling), Couchbase (exercise library, workout logs), Stripe, AWS (later).

## Where things are
```
pt-service-backend/
  api/                 the one deployable (Gradle module)
    src/main/java/com/zac_fuller_fitness/
      api/             Application (entry point) and config/
      modules/         identity, scheduling, billing, training, content, notifications, shared
  config/              dev.env.example, stable.env.example
  docs/adr/            architecture decisions (read these before designing): see docs/adr/README.md
  gradle/libs.versions.toml   every dependency version
  openapi.yaml         API contract
  scripts/run.sh       run the app for dev or stable
```

## Commands (run from the repo root)
- Build and test: `./gradlew build`
- Run: `scripts/run.sh dev` (or `stable`); needs `config/dev.env` copied from the example
- Test only: `./gradlew test`

## Architecture rules (see docs/adr)
- One deployable, feature modules with strict boundaries (ADR-0001). Each module exposes
  one public facade; other modules never reach into its internals or tables.
- Layers: `api` to `application` to `domain`; `infrastructure` implements ports.
  Domain is plain Java: no Vert.x, JDBC, Couchbase, Stripe or Google imports (ADR-0002).
- Use cases may return `Future<T>`; domain code stays synchronous.
- Multi-tenancy (ADR-0003): trainer is the tenant. Tenant-scoped repository methods take a
  `TenantId`. Pass the tenant explicitly; never use ThreadLocal or statics for it.
- Environments (ADR-0004): dev and stable differ only by environment variables. Never
  branch on the environment name.

## Conventions
- API contract: `openapi.yaml` is the source of truth. Update it with every endpoint.
- Errors: RFC 9457 `application/problem+json` with `code`, `traceId`, `errors[]`.
  500s never expose stack traces. Status codes are listed in openapi.yaml.
- JSON: camelCase, UUID string ids, ISO-8601 UTC timestamps, UPPER_CASE enums.
- Money: integer minor units plus currency code, never floating point. Inject a `Clock`.
- Config: environment variables only, validated at startup (`AppConfig`). Add new variables
  to both `config/*.env.example` files and `AppConfig`.
- Dependencies: add versions only in `gradle/libs.versions.toml`.
- Secrets and personal data (names, emails, phone, addresses, health data) must never be
  committed or logged. Passwords are only stored as salted slow hashes.

## Testing standard
Tests must validate real application logic against real behaviour, not superficial cases
such as DTO serialisation. Prefer in-memory fakes for ports and property tests (jqwik) for
invariants such as no double booking.

## Definition of done
Builds and tests pass; openapi.yaml and docs updated; ADRs respected (write a new ADR if a
decision changes); no secrets or personal data in code or logs; the story key is in the
branch name and PR title (`feature/SCRUM-123-short-name`).
