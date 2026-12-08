# Dinez

## Use of AI assistants

| Tool | Where | Purpose |
|---|---|---|
| Claude (Anthropic) | API and screen of the ticket assignment slice (REQ-04): `src/backend/.../turn/{application,persistence,presentation}`, `src/backend/.../presentation/ApiExceptionHandler`, `src/frontend/src/pages/TicketAssignmentPage.tsx`, `src/frontend/src/api/tickets.ts`, their tests, `docs/dev/code/ticket_api.md`, ADR-0006 | Generate the code from the team's requirements and design. The team reviews it and must be able to explain all of it. |
| Claude Code (Anthropic) | Embedded PostgreSQL for the tests (SCRUM-25): test configuration and `pom.xml` under `src/backend/`, ADR-0010, related documentation | Research the options, implement the chosen one and write the documentation. The team reviews it and must be able to explain all of it. |
