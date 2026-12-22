# TMANAGER-K9X-BACKEND

The backend follows a hexagonal structure, the following sections explain how the 'conflicting'
parts or those that must be well understood of the application have been developed.

## Gradle resource filtering

As using Gradle resource filtering in Spring Boot application.yml, `'@project.artifactId@'` and `'@project.version@'`
are replaced in `k9x-backend-loader/build.gradle.kts` during `processResources`. Only build metadata is filtered in:
the active profile and every secret are resolved at runtime from the environment, so the jar is the same for all
environments and contains no credentials.

## Profiles and environment variables

Three profiles, chosen at runtime with the `SPRING_PROFILES_ACTIVE` environment variable (defaults to `local`):

| Profile | Where the app runs | Database | Notes |
|---|---|---|---|
| `local` | your machine | local Postgres container | DEBUG logs, swagger enabled, real cron schedule |
| `local-remote` | your machine | remote Supabase | DEBUG logs, swagger enabled, real cron schedule |
| `deployed` | Render (staging) and Fly (production) | remote Supabase | WARN logs, swagger and api-docs disabled, only the `health` actuator endpoint exposed |

Staging and production share the `deployed` profile: they differ in environment variables, not in configuration files.

Secrets (`JWT_SECRET`, `GOOGLE_CLIENT_*`, `VAPID_*`, `POSTGRES_*`) have no fallback in `application.yml`, so a missing
variable fails startup instead of booting with a value committed to the repository. They live in git-ignored per
environment files at the repository root — copy `.env.example` to get started:

```
.env.local         read at startup by application-local.yml
.env.local-remote  read at startup by application-local-remote.yml
.env.staging       local record of what is configured in Render (staging)
.env.production    local record of what is configured in Fly (production)
```

The two local files are loaded through `spring.config.import` and parsed as `.properties`: no quotes, no `export`.
Each environment has its own VAPID key pair, see `docs/vapid-keys.md`.

## Deployment

Staging runs on Render and production on Fly, both on the `deployed` profile and both on the very
same image: `.github/workflows/deploy.yml` builds it once and pushes it to GHCR (Render pulls from
there) and to `registry.fly.io` (Fly can only pull private images from its own registry). Neither
platform builds from source, which is what keeps the GitHub Packages token confined to the workflow
and guarantees that promoting to production deploys the digest staging already ran.

Nothing deploys on its own: a push to `main` only builds and publishes the image. Both deployments
are a manual run of the *Deploy* workflow, choosing the target.

| | Trigger | Deployed by |
|---|---|---|
| staging (Render) | *Deploy* workflow, target `staging` | the workflow calls Render's deploy hook |
| production (Fly) | *Deploy* workflow, target `production` | `flyctl deploy --image registry.fly.io/k9x-backend:<tag>` |

Runtime configuration is not in the image: Render takes it from the service's environment variables
and Fly from `fly.toml` plus `fly secrets`. See `.env.staging` / `.env.production` for the values.

### Native image

The image carries a GraalVM native executable instead of a jar and a JRE (`./gradlew :k9x-backend-loader:nativeCompile`,
run by the Dockerfile). It boots in well under a second and uses a fraction of the JVM's memory, which is what the
512MB boxes needed. Local runs (`bootRun`, the IDE) stay on the JVM.

What the native image cannot discover by itself has to be declared: resources read by path and types that Jackson or
Google's client fill by reflection outside an endpoint go in `NativeImageHintsConfiguration`. A new JSON resource or a
new type serialized by hand with `ObjectMapper` needs an entry there, or it works on the JVM and fails only once deployed.

### Observability

Production sends metrics, traces and logs over OTLP to New Relic (the `management` block in `application.yml`): a native
image cannot load the New Relic Java agent. Export is off unless `OTLP_EXPORT_ENABLED=true` (set in `fly.toml`), and it
authenticates with the `NEW_RELIC_LICENSE_KEY` Fly secret. Staging exports nothing.

