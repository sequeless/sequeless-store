# Contributing to sequeless-store

## Setup

Requires JDK 25. The Maven wrapper (`./mvnw`) is committed, so no local Maven install is needed.
The devcontainer (`.devcontainer/`) provides a ready JDK 25 toolchain.

Each of the three modules compiles with `--release 25` (`maven.compiler.release` in its POM). The parent POM rejects a
build JDK older than 25. Maven reads the `github` package registry, so a read token is necessary:

```bash
export GITHUB_PACKAGES_TOKEN=<token with read:packages>
make verify    # confirm a green baseline
```

Add a server with the id `github` to `~/.m2/settings.xml`. Set its password to `${env.GITHUB_PACKAGES_TOKEN}`. The
`sequeless-build` README shows the full entry. CI uses the organization secret `PACKAGES_READ_TOKEN` in its place.

The repository has no local git hooks. CI checks the PR title against Conventional Commits.

## Workflow

1. **Branch** off `main`.
2. **Make the change** with tests. The test is the specification. Format with `make fmt`.
3. **Verify** with `make verify`.
4. **Commit** using Conventional Commits.
5. **Open a PR** following the template. The `pr-title.yml` check lints the PR title with commitlint.
6. **Merge by rebase.** The repository permits only rebase merges, so each commit of the PR goes to `main`.
   release-please reads each commit message.

## Conventional Commits

`feat`, `fix`, `docs`, `style`, `refactor`, `perf`, `test`, `build`, `ci`, `chore`, `revert`.
Use `feat!:` or a `BREAKING CHANGE:` footer for majors. release-please calculates versions and changelogs from the
commit messages on `main`. Never hand-edit a `CHANGELOG.md`.

## Recording a decision (ADR)

`make new-adr title="Short title"` scaffolds the next-numbered record under `docs/adr/`. Fill in
Context, Decision and Consequences. ADRs are immutable: supersede with a new one instead of editing.

## Quality gates

`make verify` runs Spotless (format), the Enforcer rules, `dependency:analyze` and the ArchUnit rules in
`ArchitectureTest`. The Enforcer bans Spring, Jena and Lombok in `store-core` and `store-testkit`. CI also builds the
release-profile javadoc for each PR. The CodeQL workflow analyzes the Java code. SonarQube Cloud analyzes each PR
through its GitHub app.

## Coverage (JaCoCo)

The parent POM attaches the JaCoCo agent to the unit tests and the integration tests. At `verify`, JaCoCo writes a
report for each module in `<module>/target/site/jacoco/`. The build has no coverage threshold.
