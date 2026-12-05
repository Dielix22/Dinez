# ADR-0008: Package layout of the repository ports and adapters

Authors:
- @sereypretel

Date: 2026-12-05

## Status

Proposed

## Context

[ADR-0007](ADR-0007-persistence-layer.md) moved tickets, counters and wait limits to PostgreSQL behind ports and `JdbcClient` adapters, but it did not fix where the classes live. The result was inconsistent:

- The four `Jdbc*` adapters were spread over three `persistence` packages (`queue`, `turn`, `wait`).
- Three ports were in `<module>/domain`, but `PatientRepository` was in `turn/application`.
- [01 Project Structure](../01_project_structure.md) only said "application code" for `src/backend/`, so nothing defined the layout (ticket SCRUM-9).

## Decision

1. All repository adapters live in one package, `com.adres.urgencias.persistence`.
2. All repository ports live in `<module>/domain`. `PatientRepository` moves from `turn/application` to `turn/domain`.
3. Dependencies go from `persistence` to the domains, never the other way.
4. The layout is written in [01 Project Structure §2.1](../01_project_structure.md).

This changes no behaviour: no SQL, migration or business rule is touched. It refines where ADR-0007 places the adapters; ADR-0007 is not edited.

## Alternatives considered

- **Ports also in a single `repository` package:** rejected. The ports depend on domain types (`Patient`, `Ticket`, `TriageLevel`) and domain classes depend on the ports (`TicketAssigner` uses `TicketCounterRepository`). A shared package would create a cycle with the domains and break the direction `turn → queue → wait` ([03 Coding Conventions §5.2](../03_coding_conventions.md)).
- **Keep one `persistence` package per module:** rejected. The SQL stays in three places and the layout needs a per-module exception to explain.
- **Keep `PatientRepository` in `application`:** rejected. It is a port like the others, and the domain class `Patient` it stores is in `turn/domain`.

## Consequences

### Positive

- One place to read, review and test everything that talks to the database.
- The rule "domain never imports persistence" can be checked with a single search.
- Every port is where its domain classes are, so the rule has no exception.

### Negative and trade-offs

- `persistence/` knows the three domains, so it is a coupling point: a new table touches its module and `persistence/`.
- The rule is enforced by review and by a search, not by an automatic architecture test.