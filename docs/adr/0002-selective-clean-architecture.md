# ADR-0002: Selective clean architecture (ports and adapters where it pays)

- **Status:** Accepted
- **Date:** 2026-11-16
- **Story:** PT-E01-S44 (SCRUM-257); implemented by PT-E01-S45, S46 (SCRUM-259) and S47

## Context

Some modules hold real business rules or depend on external systems that must
be replaceable and fakeable in tests:

- **billing**: Stripe subscriptions, pro-rata upgrades, credits, refunds.
- **scheduling**: no double booking, 24-hour rules, confirm-or-pending
  bookings, availability rules.
- **calendar sync**: Google Calendar, where we must never edit events we did
  not create.

Other modules (content, settings, the exercise library) are mostly storing and
returning data. Wrapping those in full ports and adapters is ceremony with no
payoff for a solo developer.

Vert.x is asynchronous. Use cases naturally return `Future<T>`, but business
rules are easier to test and reason about as plain synchronous code.

## Decision

We apply architecture **in proportion to the module**.

**Full ports and adapters** (clean/hexagonal) for `billing`, `scheduling` and
calendar sync:
- Ports are interfaces owned by the `application` layer: `PaymentGateway`,
  `CalendarProvider`, `EmailSender`, `ObjectStorage`, and repositories.
- Adapters in `infrastructure` implement them (Stripe, Google, SES/SMTP, S3,
  Postgres, Couchbase).
- Every port has an in-memory fake for tests.
- No Stripe, Google, AWS, SMTP, JDBC or Couchbase types in `domain` or
  `application`.

**Simple handler, service, repository** for `content`, settings and the
exercise library.

Across both styles:
- **The domain is plain Java**: synchronous, no Vert.x, JDBC, Couchbase,
  Stripe or Google imports.
- **Use cases may return `Future<T>`.** The async boundary is the application
  layer, not the domain.
- Dependencies point inward only: `api` to `application` to `domain`.
  `infrastructure` implements ports and is never referenced by inner layers.
- Money and time follow one convention (a `Money` value object in minor units,
  an injected `Clock`), see PT-E01-S51.
- Rules are checked by ArchUnit (PT-E01-S47).

## Alternatives considered

| Option | Why it was not chosen |
| --- | --- |
| Full clean architecture everywhere | Too much boilerplate for CRUD-style modules. Slows a solo developer for little protection. |
| Plain layered (controller, service, repository) everywhere | The business-critical modules would end up coupled to Stripe, Google and SQL types and hard to test without real services. |
| Reactive domain (domain methods return `Future`) | Pulls Vert.x into the domain, makes rules harder to unit test and property test (jqwik), and ties business logic to the framework. |
| Hexagonal with a framework such as Spring | Not our stack; Vert.x is already chosen. |

## Consequences

**Positive**
- Billing and scheduling rules are testable in memory, quickly and deterministically, including property tests for invariants.
- Stripe, Google, email or storage can be swapped or faked without touching business rules.
- Simple modules stay small.

**Negative / trade-offs**
- Two styles in one codebase. A contributor must know which one a module uses. The module skeleton and README document this.
- Mapping between layers (DTO, domain object, row or document) adds code in the full-ports modules.
- The line between "has real business rules" and "simple" can blur. A simple module that grows rules should be promoted to the full style.

**Revisit when**
- A simple module gains real business rules or an external integration.
- A port ends up with only one possible adapter and no test value, in which case remove it.

## Related

- ADR-0001 (module structure), ADR-0003 (`PaymentGateway` is tenant-aware).
