# AGENTS.md: guide for AI agents and new engineers

Purpose: the single source of project rules. Tool-specific files (CLAUDE.md) point here
rather than copying it. Keep it short and correct; update it with the code.

## How we work together (read first)
This is a **training project**: the owner is learning by writing the code. Agents must **not write
or change application code (Java, TypeScript, SQL migrations, build logic) unless the owner
explicitly asks** for that specific change. Allowed without asking: documentation, ADRs, AGENTS.md
and other agent/guidance files, explanations, code review, suggestions shown in chat (describe the
approach, or show a short snippet in the reply instead of editing files), and running or inspecting
things to diagnose problems. When asked to "help" with a task, guide: explain the concept, outline
the steps, point at the files, let the owner write it, then review what they wrote. If unsure whether
something counts as code, ask.

## Keeping the architecture and walkthrough docs in sync
`docs/architecture.md` (tracked) and `learning-notes/01-codebase-walkthrough.md` (git-ignored,
local study notes) describe the code as it actually is. Agents must update them, based on the code
that exists and not on plans or memory, whenever:
- code is added, changed, moved or removed (new module content, routes, tables, adapters, config);
- the codebase is searched or read in a way that shows a doc is stale or incomplete;
- a ticket or story is completed.

Verify each statement against the source before writing it. Keep "as built" and "planned" clearly
separate in `docs/architecture.md`; move an item from planned to built only once the code exists.
If a change makes an ADR wrong, write a superseding ADR instead of editing the old one.

## Writing style for documentation and comments
All informational text written in the repository (Markdown files, code comments, Javadoc, commit
messages, PR text, ADRs, error messages and READMEs) is professional and impersonal, and addresses
any contributor rather than one individual.
- Do not address a specific person ("you", "your", "the owner", "Cameron"), and do not use phrases
  such as "so you can...", "I added..." or "we agreed in chat".
- Prefer the imperative ("Run `scripts/run.sh dev`") or a neutral subject ("The app closes the
  pool on shutdown", "Contributors run...").
- "You" is acceptable only where it is clearly universal, such as a generic instruction to the
  reader of a how-to.
- Describe what the code does and why. Do not refer to the conversation that produced it.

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
      api/             Application (entry point), HttpApi (router wiring), config/, seed/
      modules/         identity, scheduling, billing, training, content, notifications, shared
                       each: api / application / domain / infrastructure + an I<Module>Facade
    src/main/resources/db/migration/   Flyway migrations (V1__baseline.sql, ...)
  config/              env templates, checkstyle/ (naming rules)
  docs/                adr/ (decisions, read first), configuration.md, database.md, api-conventions.md
  gradle/libs.versions.toml   every dependency version
  openapi.yaml         API contract (linted in CI; served at /docs when enabled)
  docker-compose.yml   local Postgres, S3, mail, Couchbase (use scripts/stack.sh)
  scripts/             run.sh, stack.sh, reset-dev.sh, install-hooks.sh
  .githooks/           commit-msg and pre-commit (install with scripts/install-hooks.sh)
```

## Commands (run from the repo root)
- Build and test: `./gradlew build`
- Run: `scripts/run.sh dev` (or `stable`); needs `config/dev.env` copied from the example
- Test only: `./gradlew test`
- Format: `./gradlew spotlessApply`; naming rules: `./gradlew checkstyleMain checkstyleTest`
- Seed local data: `./gradlew :api:seed` (`-PseedReset=true` wipes dev first); local infra:
  `scripts/stack.sh dev up`
- Contributing rules (branches, commits, PRs): CONTRIBUTING.md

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

## Naming conventions
Enforced by Checkstyle where a tool can check it (the build fails), by review otherwise.
- Classes, records, enums: `PascalCase`. **Interfaces start with `I`** (`IUser`, `ITenantRepository`).
- Variables, fields, parameters, methods, record components: `camelCase`.
- Constants (`static final`): `SCREAMING_SNAKE_CASE`.
- **Booleans start with `is`, `has`, `can` or `should`** (`isActive`, `hasConsent`), including
  fields, parameters, record components and methods that return `boolean`.
- Packages: lowercase. Environment variables: `SCREAMING_SNAKE_CASE`.
- Database: `snake_case` tables (singular) and columns, boolean columns also `is_...`, money
  `<name>_amount_minor` plus `currency`, timestamps `timestamptz` named `..._at`.
- JSON: `camelCase` properties, `UPPER_CASE` enum values. Frontend follows the same rules (ESLint).
- Ports implemented by adapters keep the `I` name; the adapter is named for its technology
  (`ITenantRepository` / `PostgresTenantRepository`).

## Conventions
- API contract: `openapi.yaml` is the source of truth. Update it with every endpoint.
- Errors: throw `ApiException` (`shared.error`); `ProblemHandler` turns it into RFC 9457
  `application/problem+json` with `code`, `traceId`, `errors[]`. 500s never expose stack traces.
  Success: 200 GET/PUT/PATCH, 201 POST with `Location`, 204 DELETE. Details: docs/api-conventions.md.
- Database: Flyway migrations only (forward-only), never edit an applied migration. See docs/database.md.
- JSON: camelCase, UUID string ids, ISO-8601 UTC timestamps, UPPER_CASE enums.
- Money: integer minor units plus currency code, never floating point. Inject a `Clock`.
- Config: environment variables only, validated at startup (`AppConfig`). Add new variables
  to both `config/*.env.example` files and `AppConfig`.
- Collections: prefer `List` (built as an `ArrayList`) over arrays for readability. Arrays or
  varargs are acceptable where they are clearly better (for example primitive arithmetic in
  `Money`). Immutable fixed lists may use `List.of`.
- Dependencies: add versions only in `gradle/libs.versions.toml`.
- Secrets and personal data (names, emails, phone, addresses, health data) must never be
  committed or logged. Passwords are only stored as salted slow hashes.

## Testing standard
Tests must validate real application logic against real behaviour, not superficial cases
such as DTO serialisation. Prefer in-memory fakes for ports and property tests (jqwik) for
invariants such as no double booking.

## Definition of done
Builds and tests pass (`./gradlew build` runs spotless, checkstyle and tests); openapi.yaml and
docs updated; ADRs respected (write a new ADR if a decision changes); no secrets or personal
data in code or logs; the story key is in the branch name and the commit/PR title
(`feature/SCRUM-123-short-name`, `feat(scope): SCRUM-123 description`).
