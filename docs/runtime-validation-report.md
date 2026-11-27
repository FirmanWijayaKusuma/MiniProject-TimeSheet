# Runtime Validation Report

**Generated**: 2026-11-26T14:14:14+07:00  
**Target**: `C:\kerjaan\Eksad`

## Summary

| Step | Status | Exit code | Details |
|---|---|---:|---|
| Docker infrastructure | PASS | 0 | Docker 29.7.2 available. Isolated PostgreSQL 16.16 Compose project and named volume on host port 5433; original `eksad_postgres_data` untouched. |
| Backend integration | PASS | 0 | `mvn clean test`: 33 tests, 0 failures/errors/skips; includes project CRUD, soft-delete/history, role, migration, and Swagger checks. |
| Frontend unit tests | PASS | 0 | `npm.cmd test`: 3 tests passed. |
| Frontend build | PASS | 0 | `npm.cmd run build`: TypeScript and Vite production build passed. |
| Browser acceptance | PASS | 0 | UI-01/02 were verified in the prior integrated-browser run; UI-03/04 verified against the running app in this run. UI-04 produced no POST for missing/fractional duration. |
| OpenAPI and Swagger UI | PASS | 0 | OpenAPI 3.0.3 validation: 10 paths, 16 operations, 77 internal references resolved. Integration tests confirm the UI route loads and the spec includes project management operations. |
| Project management | PASS | 0 | API integration tests cover create/update/deactivate, ADMIN authorization, duplicate/invalid input, and retained timesheet history. Frontend TypeScript/Vite build passed; page was not visually browser-tested in this run. |
| Fresh app standalone startup | PASS | n/a | User confirmed backend startup against the fresh database on port 18080. `GET /api/me` returned 401 “Autentikasi diperlukan” without a session, which is the expected unauthenticated response. |

**Overall**: PASS — AT-01–AT-05, AT-10, SW-01, and PRJ-01 API/integration checks pass. Fresh-volume startup evidence was supplied by the user after the initial debugger attempt; no retry or access to the primary volume was performed.

## Environment and test approach

- Docker: AVAILABLE — `docker info` succeeded; Docker 29.7.2.
- Node.js: AVAILABLE — v22.20.0.
- Playwright: AVAILABLE — Chromium installed with `npx.cmd playwright install chromium`; integrated browser used for UI journeys.
- Infra tier: PRIMARY (Docker Compose + real PostgreSQL). AT-10 used a distinct Compose project, named volume, and free port 5433.
- Browser tier: PRIMARY (integrated browser / Playwright interactions). UI-01–UI-04 evidence is summarized in [acceptance-tests.md](./acceptance-tests.md).
- Swagger UI dependency: `org.springdoc:springdoc-openapi-starter-webmvc-ui:2.10.1` (springdoc 2.x supports Spring Boot 3).
- Test scope was the user's Fase 8 acceptance checklist, Swagger UI integration, and the approved project CRUD expansion; no separate testing-strategy plan artifact was present.

## Fresh-volume evidence

Compose project `eksad-at10-20261126` created `eksad-at10-20261126_postgres_data` and ran image `postgres:16-alpine`. The service became healthy. At the time, direct checks showed V1/V2 applied and 3 seeded users (1 ADMIN, 2 USER) plus 4 seeded projects in both databases. The isolated suite had 27 passing tests, and the user confirmed standalone startup on port 18080 with the expected unauthenticated 401 from `GET /api/me`. This AT-10 evidence predates the later V3/V4 project catalog migrations.

The initial selected host port 55432 could not bind because Windows reserved the port range 55429–55528. The same isolated Compose setup was successfully started on port 5433. No command stopped or removed the original Compose project or its volume.

## Issues and remaining checks

| Severity | Description | Status |
|---|---|---|
| Low | The new Project management screen was not visually checked in a browser; backend integration tests and frontend build passed. | Manual visual check recommended. |
| — | The main Docker volume was not removed; Swagger exposes only the documented API contract, while API routes retain their existing auth and role checks. | AT-01–AT-05, AT-10, SW-01, and PRJ-01 API/integration PASS. |
