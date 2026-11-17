# ADR-0003: Multi-tenancy: trainer as tenant, shared schema, subdomain resolution

- **Status:** Accepted
- **Date:** 2026-11-16
- **Story:** PT-E01-S44 (SCRUM-257); implemented by PT-E01-S48 (SCRUM-261), S49 (SCRUM-262) and S50 (SCRUM-263)

## Context

The site starts with one trainer, but the roadmap makes it a marketplace
where users choose between trainers and subscribe. Adding a tenant column
later would mean touching every table, query, constraint and test.

A client may want to train with more than one trainer using the same email. A
person should have one login, but a separate relationship (role, profile data)
with each trainer.

Vert.x event-loop threads are shared across requests, so request-scoped state
cannot be held in a `ThreadLocal` or a static holder.

Trainer data and client personal data are sensitive (PII, UK GDPR). One
trainer must never see another's clients.

## Decision

- **The trainer is the tenant.**
- **Shared database, shared schema, discriminator column.** Every
  tenant-owned Postgres table has `tenant_id UUID NOT NULL` with a foreign key
  and tenant-scoped unique constraints. Couchbase documents carry `tenantId`
  as a field and in the key prefix.
- **Identity model:** a global `account` (email, credentials, 2FA settings)
  plus a per-tenant `tenant_membership` (account, tenant, role, client profile
  data). The `tenant` table holds slug, display name, status, time zone,
  currency and a nullable `stripe_account_id`.
- **Subdomain resolution:** a Vert.x router handler resolves the tenant from
  the host (`{slug}.domain`). In the single-trainer phase it falls back to a
  default tenant from an environment variable (`DEFAULT_TENANT_SLUG`). An
  unknown tenant returns 404 in the standard error format.
- **Explicit propagation:** the tenant id is stored on the request context and
  passed explicitly into use cases. Tenant-scoped repository methods take a
  `TenantId` parameter. No `ThreadLocal`, no static holder. ArchUnit enforces
  the `TenantId` rule.
- **Tokens:** JWTs carry the tenant and membership role. A token issued for
  another tenant is rejected with 403.
- **Visibility:** a trainer sees only memberships in their own tenant.
- **Billing readiness:** `PaymentGateway` takes the tenant's
  `stripe_account_id` (null now, used later for Stripe Connect).
- Roles live on the membership (client, trainer). The future platform-level
  admin role in the requirements (see all accounts, assign roles) sits above
  tenants and is out of scope here. It will need its own decision on
  cross-tenant access.
- Tenant resolution and token claims are transport-neutral, so the planned
  mobile apps can use the same API (for example by sending the tenant
  explicitly, since they have no subdomain).
- A single default tenant is seeded. Isolation is proven by dedicated tests
  (PT-E01-S50).

## Alternatives considered

| Option | Why it was not chosen |
| --- | --- |
| No tenancy until phase 2 | Retrofitting touches every query, constraint, test and document key. Cheap now, expensive later. |
| Schema per tenant | Harder migrations (run per schema), connection and tooling complexity, little benefit at expected tenant counts. |
| Database per tenant | Strongest isolation but heavy operations cost, hard for a solo developer, and wasteful for many small trainers. |
| Path-based resolution (`/t/slug/...`) | Simple, but subdomains give cleaner per-trainer branding and cookie separation, and match the marketplace model. |
| Account per tenant (no global account) | Same person would need separate logins per trainer. A global account plus membership matches how users will behave. |
| `ThreadLocal` tenant context | Unsafe on shared event-loop threads, so it can leak a tenant across requests. |
| Postgres row-level security as the main control | Valuable defence in depth, and a candidate later, but depends on setting session variables per connection and does not cover Couchbase. Explicit `TenantId` parameters work for both stores. |

## Consequences

**Positive**
- Adding a second trainer is configuration and data, not a schema rewrite.
- One account can hold memberships with several trainers.
- Isolation rules are visible in code (`TenantId` parameters) and checked by tests and ArchUnit.

**Negative / trade-offs**
- Every query and test carries `tenant_id`. Forgetting it is the main risk, hence the ArchUnit rule and isolation tests.
- A shared schema means a bug can leak data across tenants. There is no database-level wall.
- A noisy tenant can affect others (shared resources).
- Subdomains need wildcard DNS and certificates in E1, and a host-aware local setup.
- Field-level encryption of PII (PT-E01-S16) means encrypted fields cannot be filtered or sorted in the database. Search uses a keyed blind index or in-memory filtering.

**Revisit when**
- A tenant needs stronger isolation (regulatory, data residency in phase 3, or a large enterprise customer).
- Add Postgres row-level security as defence in depth.
- Tenant count or load makes shared tables a performance problem.

## Related

- ADR-0001 (tenant context lives in the `shared` module).
- Amends PT-E01-S05 (Postgres baseline) and PT-E01-S28 (Couchbase model).
- Configuration: PT-E01-S04.
