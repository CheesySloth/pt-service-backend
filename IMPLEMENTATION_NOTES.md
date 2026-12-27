# Implementation notes: setup stories S01 to S12, S45, S48, S51

Record of what each ticket does, what came out of it, and the decisions made (work done 2026-11-17
and 2026-11-18). The same detail is in the "Notes" column of `User Stories.xlsx`. Jira and the
spreadsheet match this status. For the current shape of the code see
[docs/architecture.md](docs/architecture.md).

## Status at a glance

| Story | Jira | Does | Outcome |
| --- | --- | --- | --- |
| S01 Backend skeleton | SCRUM-52 | One shared structure and the core libraries | **Completed** |
| S02 Frontend skeleton | SCRUM-53 | React app structure, tokens, env config, tooling | **Completed** (TypeScript repo content) |
| S12 Repo hygiene | SCRUM-62 | Ignore files, linters, hooks, templates, CI, secret scanning | **Completed**, 3 manual steps below |
| S45 Module skeleton | SCRUM-258 | Feature modules, layers, facades, end-to-end slice | **Completed** |
| S04 Config and secrets | SCRUM-55 | Env-var config, fail-fast validation | Already completed; re-checked |
| S03 Local environment and seed | SCRUM-54 | One-command local infra and seed data | **In progress**: built, Docker Couchbase never run |
| S32 Environment model | SCRUM-44 | dev, stable and hosted differ only by variables | Already completed; re-checked |
| S48 Tenant model | SCRUM-261 | Tenancy in the data model from day one | **Completed** (see scope notes) |
| S05 Postgres schema | SCRUM-56 | Versioned, reproducible schema | **Completed** |
| S51 Money and time | SCRUM-264 | Exact money, UTC time, injected clock | **Completed** |
| S07 OpenAPI baseline | SCRUM-57 | Spec as source of truth, Swagger UI, CI lint | **Completed** |
| S08 Error contract | SCRUM-58 | One error body and agreed status codes | **Completed** |
| S09 (naming) | SCRUM-59 | Naming conventions | **Completed** (last open criterion) |

## Design decisions from the project owner
- Frontend language: **TypeScript**.
- Commits: **Conventional Commits plus story key**, e.g. `feat(billing): SCRUM-123 add checkout session`.
- Branching: **trunk-based** (`main` plus short-lived `feature/SCRUM-123-name`, squash PRs).
- Naming: classes PascalCase, interfaces `I`-prefixed, variables and functions camelCase,
  constants SCREAMING_SNAKE_CASE, booleans start with `is/has/can/should`. Enforced by Checkstyle
  (build fails) and ESLint. Existing code was renamed to comply (`seedAllowed` became `isSeedAllowed`).
- Each session has an ordered list of workouts (see the 2026-11-18 update).

## Implementation decisions (open to change)
- **Flyway** for migrations, forward-only, run at start-up (ADR-0007).
- **Rules live in the database too**: an exclusion constraint stops double booking; composite
  `(id, tenant_id)` foreign keys stop a row pointing at another tenant's row.
- **Errors**: framework statuses are folded into the agreed set (404/405 become 404, bad JSON or
  oversized body become 400) so clients only see documented codes.
- The error model sits in its own framework-free package (`shared.error`) so use cases can throw it
  without depending on the HTTP layer.
- Pro-rata rounds half-up and returns the remainder, so totals never drift.
- **Local Docker stack** uses offset ports (dev Postgres 5433, stable 5434) so it never clashes with
  a native Postgres on 5432. Couchbase cannot be moved off its default ports, so one container
  (or a native install) serves both tiers with a bucket each.
- S3 mock: Adobe S3Mock; mail catcher: Mailpit.
- Spotless (google-java-format) and Checkstyle in the Gradle build; Prettier and typed ESLint in the frontend.
- Frontend targets Node 22 LTS; Node 20.11 works but prints engine warnings.
- Two new ADRs: 0006 (engineering conventions) and 0007 (migrations and schema conventions).

## What was built, per ticket

**S01.** Gradle 9.1 build with every version pinned in `gradle/libs.versions.toml`. The Couchbase SDK,
Flyway, Postgres JDBC, logback, jqwik, Mockito and Testcontainers were added to the existing Vert.x
libraries. The app loads validated config, runs migrations, ensures the default tenant and serves HTTP.
A fat-jar bug (Flyway could not find its plugins because service files were not merged) is fixed.

**S02.** `pt-service-frontend`: React 19, Vite, Redux Toolkit with RTK Query, React Router, Sass.
Design tokens as CSS variables plus a base layout; `VITE_API_BASE_URL` validated at start-up; an example
`tenant` feature calling `GET /tenant`; 8 tests; `npm run check` and `npm run build` pass.

**S12.** Both repos: `.gitignore` (the frontend one was a Gradle template), `.gitattributes`,
`.editorconfig`, formatters, hooks in `.githooks`, PR and issue templates, CODEOWNERS, Dependabot, a CI
workflow, gitleaks config and `CONTRIBUTING.md`.

