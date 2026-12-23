# k9x-backend guide

> **Must:** if you touch a use case, its endpoint or a rule it applies, update its section in
> [`docs/endpoints/`](docs/endpoints/README.md) in the same commit. Read the whole section again, not only the line that
> changed. The work is not done without it. `make verify` checks part of it, and the summary on the issue says which
> sections were updated or, if none, why.

## Scope

The K9X API: business rules, persistence, scheduled jobs and push notifications. The API's shape is not
decided here: it comes from `k9x-oas-definition`, as generated `*ApiDelegate` interfaces.

## Validate

```bash
make verify   # ./gradlew check: compiles the four modules and runs every unit test
```

Tests live in `src/unitTest`, not `src/test`.

When the task also changes the contract, run `make stubs-local` in `k9x-oas-definition` first and then
`make verify LOCAL_STUBS=1` here. Without it, the build uses the published stubs.

## Definition of done

Any change meets all of this, besides the acceptance criteria of its issue:

- [ ] `make verify` passes.
- [ ] The sections of `docs/endpoints/` that the change affects are updated, and what they say is true.
- [ ] Business rules are in the domain, and each layer only knows the ones inside it.
- [ ] Writes go through the aggregate. Reads use a projection and load no aggregate.
- [ ] The database reads are stated on the issue, and nothing in "Tell the user" below was left unsaid.
- [ ] The API stays backward compatible: a replaced field is still sent next to the new one until the
      frontend that uses the new one is published. See "Expand and contract" in `k9x-oas-definition`.
- [ ] New rules have domain or service case tests, and new queries have adapter tests.
- [ ] A schema change is a new migration, and `k9x-etl` was checked for writes to those tables.
- [ ] A new resource file, or a type serialized by hand, is declared in `NativeImageHintsConfiguration`:
      otherwise it only fails once deployed.

## Never

- Deploy, push, or start a workflow.
- Read or print `.env*` (except `.env.example`) or `gradle.properties`.
- Run with the `local-remote` profile: it uses the remote database.
- Edit an applied migration.

---

## Architecture: hexagonal and DDD

```
domain  ←  application  ←  infrastructure  ←  loader
```

| Module | Holds |
|---|---|
| `k9x-backend-domain` | Aggregates, value objects, lifecycle rules, domain exceptions. Plain Java: no dependencies |
| `k9x-backend-application` | Service cases, ports, commands, DTOs, payloads. No Spring, jOOQ or HTTP |
| `k9x-backend-infrastructure` | REST endpoints, schedulers, jOOQ and cache adapters, and their adapter `@Configuration` |
| `k9x-backend-loader` | Spring Boot entry point, and the wiring of service cases and endpoints |

Dependencies only flow inward. Endpoints call a service case, never a port or an adapter.

### Writes: through the aggregate

1. The service case implements `TransactionalUseCase`, so all its writes commit or roll back together.
2. It loads the snapshot through a port and wraps it: `CompetitionAggregate.of(...)`.
3. It calls one method of the aggregate, which checks the invariants and records a `CompetitionChange`.
4. It hands the aggregate to `SaveCompetitionPersistencePort`, whose adapter writes only those changes.

```java
CompetitionAggregate competition = CompetitionAggregate.of(getCompetitionPersistencePort.getCompetition(id));
competition.update(new CompetitionUpdateData(...), userId, DateUtils.nowUtcMillis());
saveCompetitionPersistencePort.save(competition);
```

- `CompetitionAggregate` is the root for competitions, stages, events, enrolments, scores and cards. A
  new rule about them is a method there, not an `if` in the service case.
- Dogs, judges and rankings are small aggregates of their own, saved through ports that take a payload.
- A payload is a `record` in `port.payload` with a `static from(command)`. The service case never builds
  it field by field.

### Reads: through a projection

A read never loads an aggregate. `CompetitionSnapshot` brings every competitor, exercise and score of
the competition, and reading them for a list once pushed Supabase over its quota.

- The port returns a `record` with only the columns that the answer needs, such as
  `FetchCompetitionListRowDTO`. Counts and existence checks are done in SQL.
- The rules are still the domain's: `CompetitionLifecycle`, `StageLifecycle` and `EventLifecycle` work out
  a status from those few facts, without an aggregate.
- Value types of the domain, such as `Sex` or `CompetitionExtraction`, are fine in a projection.
- Example to copy: `GetCompetitionListServiceCase` and `GetCompetitionListJooqAdapter`.

`ReadsDoNotLoadAggregatesTest` enforces it. Its `KNOWN_DEBT` lists the reads from before the rule: never
add to it, and remove an entry when you fix it.

### Database reads

Supabase limits how much data leaves the database, so what a change reads is part of its design.

- Every query is bounded by ids, a page or a filter. Nothing grows with the whole table.
- Select columns, not whole rows, and never run a query per item of a list.
- A public endpoint that always answers the same is cached, and whatever changes its data empties the
  cache. Example: `ExtractionLogCacheAdapter` and `ExtractionLogEvictingUpdateMaintenanceAdapter`.

State it in the spec, and again when handing the work over:

> **Database reads:** tables, rows per request, how often it is called, and whether it is cached.

**Tell the user** before building, with the `db-reads` label on the issue and a less costly alternative,
and wait for an answer, when a change:

- reads more than about 1,000 rows in one request,
- reads an amount that grows with the total data,
- loads an aggregate to answer a read,
- runs a query per item, or
- adds a job or a polling endpoint that reads the database.

If you find one of these in existing code, report it too. Do not fix it inside another task.

---

## Recipe: a new endpoint

The files behind "update a competition", in the order to write them:

