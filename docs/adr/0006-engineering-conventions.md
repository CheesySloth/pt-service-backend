# ADR-0006: Engineering conventions: naming, commits, branching, formatting

- **Status:** Accepted
- **Date:** 2026-11-17
- **Story:** PT-E01-S09 (naming) and PT-E01-S12 (repository hygiene)

## Context
One developer builds both repositories, with AI assistance. Consistency has to come from rules a
tool can check, not from memory. The naming rules came from the project requirements; the branching and commit
conventions were agreed when S12 was built.

## Decision
- **Naming:** `PascalCase` classes and types; `camelCase` variables, methods and parameters;
  `SCREAMING_SNAKE_CASE` constants; booleans start with `is`, `has`, `can` or `should`; **interfaces
  start with `I`** (`IUser`). Database `snake_case`. Enforced by Checkstyle (Java) and
  `@typescript-eslint/naming-convention` (frontend). The boolean rule is a regex check on the
  `boolean` keyword, so the wrapper `Boolean` is not covered and is left to review.
- **Formatting:** google-java-format through Spotless (Java), Prettier (frontend). `spotlessCheck`
  is part of `./gradlew build`.
- **Branching:** trunk-based. `main` is always releasable; short-lived `feature/SCRUM-123-name`
  branches merged by squash PR. No `develop` branch.
- **Commits and PR titles:** Conventional Commits plus the Jira key:
  `feat(billing): SCRUM-123 add checkout session`. Only `chore(deps)`, merges and reverts may omit
  the key. Checked by a `commit-msg` hook; hooks are versioned in `.githooks` and installed with
  `scripts/install-hooks.sh` (backend) or `npm install` (frontend).
- **Automation:** CODEOWNERS, PR and issue templates, Dependabot, gitleaks (hook and CI), and a CI
  workflow in each repository.

## Alternatives considered
| Option | Why it was not chosen |
| --- | --- |
| Standard Java interface names (no `I` prefix) | The owner prefers the `I` prefix to see at a glance that a type is a contract. It is a common convention in other ecosystems and costs nothing here. |
| GitFlow (`develop` plus release branches) | Overhead for one developer, and dev/stable promotion already gives a release gate (ADR-0004). |
| Story key only in commits | Loses type and scope, so no changelog or breaking-change signal. |
| pre-commit (Python) or Husky | Extra runtime to install. Plain git hooks need nothing beyond git and the build tool. |

## Consequences
**Positive:** rules are executable, new contributors and agents get immediate feedback, history
is searchable by story.
**Negative:** the `I` prefix is unusual for Java and some library interfaces we implement keep their
own names. Hooks can be bypassed with `--no-verify`, so CI repeats every check. Secret scanning
as a GitHub repository setting cannot be turned on from code and is a manual step.
**Revisit when** a second contributor joins (CODEOWNERS and required reviews) or the build gets
slow enough that the pre-commit hook should check only changed files.

## Related
ADR-0001 to ADR-0004, AGENTS.md, CONTRIBUTING.md.
