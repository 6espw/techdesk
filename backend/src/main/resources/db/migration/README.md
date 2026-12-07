# Database migrations

Flyway applies the SQL files in this folder in version order when the backend starts.

Naming convention: `V<version>__<description>.sql`, for example:

- `V1__create_users_table.sql`
- `V2__create_ticket_tables.sql`

Rules:

- Never edit a migration that has already been applied to a shared database. Add a new one instead.
- Keep each migration focused on one change.
- Use synthetic demonstration data only.

Migrations contain schema and reference data only (ticket categories). Demo users, assets
and tickets are created by `DemoDataInitializer` when enabled through environment variables.
Flyway ignores this README because it does not match the naming pattern.
