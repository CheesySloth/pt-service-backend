# Architecture Decision Records

An ADR is a short document that records one significant architecture
decision: what we chose, why, and what it costs us. They are kept in git next
to the code so decisions can be checked later and are never lost in chat.

## Index

| ADR | Title | Status |
| --- | --- | --- |
| [0001](0001-modular-monolith.md) | Modular monolith with strict module boundaries | Accepted |
| [0002](0002-selective-clean-architecture.md) | Selective clean architecture | Accepted |
| [0003](0003-multi-tenancy.md) | Multi-tenancy: trainer as tenant, shared schema, subdomain resolution | Accepted |
| [0004](0004-environments.md) | Environments: dev, stable and hosted E1 | Accepted |
| [0005](0005-kubernetes-deferred.md) | Kubernetes deferred, with triggers to revisit | Accepted |
| [0006](0006-engineering-conventions.md) | Engineering conventions: naming, commits, branching, formatting | Accepted |
| [0007](0007-database-migrations-and-schema-conventions.md) | Database migrations and schema conventions | Accepted |

## How to write one

1. Copy [0000-template.md](0000-template.md) to `NNNN-short-title.md` using the next number.
2. Fill in Context, Decision, Alternatives considered and Consequences.
3. Set the status and link the story key.
4. Add it to the index above and open a pull request.

ADRs are **immutable once accepted**. To change a decision, write a new ADR
that supersedes the old one and update the old one's status to
`Superseded by ADR-NNNN`. Do not rewrite history.
