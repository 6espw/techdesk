# Implementation Phases

Each phase ended with working, tested code and a review by the owner. Version **1.0.0** completes the
planned scope except the items marked as planned.

| # | Phase | Main deliverables | Status |
|---|-------|-------------------|--------|
| 1 | **Project initialization** | Backend + frontend skeletons, PostgreSQL in Docker, `/api/health`, docs | ✅ Done |
| 2 | **Authentication & users** | Session login, CSRF, BCrypt, roles, user management (deactivate, safe delete, password reset), session revocation, login throttling | ✅ Done |
| 3 | **Ticket core** | Categories, tickets, priorities, status workflow with explicit Apply, assignment, role-based visibility | ✅ Done |
| 4 | **Comments & activity history** | Public comments, internal notes, activity log, visual ticket timeline | ✅ Done |
| 5 | **Asset inventory & network management** | Assets, network interfaces with IP/MAC validation and conflict detection, linked tickets | ✅ Done |
| 6 | **Search, filtering & pagination** | List filters, server-side paging and sorting, global search (Ctrl+K) | ✅ Done |
| 7 | **Dashboard** | Interactive charts, date ranges, clickable KPIs | ✅ Done |
| 8 | **Notifications** | In-app notification center, optional SMTP e-mail with allowlist and delivery log, scheduled escalations | ✅ Done |
| 9 | **UI/UX** | Kanban board, dark mode, responsive layout, accessibility, toasts, automatic refresh, visual refresh | ✅ Done |
| 10 | **Testing & CI** | Testcontainers PostgreSQL tests, browser regression tests, ESLint, GitHub Actions | ✅ Done |
| 11 | **API documentation** | OpenAPI/Swagger UI | Planned |
| 12 | **Containerisation** | Dockerfiles for backend and frontend, full-stack Docker Compose, browser tests in CI | Planned |

## Principles for every phase

- Database changes only through new Flyway migrations.
- Each new endpoint gets at least one controller test and service unit tests.
- New dependencies are added only with a stated purpose.
- No secrets in code; synthetic data only; e-mail delivery is disabled in every test.
- Nothing is committed or pushed without explicit approval.
