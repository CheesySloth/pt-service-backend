# ADR-0004: Environments: dev, stable and hosted E1

- **Status:** Accepted
- **Date:** 2026-11-16
- **Story:** PT-E01-S44 (SCRUM-257); amends PT-E01-S32 (SCRUM-44); implemented by PT-E01-S41 (SCRUM-254), S42 (SCRUM-255), S43 (SCRUM-256)

## Context

Development is local-first. The target host for production is AWS (probably
App Runner), but hosting is not decided yet. The earlier model had two tiers:
E0 (local) and E1 (hosted).

Working on a feature branch with hot reload and disposable data is a very
different need from having a known-good version running that can be relied on.
A single local tier mixes the two, so a half-finished change can break the
only working copy.

Local infrastructure is Docker Compose (Postgres, Couchbase Server, a
local S3-compatible service, a mail catcher). Moving to hosting should be a
matter of setting environment variables.

## Decision

Three tiers, all using the **same configuration mechanism** (environment
variables):

| Tier | Where | What runs | Data |
| --- | --- | --- | --- |
| **Dev** (sandbox) | Local | Working tree on a feature branch, hot reload | Disposable volumes, one-command reset from migrations plus seed |
| **Stable** | Local | Only CI-built images promoted after the regression gate (`STABLE_TAG`) | Own named volumes and ports |
| **Hosted E1** | AWS (later) | The same image as stable, with E1 variable values | Managed or unmanaged hosted databases, S3, SES |

Rules:
- E0 (local) is the default and E1 differs only by variable values.
- **No code branches on environment name.** Behaviour differs through configuration only.
- One documented variable list (database, Couchbase, S3, Stripe, Google, email, JWT keys, CORS origins, base URLs) with an E0 value and an E1 placeholder. The configuration is validated at startup and the app fails fast on missing values.
- Secrets are never committed. Locally they come from an uncommitted `.env`. In E1 they come from the AWS secret store, injected as variables.
- Dev and stable run side by side with their own Compose project names, ports and volumes (no clashes).
- Promotion path: merge to `main`, CI builds a tagged image (commit SHA) and pushes it to the registry (GitHub Container Registry first, ECR for E1). The regression suite runs against the candidate and only a pass promotes it to stable. Migrations are forward-only, and the rollback runbook covers code and data.
- Seed and test-only tooling refuses to run when E1 variables are set.

## Alternatives considered

| Option | Why it was not chosen |
| --- | --- |
| Two tiers only (local and hosted) | A broken feature branch would take down the only working copy. No known-good version to compare against. |
| Environment-name flags in code (`if (env == "prod")`) | Hides differences, makes E1 behaviour untestable locally, and invites bugs that only appear after deploy. |
| Hosted dev, staging and prod from the start | Real cost and operations burden before the product needs hosting, and against the local-first rule. |
| Separate Docker image per environment | Defeats "promote the tested artefact". The same image must run in stable and E1. |

## Consequences

**Positive**
- Moving to hosting is mostly setting E1 variables.
- A tested, known-good version always exists locally, with a rollback path.
- The regression gate sits between merge and stable.

**Negative / trade-offs**
- Three tiers are more to maintain: two Compose files, promote and rollback scripts, a release process.
- Stable is only as good as the regression suite.
- Local disk and RAM must hold two stacks (Postgres, Couchbase and others) at once.
- E1 cannot be fully proven until it exists. Running an E1-style variable file against local containers is the closest check.

**Revisit when**
- Hosting is chosen and E1 is set up (add a hosted staging tier if one tier is not enough).
- A second developer joins and shared environments are needed.
- Local resource use of dev plus stable becomes a problem.

## Related

- ADR-0005 (how E1 will run).
- PT-E01-S03 (local stack), S04 (configuration), S13 (CI), S14 (AWS infrastructure as code), S23 (image build).
