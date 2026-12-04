# Lifecycles

### Business object

```mermaid
stateDiagram-v2
    direction LR
    [*] --> Live: add (version 1, initial state if the type has a state machine)
    Live --> Live: edit (version + 1)
    Live --> Live: fire, signal or fireAutomated (state S to state T, version + 1)
    Live --> Deleted: delete (deleted_at set, version + 1)
    Deleted --> [*]
    note right of Deleted
        find and typesOf skip the row.
        No code clears deleted_at.
    end note
```

A transition starts from the current state. An object of a type without a state machine has no state, so it cannot
transition (`DefaultTransitionService.java:146-148`).

### Outbox row

```mermaid
stateDiagram-v2
    direction LR
    [*] --> Pending: commit inserts the row (processed_at NULL, fail_count 0)
    Pending --> Processed: handler returns (processed_at set in the same transaction)
    Pending --> Pending: handler throws (transaction cancelled, then fail_count + 1)
    Pending --> DeadLettered: third failure (dead_lettered_at and error set)
    Processed --> [*]
    DeadLettered --> [*]
    note right of Pending
        claimNext takes the oldest row of a requested kind
        with FOR UPDATE SKIP LOCKED.
    end note
```

Source: `PostgresOutboxPort.java:69-152`.

- `claimNext` claims one row, calls the handler and sets `processed_at`, all in one transaction.
- If the handler throws an exception, the database cancels that transaction. A second transaction then adds one to
  `fail_count`.
- At three failures, the row gets `dead_lettered_at` and `error`, and `claimNext` skips it. Its `processed_at` stays
  NULL.
- Migrations V8, V9 and V11 set `processed_at` on open rows of older kinds, for example `ActionRequest`.

