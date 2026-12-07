# TechDesk

**Full-stack IT service desk and asset management platform** built with Spring Boot, React and PostgreSQL.

TechDesk lets an IT team handle support tickets and keep an inventory of IT equipment, including the
network details (IP and MAC addresses) of every device, and link incidents to the affected hardware.
It is a portfolio project; all data shown below is synthetic.

![Dashboard](docs/screenshots/dashboard.png)

## Features

**Service desk**
- Tickets with categories, priorities and a status workflow (Open → In progress / On hold → Resolved → Closed).
- Assignment to technicians, public comments and staff-only internal notes.
- Ticket timeline built from the stored history: creation, assignments, status and priority changes,
  comments and (staff only) internal notes.
- Workflow changes are staged and only saved with **Apply**; leaving with unsaved changes asks first.
- **Kanban board** (List / Board switch, same filters). Staff move tickets by drag-and-drop or with a
  keyboard-friendly "Move to" menu; every move is confirmed and is undone if cancelled or rejected.
  Columns load more tickets on demand.

**Assets and network**
- Asset inventory with types, statuses, assigned user, warranty tracking and linked tickets.
- Network interfaces with MAC normalisation, IPv4/IPv6 validation and conflict detection
  (duplicate MAC, clashing static IP).

**Insight and communication**
- **Interactive dashboard** (staff): clickable KPI tiles (open, unassigned, critical, resolved, average
  resolution time) that open the matching ticket list, created-vs-resolved trend chart, status, priority,
  workload and asset charts, 7 / 30 / 90 days / all time filter.
- **In-app notifications**: bell with unread count and a notification center (read/unread filter,
  mark one or all as read), stored per recipient in PostgreSQL.
- **E-mail notifications** (optional SMTP, disabled by default) with an admin delivery log and test e-mail.
- Scheduled escalation of unassigned and overdue tickets (in-app; optionally also by e-mail) and warranty alerts.
- **Global search** (Ctrl+K / Cmd+K) for tickets, assets (including IP, MAC and hostname) and, for
  administrators, users; results respect each role's permissions.

**Administration and usability**
- Roles `ADMIN`, `TECHNICIAN`, `USER`; user management with deactivation, safe deletion and password reset.
- Light / dark / system theme, collapsible sidebar, responsive layout with mobile ticket cards, toasts,
  loading skeletons, accessible dialogs and quiet automatic refresh (paused in hidden browser tabs).

| Kanban board | Ticket details |
|--------------|----------------|
| ![Kanban board](docs/screenshots/kanban.png) | ![Ticket details](docs/screenshots/ticket-detail.png) |

| Dark mode | Notification center |
|-----------|---------------------|
| ![Dashboard in dark mode](docs/screenshots/dashboard-dark.png) | ![Notification center](docs/screenshots/notifications.png) |

| Sign in | Tickets | Assets |
|---------|---------|--------|
| ![Login](docs/screenshots/login.png) | ![Tickets](docs/screenshots/tickets.png) | ![Assets](docs/screenshots/assets.png) |

All screenshots were taken from an isolated database with synthetic demo data (example.com addresses,
private IP ranges, locally administered MAC addresses).

## Technology stack

| Area | Technology |
|------|------------|
| Backend | Java 21, Spring Boot 4.1, Spring Security, Spring Data JPA / Hibernate, Bean Validation, Spring Mail, Maven |
| Database | PostgreSQL 17, Flyway migrations |
| Frontend | React 19, React Router, Vite 8, Tailwind CSS 4, JavaScript (charts are plain SVG) |
| Testing | JUnit 5, Mockito, MockMvc, Spring Security Test, Testcontainers (PostgreSQL), Node test runner, Chrome DevTools Protocol browser tests |
| Tooling | ESLint, GitHub Actions CI, Docker Compose (PostgreSQL) |

## Architecture

