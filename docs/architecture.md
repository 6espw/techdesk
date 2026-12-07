# TechDesk Architecture

## 1. Overview

TechDesk is a **modular monolith**: one Spring Boot application with one PostgreSQL
database, and one React single-page application (SPA) in the browser.

```mermaid
flowchart LR
    Browser["Browser<br/>React SPA"] -->|"HTTP /api/* (JSON)"| Vite["Vite dev server :5173<br/>(proxy, dev only)"]
    Vite -->|"forwards /api/*"| API["Spring Boot API :8080"]
    API -->|"JDBC (HikariCP pool)"| DB[("PostgreSQL 17<br/>Docker :5432")]
    Flyway["Flyway migrations"] -. "runs at startup" .-> DB
```

Why a monolith and not microservices? A helpdesk built by one developer has one team,
one deployment and one database. Microservices would add network calls, distributed
transactions and deployment complexity without any benefit. A *modular* monolith still
keeps features separated in code, so a module could be extracted later if it ever needed to be.

## 2. Backend structure

Code is grouped **by feature first, then by layer**:

```
com.techdesk
├── TechDeskApplication.java
├── health/              ← Phase 1
│   ├── HealthController.java
│   ├── HealthService.java
│   ├── HealthResponse.java   (DTO)
│   └── HealthStatus.java
├── common/              ← shared: exception handling, base config (Phase 2)
├── auth/                ← login, logout, current user (Phase 2)
├── user/                ← user management (Phase 2)
├── ticket/              ← tickets, categories, comments, activity (Phases 3–4)
├── asset/               ← assets, network interfaces (Phase 5)
└── dashboard/           ← statistics (Phase 7)
```

Inside each feature package the layers have strict responsibilities:

| Layer | Responsibility | Must not |
|-------|----------------|----------|
| **Controller** | Map HTTP ⇄ Java, validate request DTOs, choose status codes | Contain business rules or call repositories |
| **Service** | Business rules, transactions (`@Transactional`), authorization checks | Know about HTTP |
| **Repository** | Database access via Spring Data JPA | Contain business rules |
| **Entity** | JPA mapping of a table | Be returned directly from controllers |
| **DTO** | Shape of API requests/responses (Java `record`s) | Contain logic |

Request flow: `HTTP request → Controller → Service → Repository → PostgreSQL`, and the
service maps entities to DTOs before returning.

**Why DTOs instead of returning entities?** Entities mirror the database. Returning them
leaks internal fields (e.g. password hashes), creates lazy-loading errors during JSON
serialisation, and couples the API contract to the table layout.

## 3. Frontend structure

```
frontend/src
├── main.jsx            ← React entry point
├── App.jsx             ← layout (routing added in Phase 2)
├── index.css           ← Tailwind CSS import
├── api/                ← one module per backend resource (fetch wrappers)
├── components/         ← reusable UI components
└── pages/              ← one component per screen (from Phase 2)
```

All HTTP calls live in `src/api/`, never directly inside components, so the API base
path, error handling and (later) authentication headers are handled in one place.

## 4. Key decisions (Phase 1)

| Decision | Choice | Reason |
|----------|--------|--------|
| Spring Boot version | **4.1.3** | Latest patch of the 4.1 line (Nov 2026). 4.2.0 was released 8 days earlier; 4.1.x is the safer, mature choice. Upgrading to 4.2 later is a one-line change. |
| Java version | **21 (LTS)** | Required by the project brief and fully supported by Spring Boot 4. |
| Starters | `spring-boot-starter-webmvc`, `-data-jpa`, `-flyway` | Spring Boot 4 renamed/modularised starters; `spring-boot-starter-web` is deprecated. |
| Schema management | **Flyway** owns the schema; Hibernate `ddl-auto: validate` | Versioned, reviewable SQL instead of Hibernate guessing the schema. |
| Database | **PostgreSQL 17** (`postgres:17-alpine`) | Mature, widely supported by Flyway and Hibernate. |
| Health check | Custom `GET /api/health` | Small, explicit example of controller → service → DTO layering. Spring Boot Actuator can be added later for operational monitoring. |
| Dev networking | Vite proxy for `/api` | Browser sees one origin, so no CORS configuration is needed. |
| Configuration | Environment variables, single root `.env` | No secrets in source code; same file feeds Docker Compose and the backend. |
| Security | Spring Security, added in the backend MVP | See section 5. |
| Frontend | React 19 + Vite 8 + Tailwind CSS 4, JavaScript | As specified. Tailwind 4 needs only the Vite plugin and one CSS import. |

## 5. Security

**Decision: server-side session + HttpOnly cookie + CSRF token** (chosen over JWT: simplest
secure option for an SPA served from the same origin; logout and revocation are trivial).

- **Log-in flow:** `GET /api/auth/csrf` sets the readable `XSRF-TOKEN` cookie →
  `POST /api/auth/login` (header `X-XSRF-TOKEN`) → session cookie `JSESSIONID`
  (HttpOnly, SameSite=Lax, 30 min idle timeout). The session id is changed at log-in
  (session fixation protection). `POST /api/auth/logout` invalidates the session.
