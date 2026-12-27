# Contributing

One developer today, but the rules are written down so they hold for the next one (and for AI
agents, see [AGENTS.md](AGENTS.md)).

## One-time setup
```bash
scripts/install-hooks.sh     # points git at .githooks (commit-msg and pre-commit)
brew install gitleaks        # optional: local secret scan (CI always runs it)
```

## Branching: trunk-based
- `main` is always releasable. Nothing is committed to it directly.
- Work on a short-lived branch named `feature/SCRUM-123-short-name`
  (`fix/SCRUM-123-...` for bugs, `chore/...` and `docs/...` for the rest). Merge by pull request
  within a few days; delete the branch after.
- Branches are squash-merged, so the PR title becomes the commit on `main`.
- Promotion (dev, stable, hosted) is by building from `main`; see
  [ADR-0004](docs/adr/0004-environments.md). There is no `develop` branch.

## Commit and PR title convention
[Conventional Commits](https://www.conventionalcommits.org/) plus the Jira story key:

```
<type>(<scope>): SCRUM-123 short description
feat(billing): SCRUM-123 add checkout session
fix(scheduling): SCRUM-141 stop double booking across midnight
```

- Types: `feat fix docs refactor test chore build ci perf revert`.
- Scope is the module or area: `identity scheduling billing training content notifications shared
  api build docs`.
- The story key is mandatory, except for `chore(deps): ...` dependency updates, merges and reverts.
- Breaking API changes add `!` after the scope, for example `feat(identity)!: SCRUM-12 ...`.
- The `commit-msg` hook checks this locally; the PR title follows the same format.

## Before opening a PR
```bash
./gradlew spotlessApply      # format
./gradlew build              # compile, spotless, checkstyle (naming rules), tests
```
CI also lints `openapi.yaml` (Redocly) and scans for secrets (gitleaks). The pull request template
lists the definition of done.

## Pull requests and reviews
- Use the PR template. Link the story. Say how it was tested.
- `CODEOWNERS` requests review automatically. Every endpoint change updates `openapi.yaml`.
- Dependency updates arrive as Dependabot PRs titled `chore(deps): ...`; versions are only ever
  changed in `gradle/libs.versions.toml`.

## Secrets
Never commit secrets or personal data. `config/*.env` and `.env` are git-ignored; the `.example`
files hold dummy values only. Enable **Secret scanning** and **Push protection** for the repository
under GitHub Settings, Code security (a repository setting, not something the code can turn on).
