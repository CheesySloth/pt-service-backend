# Architecture

The single overview of how the backend is built. The reasons behind each choice are in the
[ADRs](adr/README.md); this page shows the shape. Two views: **as built today** and **the target
at the end of phase 1** (one trainer, one tenant). Phase 1 items below are planned from the story
backlog and may change as stories are refined.

## The idea in one paragraph

One deployable Java program (a *modular monolith*, ADR-0001). Inside it, features are split into
modules (identity, scheduling, billing, training, content, notifications). Each module has four
layers (api, application, domain, infrastructure) that only depend inwards (ADR-0002), and other
modules may only use a module through its one `I<Module>Facade`. Every trainer is a *tenant*
(ADR-0003): all data carries a `tenant_id`, even though phase 1 has exactly one trainer.
Postgres holds the transactional data, Couchbase holds the exercise library and logs, S3 holds
images. Dev, stable and hosted run the same code and differ only by environment variables (ADR-0004).

## As built today

```mermaid
flowchart TB
  FE["React frontend<br/>(pt-service-frontend)"] -->|HTTP JSON| HTTP
  subgraph JVM["One Java process (api)"]
    HTTP["HttpApi router<br/>CORS, body limit, trace id,<br/>ProblemHandler (RFC 9457 errors)"]
    HTTP --> OPS["/health, /ready, /docs"]
    HTTP --> TR["TenantRoutes (GET /tenant)"]
    TR --> UC["GetCurrentTenant<br/>(use case)"]
    UC --> PORT["ITenantRepository<br/>(port)"]
    PORT -.implemented by.-> PGR["PostgresTenantRepository"]
    PGR --> POOL["PostgresPool<br/>(max 10 connections)"]
    HTTP --> READY["IReadinessCheck x2"]
    READY --> POOL
    READY --> CBR["CouchbaseReadinessCheck"]
    SHARED["shared kernel:<br/>Money, TenantTime, TenantId, error model"]
    EMPTY["identity, scheduling, billing,<br/>training, content, notifications<br/>(empty: layers + facade only)"]
  end
  POOL --> PG[("Postgres<br/>V1 + V2 schema via Flyway")]
  CBR --> CB[("Couchbase<br/>exercises (seeded)")]
  START["Application.main at start-up:<br/>config, Flyway, pool, default tenant, HTTP"] --> PG
```

What exists and works: configuration loading, migrations, the Postgres schema (all phase 1 tables),
the router with the error contract, health and readiness, Swagger UI, the money and time rules,
the seed script, and one real vertical slice (`GET /tenant`). The six feature modules are
structure only; nothing in them is implemented yet.

## Target at the end of phase 1 (one tenant)

```mermaid
flowchart TB
  subgraph Clients
    WEB["React website"]
  end
  WEB --> API
  subgraph Backend["pt-service-backend (one process)"]
    API["HttpApi + tenant resolution<br/>(default tenant from DEFAULT_TENANT_SLUG)"]
    API --> ID["identity<br/>register, login, JWT,<br/>2FA, consent"]
    API --> SC["scheduling<br/>availability, booking,<br/>cancellation rules"]
    API --> BI["billing<br/>plans, subscriptions,<br/>pay per session, credits"]
    API --> TRN["training<br/>sessions with ordered workouts,<br/>progress"]
    API --> CO["content<br/>exercise library, images"]
    API --> NO["notifications<br/>email reminders and receipts"]
    SC -. facade .-> BI
    SC -. facade .-> NO
    BI -. facade .-> NO
    TRN -. facade .-> CO
    ID -. facade .-> NO
  end
  ID --> PG[("Postgres")]
  SC --> PG
  BI --> PG
  TRN --> PG
  TRN --> CB[("Couchbase")]
  CO --> CB
  CO --> S3[("S3 images")]
  BI --> STRIPE["Stripe"]
  SC --> GCAL["Google Calendar"]
  NO --> SMTP["SMTP provider"]
```

Dotted arrows are calls through a facade, never into another module's internals or tables.

| Concern | Phase 1 answer |
| --- | --- |
| Tenancy | One tenant (the trainer). The slug comes from `DEFAULT_TENANT_SLUG`. Every table and Couchbase key already carries the tenant, so phase 2 only changes how the tenant is resolved (subdomain, story S49) |
| Auth | Account plus per-tenant membership; short-lived tokens carrying the tenant and role |
| Money | Stripe handles cards; we store state and amounts in pence (`Money`) |
| Time | Stored in UTC, shown and ruled in the trainer's time zone (`TenantTime`) |
| Data split | Postgres: users, bookings, payments. Couchbase: exercises and workout logs. S3: images |
| Boundaries | ArchUnit tests fail the build if a module reaches into another (story S47) |
| Environments | Same image everywhere; only environment variables differ |

## Beyond phase 1 (not built, kept possible)

Phase 2 adds many trainers: tenant resolved from the subdomain, Stripe Connect per trainer, a
marketplace view. Later phases may split heavy modules (video, AI, messaging) into their own
services by replacing a facade with a network client (ADR-0001, ADR-0005).

## Where things live

| Looking for | Go to |
| --- | --- |
| Why we chose X | [docs/adr](adr/README.md) |
| Table design and rules | [database.md](database.md) |
| Error format and API rules | [api-conventions.md](api-conventions.md) |
| Every environment variable | [configuration.md](configuration.md) |
| The API contract | `openapi.yaml` (also at `/docs` when running) |
| Rules for people and agents | `AGENTS.md`, `CONTRIBUTING.md` |
