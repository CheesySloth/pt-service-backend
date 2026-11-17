# ADR-0001: Modular monolith with strict module boundaries

- **Status:** Accepted
- **Date:** 2026-11-16
- **Story:** PT-E01-S44 (SCRUM-257); implemented by PT-E01-S45 (SCRUM-258) and PT-E01-S47 (SCRUM-260)

## Context

Phase 1 is one trainer's website. Phase 2 turns that into a marketplace where
users choose between trainers and subscribe. Phase 3 is potentially
multi-region. The backend (Java 25, Vert.x 5) is built and operated by one
developer. It covers identity, scheduling, billing (Stripe), training content,
notifications and calendar sync (Google), backed by PostgreSQL, Couchbase and
S3.

The requirements also list later features: iOS and Android apps, in-app
messaging, video streaming and calling, AI workout and meal tools, and a
possible admin role. Several of these (video, AI, messaging) have very
different load and runtime profiles from the core booking and billing code,
so they are the most likely modules to be extracted one day. The API must also
serve mobile clients, not just the website.

Splitting into services early would add network calls, distributed
transactions, per-service deployment and cross-service observability. A solo
developer cannot afford that before the product has proven it needs it. But
one unstructured codebase would make the later marketplace expensive to reach.

## Decision

We will build **one deployable** (a single Vert.x application and one image),
organised as **feature modules** with enforced boundaries:

- Modules: `identity`, `scheduling`, `billing`, `training`, `content`,
  `notifications`, plus `shared` (tenant context, error model, config).
- Package-by-feature. Inside a module the layers are `api`, `application`,
  `domain` and `infrastructure`.
- Each module exposes **one public facade**. Other modules call only that
  facade, never its internals or its database tables or collections.
- No cyclic dependencies between modules.
- The rules are enforced by ArchUnit tests that fail the build (PT-E01-S47),
  not by convention alone.

A module can later be extracted to its own service by replacing its facade
with a network client. No caller changes.

## Alternatives considered

| Option | Why it was not chosen |
| --- | --- |
| Microservices from day one | Distributed-system cost (messaging, sagas, deployment, tracing) with no scaling or team need yet, for a solo developer. |
| Unstructured monolith (layer-by-layer packages) | Fastest at first, but coupling would grow unseen and make extraction or the marketplace move a rewrite. |
| Multi-module Gradle build, one module per feature | Stronger compile-time isolation, but more build complexity now. ArchUnit gives most of the benefit. Can be adopted later without changing this decision. |
| Serverless functions | Poor fit for Vert.x's long-lived event loop, plus cold starts and a scattered deployment model. |

## Consequences

**Positive**
- One build, one deploy, one process to debug. In-process calls are cheap and transactional where needed.
- Boundaries are real, so extracting a service later is a facade swap, not an untangling.
- Fits the local-first E0/E1 model (ADR-0004) with a single image.

**Negative / trade-offs**
- Discipline is needed. The boundaries exist only as long as the ArchUnit rules are kept green and meaningful.
- One deployable means one scaling unit and one failure domain. A bug in any module can take the whole app down.
- Each module owns its data. Cross-module reads go through facades, which sometimes means extra code instead of an easy SQL join.

**Revisit when**
- One module needs to scale or deploy independently of the rest (for example video streaming, AI features or messaging).
- A separate team or a regulatory boundary needs to own a module.
- See also the triggers in ADR-0005.

## Related

- ADR-0002 (layering inside modules), ADR-0003 (tenancy lives in `shared`), ADR-0005.
- Roadmap context in PT-E01-S44.
