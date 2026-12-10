# Ticket API


| | |
|---|---|
| **Project** | Adres en Urgencias (repository `Dinez`) |
| **Scope** | HTTP contract for ticket assignment (REQ-04) and business logic contract for next patient selection and retirement (REQ-11, REQ-12) |
| **Related** | [REQ-04 v2](../../business/requirements/REQ-04_v2.md) · REQ-11 · REQ-12 · BR-TRG-02 · [02 Interaction & Data Design v2](../design/02_Interaction_and_Data_Design_v2.md) §1.1, §1.2 and §3 · [ADR-0006](../decisiones/ADR-0006-ticket-assignment-api.md) · [ADR-0007](../decisiones/ADR-0007-persistence-layer.md) · [ADR-0008](../decisiones/ADR-0008-backend-structure.md) · [ADR-0009](../decisiones/ADR-0009-orm-friendly-repositories.md) · [ADR-0010](../decisiones/ADR-0010-embedded-postgresql-tests.md) |


```mermaid
flowchart LR
    FE["Front end<br/>page /tickets"] -->|POST /api/tickets| API["API<br/>TicketController + TicketAssignmentService"]
    API -->|1. store the patient| DB[(PostgreSQL<br/>patient, ticket,<br/>ticket_counter, wait_limit)]
    API -->|"2. assignTicket(patientId, level)"| TA["Ticket assigner<br/>TicketAssigner (domain)"]
    TA -->|"counter + ticket, same transaction"| DB
```

The Triage and Registration modules do not exist yet. The page `/tickets` plays their role: it sends the patient data and the triage level. The API stores the patient and then calls the ticket assigner of the domain.

---

## 1. Assign a ticket — `POST /api/tickets`

Request body (JSON):

| Field | Type | Rule |
|---|---|---|
| `patientId` | text | Registration number. Required, at most 50 characters. |
| `document` | text | Required, at most 50 characters. |
| `firstName` | text | Required, at most 100 characters. |
| `lastName` | text | Required, at most 100 characters. |
| `level` | number | Triage level, 1 to 5. |

What the API does, in order:

1. Validates the data and rejects a patient who already has a waiting ticket.
2. Inserts the patient in the `patient` table (or updates it if the `patientId` already exists).
3. Level 2 to 5: calls `TicketAssigner.assignTicket(patientId, level)`. Level 1: stops here, the patient goes to immediate care without a ticket.

Answers:

| Case | Status | Body |
|---|---|---|
| Level 2 to 5: ticket assigned | `201` | `{"patientId": "P-1001", "level": 3, "immediateCare": false, "ticketNumber": "T3-015", "arrivalTime": "2026-11-12T15:00:00Z", "position": 3}` |
| Level 1: immediate care, no ticket | `200` | `{"patientId": "P-1001", "level": 1, "immediateCare": true, "ticketNumber": null, "arrivalTime": null, "position": null}` |
| Missing or malformed data | `400` | `{"code": "DATOS_INVALIDOS", "message": "..."}` |
| The patient already has a waiting ticket | `409` | `{"code": "PACIENTE_DUPLICADO", "message": "..."}` |

- `ticketNumber` is `T<level>-<NNN>`: a counter per level and per day. The day ends at midnight in the hospital's time zone (`app.time-zone`, default `America/Bogota`).
- `position` is the place in the queue of that level; a new ticket always goes to the end.
- `arrivalTime` is set by the server and is an ISO-8601 instant in UTC.
- The error codes are the ones defined by the domain exceptions. The front end maps them to Spanish text.
- After a `400` or a `409` nothing is stored: the patient insert runs in a transaction that is rolled back.

Example:

```bash
curl -i -X POST http://localhost:8080/api/tickets \
  -H "Content-Type: application/json" \
  -d '{"patientId":"P-1001","document":"79456123","firstName":"Jorge","lastName":"Castaño","level":3}'
```

## 2. List the waiting queue — `GET /api/tickets`

Answers `200` with the waiting tickets, most urgent level first and, within a level, in order of arrival. This is the order of the queue by level (BR-TRG-02), **not** the order in which patients will be called: the exception of REQ-11 (a ticket that exceeded its wait limit goes first) is not applied here.

