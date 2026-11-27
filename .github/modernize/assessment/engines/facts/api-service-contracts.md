# API & Service Communication Contracts

The application exposes a synchronous REST API for authentication, user management, projects, timesheets, and reports. The OpenAPI specification is maintained in [`docs/openapi.yaml`](../../../../../docs/openapi.yaml); there are no asynchronous API or message-broker flows.

## Service Catalog

| Service | Port | Category | Purpose |
|---|---:|---|---|
| React frontend (Vite development server) | 5173 | Client | Renders login, timesheet, report, and Admin user-management screens; proxies `/api` during development. |
| Timesheet backend | 8080 | API Layer / Business | Authenticates users, applies access and business rules, serves REST endpoints, and persists data. |
| PostgreSQL container | 5432 | Infrastructure | Stores users, seeded projects, and timesheets. |

The frontend is source-built from `frontend/`; the backend is source-built from `backend/`. Docker Compose runs only the third-party PostgreSQL image.

## API Endpoints Inventory

All paths below are relative to the `/api` server base. There is no URL or header API version prefix.

| Service | Method | Path | Request Type | Response Type |
|---|---|---|---|---|
| AuthController | POST | `/auth/login` | `LoginRequest` JSON; CSRF header | `CurrentUserResponse`; 200, 400, 401 |
| AuthController | POST | `/auth/logout` | Session cookie; CSRF header | Empty; 204, 401, 403 |
| CurrentUserController | GET | `/me` | Session cookie | `CurrentUserResponse`; 200, 401 |
| UserController | GET | `/users` | ADMIN session | `List<UserResponse>`; 200, 401, 403 |
| UserController | POST | `/users` | ADMIN session, `CreateUserRequest` JSON, CSRF header | `UserResponse`; 201, 400, 401, 403, 409 |
| UserController | PATCH | `/users/{id}` | ADMIN session, path ID, partial `UpdateUserRequest` JSON, CSRF header | `UserResponse`; 200, 400, 401, 403, 404, 409 |
| ProjectController | GET | `/projects` | Session cookie | `List<ProjectResponse>` containing active projects; 200, 401 |
| TimesheetController | GET | `/timesheets` | Session cookie; date, project, page, and size query parameters | `PageResponse<TimesheetResponse>`; 200, 400, 401 |
| TimesheetController | GET | `/timesheets/{id}` | Session cookie; path ID | `TimesheetResponse`; 200, 401, 403, 404 |
| TimesheetController | POST | `/timesheets` | Session cookie, `CreateTimesheetRequest` JSON, CSRF header | `TimesheetResponse`; 201, 400, 401, 404 |
| TimesheetController | PUT | `/timesheets/{id}` | Session cookie, path ID, `UpdateTimesheetRequest` JSON, CSRF header | `TimesheetResponse`; 200, 400, 401, 403, 404 |
| TimesheetController | DELETE | `/timesheets/{id}` | Session cookie, path ID, CSRF header | Empty; 204, 401, 403, 404 |
| TimesheetReportController | GET | `/reports/timesheets` | Session cookie; date, project, and optional user query parameters | `TimesheetReportResponse`; 200, 400, 401, 503 |

## Management & Observability Endpoints

| Service | Endpoint | Custom Metrics |
|---|---|---|
| Timesheet backend | None found; Spring Boot Actuator is not configured | None found |

OpenAPI is provided as a checked-in specification, not as a runtime Swagger UI endpoint.

## DTOs & Contracts

Request DTOs are `LoginRequest`, `CreateUserRequest`, `UpdateUserRequest`, `CreateTimesheetRequest`, and `UpdateTimesheetRequest`. Response DTOs are `CurrentUserResponse`, `UserResponse`, `ProjectResponse`, `TimesheetResponse`, `PageResponse<T>`, `TimesheetReportItem`, `TimesheetReportResponse`, and `ApiErrorResponse`. They are Java records and therefore immutable API values; `PageResponse<T>` is a generic pagination envelope.

The API does not expose persistence entities as response contracts. `TimesheetReportItem` is an aggregated response value, not a gateway DTO combining remote services. Request and response schemas, role behavior, and error bodies are documented in [`docs/openapi.yaml`](../../../../../docs/openapi.yaml). PostgreSQL relationships are summarized in [`docs/data-model.md`](../../../../../docs/data-model.md). Jackson handles JSON serialization, including ISO date and timestamp values.

## Communication Patterns

- Browser-to-API communication is synchronous HTTP/JSON. In development, Vite forwards `/api` requests to the backend.
- Controllers call services in-process; services apply authorization and business rules before using Spring Data JPA repositories. PostgreSQL is the only persistent data service.
- There are no message brokers, asynchronous flows, retries, circuit breakers, bulkheads, service discovery, load balancing, or API gateway aggregation.
- PostgreSQL must be available for the backend to start and run Flyway migrations. The frontend is started separately and calls the API.
- API authentication uses server-side `JSESSIONID` sessions, CSRF tokens on state-changing requests, and role/ownership checks. The local configuration uses HTTP; TLS is not configured in this repository.

## Service Technology Matrix

| Service | Web | Data Access | Discovery | Gateway | Actuator | Cache | Metrics |
|---|---|---|---|---|---|---|---|
| React frontend | Vite dev server | None | None | Development proxy only | None | None | None |
| Timesheet backend | Spring MVC | Spring Data JPA | None | None | None | None | None |
| PostgreSQL container | PostgreSQL server | Native SQL | None | None | Docker healthcheck only | None | None |

## Service Communication Sequence

<!-- mermaid-checked: every participant uses `participant Id as "Label"`, no \n in aliases/messages/notes, every alt/opt/loop closed by end, no `:` inside any alias -->
```mermaid
sequenceDiagram
    participant Browser as "React Browser"
    participant Vite as "Vite Proxy"
    participant Controller as "Timesheet Controller"
    participant Service as "Timesheet Service"
    participant Repository as "Timesheet Repository"
    participant Database as "PostgreSQL"

    Browser->>Vite: POST /api/timesheets with JSON, session, and CSRF token
    Vite->>Controller: Forward request to backend
    Controller->>Service: Pass validated request and authenticated principal
    Service->>Service: Check ownership and project eligibility
    Service->>Repository: Save timesheet in transaction
    Repository->>Database: INSERT timesheet row
    Database-->>Repository: Persisted row
    Repository-->>Service: Saved entity
    Service-->>Controller: TimesheetResponse
    Controller-->>Vite: HTTP 201 and response JSON
    Vite-->>Browser: HTTP 201 and response JSON
    alt Invalid request or denied ownership
        Controller-->>Vite: HTTP 400 or HTTP 403 error response
        Vite-->>Browser: Error JSON with message
    end
```
