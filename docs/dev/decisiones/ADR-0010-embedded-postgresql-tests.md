# ADR-0010: Run the integration tests on an embedded PostgreSQL

Authors:
- @hoverwars

Date: 2026-12-08

## Status

Accepted

Supersedes the Testcontainers part of decision 7 of [ADR-0007](ADR-0007-persistence-layer.md), and the related consequence about Docker. It also replaces the mention of Testcontainers in [ADR-0008](ADR-0008-backend-structure.md). Everything else in both ADRs remains valid.

> Number 0009 is used by the ADR of pull request #49.

## Context

[ADR-0007](ADR-0007-persistence-layer.md) runs the integration tests on PostgreSQL with Testcontainers, which needs Docker. The developers of the team do not use Docker. On their machines these tests are skipped while the build still succeeds, so the persistence layer and the migrations are only verified in CI.

## Decision

1. **The integration tests run on an embedded PostgreSQL 17** (`io.zonky.test:embedded-postgres`): real PostgreSQL binaries, downloaded by Maven and started by the tests, with the Flyway migrations enabled.
2. **The binaries version is pinned** in `pom.xml` (`embedded-postgres-binaries-bom`), so that every machine and CI use the same server version.
3. **Testcontainers is removed**, and no test is skipped for a missing tool.

## Alternatives considered

- **Keep Testcontainers:** requires installing and running Docker on every machine, which the team does not do. Rejected.
- **Use a PostgreSQL installed on the machine:** each developer would create and configure a test database, versions would differ between machines, and a wrong setting would let the tests erase useful data. Rejected.
- **H2:** already rejected by [ADR-0007](ADR-0007-persistence-layer.md), it cannot run the SQL of the schema.

## Consequences

### Positive

- `mvnw test` runs all the tests with no setup, on a developer machine as in CI.
- The database of the tests is disposable: no local or shared database is touched.

### Negative and trade-offs

- New test dependency. The PostgreSQL binaries are downloaded on the first build.
- The binaries are a reduced bundle: a future migration needing an extension that is not included would fail in the tests.
- The binaries are platform specific. A platform not covered by the dependencies of `pom.xml` needs one more.
