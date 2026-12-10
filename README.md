# Dinez — Adres en Urgencias

Emergency-department waiting-room management, built for the course *Software Engineering I* (Universidad Nacional de Colombia, 2026-II, Group 3).

Once a patient has been classified by Triage (levels I to V), the system **assigns a priority ticket** (e.g. `T3-015` = 15th level-3 ticket of the day), **places it in the queue of its level**, and keeps the order of attention (level II before III before IV before V, first come first served inside a level, with configurable maximum wait times per level).

The application is a monolith delivered as a service: a Java back end exposes a REST API under `/api` and, in production, also serves the React front end from the same container.

---

## 1. Run the project

Full instructions, prerequisites and troubleshooting are in:

| Part | Documentation |
|---|---|
| Back end | [Back-end Setup and Execution](docs/dev/code/backend_setup.md) |
| Front end | [Front-end Setup and Execution](docs/dev/code/frontend_setup.md) |
| Database schema | [Database Migrations](docs/dev/code/database_migrations.md) |
| Production | [Deployment](docs/dev/code/deploy.md) |

### Quick summary

Prerequisites: JDK 25, Node.js 22.12+ (npm), and PostgreSQL 17 with a database named `urgencias_db` (only needed to *run* the back end, not to test it). The Maven Wrapper is included, so Maven is not required. Connection settings default to `postgres` / `postgres` on `localhost:5432`; override them with `DB_URL`, `DB_USER` and `DB_PASSWORD` if needed.

Optional database with Docker:

```bash
docker run -d --name urgencias-db -p 5432:5432 -e POSTGRES_PASSWORD=postgres -e POSTGRES_DB=urgencias_db postgres:17-alpine
```

**Back end** (from `src/backend`; on Windows use `.\mvnw.cmd` instead of `sh mvnw`):

```bash
cd src/backend
sh mvnw test                # run all tests (uses an embedded PostgreSQL, no setup)
sh mvnw spring-boot:run     # start the API on http://localhost:8080
```

**Front end** (from `src/frontend`, with the back end already running):

```bash
cd src/frontend
npm ci                      # install the pinned dependencies
npm test                    # run all tests
npm run format:check        # check formatting (same check as CI)
npm run build               # type-check and build for production
npm run dev                 # start the app on http://localhost:5173
```

The ticket assignment screen is at <http://localhost:5173/tickets>.

---

## 2. Technologies

| | Technologies | Why |
|---|---|---|
| **Back end** | Java 25, Spring Boot (Web MVC, Validation, Spring Data JDBC), Flyway (schema migrations), PostgreSQL 17, Maven (wrapper), JUnit 5 + Spring Boot Test, embedded PostgreSQL for tests | [ADR-0001](docs/dev/decisiones/ADR-0001-stack-tecnologico.md), [ADR-0004](docs/dev/decisiones/ADR-0004-backend-tooling.md), [ADR-0007](docs/dev/decisiones/ADR-0007-persistence-layer.md), [ADR-0010](docs/dev/decisiones/ADR-0010-embedded-postgresql-tests.md) |
| **Front end** | React 19, TypeScript, Vite, React Router, Material UI (MUI), i18next / react-i18next, Vitest + Testing Library, Prettier | [ADR-0003](docs/dev/decisiones/ADR-0003-frontend-tooling.md) |
| **Infrastructure** | Docker (multi-stage image), Docker Compose, GitHub Actions | [ADR-0005](docs/dev/decisiones/ADR-0005-production-deployment.md) |

All architecture decisions are in [`docs/dev/decisiones/`](docs/dev/decisiones/).

---

## 3. Automated scripts (GitHub Actions)

The workflows are in [`.github/workflows/`](.github/workflows/).