```mermaid
flowchart LR
    Browser["Browser<br/>React SPA"] -- "/api (JSON, session cookie, CSRF header)" --> Proxy["Vite dev server<br/>(proxy)"]
    Proxy --> API
    subgraph API["Spring Boot API"]
        direction TB
        Security["Spring Security<br/>session, CSRF, roles,<br/>login throttling"] --> Controllers
        Controllers["REST controllers<br/>(DTOs only)"] --> Services["Services<br/>business rules, ownership"]
        Services --> Repositories["Spring Data repositories"]
        Services -- "domain events<br/>(after commit)" --> Notifications["Notification module<br/>in-app + e-mail (async)"]
        Scheduler["Scheduled escalations"] --> Notifications
    end
    Repositories -- JDBC --> DB[("PostgreSQL 17<br/>Flyway")]
    Notifications --> DB
    Notifications -. "optional, allowlisted" .-> SMTP["SMTP server"]
```

- **Modular monolith:** one package per feature (`auth`, `user`, `ticket`, `asset`, `dashboard`,
  `notification`, `search`), each with controller → service → repository layers.
- **Security:** `@PreAuthorize` on every endpoint plus ownership checks in services (a user gets 404 for
  other people's tickets and assets).
- **Notifications:** services publish domain events; a listener runs after the transaction commits,
  stores in-app notifications and (if enabled) sends e-mails in the background.
- **Frontend:** one API client (`src/api/client.js`) for session, CSRF and errors; shared components;
  theme tokens in `src/index.css`.

### Database

```mermaid
erDiagram
    USERS ||--o{ TICKETS : "requests / is assigned"
    USERS ||--o{ TICKET_COMMENTS : writes
    USERS ||--o{ TICKET_ACTIVITIES : performs
    USERS |o--o{ ASSETS : uses
    USERS ||--o{ IN_APP_NOTIFICATIONS : receives
    TICKET_CATEGORIES ||--o{ TICKETS : classifies
    ASSETS |o--o{ TICKETS : "is affected by"
    ASSETS ||--o{ NETWORK_INTERFACES : has
    TICKETS ||--o{ TICKET_COMMENTS : has
    TICKETS ||--o{ TICKET_ACTIVITIES : has
    TICKETS |o--o{ IN_APP_NOTIFICATIONS : "is about"
    TICKETS |o--o{ EMAIL_NOTIFICATIONS : "is about"
    USERS { bigint id PK
        string email UK
        string password_hash
        string role
        boolean active }
    TICKETS { bigint id PK
        string title
        string status
        string priority
        bigint requester_id FK
        bigint assignee_id FK
        bigint asset_id FK
        timestamptz resolved_at }
    ASSETS { bigint id PK
        string asset_tag UK
        string status
        bigint assigned_user_id FK
        date warranty_expires_on }
    NETWORK_INTERFACES { bigint id PK
        bigint asset_id FK
        string mac_address UK
        string ip_address }
    TICKET_COMMENTS { bigint id PK
        bigint ticket_id FK
        bigint author_id FK
        boolean internal }
    TICKET_ACTIVITIES { bigint id PK
        bigint ticket_id FK
        bigint actor_id FK
        string activity_type }
    TICKET_CATEGORIES { bigint id PK
        string name UK }
    IN_APP_NOTIFICATIONS { bigint id PK
        bigint recipient_id FK
        bigint ticket_id FK
        string dedup_key
        timestamptz read_at }
    EMAIL_NOTIFICATIONS { bigint id PK
        string recipient_email
        string status
        string dedup_key }
```

Six Flyway migrations (`V1`–`V6`) create the schema; Hibernate only validates it. Details:
[docs/architecture.md](docs/architecture.md) · [docs/database-design.md](docs/database-design.md) ·
[docs/implementation-phases.md](docs/implementation-phases.md)

## Getting started

### Prerequisites

| Tool | Version |
|------|---------|
| JDK | 21 |
| Node.js / npm | 22.12+ / 10+ |
| Docker Desktop (Docker Compose) | recent |

Maven does not need to be installed: the Maven Wrapper (`mvnw`, `mvnw.cmd`) downloads it.

### 1. Configure the environment

```powershell
Copy-Item .env.example .env      # Linux/macOS: cp .env.example .env
```

Edit `.env`: set your own `POSTGRES_PASSWORD`; for demo data set `TECHDESK_DEMO_DATA_ENABLED=true` and a
`TECHDESK_DEMO_PASSWORD` (at least 8 characters). `.env` is git-ignored. E-mail stays disabled unless you
configure it (see [E-mail notifications](#e-mail-notifications)).

### 2. Start PostgreSQL

```powershell
docker compose up -d
docker compose ps        # wait until postgres shows "healthy"
```

### 3. Start the backend (port 8080)

Windows PowerShell:

```powershell
cd backend
Get-Content ..\.env | Where-Object { $_ -match '^[A-Z_]+=' } | ForEach-Object { $name, $value = $_ -split '=', 2; Set-Item -Path "Env:$name" -Value $value.Trim('"') }
.\mvnw.cmd spring-boot:run
```

Linux / macOS / Git Bash:

```bash
cd backend
set -a; source ../.env; set +a
./mvnw spring-boot:run
```

Flyway creates the schema on first start. Check: `curl http://localhost:8080/api/health` → `"status":"UP"`.

### 4. Start the frontend (port 5173)

```powershell
cd frontend
npm install
npm run dev
```

Open <http://localhost:5173>. Vite forwards `/api` requests to the backend.

## Usage

With demo data enabled, an empty database gets these synthetic accounts, all using `TECHDESK_DEMO_PASSWORD`:

| Account | Role | Sees |
|---------|------|------|
| `admin@example.com` | Administrator | Everything, including user management and the e-mail log |
| `sam.taylor@example.com`, `jordan.lee@example.com` | Technician | Dashboard, all tickets and assets |
| `riley.chen@example.com`, `casey.novak@example.com` | User | Own tickets and assigned devices |

Typical flow: a user reports a ticket (optionally linking their device) → a technician assigns it, adds
internal notes and moves it through the workflow (detail page or Kanban board) → the requester is notified
in the app → the dashboard shows workload and resolution time.

## Configuration

All settings come from environment variables (see [.env.example](.env.example)); the most important:

| Variable | Default | Purpose |
|----------|---------|---------|
| `TECHDESK_DEMO_DATA_ENABLED`, `TECHDESK_DEMO_PASSWORD` | `false`, – | Synthetic demo data on an empty database |
| `TECHDESK_MAIL_ENABLED` | `false` | Master switch for e-mail delivery |
| `TECHDESK_MAIL_ALLOWED_RECIPIENTS` | – | The only addresses that may receive e-mail |
| `TECHDESK_ESCALATION_UNASSIGNED_AFTER` / `_OVERDUE_AFTER` | `4h` / `72h` | Escalation thresholds |
| `TECHDESK_ESCALATION_LOOKBACK` | `24h` | Only recent threshold crossings are escalated (no floods from old tickets) |
| `TECHDESK_ESCALATION_IN_APP_ENABLED` / `_EMAIL_ENABLED` | `true` / `true` | Independent switches for scheduled in-app and e-mail alerts |
| `TECHDESK_LOGIN_MAX_FAILURES_PER_ACCOUNT` / `_PER_CLIENT` | `5` / `50` | Failed logins before a temporary block |
| `TECHDESK_LOGIN_WINDOW` / `_BLOCK_DURATION` | `15m` / `15m` | Counting window and block length |

## E-mail notifications

Delivery is **off** by default; notifications are then only recorded as *Skipped* in **E-mail delivery**
(admin). To activate it, set the SMTP values in `.env` (any provider, port 587 with STARTTLS and
authentication), list consenting recipients in `TECHDESK_MAIL_ALLOWED_RECIPIENTS`, set
`TECHDESK_MAIL_ENABLED=true` and restart the backend.

- Only allowlisted addresses receive e-mail; `example.com` and other reserved domains never do.
- Passwords and internal-note text are never e-mailed; every message is marked as a TechDesk test notification.
- *Accepted* means the SMTP server accepted the message, not that it reached the inbox.
- Each event is sent at most once per recipient; failures are retried a limited number of times.

## REST API

All endpoints live under `/api` and use session login with CSRF protection. The full endpoint list
is in [docs/architecture.md](docs/architecture.md#9-rest-api).

## Tests and quality checks

```powershell
cd backend;  .\mvnw.cmd verify       # 157 tests: unit, web-layer and PostgreSQL integration tests (Testcontainers)
cd frontend; npm run lint            # ESLint
cd frontend; npm test                # workflow unit tests (Node test runner)
cd frontend; npm run build           # production build
cd frontend; npm run test:e2e        # 34 browser regression checks in an isolated environment
```

- The PostgreSQL integration tests start a throw-away container and are skipped when Docker is not running.
- `npm run test:e2e` needs Docker, Chrome, the backend jar (`.\mvnw.cmd package -DskipTests`) and
  `npm run build`. It starts its own PostgreSQL container with synthetic data and a backend with random
  passwords, never reads `.env`, and cleans up afterwards. Add `-- --screenshots ../docs/screenshots` to
  refresh the README screenshots.
- E-mail delivery is forced off in every test process and in CI.
- GitHub Actions ([.github/workflows/ci.yml](.github/workflows/ci.yml)) runs the backend suite (including
  the PostgreSQL tests), lint, frontend tests and the production build on every push and pull request.

## Project structure

```
techdesk/
├── backend/                 Spring Boot REST API (Maven)
│   └── src/main/java/com/techdesk/{auth,user,ticket,asset,dashboard,notification,search,common,demo,health}/
├── frontend/                React + Vite + Tailwind SPA
│   ├── src/{api,auth,components,hooks,pages,theme,utils}/
│   └── e2e/                 Browser regression tests
├── docs/                    Architecture, database design, phases, screenshots
├── .github/workflows/       CI pipeline
├── docker-compose.yml       PostgreSQL for local development
└── .env.example             Template for local configuration
```

## Security

- Session-based login with BCrypt password hashes; CSRF protection for every state-changing request.
- Role checks on every endpoint and ownership checks in the services; regular users never see other
  people's tickets, assets, internal notes or notifications.
- Sessions end immediately when a user is deactivated, deleted, changes role or gets a password reset;
  changing the own password ends all other sessions.
- Temporary login throttling per account and per client address; identical responses for existing and
  unknown accounts (no account enumeration) and blocks always expire.
- Validated input, parameterised queries, sort-field allow-lists; React escapes all output and e-mail
  templates escape all values.
- No credentials in the repository: configuration comes from environment variables; `.env` is git-ignored;
  demo and test data are synthetic.
- PostgreSQL is published on `127.0.0.1` only.

## Known limitations

- Designed for a single backend instance: sessions, the session registry and login counters are kept in
  memory (a restart signs everybody out and resets counters).
- For a deployment behind HTTPS, enable secure cookies (`server.servlet.session.cookie.secure=true`) and
  add a Content-Security-Policy; behind a reverse proxy the per-client login limit sees the proxy address
  unless forwarded headers are configured.
- Scheduled e-mails (escalations, warranty alerts) only run when SMTP delivery is enabled; warranty alerts
  are e-mail only.
- The browser tests run locally (Docker and Chrome required) and are not part of CI.
- No OpenAPI documentation and no Docker image for the application itself yet.
- Dependency scanning is not part of CI. A manual Trivy scan of the backend jar (2026-11-28) and `npm audit`
  reported no known vulnerabilities, but the scan was incomplete (for example, `hibernate-core` was not checked).

## Roadmap

OpenAPI documentation, Dockerfiles for backend and frontend with a full-stack Compose file, and running
the browser tests in CI.

## License

Released under the [MIT License](LICENSE).