| Step | File |
|---|---|
| Rule | `CompetitionAggregate.update` and the `CompetitionUpdated` change, in the domain |
| Command | `application/competitions/use_case/command/UpdateCompetitionCommand` |
| Service case | `application/competitions/use_case/UpdateCompetitionServiceCase` |
| Port | `application/competitions/port/SaveCompetitionPersistencePort` |
| Adapter | `infrastructure/out/postgres/competitions/SaveCompetitionJooqAdapter` |
| Endpoint | `infrastructure/in/rest/endpoints/secured/competitions/UpdateCompetition` |
| Adapter wiring | `infrastructure/configuration/postgres/CompetitionJooqAdapterConfiguration` |
| Service case wiring | `configuration/secured/competitions/SecuredCompetitionUseCaseConfiguration`, in the loader |
| Endpoint wiring | `configuration/secured/competitions/SecuredCompetitionsEndpointConfiguration`, in the loader |
| Tests | `UpdateCompetitionServiceCaseTest` and `SaveCompetitionJooqAdapterTest` |

An endpoint implements the generated delegate, turns the body into a command and calls the service case.
The user comes from `UserInfoDTO`, never from the request.

### Where each class goes

```
com.k9x.application.<entity>/
  port/                 XxxPersistencePort       one interface per operation
  port/payload/         XxxPersistencePayload    what a write port takes
  use_case/             XxxServiceCase
  use_case/command/     XxxCommand               what a write receives
  use_case/dto/         FetchXxxDTO              what a read returns
```

### jOOQ adapters

- One class per port, named `XxxJooqAdapter`, in `com.k9x.infrastructure.out.postgres.<entity>`.
- Filter deleted rows with `deleted_at IS NULL`. In a LEFT JOIN, the joined table's filter goes in the
  `ON`, not in the `WHERE`, so that parents with no active children are kept.
- `NOT NULL` columns with no matching input are filled in the adapter, not passed through every layer.

---

## Database Schema

- Flyway scripts: `k9x-backend-infrastructure/src/main/resources/db/schema/` (`V1__create_mvp_db.sql`, then one file per later change)
- Soft deletes: every table has `deleted_at BIGINT` (nullable — `NULL` = active).
- Timestamps (`created_at`, `last_update`, `deleted_at`) are stored as epoch milliseconds (`BIGINT`).
- jOOQ classes are generated from the DDL at build time.
- **Important**: the jOOQ generated classes may contain columns (e.g. `created_at`) that were removed from the DDL in a later migration. Always check the DDL before setting fields in adapters — never trust the generated class alone.
- Schema changes go in a **new versioned migration** (`V2__maintenance.sql`, `V3__…`), never by editing an applied one: `FlywayConfiguration` runs `migrate` at startup, applies the new ones on deploy and validates the old ones, so editing `V1` makes a database that already has it refuse to boot ("Migration checksum mismatch for version 1"). jOOQ's codegen reads the whole folder in Flyway order, and the native image lists `db/schema/*`, so a new file needs nothing else.

---

## Testing Conventions

### Application unit tests (Mockito)

```java
@ExtendWith(MockitoExtension.class)
class UpdateXxxServiceCaseTest {
    @Mock XxxPersistencePort port;
    private UpdateXxxServiceCase serviceCase;

    @BeforeEach void setUp() { serviceCase = new UpdateXxxServiceCase(port); }

    @Test void throws_exception_when_user_is_not_organizer() { ... }
    @Test void throws_exception_when_xxx_not_found() { ... }
    @Test void throws_exception_when_xxx_is_deleted() { ... }
    @Test void throws_exception_when_user_is_not_creator() { ... }
    @Test void updates_xxx_when_all_validations_pass() {
        // verify(port).updateXxx(eq("id"), any());
    }
}
```

Use `any()` for the payload argument in the happy-path `verify` — field-level assertions go in a separate test with `ArgumentCaptor` if needed.

### Infrastructure unit tests (jOOQ MockDataProvider)

Use `MockConnection` / `MockDataProvider` — no real database, no Spring context. One test class per adapter.

---

## Utilities

- `DateUtils.nowUtcMillis()` — always use this for timestamps, never `System.currentTimeMillis()` directly.
- `UserInfoDTO` — carries `getEmail()` and `isOrganizer()` for the authenticated user; injected into every secured endpoint.
- `AuthAssertions.SUPPORT_EMAIL` / `isSupport(email)` / `assertSupport(email)` — the support account, written in one place. `assertSupport` throws `ForbiddenResourceException` (403).
- Operator endpoints (`/maintenance`, `/secured/admin/...`) are hand-written `@RestController`s, not in the OAS definition; see README "Operator endpoints".

---

## Deploys and the image registry

On 2026-12-11 production was down for three days. Two "Deploy production" runs overlapped, and the GHCR prune deleted the image Fly was running: `docker buildx imagetools create` wraps the image in a new index by default, so the real manifest was left untagged and pruned. The failed overlapping Fly release left the app with 0 machines.

- Never start a deploy while another run of either backend workflow is in progress (`gh run list`). Both workflows share `concurrency: group: ghcr-k9x-backend`; keep it.
- Moving the `production` / `staging` tag must stay a carbon copy: `imagetools create --prefer-index=false`. Without it, the prune step deletes the running image.
- Fly and Render pull from GHCR on every machine start: an image an environment may run must never be deleted. Before changing tagging or pruning, inspect the real registry state (digests, tags, what each machine references) and list what would be deleted first.
- Production runs in Fly region `fra` with one machine (`--ha=false`). `cdg` is deprecated and refuses new machines: if a deploy ever has to recreate a machine there, it fails and the app stays at 0 machines.
- After every production deploy, check `https://k9x-backend.fly.dev/actuator/health`, a request through `https://k9x.vercel.app/api/...`, and that Fly shows a running machine.
