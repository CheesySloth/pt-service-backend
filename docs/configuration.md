# Configuration reference

All configuration is environment variables, validated at startup by `AppConfig` (the app
refuses to start and lists every problem). Nothing in the code branches on the environment
name: **dev**, **stable** and hosted **E1** differ only by these values (ADR-0004).

Templates: [`config/dev.env.example`](../config/dev.env.example),
[`config/stable.env.example`](../config/stable.env.example) and
[`config/e1.env.example`](../config/e1.env.example). Copy a local one to `config/dev.env` or
`config/stable.env` (git-ignored) and run `scripts/run.sh dev|stable`.

## The three environments

| | Dev | Stable | Hosted E1 (later) |
| --- | --- | --- | --- |
| Purpose | Local sandbox, working tree, disposable data | Local, production-like, only tested builds | AWS, same image as stable |
| API port | 8888 | 8889 | 8080 (container) |
| Frontend (CORS) | http://localhost:5173 | http://localhost:5174 | the hosted domain |
| Postgres | `pt_dev` on localhost:5432 | `pt_stable` on localhost:5432 | managed Postgres |
| Couchbase bucket | `pt_dev` | `pt_stable` | hosted Couchbase |
| Seeding | allowed (`SEED_ALLOWED=true`) | refused | refused |
| Secrets | local `config/dev.env` | local `config/stable.env` | AWS secret store, injected as variables |

Each environment must have its **own** keys (JWT, encryption, blind index) so a leak in one
does not affect another. Generate with `openssl rand -base64 32`.

## Variables

Secret means the value is wrapped in `Secret` and never logged. Placeholder is the value in
the E1 template; startup fails while any value still contains `__SET_ME__`.

| Variable | Purpose | Dev value | E1 | Secret |
| --- | --- | --- | --- | --- |
| `APP_ENV` | Label only (`dev`, `stable`, `e1`); logged, never branched on | `dev` | `e1` | no |
| `HTTP_PORT` | Port the API listens on | `8888` | `8080` | no |
| `BASE_URL` | Public URL of the API | `http://localhost:8888` | placeholder | no |
| `FRONTEND_BASE_URL` | Public URL of the website (links in emails) | `http://localhost:5173` | placeholder | no |
| `CORS_ALLOWED_ORIGINS` | Allowed browser origins | `http://localhost:5173` | placeholder | no |
| `DEFAULT_TENANT_SLUG` | Tenant used when the host has no trainer subdomain (ADR-0003) | `zac` | placeholder | no |
| `SWAGGER_UI_ENABLED` | Serves Swagger UI at `/docs` (off in E1) | `true` | `false` | no |
| `SEED_ALLOWED` | Lets seed and test tooling run (also needs local hosts and no live keys) | `true` | `false` | no |
| `POSTGRES_HOST` / `POSTGRES_PORT` / `POSTGRES_DB` / `POSTGRES_USER` | Postgres connection | `localhost` / `5432` / `pt_dev` / `pt_dev` | placeholder | no |
| `POSTGRES_PASSWORD` | Postgres password | local | placeholder | yes |
| `COUCHBASE_CONNECTION_STRING` / `COUCHBASE_BUCKET` / `COUCHBASE_USER` | Couchbase connection | `couchbase://localhost` / `pt_dev` / `pt_dev` | placeholder | no |
| `COUCHBASE_PASSWORD` | Couchbase password | local | placeholder | yes |
| `S3_ENDPOINT` / `S3_REGION` / `S3_BUCKET` / `S3_ACCESS_KEY` | Object storage (local S3-compatible service) | `http://localhost:9000` / `eu-west-2` / `pt-dev` / local | placeholder | no |
| `S3_SECRET_KEY` | Object storage secret | local | placeholder | yes |
| `STRIPE_SECRET_KEY` | Stripe API key. Test keys (`sk_test_`) outside E1 | dummy | placeholder | yes |
| `STRIPE_WEBHOOK_SECRET` | Verifies Stripe webhooks | dummy | placeholder | yes |
| `GOOGLE_CLIENT_ID` / `GOOGLE_REDIRECT_URI` | Google Calendar OAuth | dummy | placeholder | no |
| `GOOGLE_CLIENT_SECRET` | Google OAuth secret | dummy | placeholder | yes |
| `SMTP_HOST` / `SMTP_PORT` / `SMTP_USER` / `EMAIL_FROM` | Email (local mail catcher on 1025; SES in E1) | `localhost` / `1025` / `dev` / `dev@pt.local` | placeholder | no |
| `SMTP_PASSWORD` | Email password | `dev` | placeholder | yes |
| `JWT_SIGNING_KEY` | Signs login tokens (min 32 chars) | generated | placeholder | yes |
| `FIELD_ENCRYPTION_KEY` | Field-level encryption of personal data (min 32 chars) | generated | placeholder | yes |
| `BLIND_INDEX_KEY` | Keyed hash so encrypted fields (email) can be searched (min 32 chars) | generated | placeholder | yes |

Seed-only inputs (read by `./gradlew :api:seed`, not by the app, so not in `AppConfig`):
`SEED_TRAINER_EMAIL` (default `trainer@pt.local`) and `SEED_TRAINER_PASSWORD` (required, 8+
characters). They exist only in `dev.env.example`.

The Stripe, Google and S3 values in the local templates are dummies. Replace them with real
test values when those stories are built.

## Running with Docker or native services

`scripts/stack.sh dev up` starts Postgres, an S3-compatible service and a mail catcher in Docker on
**offset ports** so they do not clash with a native install: dev Postgres `5433`, stable `5434`;
S3 `9000` / `9100`; SMTP `1025` / `1125` (mail UI `8025` / `8125`). Set `POSTGRES_PORT`
accordingly in `config/<env>.env`. With a native Postgres (port 5432) leave the examples as they
are. Couchbase has one shared container or native install for both tiers (it cannot be moved to
other ports); see [COUCHBASE_SETUP.md](../COUCHBASE_SETUP.md).

## Adding a variable

1. Add it to `AppConfig` (and `EnvReader` helper if needed).
2. Add it to all three `config/*.env.example` files and the table above.
3. `AppConfigTest` loads every template, so a missing value fails the build.

## Secrets rules

Never commit `config/*.env` or any real key. Never log a secret (use `Secret`). In E1,
secrets come from the AWS secret store and arrive as environment variables.

## Dependency versions

Every dependency and plugin version is in [`gradle/libs.versions.toml`](../gradle/libs.versions.toml).
The Java version is set there too.