`ticketDate` is part of the identity of a ticket: the number restarts every day, but a patient who is still waiting after midnight keeps the ticket of the previous day, so two waiting tickets can have the same `ticketNumber` and different `ticketDate`.

```json
[
  {"ticketDate": "2026-11-12", "ticketNumber": "T2-001", "patientId": "P-1005", "level": 2, "position": 1, "arrivalTime": "2026-11-12T15:10:00Z"},
  {"ticketDate": "2026-11-12", "ticketNumber": "T3-014", "patientId": "P-0999", "level": 3, "position": 1, "arrivalTime": "2026-11-12T14:30:00Z"}
]
```
## 3. Attend the next patient (temporary) — POST /api/tickets/next

Temporary endpoint (SCRUM-30) used while the medical care module is not implemented yet. It calls `PriorityQueueManager.nextPatient()` (REQ-11, REQ-12): the first ticket of the most urgent level, unless the first ticket of another level has exceeded its wait limit (the one that exceeded it the most goes first). The selected ticket's exit_time is set in the database.

Answers:

| Case | Status | Body |
|---|---|---|
| A waiting ticket was attended | 200 | {"ticketDate": "2026-11-12", "ticketNumber": "T2-001", "patientId": "P-1005", "level": 2, "position": 1, "arrivalTime": "2026-11-12T15:10:00Z"} |
| The waiting queue is empty | 204 | Empty body |

## 4. Current limits

- Patients, tickets, queues, daily counters and wait limits are stored in the database (ADR-0007). Application restarts do not lose persisted data as long as the database is preserved.
- Ticket assignment uses a transaction covering the patient, counter and ticket. Concurrent ticket assignments are coordinated through database counter row locks.
- Wait limits are read from `wait_limit`, but no API edits them yet (REQ-10).
- Next patient selection and retirement (REQ-11, REQ-12) are implemented in the business logic layer through `PriorityQueueManager.nextPatient()`.
- `POST /api/tickets/next` uses `nextPatient()`. If its retries are exhausted under concurrent calls, the `IllegalStateException` is not mapped yet and the API answers `500` (see the SCRUM-28 note below).
- Concurrent retirement of the same ticket is protected by a conditional database update. Full serialization of concurrent queue selections is not guaranteed.



## 5. Where each part lives

| Part | Code |
| ---- | ---- |
| Screen | `src/frontend/src/pages/TicketAssignmentPage.tsx` (route `/tickets`), calls in `src/api/tickets.ts`, texts in `src/i18n/locales/es.json` |
| HTTP | `presentation/turn/TicketController`, `presentation/ApiExceptionHandler` |
| Orchestration (store patient, then assign) | `service/turn/TicketAssignmentService` |
| Ticket assignment result | `service/turn/TicketAssignmentResult` |
| Wiring of the application components and hospital clock | `config/TurnConfig` |
| Table `patient` | `persistence/turn/repository/JdbcPatientRepository`, backed by `SpringDataPatientRepository` |
| Table `ticket` | `persistence/queue/repository/JdbcTicketRepository`, backed by `SpringDataTicketRepository` |
| Table `ticket_counter` | `persistence/turn/repository/JdbcTicketCounterRepository`, backed by `SpringDataTicketCounterRepository` |
| Table `wait_limit` | `persistence/wait/repository/JdbcWaitLimitRepository`, backed by `SpringDataWaitLimitRepository` |
| Entities (one per table, mapped with Spring Data JDBC) | `persistence/turn/entities/PatientEntity` and `TicketCounterEntity`, `persistence/queue/entities/TicketEntity` and `LevelQueueEntity`, `persistence/wait/entities/WaitLimitEntity` and `TriageLevelEntity` |
| Ticket assignment | `service/turn/TicketAssigner` |
| Priority queue management and next patient selection | `service/queue/PriorityQueueManager` |
| Waiting time limits | `service/wait/WaitTimeManager` |

Back-end paths are relative to `src/backend/src/main/java/com/adres/urgencias/`.

