# Database

PostgreSQL is authoritative. Flyway migrations live in `src/main/resources/db/migration`; never change an applied migration in a deployed database. Add a new numbered migration. Hibernate runs in `validate` mode.

```mermaid
erDiagram
  USERS ||--o{ TASKS : owns
  USERS ||--o{ GOALS : owns
  USERS ||--o{ ACTIVITIES : performs
  USERS ||--o{ INVITATIONS : creates
  USERS ||--o{ AUDIT_LOGS : administers
  USERS ||--o{ AUDIT_LOGS : affected
  USERS { bigint id PK string email UK string display_name string password_hash string role boolean active }
  TASKS { bigint id PK bigint owner_id FK string title string status date deadline timestamp deleted_at }
  GOALS { bigint id PK bigint owner_id FK string title boolean shared int progress string status date target_date }
  ACTIVITIES { bigint id PK bigint actor_id FK string action string record_type bigint record_id timestamp created_at }
  INVITATIONS { bigint id PK bigint created_by FK string code UK timestamp expires_at int usage_limit int used_count }
  AUDIT_LOGS { bigint id PK bigint administrator_id FK bigint affected_user_id FK string action string record_type bigint record_id timestamp created_at }
```

Full database backup and restore use PostgreSQL tools, not CSV exports:

```bash
pg_dump --format=custom --no-owner --file=tandem-$(date +%F).dump "$DATABASE_URL"
createdb tandem_restore
pg_restore --no-owner --dbname=tandem_restore tandem-YYYY-MM-DD.dump
```

Treat dumps as sensitive data and test restoration in a separate database.