## Logging

Springboot by default brings a logging configuration that can be overwritten, that is
done through the logback.xml file, but in this case, to avoid more configuration files, the logback-spring.xml is used
where we can also use other Spring annotations (such as that of the profile) to have different configurations depending
on the chosen profile.

## Locale

In the WebMvcConfigurer class, the locale resolver is defined, which in each request it receives looks for the '
Accept-language' header to define the locale in which it has to display the messages.

## Exception handling

Exceptions are collected in CustomExceptionHandler, this is where they are transformed to CustomException so that the
frontend always receives the same fields regardless of the type of error.

## Timeout

The timeout is managed with the filter TimeoutFilter in the web project, this cuts the thread according to the value
defined of 'k9x-backend.timeoutValue' in the application.yml (5000ms by default).

## Validations

The routes and objects that are received in the requests are validated with the @Valid annotation and in case of not
passing it, the CustomExceptionHandler detects it, for an example see the case of createFoo in the web project, where it
receives a CreateFooWeb object and the name value is mandatory, in turn, it tells the label to display in the
appropriate locale. It is one more layer of validation, since the frontend also validates this.

## Spring

TODO

## Authentication (Google + JWT)

The login flow uses a Google ID token (OIDC) and then issues a backend JWT:

- The client sends a Google `id_token` to `/login`.
- `GoogleValidateIdTokenAdapter` verifies the token against the configured Google
  client IDs (`k9x-backend.security.google-client-ids`) and extracts the email.
- The backend generates its own JWT with `JwtTokenGeneratorAdapter` using
  `k9x-backend.security.jwt-secret`. The JWT includes `sub` (email), `iss` (`k9x-backend`),
  `aud` (`k9x-backend`), `iat`, `exp`, and a custom `version` claim.

## Security filter (JWT token validation)

The `Auth` filter protects all `/secured/**` routes and expects a `Bearer` token in
the `Authorization` header (on public routes a token is resolved if present, never demanded):

- The token is checked by `TokenUserResolver`, shared with the `Maintenance` filter.
- It parses the JWT using the `AuthorizationExtractor`.
- It validates the token against the Caffeine cache:
    - The cache stores the latest JWT per user email.
    - If the cached token does not exist, or the token data (subject, issuer,
      audience) does not match, the request is rejected.
    - The `version` claim must match the cached token `version`.
    - The `iat` timestamp is checked against `k9x-backend.security.jwt-cache-ttl-minutes`.

## JWT cache and versioning (Caffeine)

The JWT cache is a Caffeine in-memory cache configured in
`AuthTokenCacheConfiguration`:

- On login, the system checks the cached token by email. If a token exists, the
  `version` is incremented and a new JWT is generated; if none exists, `version`
  starts at `0`.
- The new JWT replaces the cached entry. This makes old tokens invalid because
  the filter enforces that the cached token `version` matches the token `version`.

Filter order: `Cors` → `Maintenance` → `Auth`.

## Operator endpoints (support account)

Hand-written `@RestController`s, deliberately **not** in the OAS definition. Only the support account
(`AuthAssertions.SUPPORT_EMAIL`) may call the `/secured/admin/...` ones; any other valid token gets a 403. The ETL
drives a production load with them (`k9x-etl/obdx/etl/backend.py`).

| Endpoint | Answer |
|---|---|
| `GET /maintenance` (no token) | 200 `{"on": boolean, "since": epoch ms or null}` |
| `PUT /secured/admin/maintenance` `{"on": boolean}` | 200, same shape as `GET`. Idempotent: turning on what is on keeps `since` |
| `POST /secured/admin/crons?cron=snapshots\|dog-rank-history` | 202 `{"cron", "run", "state": "running"}`; 409 `{"error": "already running", "run"}` if that cron is still running; 400 for an unknown cron |
| `GET /secured/admin/crons/{run}` | 200 `{"cron", "run", "state": "running"\|"done"\|"failed", "written", "error", "started", "ended"}`; 404 for an unknown run |