- **CSRF:** every POST/PUT/DELETE needs the `X-XSRF-TOKEN` header (`csrf.spa()` in `SecurityConfig`).
- **Passwords:** BCrypt hashes only; never returned by the API.
- **Authorization** is enforced on the backend in two layers:
  1. *Role rules* with `@PreAuthorize` on each controller method (e.g. only staff change tickets,
     only admins manage users and delete records).
  2. *Ownership rules* in services: a `USER` sees only tickets they requested and assets assigned
     to them; someone else's ticket returns **404** (not 403) so IDs cannot be probed.
     Internal notes are visible to staff only.
- The logged-in user is a snapshot taken at log-in. Therefore all sessions of a user are ended
  (`UserSessionService`, Spring `SessionRegistry`) when the account is deactivated or deleted, the role
  changes or an administrator resets the password; changing the own password ends all *other* sessions.
- **Login throttling** (`LoginThrottle`): failed logins are counted per e-mail and per client address;
  after the limit, logins are refused with 429 for a configurable time. Unknown and existing accounts are
  treated identically and blocks expire, so there is no account enumeration and no permanent lock-out.
- **Errors:** RFC 9457 problem details from `GlobalExceptionHandler`, never stack traces or SQL.
  Unknown e-mail, wrong password and disabled account give the same 401 message.
- Sorting is limited to an allow-list of fields per endpoint (`SortValidator`).
- Database port bound to `127.0.0.1` only. Demo accounts get their password from an environment variable.

## 6. Notifications, search and refresh

- **Domain events:** ticket and user services publish events (`TicketEvents`, `UserEvents`).
  `NotificationEventListener` runs *after commit* and asynchronously: `NotificationComposer` decides the
  recipients once (no self-notification, inactive users skipped, internal notes to staff only), then
  `InAppNotificationService` stores in-app notifications and `EmailDeliveryService` sends e-mails
  (disabled by default, allowlist, synthetic domains blocked, limited retries, duplicate keys).
- **Scheduled escalations** (`NotificationScheduler`): unassigned/overdue tickets; in-app and e-mail have
  separate switches, and a look-back window limits alerts to recent threshold crossings.
- **Global search** (`SearchService`) reuses the ticket, asset and user list services, so it inherits their
  visibility rules; users are searched for administrators only.
- **Frontend refresh:** `useApi` can poll in the background (paused in hidden tabs) and reloads after every
  successful change made by the app; forms keep unsaved input and warn before it is discarded.

## 7. Testing

- Unit and web-layer tests (Mockito, MockMvc) for services and controllers.
- `PostgresIntegrationTest` runs migrations, native SQL and date logic against PostgreSQL in Testcontainers.
- `frontend/e2e/run.mjs` drives Chrome against an isolated stack (own database container, e-mail off).
- GitHub Actions runs backend tests, lint, frontend tests and the production build.

## 8. Ports

| Service | Port |
|---------|------|
| React (Vite dev server) | 5173 |
| Spring Boot API | 8080 |
| PostgreSQL | 5432 (localhost only) |

## 9. REST API

All endpoints except health, CSRF and login require a session. POST/PUT/DELETE need the `X-XSRF-TOKEN`
header. Lists are paginated: `?page=0&size=20&sort=createdAt,desc` (max size 100).

| Method & path | Who | Purpose |
|---------------|-----|---------|
| `GET /api/health` | public | Application and database status |
| `GET /api/auth/csrf` · `POST /api/auth/login` · `POST /api/auth/logout` | public · public · any | CSRF cookie, session login / logout |
| `GET /api/auth/me` · `PUT /api/auth/me/password` | any | Current user, change own password (ends other sessions) |
| `GET/POST /api/users`, `GET/PUT/DELETE /api/users/{id}`, `PUT /api/users/{id}/password` | ADMIN | User management |
| `GET /api/users/assignable` | staff | Active technicians and admins |
| `GET /api/categories` · `POST`, `PUT /{id}` | any · ADMIN | Ticket categories |
| `GET /api/tickets` · `POST` · `GET /{id}` | any (USER: own) | List (filters: status, priority, category, assignee, `unresolved`, `resolved`, `resolvedSince`, search), create, read |
| `PUT /api/tickets/{id}` · `/status` · `/assignee` | staff | Edit, workflow, assignment |
| `DELETE /api/tickets/{id}` | ADMIN | Delete ticket |
| `GET/POST /api/tickets/{id}/comments` · `GET …/activities` | any (USER: own, public only) | Comments, history |
| `GET /api/assets` · `GET /api/assets/{id}` | any (USER: assigned) | List (search incl. IP/MAC), read |
| `POST /api/assets` · `PUT /api/assets/{id}` · `DELETE` | staff · staff · ADMIN | Asset management |
| `POST /api/assets/{id}/interfaces`, `PUT/DELETE …/interfaces/{interfaceId}` | staff | IP/MAC management |
| `GET /api/dashboard?days=7\|30\|90` | staff | Statistics (omit `days` for all time) |
| `GET /api/inbox` · `GET …/unread-count` · `PUT …/{id}/read` · `PUT …/read-all` | any (own only) | In-app notifications |
| `GET /api/search?q=` | any (role-scoped) | Global search |
| `GET /api/notifications` · `GET …/settings` · `POST …/test` | ADMIN | E-mail log, settings, test e-mail |

"staff" = `ADMIN` or `TECHNICIAN`.
