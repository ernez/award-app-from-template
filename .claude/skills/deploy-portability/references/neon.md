# Neon and other managed / serverless PostgreSQL

Neon is standard PostgreSQL; no code or driver change is needed. Confirm limits and syntax in the provider's current docs.

## Connection strings

- Providers give `postgresql://user:password@host/db?sslmode=require`. Spring needs JDBC: `SPRING_DATASOURCE_URL=jdbc:postgresql://host/db?sslmode=require`, with `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD` as separate variables (credentials are not embedded in the JDBC URL).
- Always `sslmode=require` (or stricter) for a remote database.
- Neon offers a **direct** endpoint and a **pooled** endpoint (PgBouncer, transaction mode, host contains `-pooler`).
  - **Flyway must use the direct endpoint:** it takes session-level locks that transaction pooling breaks. Set `spring.flyway.url` / `user` / `password` from separate variables (`FLYWAY_URL`, ...) when the application itself uses the pooled one.
  - The application may use the pooled endpoint if connections are many; transaction pooling forbids session state (session-level advisory locks, `SET` without `LOCAL`, server-side prepared statements across transactions). If a feature needs these, use the direct endpoint and size the pool small.

## Pool and cold starts

- Serverless instances may suspend when idle and need a moment to resume: allow the first connection to wait (`spring.datasource.hikari.connection-timeout` generous, for example 30000) and keep `maximum-pool-size` small (5-10) so the service does not exhaust the provider's connection limit across replicas.
- Set `hikari.max-lifetime` below the provider's idle/connection timeout and `minimum-idle` low so the pool does not hold dead connections after a suspend.
- Readiness must include the database (`management.endpoint.health.group.readiness.include=readinessState,db`); it will flip after a suspend and recover, which is fine. Do not put `db` in liveness: a database blip must not restart the application.

## Environments and branches

- One database (or Neon branch) per environment. Branching for pull-request previews is encouraged; a preview branch never holds production data unless the owner explicitly decides so (and then only masked).
- Production credentials exist only in the production environment's secret store.

## Tests and local

- Tests keep using Testcontainers/PostgreSQL (`spring-testing-patterns`); the CI never connects to the managed production database.
- Local development uses the Compose PostgreSQL service, with the same Flyway migrations.

## Backups and migration

- Check the plan's point-in-time-restore window and say it in the runbook. For moving off the provider: `pg_dump -Fc` and `pg_restore`, then `flyway validate` against the target before switching traffic.