**Maintenance.** The flag is the single row of `k9x.maintenance`, so it survives restarts. While it is on, the
`Maintenance` filter answers every request but the support account's (recognised from its token, public endpoints
included) with 503 `{"error": "maintenance", "on": true}`. Never blocked: `OPTIONS`, `GET /maintenance`, `/login`,
`/refresh`, `/secured/logout` (so support can log in) and `/actuator/**` (Fly's health check). The filter reads the
flag through `MaintenanceCacheAdapter`, a 5-second cache that a `PUT` on the same machine refreshes at once.
Turning it off also empties the 1-hour cache of `GET /extractions` (`ExtractionLogCacheAdapter`), so what a load
brought is listed right away.

**Crons.** The run executes on a virtual thread and the `POST` answers at once: a synchronous call was cut by the
platform proxy on long jobs. Runs live in memory (`CronRunsInMemoryAdapter`), which holds because exactly one
machine serves requests (Fly `--ha=false`, one Render instance); a restart forgets them. The `@Scheduled` runs
(`EventSnapshotScheduler`, `DogRankScheduler`) do not go through this.

## CORS

As it is a SPA intended to be used as a microservice and a microfrontend, the CORS must allow absolutely everything,
since in case an unidentified user wants to access an api resource he will not be able to because he does not have the
authentication token.

## Swagger

The swagger UI is provided by springdoc auto-configuration on the classpath
module).

http://localhost:4000/swagger-ui.html It's disabled in the `deployed` profile, so it is only reachable when
running locally.

## OpenAPI

OpenAPI is configured via `OpenApiConfiguration`:

-

`k9x-backend-infrastructure/src/main/java/com/k9x/infrastructure/in/rest/configuration/openapi/OpenApiConfiguration.java`

- Sets API title to `K9x-Backend API`
- Defines `bearerAuth` security scheme (HTTP bearer, JWT)
- Groups:
    - `secured`: `/api/**` with `bearerAuth` requirement
    - `public`: all non-`/api/**` paths without security (removes security schemes for this group)
- Endpoints are generated in the OAS stubs package (`com.k9x.oas.stub.api`). The loader app scans that package so
  the generated controllers are registered at runtime.
- Use `http://localhost:4000/v3/api-docs/secured` for `/api/**` endpoints.

## Building

Run the build from the repository root. The build is profile-agnostic (see *Profiles and environment variables*
above), so there is no profile flag to pass. The build targets Java 25; for an exact JVM 25.0.2, set `JAVA_HOME` (or
`org.gradle.java.home`)
to a JDK 25.0.2 installation.

The project pulls packages from GitHub Packages; configure credentials via environment variables or local
Gradle properties:

Environment variables:
`GITHUB_ACTOR`, `GITHUB_TOKEN`

Local properties (recommended):
`gpr.user`, `gpr.key` in `gradle.properties` (do not commit real tokens).

`GRADLE_USER_HOME=/tmp/gradle ./gradlew build`

## Execution

First execute

`docker stop k9x_postgres_container && docker rm k9x_postgres_container && docker run -d --name k9x_postgres_container -p 2345:5432 -e POSTGRES_USER=admin -e POSTGRES_PASSWORD=password -e POSTGRES_DB=k9x-backend postgres:18`

To execute this project, you must go to the loader project and execute

`GRADLE_USER_HOME=/tmp/gradle ./gradlew :k9x-backend-loader:bootRun`

That uses the `local` profile and reads `.env.local`. For the remote database, run
`SPRING_PROFILES_ACTIVE=local-remote GRADLE_USER_HOME=/tmp/gradle ./gradlew :k9x-backend-loader:bootRun`

Clean gradle cache k9x

`rm -rf ~/.gradle/caches/modules-2/files-2.1/com.k9x/oas-definition-stubs`
`./gradlew :k9x-backend-infrastructure:compileJava --refresh-dependencies`