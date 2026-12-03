# Design Preferences

## Philosophy

Design decisions in this project should prioritise:

1. **Minimal and modular.** Implement only what's needed. Avoid over-engineering or speculative design.
2. **Maintainable.** Favour clarity, loose coupling and high cohesion.
3. **Open to evolve.** Design to support future alternatives without major rewrites. Avoid locking into a single implementation.

## Architectural pattern: hexagonal (ports and adapters)

`store-core` has three layers. `ArchitectureTest` (`store-core/src/test/java/org/sequeless/store/ArchitectureTest.java`)
enforces the rules between them:

- **`org.sequeless.store.api`**: the inbound types that callers use. Public.
- **`org.sequeless.store.spi`, `org.sequeless.spi.object` and `org.sequeless.spi.outbox`**: the ports that adapters
  implement, and their value types. Public.
- **`org.sequeless.store.core`**: the use cases. Their interfaces are in `org.sequeless.store.core.api`.

The api and spi layers use only the JDK, the released kernel and ontology contracts, and each other. The core layer
also uses the expression API, the filter API, Jackson 2 databind and SLF4J. No layer uses Spring, Lombok or Jena, and
the core layer does not use JDBC or Temporal. The parent POM Enforcer rule bans Spring, Jena and Lombok in `store-core`
and `store-testkit`. Adapter modules, such as `store-postgres-jsonb-adapter`, can use Spring.

## Adapter strategy

Each port has a default adapter, and a configuration property selects it, not code branching
or feature flags. Contract tests in a testkit module hold every adapter to the same guarantees.

## How agents should apply this

When grilling or recommending architecture:

1. **Ask about boundaries.** Does this logic belong in the core, or behind a new port in an adapter?
2. **Prefer ports to magic.** Propose a new port before baking a cross-cutting concern into core.
3. **Sketch adapters.** Suggest two or three plausible adapter implementations before settling a port.
4. **Avoid premature unification.** Don't merge similar concerns into one port until they share semantics.
5. **Configuration over code.** Recommend configurable adapter selection, not compile-time choices or constants.

## Reference

- **Decision records**: `docs/adr/`. Consult them before revisiting a design choice.
- **Glossary**: `GLOSSARY.md`, read before ADRs.