**S45.** Seven modules with four layers each and one `I<Module>Facade`; the shared kernel holds the real
code. `GET /tenant` is the end-to-end slice (route, use case, port, Postgres adapter). The README has the diagram.

**S04 and S32.** Re-checked. `SWAGGER_UI_ENABLED` and slug validation for `DEFAULT_TENANT_SLUG` were added.

**S03.** `docker-compose.yml`, `scripts/stack.sh`, `scripts/reset-dev.sh`, a Couchbase init script and a Java
seed task (`./gradlew :api:seed`) that creates the default tenant name, trainer account (hashed password),
three plans, the pay-per-session price and 10 sample exercises. `-PseedReset=true` wipes and rebuilds.

**S48 and S05.** `V1__baseline.sql`: tenant, account, tenant_membership, plan, tenant_pricing, subscription,
payment, availability_rule, training_session, credit_ledger_entry, consent_record, google_connection.
ERD and rules in `docs/database.md`.

**S51.** `Money` (exact minor units, split, allocate, pro-rata) and `TenantTime` (UTC storage, tenant
time zone for display and rules). jqwik properties show that totals never gain or lose a penny.

**S07 and S08.** `openapi.yaml` lints clean with Redocly; Swagger UI at `/docs` (off in hosted). `ProblemHandler`
produces RFC 9457 errors everywhere; documented in `docs/api-conventions.md`.

## What was verified, and what was not
Verified:
- `./gradlew build` passes (spotless, checkstyle, unit tests; schema tests skipped without Docker).
- All schema tests pass against a real Postgres 17 (Testcontainers and a throwaway instance).
- The fat jar ran against real Postgres: `/health`, `/tenant`, `/docs`, 404 problem body, migrations, default tenant.
- `/ready` reports 503 with Couchbase DOWN when Couchbase is not running (this exposed a bug: the SDK
  ping returns normally even when nothing is reachable, now fixed).
- The seed ran twice (idempotent), plus a reset, against native Postgres and Couchbase; the seed guard
  refuses when `SEED_ALLOWED` is false.
- Frontend: typecheck, lint (the naming rules catch violations), tests, build, dev server, CORS from
  `http://localhost:5173`.
- OpenAPI lint passes; the commit-msg hook accepts and blocks the right messages; compose files validate.
- The Docker dev stack (Postgres, S3Mock, Mailpit) started and worked.

Not verified:
- The Docker Couchbase container and its init script (native Couchbase was used instead).
- CI workflows have never run (nothing is pushed to GitHub).

## Outstanding manual steps
1. Run `scripts/install-hooks.sh` in the backend (the frontend installs its hooks through `npm install`;
   its commits must match the commit convention).
2. Enable **Secret scanning** and **Push protection** for both GitHub repos (Settings, Code security).
3. Add `SWAGGER_UI_ENABLED=true` to `config/stable.env` when it is created (already in `config/dev.env`).
4. Create the `pt_stable` role and database when the stable tier is needed.
5. Close `User Stories.xlsx` in Excel without saving and reopen it if it was open during editing; the
   saved copy on disk is the updated one.
6. Push to GitHub so CI runs. Nothing is committed in either repo; the only staged change is the
   `.editorconfig` move.
7. Optionally mark SCRUM-54 (S03) Completed once the Docker Couchbase path is tested or judged unnecessary.

## Scope notes and limits
- S48 criteria 4 and 6 (tenant-scoped repository methods take `TenantId`; trainers see only their tenant's
  memberships) apply to repositories that do not exist yet. The `TenantId` type is in place; ArchUnit (S47)
  and the isolation tests (S50) enforce and prove them. S48 can be treated as In progress until then.
- S45 boundaries are by structure and review; ArchUnit enforcement is S47.
- The boolean naming rule checks the primitive `boolean`; the wrapper `Boolean` is left to review.
- Couchbase document shapes in the seed are provisional until S28.
- S10 (documentation) and S11 (`.agents/` guidance) remain open.

## Update 2026-11-18
- **Ordered workouts per session:** migration `V2__session_workouts.sql` (`session_workout` with a
  deferrable `(session_id, position)` key). OpenAPI: `Session.workouts` is ordered, `CreateSessionRequest.workoutIds`,
  templates hold `workoutIds`, new `SetSessionWorkoutsRequest`. Tested on real Postgres.
- **Local databases:** role and database `pt_dev` created on the local Postgres server (password from
  `config/dev.env`). `pt_stable` is not created yet.
- **Seed** run against native Postgres and Couchbase; reset also tested.
- **Docker dev stack** tested, then stopped to save memory. A wrong S3Mock tag was fixed.
- Fixes: scripts no longer `source` the env file (a password containing a quote broke it); `/ready` no
  longer reports Couchbase DOWN on the first call after start-up.
- **Working agreements added:** AGENTS.md now records that application code is written by the project
  owner (training project), that `docs/architecture.md` and the walkthrough are kept in sync with the
  code, and the impersonal documentation style.
