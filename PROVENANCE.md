# Provenance

This repository takes its Command side from `sequeless/sequeless-prototype`. The code is a copy of the prototype files
at the import SHA below. The prototype cut-over commit (spec 18 unit U11, prototype #233, `6885cea`) names this
repository and that import SHA.

| Field | Value |
|---|---|
| Source repository | `sequeless/sequeless-prototype` |
| Import SHA | `429b2de` (prototype `main` at PR #232) |
| Spec | [Spec 18](https://github.com/sequeless/sequeless-prototype/blob/429b2de/docs/extraction/spec-18-prototype-stage5-final-fold.md) at the import SHA, sections 5 and 10 (`Refs sequeless/sequeless-prototype#46`) |
| Copy made | 2026-11-27, spec 18 unit U8, on branch `spec-18-u7-scaffold`. PR #2 was closed unmerged; the copy merged as PR #3. |
| Merge date | 2026-11-27T21:25:37Z, PR #3, a rebase merge. Its last commit on `main` is `7bde567`. |

## Source paths

The package names in this repository are the names of the prototype at the import SHA. The third column gives the
earlier prototype names, from before the rename units U2 to U4.

| In this repository | Source at `429b2de` | Before the rename (prototype base `5c0fffa`) |
|---|---|---|
| `store-core/src/main/java/org/sequeless/store/spi` | `sequeless-spi/src/main/java/org/sequeless/store/spi` | `org.sequeless.spi.{object, outbox, authz, automation, derivation, validation, query}` (U2) |
| `store-core/src/main/java/org/sequeless/store/api` | `sequeless-spi/src/main/java/org/sequeless/store/api` | `org.sequeless.spi.{authz, automation}` (U3) |
| `store-core/src/main/java/org/sequeless/store/core` | `sequeless-core/src/main/java/org/sequeless/store/core` | `org.sequeless.core` (U4) |
| `store-core/src/main/java/org/sequeless/spi/object` | `sequeless-spi/src/main/java/org/sequeless/spi/object` | unchanged |
| `store-core/src/main/java/org/sequeless/spi/outbox` | `sequeless-spi/src/main/java/org/sequeless/spi/outbox` | unchanged |
| `store-testkit/src/main/java/org/sequeless/testkit` | `sequeless-spi-testkit/src/main/java/org/sequeless/testkit` (Command doubles, U5) | unchanged |
| `store-testkit/src/main/resources` | `sequeless-spi-testkit/src/main/resources` (`META-INF/services` and `ontology/unknown-plugin.ttl`) | unchanged |
| `store-postgres-jsonb-adapter/src/main/java/org/sequeless/store/postgres` | `sequeless-adapter-persistence-postgres/src/main/java/org/sequeless/store/postgres` (Command classes) | `org.sequeless.adapter.persistence.postgres` (U4) |
| `store-postgres-jsonb-adapter/src/main/resources/db/migration/sequeless/postgres` | `sequeless-adapter-persistence-postgres/src/main/resources/db/migration/sequeless/postgres` (V1, V3 to V12) | unchanged |
| `store-postgres-jsonb-adapter/src/test/resources/frozen-migrations/{post-p2,post-p3,post-p4,post-p7}/command` | the same paths in the prototype | unchanged |

Tests follow their sources into the matching `src/test` trees.

## Changes made in the copy

Everything in the copy is the import SHA's content, except the following. Each change is listed so that a diff against
`429b2de` shows nothing else.

1. **Javadoc-only references to host types.** `store.spi.Criterion`, `store.spi.AggregateRequest` and `store.spi.QueryPort`
   have no imports of `org.sequeless.spi.query` types, because the query package is in the host (spec Q18). At the
   import SHA, they import those types only for javadoc links. The same holds for the javadoc links in
   `store.spi.DerivationPlugin` (to the host's `AdapterDescriptor` types), in `spi.object.Page` (to `BrowsePort`) and in
   the testkit's query `package-info` (to `org.sequeless.spi.query`). In the copy, each of these links is `{@code ...}`
   text.
2. **Store architecture rules (spec G3).** `store-core/src/test/java/org/sequeless/store/ArchitectureTest.java` is new.
   It carries the Command subset of the host's `ArchitectureTest` rules: SPI and API depend only on the JDK and the
   released contracts, core depends only on the allowed packages, and neither layer depends on Spring, Lombok or Jena,
   and core does not depend on JDBC or Temporal.
3. **Test-only schema (spec G1 and Q-E).** `store-postgres-jsonb-adapter/src/test/.../StoreTestSchema.java` is new. It
   runs the Command set through the hook between Command V6 and V7, and creates `sq_searchable_property` with a copy of
   the Query set's V1 table. Ten copied integration tests change one line each, from
   `PostgresMigrations.migrate(dataSource)` to `StoreTestSchema.migrate(dataSource)`. These tests are
   `PostgresAutomationFailureRecorderIT`, `PostgresObjectStoreContractIT`, `PostgresOntologyDocumentStoreContractIT`,
   `PostgresOutboxClaimIT`, `PostgresOutboxDecodeFailureIT`, `PostgresOutboxIndexV10IT`, `PostgresOutboxPortIT`,
   `PostgresQueryStoreAggregateContractIT`, `PostgresQueryStoreIndexUsageIT` and `PostgresSearchVectorBackfillIT`.
4. **Settling test (spec G4).** `PostgresMigrationsSettlingIT` has only the command-only cases: fresh database, frozen
   post-P7, post-P2 and post-P3 pairs, re-migrating an up-to-date database, and a command-only write that must fail. The
   host's version of the test has the cut-over and P2a cases (frozen `3328993` and `fbb82c5`), the Query-history cases
   and the default-write cases.
5. **Frozen-sets test.** `PostgresMigrationFrozenSetsTest` has no Query-set cases. Its Command-set checks are the same as
   at the import SHA. The teardown `TRUNCATE` of `PostgresQueryStoreIndexUsageIT` does not name `sq_index_registry`,
   because the store does not create that Query-set table. Its test methods are the same as at the import SHA.
6. **New build files.** The three module POMs, the aggregator's module list, the release-please entry for
   `store-postgres-jsonb-adapter` (initial version 0.1.0, skip-snapshot), and the Sonar coverage path for that module.

## Not carried, and known stale text

- **Host rule `noAdapterDependsOnCore` (adapters must not depend on core).** It covers `org.sequeless.store.postgres..`,
  but the test of store-core cannot see the adapter classes, so the rule cannot run there. This repository does not
  have the rule. The host's `ArchitectureTest` has it, and it applies to these classes because the host has them on its
  classpath (prototype #233, `6885cea`). Where the rule belongs is an open question, because spec G3 puts the store
  rules in store-core.
- **Stale javadoc in the copy.** Some copied javadoc names prototype items: the `sequeless-app` ArchUnit rules,
  `sequeless-spi-testkit`, `DefaultTriggerEvaluator` and sections of `plan.md`. The `package-info` of `store.postgres`
  says that this module has the Query set, and that `PostgresPersistenceAutoConfiguration` comes in a later task. The
  `package-info` of `store.core` says that the module POM has the `bannedDependencies` rule. The parent POM has that
  rule, and each core module POM sets `sequeless.enforcer.core.skip` to `false` to apply it. These lines are the same
  as at the import SHA. A follow-up can correct them.
- **Classpath condition for the default migrate.** `PostgresMigrations.migrate(DataSource)` runs the Query set from the
  classpath. In this repository that path is exercised by nothing, because the tests use the command-only hook. The host
  must carry `query-postgres-jsonb-adapter` at runtime.
- **`junit-jupiter-api` is declared** in store-core and store-postgres at test scope, because `dependency:analyze` with
  `failOnWarning` reports it as used undeclared without the explicit entry.

## Not copied

These items are in the prototype at the import SHA. This repository does not have them.

- `PostgresPersistenceAutoConfiguration`, `PostgresPersistenceProperties`, `PostgresAdapterDescriptorProvider` and
  `PostgresMigratingDataSource`, and their Spring registration files (Q8, Q-A). The prototype host has them.
- The frozen directories `frozen-migrations/3328993` and `frozen-migrations/fbb82c5` (Q-B). The prototype host has them.
- The Query migration set and `frozen-migrations/post-p7/query` (Q15 and Q23). `query-postgres-jsonb-adapter` in
  `sequeless-query` has the Query migration set.
- `AdapterDescriptor`, `AdapterDescriptorProvider` and `SpiVersion` (Q22). The prototype host has them in `sequeless-app`,
  in package `org.sequeless.spi` (prototype #237).
- The Query and browse ports and their types, in package `org.sequeless.spi.query`. The prototype host has them.
