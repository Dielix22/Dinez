# ADR-0009: Repositories on Spring Data JDBC entities instead of explicit SQL

Authors:
- @sereypretel

Date: 2026-12-06

## Status

Proposed

Supersedes decision 2 of [ADR-0007](ADR-0007-persistence-layer.md) ("adapters use `JdbcClient` with explicit SQL") and the corresponding "`JdbcClient` with explicit SQL" clause in the "Unchanged from ADR-0007" statement of [ADR-0008](ADR-0008-backend-structure.md) (Decision section). The rest of ADR-0007 and ADR-0008 remains valid.

## Context

The persistence adapters (`JdbcPatientRepository`, `JdbcTicketRepository`, `JdbcTicketCounterRepository`, `JdbcWaitLimitRepository`) write every query by hand with `JdbcClient` and map rows to domain objects manually. Each new operation (for example `markAttended`, SCRUM-32) adds more SQL and more mapping code. [ADR-0008](ADR-0008-backend-structure.md) already defines where entities live (`persistence/<module>/entities`) and that they are separate from the classes of `model`. `spring-boot-starter-data-jdbc` is already a dependency, so no new library is needed.

ADR-0007 rejected annotating the domain classes with persistence annotations ([03 Coding Conventions §5.2](../03_coding_conventions.md)). That constraint still holds.

## Decision

1. **Adapters use Spring Data JDBC repositories over entity classes** in `persistence/<module>/entities`. The domain classes (`Ticket`, `Patient`) stay free of annotations; each adapter maps between entity and domain object.
2. **The ports do not change** (`TicketRepository`, `PatientRepository`, `TicketCounterRepository`, `WaitLimitRepository`): services and tests that use them are not affected.
3. **Some queries stay native where an ORM cannot express them or where atomicity/upsert semantics require it:**
   - The daily counter upsert (`INSERT ... ON CONFLICT ... RETURNING`, which relies on the row lock).
   - Queries depending on partial unique indexes.
   - `TicketRepository.markAttended(ticketId, attendedAt)` must preserve its atomic conditional update (`UPDATE ticket SET exit_time = :attendedAt WHERE ticket_id = :ticketId AND exit_time IS NULL`, including its input validations and `updated == 1` result) rather than a read-modify-save cycle, so concurrency guarantees relied upon by SCRUM-31 hold.
   - `PatientRepository.save(patient)` must preserve the existing upsert semantics (`INSERT ... ON CONFLICT (patient_id) DO UPDATE`): keeping the original `created_at` timestamp from the first registration while updating `document`, `first_name`, `last_name`, and the current `triage_level`.
4. **Flyway stays the only source of the schema.** Entities never generate or alter tables.
5. **The duplicate waiting patient is still rejected through the unique index** `uq_ticket_waiting_patient`, translated by the adapter into `DuplicatePatientException`. An integration test must prove that the exception still arrives translated.
6. **Migration is done one repository at a time**, starting with `WaitLimit`. After each repository migration, all existing business-logic unit tests and PostgreSQL integration tests (`PersistenceIntegrationTest`) must pass before moving to the next repository.
7. **The entity classes already exist in `main`** (`persistence/<module>/entities`, created by SCRUM-24). This ADR only defines how the adapters use them.

## Alternatives considered

- **Keep explicit SQL (ADR-0007):** most control and no mapping layer to learn, but every operation costs SQL plus manual mapping, which is the pain this change addresses. Rejected.
- **JPA / Hibernate:** richer features, but it adds a heavy new dependency, lazy loading and a persistence context, and encourages annotating domain classes. Rejected.
- **Annotate the domain classes directly:** less code, but it breaks conventions §5.2. Rejected (as in ADR-0007).

## Consequences

### Positive

- Less SQL and less mapping code per operation; new operations are cheaper.
- The ports and the services do not change, so the unit tests keep running without a database.

### Negative and trade-offs

- Two classes per concept (entity and domain object) and a mapping step in every adapter.
- `Patient` has an assigned id (the registration number), so Spring Data JDBC would treat `save` as an update; the upsert uses a native `ON CONFLICT` query to insert new rows and update existing ones without overwriting `created_at`.
- The counter upsert, atomic conditional `markAttended`, patient upsert, and index-based duplicate detection remain native, so explicit SQL does not disappear completely.
- The team must learn Spring Data JDBC behaviour (aggregate saves, exception wrapping), and the integration tests must cover it.
