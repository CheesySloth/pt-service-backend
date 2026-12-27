# ADR-0007: Database migrations and schema conventions

- **Status:** Accepted
- **Date:** 2026-11-17
- **Story:** PT-E01-S05 (SCRUM-56), PT-E01-S48 (SCRUM-261), PT-E01-S51 (SCRUM-264)

## Context
Postgres must be reproducible on every tier (dev, stable, hosted) from one source. ADR-0003 fixed
the tenancy model (shared schema, `tenant_id` everywhere) and the money and time conventions were
agreed in S51. The remaining choice is the migration tool and how the schema enforces the rules.

## Decision
- **Flyway** with plain SQL migrations (`V<n>__name.sql`), applied automatically at start-up and
  by the seed task. Forward-only: an applied migration is never edited; fixes are new migrations.
- **Rules live in the database wherever Postgres can state them** (constraints, exclusion
  constraint, composite tenant foreign keys, `CHECK` lists mirroring the OpenAPI enums) as well as
  in code, because a bug in code must not be able to corrupt data.
- **No double booking** uses an exclusion constraint on `tstzrange(starts_at, ends_at)` per tenant
  for `CONFIRMED` and `PENDING` sessions (extension `btree_gist`).
- **Tenant integrity:** tenant-owned tables reference each other through `(id, tenant_id)`
  composite keys so a row cannot reference another tenant's row.
- Conventions: UUID keys, `timestamptz` in UTC, money as `amount_minor` plus `currency`,
  `snake_case`, `updated_at` by trigger. Money and time in code: `Money` (exact minor units,
  largest-remainder splitting, jqwik properties) and `TenantTime` with an injected `Clock`.
- The default tenant is created by start-up code from `DEFAULT_TENANT_SLUG` (it must exist in every
  tier); sample data (trainer, plans, exercises) is seed-only and guarded by `SeedGuard`.

## Alternatives considered
| Option | Why it was not chosen |
| --- | --- |
| Liquibase | More capable, but XML/YAML changelogs add indirection for a small SQL-first schema. |
| Hand-run SQL scripts | Not reproducible, no history table, drift between tiers. |
| Application-only integrity | A bug or a manual fix could silently break the rules. |
| Row-level security now | Revisit later as defence in depth (ADR-0003); needs per-connection session variables and does not cover Couchbase. |

## Consequences
**Positive:** every tier is built the same way; the hardest rules (double booking, tenant
isolation) hold even if code is wrong; schema behaviour is tested against real Postgres.
**Negative:** the exclusion constraint needs `btree_gist` (a trusted extension, fine on managed
Postgres, but check on the chosen host). Composite foreign keys are verbose. Forward-only
migrations mean a bad migration is fixed by another one or a restore.
**Revisit when** a tenant needs data residency or stronger isolation, or migrations need to run as
a separate deploy step rather than at start-up.

## Related
ADR-0001, ADR-0003, ADR-0004; docs/database.md.
