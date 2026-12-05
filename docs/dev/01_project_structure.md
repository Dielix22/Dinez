# Project Structure

| | |
|---|---|
| **Project** | Adres en Urgencias (repository `Dinez`) |
| **Status** | Draft — proposal for team review |
| **Scope** | Repository layout, code organisation, test layout, documentation placement |
| **Related** | [02 Collaboration Workflow](02_collaboration_workflow.md) · [03 Coding Conventions](03_coding_conventions.md) · [04 Project Responsibilities](04_project_responsibilities.md) |

---

## 1. Purpose and Guiding Principles

This document defines how the repository is organised so that every team member can find, run, test and explain any part of the product. It follows the stack decision in [ADR-0001](decisiones/ADR-0001-stack-tecnologico.md) (a monolith with a Java back end and a React front end) and the accepted design documents in `docs/dev/design/`. Specific tools (build tool, libraries, linters) are deliberately **not** fixed here; they will be chosen later and documented in the README.

| # | Principle | Why |
|---|---|---|
| P1 | **One repository** for back end, front end and documentation. | Single history, atomic changes across layers, simple review. |
| P2 | **Business rules are isolated from infrastructure** and testable without a server, a database or the network. | Course requirement and ADR-0001. |
| P3 | **The code mirrors the documented architecture.** A component in the design diagram can be located in the repository by name. | Architecture documentation must match the code. |
| P4 | **Vertical slices.** Each increment crosses interface → application → domain → persistence → tests. | Iterative, incremental development. |
| P5 | **Reproducible setup.** A newcomer can clone, run and test following the README alone. | Verifiable README. |
| P6 | **Minimal ceremony.** Five students, one semester: the simplest structure that satisfies P1–P5. | Team context. |

---

## 2. Repository Layout

```text
Dinez/
├── .github/
│   └── workflows/                    # CI definition (build + tests on every PR) and deployment
├── infra/                            # Dockerfile and docker compose for production
├── src/
│   ├── backend/                      # Java application (Spring Boot, Maven)
│   │   ├── src/main/java/            #   application code (package layout: §2.1)
│   │   ├── src/main/resources/       #   configuration and Flyway migrations
│   │   └── src/test/java/            #   back-end tests (Maven convention)
│   └── frontend/                     # React + TypeScript application (Vite)
│       ├── src/                      #   application code
│       │   ├── pages/                #     one component per screen
│       │   ├── api/                  #     calls to the back end
│       │   └── i18n/                 #     user-facing text (Spanish)
│       ├── tests/                    #   front-end tests
│       ├── index.html                #   entry point
│       ├── package.json              #   scripts and pinned dependencies
│       ├── package-lock.json         #   lock file (committed)
│       ├── vite.config.ts            #   Vite and Vitest configuration
│       ├── tsconfig.json             #   TypeScript configuration
│       └── README.md                 #   build, run and test commands
├── docs/
│   ├── business/                     # the problem: requirements, user stories, domain material
│   │   └── requirements/
│   ├── dev/                          # the solution and how we build it
│   │   ├── code/                     #   code-related documentation, e.g. how to run the solution
│   │   ├── design/                   #   architecture and detailed design
│   │   └── decisiones/               #   ADR / RFC
│   └── templates/                    # ADR, RFC, requirement and design templates
├── .editorconfig
├── .gitattributes
├── .gitignore
└── README.md                         # what it is, how to run, how to test, AI-use disclosure
```
### 2.1 Back-end package layout

The Java code lives under `com.adres.urgencias`. Each design component group is a module; the repository adapters are the only code outside the modules that talks to the database.

```text
com.adres.urgencias/
├── <module>/                 # turn, queue, wait: one per group of components of the design
│   ├── domain/               #   entities, domain services and the PORTS
│   │                         #   (repository interfaces). No framework imports.
│   ├── application/          #   use-case orchestration (services, transactions)
│   └── presentation/         #   controllers and DTOs of that module
├── persistence/              # ALL repository adapters (Jdbc*): the only place
│                             #   that talks to the database
├── shared/domain/            # types used by several modules (Ticket, TriageLevel, exceptions)
├── presentation/             # cross-module web concerns (error handler, error format)
└── config/                   # framework configuration
```

Rules:

1. **Ports** (`*Repository` interfaces) live in `<module>/domain`, next to the domain classes that use them.
2. **Adapters** (`Jdbc*` classes) live only in `persistence/`. SQL is written nowhere else.
3. Dependencies go from `persistence` to `domain`, never the other way. Domain code never imports `persistence` (see [03 Coding Conventions §5.2](03_coding_conventions.md)).
4. The tests mirror these packages under `src/test/java`.

The reasons are in [ADR-0008](decisiones/ADR-0008-persistence-package-layout.md).

Rules:

1. **`src/backend/` and `src/frontend/` are independent projects inside one repository**, each with its own dependency file (at the root of its folder), its own `tests/` folder next to the application code and its own README section for build, run and test commands. All product code lives under `src/`; the repository root only holds configuration and documentation. A top-level section of the root `README.md` gives the exact commands to run the whole product.
2. **`docs/business/`** holds the *problem* (requirements, user stories, domain material); **`docs/dev/`** holds the *solution and the way we work* (design, decisions, conventions); **`docs/templates/`** holds the document templates. Do not mix them.
3. **Nothing generated or machine-specific is committed**: build output, dependency folders, IDE settings, logs, local database files, `.env` files.
4. **Dependency lock files and any build-tool wrapper are committed**, so that everyone builds with the same versions.
5. **Large binaries are avoided**; the PDFs already in `docs/business` are the exception.
6. The root `README.md` is the entry point for an outsider and is kept in sync with the real commands.

---

## 3. Build, Run and Test Entry Points

Whatever tools are chosen, the README documents and CI runs exactly the same commands:

| Goal | Expectation |
|---|---|
| Run the back end | One documented command, with demo data, no manual configuration |
| Run the front end | One documented command |
| Run all back-end tests | One command, includes the coverage check |
| Run all front-end tests | One command |
| Check formatting | One command, same one as in CI |

Configuration has working defaults: the application must start without hand-set environment variables. Anything environment-specific (database location, ports) is overridable but never required. No secrets are committed.

### 3.1 Database and seed data

| Item | Convention |
|---|---|
| Schema | Versioned in the repository as ordered, numbered migration scripts. **A merged migration is never edited**; add a new one. |
| Seed data | A separate set of scripts, not applied in automated tests. It covers all five triage levels, expired and non-expired waits, empty and full queues, duplicates and other edge cases. |
| Local setup | Scripted or containerised so that nobody configures the database by hand; documented in the README. |

---

## 4. Documentation Placement

| Content | Location | Format |
|---|---|---|
| Requirements | `docs/business/requirements/` | Markdown, versioned by file suffix (`_v2`) as today |
| Architecture and detailed design | `docs/dev/design/` | Markdown + Mermaid |
| Decisions | `docs/dev/decisiones/` (`ADR-NNNN-…`, `RFC-NNNN-…`) | From `docs/templates/` |
| Engineering conventions | `docs/dev/` | Markdown, English |
| Learning log (what we learned / what changed / evidence, one row per finding) | `docs/business/evolution_log.md` | Markdown table, appended each delivery |

Documentation changes ship in the **same PR** as the code they describe; diagrams must render on GitHub. If the code and a diagram disagree, the PR that introduced the gap is incomplete.