Repository interfaces remain unchanged. All four persistence adapters
use Spring Data JDBC over their entity classes according to ADR-0009.

Tests:

- `TicketAssignmentServiceTest`: ticket assignment business logic.
- `TicketAssignerTest`: ticket numbering and assignment rules.
- `PriorityQueueManagerTest`: queue management, patient selection and retirement.
- `WaitTimeManagerTest`: waiting time limits.
- `PersistenceIntegrationTest`: database integration.
- `EntityMappingIntegrationTest`: persistence entity mapping.
- `TicketControllerTest`: HTTP status codes and JSON responses.
- `TicketAssignmentPage.test.tsx`: frontend screen behaviour.

Business logic unit tests use in-memory repositories.
Database integration tests use embedded PostgreSQL according
to ADR-0010 and do not require Docker.



## 5. Next patient selection and retirement (SCRUM-31)

### 5.1. Business logic contract

Related requirements: REQ-11, REQ-12 and BR-TRG-02.

Related design: 02 Interaction & Data Design v2 §1.2.

Component: `service/queue/PriorityQueueManager`.

Method:

```java
public Optional<Ticket> nextPatient()
```

The operation automatically selects and removes the next
patient from the waiting queue according to the business
priority rules.

It does not require input parameters because the service
determines which patient must be attended next.

| Result | Meaning |
| ------ | ------- |
| `Optional.of(ticket)` | The selected ticket was successfully retired and contains its exit time. |
| `Optional.empty()` | No patients are waiting. |
| `IllegalStateException` | Retirement attempts were exhausted while the queue remained non-empty. |

A waiting ticket without a stored identifier also results
in an `IllegalStateException`.

### 5.2. Selection rules

1. Retrieve waiting tickets ordered by triage level and position.
2. Evaluate only the first waiting ticket of each triage
   level (II to V).
3. Obtain the waiting time limit for each evaluated level.
4. Calculate how much each ticket has exceeded its waiting
   time limit.
5. If one or more tickets exceeded their limit, select the
   ticket with the greatest exceeded waiting time.
6. Otherwise, select the first ticket of the most urgent
   available triage level.
7. Preserve FIFO ordering within each level.
8. If exceeded waiting times are equal, prefer the most
   urgent triage level.

A ticket whose waiting time is exactly equal to its limit
is not considered overdue.

The waiting time excess is calculated as:

`excess = actual waiting time - waiting time limit`

Example (using the default waiting time limits):

| Patient | Triage | Waiting time | Limit | Excess |
| ------- | ------ | ------------ | ----- | ------ |
| PAT-2   | II     | 45 min       | 30 min  | 15 min |
| PAT-3   | III    | 100 min      | 60 min  | 40 min |
| PAT-5   | V      | 250 min      | 240 min | 10 min |

Selected patient: `PAT-3`, because this patient has the
greatest exceeded waiting time.


#### Future consideration: patient reclassification (REQ-05)

The current algorithm evaluates only the first waiting ticket
of each triage level, following sequence diagram §1.2.

When REQ-05 is implemented, a reclassified ticket may retain
its original arrival time while moving to the end of another
queue. Consequently, an overdue ticket behind the first
position could be missed.

The selection rules and their interaction with FIFO ordering
must be reviewed as part of REQ-05, with additional unit
tests covering overdue reclassified patients.


### 5.3. Interaction between layers

```mermaid
sequenceDiagram
    participant P as Presentation
    participant L as PriorityQueueManager
    participant W as WaitTimeManager
    participant R as TicketRepository
    participant DB as PostgreSQL

    P->>L: nextPatient()
    L->>R: findWaitingOrdered()
    R->>DB: Retrieve waiting tickets
    DB-->>R: Waiting tickets
    R-->>L: List of tickets

    alt Queue is empty
        L-->>P: Optional.empty()
    else Patients are waiting
        loop First ticket of each available level
            L->>W: getLimit(level)
            W-->>L: Waiting time limit
        end

        L->>L: selectNextTicket()
        L->>R: markAttended(ticketId, attendedAt)
        R->>DB: Update exit_time
        DB-->>R: Updated row count
        R-->>L: Retirement result

        alt Retirement succeeded
            L-->>P: Optional.of(retiredTicket)
        else Retirement conflict
            Note over L,R: Reload the queue and retry, up to three attempts
        end
    end
```