| Workflow | When it runs | What it does |
|---|---|---|
| [`backend.yml`](.github/workflows/backend.yml) — *Backend CI* | On every pull request to `main` that changes `src/backend/**` | Sets up JDK 25 and runs `./mvnw test`. |
| [`frontend.yml`](.github/workflows/frontend.yml) — *Frontend CI* | On every pull request to `main` that changes `src/frontend/**` | Sets up Node 24, then runs `npm ci`, `npm run format:check`, `npm test` and `npm run build`. |
| [`deploy.yml`](.github/workflows/deploy.yml) — *Deploy* | On every push to `main` (i.e. every merged pull request) | Builds the Docker image (front end embedded in the back end jar), copies it and `compose.yml` to the server over SSH, starts it with `docker compose up -d` and waits until the container is healthy. |

A pull request must pass these checks before it is merged. Details: [Deployment](docs/dev/code/deploy.md) and [02 Collaboration Workflow](docs/dev/02_collaboration_workflow.md).

---

## 4. Project structure and conventions

The repository layout, the organisation of the back-end packages and the placement of tests and documentation are defined in [01 Project Structure](docs/dev/01_project_structure.md). The related conventions are in [02 Collaboration Workflow](docs/dev/02_collaboration_workflow.md), [03 Coding Conventions](docs/dev/03_coding_conventions.md) and [04 Project Responsibilities](docs/dev/04_project_responsibilities.md).

```text
.github/workflows/   CI and deployment
infra/               Dockerfile and compose file for production
src/backend/         Java application (Spring Boot) and its tests
src/frontend/        React + TypeScript application (Vite) and its tests
docs/business/       the problem: requirements, deliveries
docs/dev/            the solution: design, decisions (ADR/RFC), conventions, setup guides
docs/templates/      document templates
```

---

## 5. Work done

| Item | Reference |
|---|---|
| **REQ-04** — Assignment of a priority ticket number from the Triage result | [REQ-04 v2](docs/business/requirements/REQ-04_v2.md) |
| **Use case 1** — Add a patient to the waiting queue (REQ-04) | [Interaction & Data Design v2, §1.1](docs/dev/design/02_Interaction_and_Data_Design_v2.md) · [Delivery 1](docs/business/delivery/delivery-1/delivery-1.md) · [Ticket API](docs/dev/code/ticket_api.md) · [ADR-0006](docs/dev/decisiones/ADR-0006-ticket-assignment-api.md) |
| **Use case 2** — Remove the highest-priority patient from the waiting queue (REQ-11) | [Interaction & Data Design v2, §1.2](docs/dev/design/02_Interaction_and_Data_Design_v2.md) · wait limits (`WaitTimeManager`), ordered queue (`PriorityQueueManager.getOrderedList`) and `markAttended` in the persistence layer |

Design documents: [Architectural and Detailed Design v2](docs/dev/design/01_Architectural_and_Detailed_Design_v2.md) · [Interaction and Data Design v2](docs/dev/design/02_Interaction_and_Data_Design_v2.md).

---

## 6. AI notice

AI assistants were used in this project. The team reviews all generated content and must be able to explain all of it.

| Tool | Where | Purpose |
|---|---|---|
| Claude (Anthropic) | API and screen of the ticket assignment slice (REQ-04): `src/backend/.../turn/{application,persistence,presentation}`, `src/backend/.../presentation/ApiExceptionHandler`, `src/frontend/src/pages/TicketAssignmentPage.tsx`, `src/frontend/src/api/tickets.ts`, their tests, `docs/dev/code/ticket_api.md`, ADR-0006 | Generate the code from the team's requirements and design. The team reviews it and must be able to explain all of it. |
| Claude Code (Anthropic) | Repository-wide: back-end and front-end code and tests, setup and design documentation, and this README | Command-line coding assistant working directly in the repository: implements tickets, writes tests and documentation, and refactors. Every change goes through the normal pull request review and CI. |
| ChatGPT (OpenAI) | General support across the project (to be refined by the team) | Conversational assistant used to discuss design options, clarify requirements and draft or review text and code snippets. The team reviews everything before it is used. |
| Codex (OpenAI) | Code in the repository (to be refined by the team) | Coding assistant used to generate and refactor code and tests. Every change goes through the normal pull request review and CI. |
