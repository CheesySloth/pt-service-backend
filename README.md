# pt-service-backend
The backend for the pt website. Uses Java and Vertx, PostgreSQL and Couchbase databases, Stripe and AWS.

## Architecture

The overview, as built today and as planned for the end of phase 1, is in
[docs/architecture.md](docs/architecture.md).

## Architecture decisions

Key decisions (modular monolith, layering, multi-tenancy, environments, Kubernetes, conventions,
migrations) are recorded as ADRs in [docs/adr](docs/adr/README.md).

## How the code is organised

One deployable (ADR-0001), split into feature modules. Inside a module the layers only depend
inwards, and other modules reach a module only through its facade.

```mermaid
flowchart LR
  subgraph Module["each module (identity, scheduling, billing, training, content, notifications)"]
    direction TB
    API["api<br/>Vert.x handlers, DTOs"] --> APP["application<br/>use cases, ports (I...)"]
    APP --> DOM["domain<br/>plain Java rules"]
    INF["infrastructure<br/>adapters: Postgres, Couchbase, S3, Stripe, Google, SMTP"] -. implements ports .-> APP
    FAC["I&lt;Module&gt;Facade<br/>the only public entry"] --> APP
  end
  Other["other modules"] --> FAC
  HTTP["HttpApi router<br/>(api/HttpApi.java)"] --> API
  SHARED["shared kernel<br/>Money, TenantId, TenantTime, error model, tenant slice, migrations"]
  Module --> SHARED
```

The thin end-to-end slice that proves the wiring is `GET /tenant`:
`TenantRoutes` (api) calls `GetCurrentTenant` (application), which uses the `ITenantRepository`
port, implemented by `PostgresTenantRepository` (infrastructure) against the `tenant` table. The
test `HttpApiTest` drives it through the real router with an in-memory fake of the port.

```
api/src/main/java/com/zac_fuller_fitness/
  api/                 Application (entry), HttpApi (router), SwaggerUi, config/, seed/
  modules/<module>/    api, application, domain, infrastructure, I<Module>Facade
  modules/shared/      domain (Money, Tenant...), error (ApiException), api (ProblemHandler),
                       application (ports), infrastructure (Postgres, Couchbase check, Flyway)
api/src/main/resources/db/migration/   Flyway SQL migrations
```

## Running locally

Open the **pt-service-backend** folder (not `api`) in IntelliJ so it imports the root Gradle build.

```bash
cp config/dev.env.example config/dev.env   # edit values; git-ignored
scripts/run.sh dev                         # or: stable (same as: ./gradlew :api:run -PappEnv=dev)
./gradlew build                            # format check, naming rules, tests, everything
scripts/install-hooks.sh                   # once: commit-message and pre-commit checks
```

- Postgres and Couchbase are native installs or Docker: [COUCHBASE_SETUP.md](COUCHBASE_SETUP.md),
  `scripts/stack.sh dev up` (see [docs/configuration.md](docs/configuration.md))
- Seed local data (default tenant, trainer, plans, exercises): `./gradlew :api:seed`;
  wipe and rebuild dev: `scripts/reset-dev.sh`
- Ports: dev API 8888, stable API 8889, Postgres 5432 (Docker: 5433 dev, 5434 stable),
  Couchbase 8091 (console) and 11210
- API docs while running (dev and stable): http://localhost:8888/docs
- API contract: [openapi.yaml](openapi.yaml), conventions in [docs/api-conventions.md](docs/api-conventions.md)
- Database: [docs/database.md](docs/database.md)
- Rules for engineers and AI agents: [AGENTS.md](AGENTS.md); branching and commits: [CONTRIBUTING.md](CONTRIBUTING.md)
- Dependency versions live in `gradle/libs.versions.toml`

## Starting and stopping everything

**Start (in this order):** databases first, then the API.

1. Postgres: start the Postgres server (Postgres.app, or `scripts/stack.sh dev up` for Docker).
2. Couchbase (only needed for `/ready` and exercises): start the native app, or `scripts/stack.sh couchbase up`.
3. API: `scripts/run.sh dev` in a terminal, or the **API (dev)** run configuration in IntelliJ.
   Check it with `curl localhost:8888/health` and `curl localhost:8888/ready`.

**Stop (reverse order):**

1. API: press **Ctrl+C** in the terminal running it (or the red Stop square in IntelliJ). This is a
   normal shutdown: the app closes the Couchbase connection, the Postgres pool and Vert.x before
   exiting. Never use `kill -9` unless it will not stop, because that skips the tidy shutdown.
   - If the terminal was closed and the process is still running, find it and stop it gracefully:
     ```bash
     lsof -i :8888          # shows the PID using the port
     kill <PID>             # plain kill = graceful; same as Ctrl+C
     ```
2. Docker services: `scripts/stack.sh dev down` (data is kept; `reset` wipes it).
3. Couchbase: `scripts/stack.sh couchbase down` for Docker, or quit the native app from its
   menu-bar icon. It uses a lot of RAM, so stop it when it is not in use.
4. Postgres: leave it running, or stop it from Postgres.app to free the memory.

Gradle may leave a background "daemon" process; it is harmless, and `./gradlew --stop` ends it.

**IntelliJ:** use the shared run configurations **API (dev)** and **API (stable)** (top-right run menu). They run the Gradle `run` task, which loads `config/<env>.env` automatically. Running `Application` directly does not read the env file, so every variable shows as missing.
