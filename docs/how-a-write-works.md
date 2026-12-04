# How a write works

### Add a business object

```mermaid
sequenceDiagram
    autonumber
    actor Caller
    participant S as DefaultBusinessObjectService
    participant Src as SchemaSource and BehaviourSource
    participant Authz as AuthorizationPort
    participant Val as ValidationPort
    participant Store as PostgresObjectStore
    participant DB as PostgreSQL
    Caller->>S: add(scope, type, properties)
    S->>Src: read the schema and the behaviour of the tenant
    S->>S: resolve the type
    S->>Authz: decide(scope, ADD, type IRI)
    Authz-->>S: AccessDecision
    S->>S: coerce the values and run the structural checks
    S->>Val: validate(scope, schema, candidate)
    Val-->>S: violations
    S->>Store: commit(scope, change set with Create and ObjectCreated)
    Store->>DB: BEGIN
    Store->>DB: INSERT sq_object row with version 1
    Store->>DB: INSERT sq_outbox row of kind ObjectCreated
    Store->>DB: COMMIT
    Store-->>S: CommitResult
    S-->>Caller: BusinessObject
```

Source: `DefaultBusinessObjectService.java:127-178`, `PostgresObjectStore.java:113-138`.

- A denied decision stops the call with `AuthorizationException`. A violation stops it with `ValidationException`. The
  commit does not occur in these two cases.
- `edit` follows the same steps. It also reads the current object, and it writes version + 1 with an `ObjectUpdated`
  entry.
- `delete` reads only the schema, and it does not call `ValidationPort`. Its `ObjectDeleted` entry holds a snapshot of
  the properties.
- For an update or a delete, the commit locks the row with `SELECT ... FOR UPDATE`. A different stored version causes
  `StaleObjectException` (`PostgresObjectStore.java:192-209`).

### Fire a transition

```mermaid
sequenceDiagram
    autonumber
    actor Caller
    participant T as DefaultTransitionService
    participant Authz as AuthorizationPort
    participant Store as ObjectStorePort
    participant SM as StateMachineInterpreter
    participant Expr as ExpressionPort
    participant Auto as AutomationSource
    Caller->>T: fire(scope, type, id, transitionName, expectedVersion)
    T->>T: read the schema and the behaviour, resolve the type
    T->>Authz: decide(scope, TRANSITION, type IRI)
    T->>Store: find(scope, id)
    Store-->>T: BusinessObject in state S
    T->>SM: availableTransitions(scope, behaviour, object)
    SM->>Expr: evaluate each guard
    SM-->>T: available transitions
    T->>T: match the transition from state S, check the USER_ACTION trigger
    T->>Auto: automation(tenant)
    T->>T: check that all parts have the same ontology version
    T->>Store: commit(scope, change set with Update to state T and TransitionFired)
    Store-->>T: CommitResult
    T-->>Caller: BusinessObject in state T
```

Source: `DefaultTransitionService.java:114-161`, `:324-360`.

- `fire` accepts only a transition with a user-action trigger. It does not call `ValidationPort`, because a transition
  changes only the state.
- `signal` fires the first transition from the current state that has an external signal trigger with the given name.
- `fireAutomated` is for automation. It does not authorize, and it returns an empty result on a mismatch.
- Each of the three methods commits one `Update` and one `TransitionFired` entry in one change set.

### Recompute a materialised property

`DefaultDerivationRecomputer.recompute` reads an outbox entry and finds each target object that a derivation rule links
to the changed object. For each target, it calculates the value through `QueryPort` or a `DerivationPlugin`. It commits
only a changed value. It tries again on `StaleObjectException`, up to `maxAttempts` times. It does not authorize or
validate this write (`DefaultDerivationRecomputer.java:108-251`).

