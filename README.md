# pt-service-backend
The backend for the pt website. Uses Java and Vertx, PostgreSQL and Couchbase databases, Stripe and AWS.

## Architecture decisions

Key decisions (modular monolith, layering, multi-tenancy, environments, Kubernetes) are recorded as ADRs in [docs/adr](docs/adr/README.md).

## Running locally

Open the **pt-service-backend** folder (not `api`) in IntelliJ so it imports the root Gradle build.

```bash
cp config/dev.env.example config/dev.env   # edit values; git-ignored
scripts/run.sh dev                         # or: stable (same as: ./gradlew :api:run -PappEnv=dev)
./gradlew build                            # build and test everything
```

- Install Couchbase and create the databases: [COUCHBASE_SETUP.md](COUCHBASE_SETUP.md)
- Ports: dev API 8888, stable API 8889, Postgres 5432, Couchbase 8091 (console) and 11210
- API contract: [openapi.yaml](openapi.yaml)
- Rules for engineers and AI agents: [AGENTS.md](AGENTS.md)
- Dependency versions live in `gradle/libs.versions.toml`

**IntelliJ:** use the shared run configurations **API (dev)** and **API (stable)** (top-right run menu). They run the Gradle `run` task, which loads `config/<env>.env` for you. Running `Application` directly does not read the env file, so every variable shows as missing.
