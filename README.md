# sequeless-store

`sequeless-store` is a set of three Java libraries for the Command side of a Sequeless host. It adds, edits, deletes and transitions business objects, writes an outbox entry for each change and calculates materialised properties. The PostgreSQL adapter keeps the objects and the outbox in JSONB tables and owns the Command table migrations.

## Use it

The `sequeless-prototype` host uses these libraries. [Related repositories](#related-repositories) lists the other consumers. This repository has no Spring configuration. The host builds each use case and each adapter with its constructor.

```mermaid
flowchart LR
    subgraph host["sequeless-prototype host: sequeless-app"]
        config["Spring configuration"]
        relay["OutboxRelay"]
        permit["PermitAllAuthorizationPort"]
        shacl["ShaclValidationPort"]
    end
    subgraph store["sequeless-store"]
        core["store-core: use cases and ports"]
        pg["store-postgres-jsonb-adapter"]
        tk["store-testkit"]
    end
    contracts["Contract libraries from sequeless-kernel, sequeless-ontology, sequeless-expression and sequeless-filter"]
    db[("PostgreSQL")]
    query["query-postgres-jsonb-adapter in sequeless-query"]
    onto["ontology-postgres-adapter in sequeless-ontology"]
    config -->|"builds"| core
    config -->|"builds"| pg
    relay -->|"OutboxPort.claimNext"| pg
    permit -.->|"implements AuthorizationPort"| core
    shacl -.->|"implements ValidationPort"| core
    pg -.->|"implements the store ports"| core
    tk -->|"contract tests for the ports"| core
    core -->|"uses"| contracts
    pg -->|"sq_object, sq_outbox, sq_ontology_document, sq_automation_failure"| db
    query -->|"reads sq_object"| db
    onto -->|"reads sq_ontology_document"| db
```

Solid arrows show calls, builds and reads. Dotted arrows show which component implements a port.

Add `store-core` to a Maven project with this dependency. Use the version from [Status](#status). The other two modules use the same form.

```xml
<dependency>
    <groupId>org.sequeless</groupId>
    <artifactId>store-core</artifactId>
    <version>VERSION</version>
</dependency>
```

## Modules

| Module | Purpose |
|---|---|
| [`store-core`](store-core/) | The ports, the value types, the inbound API and the use cases. It uses no framework: the Enforcer bans Spring, Jena and Lombok. |
| [`store-testkit`](store-testkit/) | Abstract contract tests, reference fixtures and the `workload` derivation plugin. It uses no framework: the Enforcer bans Spring, Jena and Lombok. |
| [`store-postgres-jsonb-adapter`](store-postgres-jsonb-adapter/) | The PostgreSQL adapters and the Command migrations V1 and V3 to V12. It uses Spring JDBC, Spring TX, Flyway and Jackson 3. |

```mermaid
flowchart TD
    parent["sequeless-build-parent"]
    core["store-core"]
    tk["store-testkit"]
    pg["store-postgres-jsonb-adapter"]
    corelibs["kernel-identity, kernel-values, ontology-core, schema-contract, behaviour-contract, automation-contract, expression-api, filter-core, Jackson 2 databind"]
    tklibs["ontology-testfixtures, JUnit Jupiter API, AssertJ"]
    pglibs["Spring JDBC, Spring TX, Flyway, PostgreSQL driver, Jackson 3 databind"]
    tk -->|"compile"| core
    pg -->|"compile"| core
    pg -.->|"test"| tk
    core -->|"compile"| corelibs
    tk -->|"compile"| tklibs
    pg -->|"compile and runtime"| pglibs
    parent -.->|"parent POM"| core
    parent -.->|"parent POM"| tk
    parent -.->|"parent POM"| pg
```

Each arrow shows a direct Maven dependency and its scope. `store-core` depends on no other module of this repository.

## Public contracts

Each Source entry names a Java file and a line in this repository.

### Ports that adapters implement

| Port | Methods | Implementation in this repository | Source |
|---|---|---|---|
| `ObjectStorePort` | `find`, `typesOf`, `commit`, `ontologyDocuments` | `PostgresObjectStore` | `ObjectStorePort.java:70` |
| `SearchVectorBackfillPort` | `backfill` | `PostgresObjectStore` | `SearchVectorBackfillPort.java:22` |
| `OutboxPort` | `claimNext` | `PostgresOutboxPort` | `OutboxPort.java:30` |
| `QueryPort` | `aggregate` | `PostgresQueryStore` | `QueryPort.java:40` |
| `AutomationFailureRecorder` | `record` | `PostgresAutomationFailureRecorder` | `AutomationFailureRecorder.java:11` |
| `AuthorizationPort` | `decide` | None. The host implements it. | `AuthorizationPort.java:43` |
| `ValidationPort` | `validate` | None. The host implements it. | `ValidationPort.java:44` |
| `DerivationPlugin` | `name`, `derive` | `WorkloadDerivationPlugin` in `store-testkit`, for tests | `DerivationPlugin.java:28` |

The ports are in `org.sequeless.store.spi`. `DerivationPluginRegistry.fromServiceLoader()` finds each
`DerivationPlugin` through `ServiceLoader` (`DerivationPluginRegistry.java:36`).

### Inbound API

| Interface | Methods | Implementation | Source |
|---|---|---|---|
| `BusinessObjectService` | `typeOf`, `add`, `edit`, `delete` | `DefaultBusinessObjectService` | `BusinessObjectService.java:32` |
| `TransitionService` | `fire`, `fireAutomated`, `signal` | `DefaultTransitionService` | `TransitionService.java:27` |
| `DerivationRecomputer` | `recompute` | `DefaultDerivationRecomputer` | `DerivationRecomputer.java:23` |

`org.sequeless.store.api` also holds `AccessDecision`, `ObjectState` and the `Operation` enum.
`org.sequeless.store.core.api` holds `BrowseQuery`, `TypeDescription` and four exception types. `AuthorizationException`
is in `org.sequeless.store.core`, and `ValidationException` is in `org.sequeless.store.core.validation`.

### Value types

`org.sequeless.spi.object` holds `BusinessObject`, `ChangeSet`, `CommitResult` and the sealed `Mutation` type with
`Create`, `Update` and `Delete`. It also holds `Audit`, `Page`, `PageResult`, `PropertyRef`, `TypeRef` and
`StaleObjectException`. `org.sequeless.spi.outbox` holds `OutboxEntry` and its four kind names (`OutboxEntry.java:45-60`).

### Contract tests in store-testkit

| Contract | Port | Method to implement | Source |
|---|---|---|---|
| `ObjectStoreContract` | `ObjectStorePort` | `freshStore()` | `ObjectStoreContract.java:91` |
| `AggregateContract` | `QueryPort` | `freshEnvironment()` | `AggregateContract.java:72` |
| `AuthorizationContract` | `AuthorizationPort` | `port()` | `AuthorizationContract.java:43` |
| `ValidationContract` | `ValidationPort` | `fixtureFor(OntologyDocument)` | `ValidationContract.java:64` |

To test an adapter, extend the contract class in a test of your module. Then implement its abstract method.
`Fixtures` and `QueryFixtures` give the reference domain. The in-memory doubles are package-private, and only the
testkit's own tests use them. `store-postgres-jsonb-adapter` runs `ObjectStoreContract` and `AggregateContract` against
PostgreSQL.

### Tables and migrations

`store-postgres-jsonb-adapter` owns four tables: `sq_object`, `sq_outbox`, `sq_ontology_document` and
`sq_automation_failure`. Other repositories read them, so [`docs/table-contract.md`](docs/table-contract.md) gives the
rules for each change.

`PostgresMigrations.migrate(DataSource)` applies the Command set and the Query set in the correct order.
`PostgresMigrations.migrate(DataSource, Consumer<DataSource>)` runs a hook between Command V6 and V7
(`PostgresMigrations.java:54`, `:66`). [ADR 0001](docs/adr/0001-command-table-contract-and-query-coupling.md) records
the reason.

## Status

| Module | Version | First release | Latest release |
|---|---|---|---|
| `store-core` | 0.1.1 | 0.1.0, 2026-11-27 | 0.1.1, 2026-11-29 |
| `store-testkit` | 0.2.0 | 0.1.0, 2026-11-27 | 0.2.0, 2026-11-29 |
| `store-postgres-jsonb-adapter` | 0.2.0 | 0.1.0, 2026-11-27 | 0.2.0, 2026-11-29 |

- All three modules are at versions before 1.0.
- The versions come from `.release-please-manifest.json`. release-please runs in manifest mode, with one package for each module (`release-please-config.json`).
- Each package has its own tag, for example `store-core-v0.1.1`. The release workflow runs on each push to `main`. It calls the reusable `maven-release` workflow from `sequeless-build`.
- release-please writes each module's `CHANGELOG.md`. Do not edit one by hand.
- The release workflow publishes each version to GitHub Packages, at `https://maven.pkg.github.com/sequeless/sequeless-store`.
- `sequeless-bom` in `sequeless-build` resolves these three modules. This repository imports `sequeless-bom` 0.3.2.
- The aggregator POM (`0.1.0-SNAPSHOT`) is for the build only. The build does not deploy it.
- On 2026-12-03, the Renovate dependency dashboard ([#1](https://github.com/sequeless/sequeless-store/issues/1)) shows these updates as waiting for their schedule:
  - `sequeless-bom` from 0.3.2 to 0.9.0.
  - `spring-boot-dependencies` from 4.1.1 to 4.2.0, and `jackson-bom`.
  - `actions/checkout` and `actions/setup-node` to v7, and Node to 26, in the PR title workflow.
  - A new digest of `actions/setup-java`.

## Build and test

Use JDK 25. Each module compiles for release 25. The repository includes the Maven wrapper, so a local Maven installation is not necessary. The devcontainer in `.devcontainer/` has JDK 25.

Maven reads the parent POM and the Sequeless libraries from GitHub Packages. GitHub Packages requires a token, also for public packages. Set up the token once:

1. Make a GitHub token with the `read:packages` scope.
2. Export the token as `GITHUB_PACKAGES_TOKEN` before you run Maven.
3. Add a server with the id `github` to `~/.m2/settings.xml`. Set its password to `${env.GITHUB_PACKAGES_TOKEN}`.

The `sequeless-build` README shows the full server entry. CI reads the organization secret `PACKAGES_READ_TOKEN`.

```bash
make verify   # builds all modules, runs all tests and the quality gates (./mvnw -B verify)
make test     # runs the unit tests only (./mvnw -B -DskipITs test); Docker is not necessary
make fmt      # formats the Java code and the POMs (./mvnw -q spotless:apply)
make new-adr title="Some decision"   # makes the next ADR file from docs/adr/_template.md
```

The integration tests in `store-postgres-jsonb-adapter` start PostgreSQL 18 in Docker through Testcontainers.

If `spotless:check` fails at `verify`, run `make fmt`. Then run `make verify` again.

## How a write works

Each write passes through the use case, the authorization and validation ports, and then one commit. The commit also writes an outbox entry. See [How a write works](docs/how-a-write-works.md).

## Lifecycles

Business objects and outbox rows move through defined states. See [Lifecycles](docs/lifecycles.md).

## Direction

Open questions and the state of open work are in [Direction](docs/direction.md).

## Documentation

- [`docs/table-contract.md`](docs/table-contract.md): the tables that other repositories read, and the migration rules.
- [`GLOSSARY.md`](GLOSSARY.md): the domain terms.
- [`docs/adr/`](docs/adr/): the architecture decisions.
- [`CONTRIBUTING.md`](CONTRIBUTING.md): how to make, check and merge a change.
- [`PROVENANCE.md`](PROVENANCE.md): the copy from the prototype and each difference from it.

## Related repositories

- `sequeless-build`: supplies the parent POM, the reusable CI, CodeQL and release workflows, and the `sequeless-bom` in Status. Renovate updates their versions.
- `sequeless-expression`: supplies `expression-api`, a released contract library that the store uses.
- `sequeless-filter`: supplies `filter-core`, a released contract library that the store uses.
- `sequeless-kernel`: supplies `kernel-identity` and `kernel-values`, released contract libraries that the store uses.
- `sequeless-ontology`: supplies released contract libraries that the store uses. Its `ontology-postgres-adapter` reads `sq_ontology_document`, and its tests use the migrations of `store-postgres-jsonb-adapter` to make that table.
- `sequeless-prototype`: the host. Its `sequeless-app` uses `store-core` and `store-postgres-jsonb-adapter`, and its tests also use `store-testkit`. The host builds the use cases and the adapters in its Spring configuration, and its `OutboxRelay` reads outbox rows through `OutboxPort.claimNext`. The host implements the two ports that this repository does not implement: `PermitAllAuthorizationPort` implements `AuthorizationPort`, and `ShaclValidationPort` implements `ValidationPort`. This repository is a copy of the prototype's Command side, with the changes that [`PROVENANCE.md`](PROVENANCE.md) lists.
- `sequeless-query`: the Query side. Its `query-postgres-jsonb-adapter` reads `sq_object`. [`docs/table-contract.md`](docs/table-contract.md) lists each table that other repositories read.

## License

This project is licensed under the [Apache License 2.0](LICENSE).
