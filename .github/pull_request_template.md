## Story
<!-- Jira key, e.g. SCRUM-123. The PR title must be: type(scope): SCRUM-123 short description -->

## What changed and why

## How it was tested
<!-- Real behaviour, not just DTO serialisation. Note anything that could not be tested. -->

## Checklist
- [ ] Builds and tests pass (`./gradlew build`), including spotless and checkstyle
- [ ] `openapi.yaml` updated for every endpoint change
- [ ] Docs updated (README, `docs/`), and a new ADR if a decision changed
- [ ] No secrets or personal data in code, logs, tests or fixtures
- [ ] Tenant-scoped queries take a `TenantId` (ADR-0003)
- [ ] The story's acceptance criteria are all met