This diagram represents the business logic contract.
The Presentation participant represents the intended
consumer of the service, not a new HTTP endpoint
implemented by SCRUM-31.

### 5.4. Persistence and concurrency

The Logic layer uses the following repository operation,
introduced in PR #47 (SCRUM-32):

```java
boolean markAttended(long ticketId, LocalDateTime attendedAt);
```

The repository records the exit time of the selected ticket
without deleting its database row.

The conditional update prevents the same waiting ticket
from being successfully retired twice.

If another request retires the selected ticket first,
the service reloads the waiting queue and repeats the
selection.

Retirement attempts are limited to three to prevent
infinite retry loops.

Full serialization of concurrent queue selections is
outside the scope of this implementation.

#### Future HTTP integration (SCRUM-28)

Retry exhaustion currently results in an IllegalStateException
when patients remain in the waiting queue.

The next-patient endpoint should map this specific concurrency
failure to HTTP 409 Conflict, with a stable error code and a
message indicating that the operation can be retried.

A dedicated concurrency exception should be considered to
distinguish retry exhaustion from other internal state errors.

HTTP exception mapping remains outside the scope of SCRUM-31.

### 5.5. Time management

`PriorityQueueManager` receives a `java.time.Clock`
through constructor dependency injection.

In production, the clock uses the configured hospital
time zone.

In unit tests, `Clock.fixed()` provides a controlled
current time, making the waiting time calculations
deterministic and reproducible.

### 5.6. Unit testing

The new business logic is tested in
`service/queue/PriorityQueueManagerTest.java`.

The unit tests use JUnit, in-memory repositories and
a fixed clock. They do not require Spring Boot,
PostgreSQL or Docker.

The tests follow the Arrange-Act-Assert (AAA) pattern:

- Arrange: initialize dependencies, create tickets
  and prepare the waiting queue.
- Act: execute `PriorityQueueManager.nextPatient()`.
- Assert: validate the selected patient, ticket state
  or expected exception.

| Test scenario | Expected result |
| ------------- | --------------- |
| Empty queue | Empty Optional |
| Single waiting patient | Successfully retired ticket |
| No exceeded waiting limits | Most urgent triage level |
| One exceeded waiting limit | Overdue patient selected |
| Multiple exceeded waiting limits | Greatest waiting time excess |
| Same triage level | FIFO ordering |
| Waiting time equals limit | No overdue priority |
| Equal waiting time excess | Most urgent triage level |
| Simulated concurrent retirement | Reload and select another ticket |
| Retry exhaustion | IllegalStateException |

The simulated concurrency unit test verifies the Logic
layer's response to a failed retirement operation.
Actual concurrent database updates are covered separately
by the persistence integration tests.


### 5.7. Validation

Backend CI validation after merging main
(commit `5810a4b`):

| Test suite | Passed | Failures | Errors | Skipped |
| --- | ---: | ---: | ---: | ---: |
| PriorityQueueManagerTest | 13 | 0 | 0 | 0 |
| Logic unit tests | 29 | 0 | 0 | 0 |
| PersistenceIntegrationTest | 14 | 0 | 0 | 0 |
| EntityMappingIntegrationTest | 5 | 0 | 0 | 0 |
| Full backend suite | 76 | 0 | 0 | 0 |

- Backend CI: BUILD SUCCESS.
- JDK 25.
- Database integration tests: embedded PostgreSQL 17.
- PriorityQueueManagerTest execution time: 0.031 seconds.

[Backend CI execution](https://github.com/Dielix22/Dinez/actions/runs/48415458792)


### 5.8. Scope

SCRUM-31 implements the business logic for next patient
selection and retirement.

Database schema changes, JDBC implementation changes,
HTTP endpoints, frontend integration and the Statistics
module are outside the scope of this task.

The tie-breaking rule for equal exceeded waiting times
and the maximum of three retirement attempts are
implementation decisions subject to team review.
