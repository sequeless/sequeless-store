# Glossary

Domain terms for this repository. Each term names the code or the document that defines it. `docs/agents/domain.md` in sequeless-home
gives the rules for this file.

**Business object**: A typed record that the store keeps for one tenant. It has an id, a type, a version, an optional
state, properties and audit data (`BusinessObject.java:28`).

**Change set**: The mutations and the outbox entries of one commit. `ObjectStorePort.commit` writes all of them in one
transaction (`ChangeSet.java:22`, `PostgresObjectStore.java:113-138`).

**Command set**: The Flyway migrations V1 and V3 to V12 in `store-postgres-jsonb-adapter`. They use the default Flyway
history table (`PostgresMigrations.java:40`, `docs/table-contract.md`).

**Command side**: The part of a Sequeless host that changes business objects. This repository holds it (`pom.xml:17`).

**Dead-lettered row**: An outbox row that failed three times. `claimNext` does not take it again
(`PostgresOutboxPort.java:51`, `:83-85`).

**Derivation plugin**: Code that calculates the value of a materialised property. `DerivationPluginRegistry` finds each
plugin by name through `ServiceLoader` (`DerivationPlugin.java:28`, `DerivationPluginRegistry.java:36`).

**Expected version**: The version that the caller read before an edit, a transition or a delete. If the stored version
is different, the commit fails with `StaleObjectException` (`PostgresObjectStore.java:192-209`).

**Frozen migration set**: A byte-for-byte copy of the Command set at an earlier step. `PostgresMigrationFrozenSetsTest`
compares each frozen file with its live file (`docs/table-contract.md`).

**Guard**: An expression on a transition. The transition is available only if `ExpressionPort` gives true for the
guard (`StateMachineInterpreter.java:114-127`).

**Materialised property**: A property whose value the store calculates from other objects, with a rollup rule or a
derivation plugin. `DerivationRecomputer` keeps the value current (`DerivationPlanner.java:165`,
`DerivationRecomputer.java:23`).

**Outbox entry**: A record of one change. The commit writes it in the same transaction as the change, and a relay reads
it through `OutboxPort` (`OutboxEntry.java:42`).

**Outbox kind**: The type name of an outbox entry. The store writes `ObjectCreated`, `ObjectUpdated`, `ObjectDeleted`
and `TransitionFired` (`OutboxEntry.java:45-60`).

**Query set**: The Flyway migrations of the Query side, in `query-postgres-jsonb-adapter`. They use the history table
`flyway_schema_history_query` (`PostgresMigrations.java:41-42`).

**Query side**: The part of a Sequeless host that reads and searches business objects. `sequeless-query` holds it.

**Scope**: The tenant and the principal of a call. `sequeless-kernel` defines it as
`org.sequeless.kernel.identity.Scope`.

**Signal**: A named external event. `signal` fires the first transition from the current state that has an external
signal trigger with that name (`DefaultTransitionService.java:268`).

**Table contract**: The names and the columns of the Command tables that other repositories read. A change to them is a
breaking change (`docs/table-contract.md`).

**Transition**: A change of a business object from its current state to a next state, as the state machine of its type
declares (`DefaultTransitionService.java:114`).
