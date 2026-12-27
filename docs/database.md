# Database

Postgres holds users, auth, payment status and scheduling only (ADR-0001). Couchbase holds the
exercise library and workout logs (data model story PT-E01-S28). The schema is created by
Flyway from [`api/src/main/resources/db/migration`](../api/src/main/resources/db/migration);
the app applies pending migrations at start-up, and `./gradlew :api:seed` does too.

## ERD (V1 baseline, V2 adds session_workout)

```mermaid
erDiagram
  tenant ||--o{ tenant_membership : has
  account ||--o{ tenant_membership : "logs in as"
  tenant ||--o{ plan : offers
  tenant ||--|| tenant_pricing : prices
  tenant_membership ||--o{ subscription : holds
  plan ||--o{ subscription : "is subscribed to"
  subscription ||--o{ payment : "is paid by"
  tenant_membership ||--o{ training_session : books
  tenant_membership ||--o{ credit_ledger_entry : earns
  training_session ||--o{ credit_ledger_entry : "spends on"
  training_session ||--o{ session_workout : "lists, in order"
  tenant ||--o{ availability_rule : sets
  account ||--o{ consent_record : records
  tenant_membership ||--o| google_connection : connects

  tenant { uuid id PK "slug unique" }
  account { uuid id PK "email unique (case-insensitive)" }
  tenant_membership { uuid id PK "unique (tenant_id, account_id)" }
  training_session { uuid id PK "no overlapping active sessions per tenant" }
```
(Every table except `account` carries `tenant_id UUID NOT NULL`; `tenant` is itself the tenant.)

| Table | Holds |
| --- | --- |
| `tenant` | A trainer's site: slug, display name, status, time zone, currency, nullable `stripe_account_id` |
| `account` | Global login: email, password hash, 2FA settings, lockout counters |
| `tenant_membership` | An account's role (`CLIENT` or `TRAINER`) and profile with one trainer |
| `plan`, `tenant_pricing` | Subscription plans and the pay-per-session price |
| `subscription`, `payment` | Stripe subscription state and payment status |
| `availability_rule` | Trainer availability (wall-clock in the tenant's time zone) |
| `training_session` | A booked session |
| `session_workout` | The ordered list of workouts for a session (`position` 1, 2, 3...); the workouts themselves live in Couchbase |
| `credit_ledger_entry` | Append-only credit ledger |
| `consent_record` | Append-only consent history |
| `google_connection` | Google Calendar link per membership |

## Conventions (ADR-0007)
- UUID primary keys (`gen_random_uuid()`), `timestamptz` stored as UTC, no naive timestamps.
- Money is `..._amount_minor BIGINT` plus `currency CHAR(3)` (GBP only for now).
- Every tenant-owned table has `tenant_id UUID NOT NULL REFERENCES tenant`. Cross-table links use
  composite foreign keys `(x_id, tenant_id)` so a row can never point at another tenant's row.
- Uniqueness is tenant-scoped (for example plan name per tenant).
- `snake_case`, singular table names, booleans start with `is_`, enums stored as `TEXT` with a
  `CHECK` list that mirrors the OpenAPI enum.
- `updated_at` is maintained by a trigger.

## Business rules the schema enforces
- **No double booking:** an exclusion constraint on `training_session` rejects two `CONFIRMED` or
  `PENDING` sessions whose time ranges overlap in the same tenant. Back-to-back sessions and
  cancelled or rejected ones are fine. (Needs the `btree_gist` extension, created by the migration;
  it is a trusted extension, so the database owner role can create it.)
- A session's workouts keep their order: `session_workout.position` is unique per session, and the key is deferrable so a reorder (swap two workouts) works in one transaction.
- One live subscription per client per trainer.
- Credit ledger signs: `EARNED`/`REVERSED` positive, `SPENT`/`EXPIRED` negative.
- Stripe ids are unique per tenant, which makes webhook handling idempotent.

## Changing the schema
Add `V<next>__description.sql`. **Never edit an applied migration**; migrations are forward-only
(rollback is a new migration or a restore, see the rollback runbook story). `PostgresSchemaTest`
runs every migration against real Postgres (Testcontainers) and checks the rules above; it is
skipped when Docker is not running and always runs in CI.

## Couchbase
Documents carry `tenantId` as a field and in the key: `tenant::<tenantId>::<type>::<id>`. The seed
task writes sample exercises with that key shape; the real model is PT-E01-S28.
