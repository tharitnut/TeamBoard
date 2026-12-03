# Teamboard API

Multi-tenant task board REST API built with Java 21, Spring Boot 3.5, PostgreSQL (Neon), Flyway, and Spring Security (HS256 JWT).

> *"Multi-tenant task board API with strict per-organization `org_id` isolation proven by an automated test matrix, per-org RBAC via Spring Security `@PreAuthorize`, and optimistic locking (`@Version`) to prevent silent overwrites."*

---

## Data Model

```mermaid
erDiagram
    users ||--o{ memberships : "joins"
    organizations ||--o{ memberships : "has"
    organizations ||--o{ projects : "owns"
    organizations ||--o{ tasks : "scopes"
    projects ||--o{ tasks : "contains"
    users ||--o{ tasks : "assigned to"
    tasks ||--o{ comments : "has"
    users ||--o{ comments : "authors"
    organizations ||--o{ audit_log : "records"
    users ||--o{ audit_log : "acts"

    users {
        uuid id PK
        varchar email UK
        varchar password_hash
        varchar display_name
        timestamptz created_at
    }
    organizations {
        uuid id PK
        varchar name
        uuid created_by FK
        timestamptz created_at
    }
    memberships {
        uuid org_id PK,FK
        uuid user_id PK,FK
        varchar role
        timestamptz joined_at
    }
    projects {
        uuid id PK
        uuid org_id FK
        varchar name
        text description
        boolean archived
        timestamptz created_at
        timestamptz updated_at
    }
    tasks {
        uuid id PK
        uuid org_id FK
        uuid project_id FK
        varchar title
        text description
        varchar status
        varchar priority
        uuid assignee_id FK
        date due_date
        bigint version
        uuid created_by FK
        timestamptz created_at
        timestamptz updated_at
        timestamptz deleted_at
    }
    comments {
        uuid id PK
        uuid org_id FK
        uuid task_id FK
        uuid author_id FK
        text body
        timestamptz created_at
    }
    audit_log {
        bigserial id PK
        uuid org_id FK
        uuid actor_id FK
        varchar entity_type
        uuid entity_id
        varchar action
        jsonb changes
        timestamptz created_at
    }
```

---

## Role Matrix (Per Organization)

| Action | OWNER | ADMIN | MEMBER | VIEWER |
| --- | :---: | :---: | :---: | :---: |
| View org, members, projects, tasks, comments | ✓ | ✓ | ✓ | ✓ |
| Create/edit/soft-delete tasks, post comments | ✓ | ✓ | ✓ | - |
| Create/update/archive projects | ✓ | ✓ | - | - |
| Invite/remove members (except OWNER) | ✓ | ✓ | - | - |
| Change any member role, remove OWNER | ✓ | - | - | - |
| Read audit log | ✓ | ✓ | - | - |
| Rename or delete organization | ✓ | - | - | - |

---

## Prerequisites & Local Setup

- **JDK 21** (`java -version`)
- **Maven Wrapper** (`.\mvnw.cmd` on Windows, `./mvnw` on Linux/macOS)
- **Two separate PostgreSQL databases** (e.g. Neon `production` and `teamboard_test` branches)

1. Copy `.env.example` to `.env` and fill in your Neon **direct** (non-`-pooler`) JDBC URLs and credentials:
   - Convert Neon's `postgresql://user:pass@host/db?sslmode=require` into `jdbc:postgresql://host/db?sslmode=require` and set `SPRING_DATASOURCE_USERNAME` / `SPRING_DATASOURCE_PASSWORD` separately.
   - `JWT_SECRET` must be at least 32 bytes.
2. Start the API:
   ```powershell
   .\mvnw.cmd spring-boot:run
   ```
3. Open **Swagger UI** at `http://localhost:8080/swagger-ui.html` (or check `GET http://localhost:8080/actuator/health`).

### Running Tests

Tests run against `TEST_DATASOURCE_*` and refuse to start if `TEST_DATASOURCE_URL` equals `SPRING_DATASOURCE_URL`:

```powershell
.\mvnw.cmd verify
```

### CI (GitHub Actions)

Workflow [.github/workflows/ci.yml](.github/workflows/ci.yml) runs `./mvnw verify` on every push and PR to `main` using these repository secrets:
- `TEST_DATASOURCE_URL`
- `TEST_DATASOURCE_USERNAME`
- `TEST_DATASOURCE_PASSWORD`
- `JWT_SECRET`

---

## API Overview (`/api/v1`)

- **Auth:** `POST /auth/register`, `POST /auth/login`, `GET /auth/me`
- **Orgs:** `POST /orgs`, `GET /orgs`, `GET|PATCH|DELETE /orgs/{orgId}`
- **Members:** `GET|POST /orgs/{orgId}/members`, `PATCH|DELETE /orgs/{orgId}/members/{userId}`
- **Projects:** `GET|POST /orgs/{orgId}/projects`, `GET|PATCH|DELETE /orgs/{orgId}/projects/{projectId}` (`DELETE` archives)
- **Tasks:** `GET|POST /orgs/{orgId}/projects/{projectId}/tasks` (filters: `status`, `priority`, `assigneeId`, `dueBefore`, `includeDone`, `q`; whitelisted `sort`), `GET|PATCH|DELETE /orgs/{orgId}/tasks/{taskId}` (`PATCH` requires `version`; `DELETE` soft-deletes)
- **Comments:** `GET|POST /orgs/{orgId}/tasks/{taskId}/comments`
- **Audit:** `GET /orgs/{orgId}/audit?entityType=&entityId=&actorId=&page=&size=` (`ADMIN+`)
- **Errors:** RFC 9457 `ProblemDetail` JSON with `code` (`VALIDATION_ERROR`, `UNAUTHENTICATED`, `FORBIDDEN`, `NOT_FOUND`, `EMAIL_TAKEN`, `ALREADY_MEMBER`, `NAME_TAKEN`, `VERSION_CONFLICT`, `LAST_OWNER`, `ASSIGNEE_NOT_MEMBER`) and `errors[]` for field validation.

---

## Design Decisions

- **Tenant isolation via `org_id` + `404` policy:** `org_id` is denormalized onto `projects`, `tasks`, `comments`, and `audit_log`. Every repository query filters by `org_id`. Non-members and cross-org resource IDs always return `404 NOT_FOUND` (not `403`) so IDs cannot be probed.
- **Roles are NOT stored in the JWT:** The JWT only carries `sub` (user UUID), `iat`, and `exp`. `OrgAccess` queries `memberships` per request so role changes and removals take effect immediately.
- **Optimistic locking (`@Version`):** `Task` has a `version` column; `PATCH` requires the client's `version` and returns `409 VERSION_CONFLICT` on mismatch instead of overwriting concurrent edits.
- **Last-owner invariant (`PESSIMISTIC_WRITE`):** Role changes and member removals lock the org's membership rows in the same transaction so concurrent demotions cannot leave an org with zero `OWNER`s (`409 LAST_OWNER`).
- **Transactional audit log:** `AuditService.record` runs with `Propagation.REQUIRED` in the same transaction as the write; failed or rolled-back writes leave zero audit rows. Comment audit entries store `bodyLength` only, never comment text.
- **Flyway-only schema:** `spring.jpa.hibernate.ddl-auto=validate` ensures Hibernate validates entities against Flyway migrations (`V1__init.sql`) without modifying the schema.

---

## Known Limitations

- Rate limiting (`429 RATE_LIMITED`) and refresh tokens are not implemented yet.
- `PATCH /tasks/{taskId}` treats `null` `assigneeId` as "no change", so unassigning a task is not supported in this version.
- No full-text search index (`tsvector`); `q` uses escaped `LIKE` on `title` and `description`.

---

## Deploy (Render + Neon)

1. **Neon Production Database:** Use a dedicated Neon branch/database (separate from `teamboard_test`) and use the **direct** (non-`-pooler`) JDBC URL (`jdbc:postgresql://<host>/<db>?sslmode=require`) so Flyway migrations work reliably at startup.
2. **Render Web Service:** Create a new **Web Service** connected to this GitHub repository, set **Language / Runtime** to **Docker** (Render builds the multi-stage `Dockerfile` remotely), and set **Health Check Path** to `/actuator/health`.
3. **Environment Variables on Render:**
   - `SPRING_PROFILES_ACTIVE=prod`
   - `SPRING_DATASOURCE_URL=jdbc:postgresql://<direct-host>/<db>?sslmode=require`
   - `SPRING_DATASOURCE_USERNAME=<neon-user>`
   - `SPRING_DATASOURCE_PASSWORD=<neon-password>`
   - `JWT_SECRET=<random-secret-at-least-32-bytes>` (app refuses to start in `prod` if missing or shorter than 32 bytes)
   - `JWT_TTL_MINUTES=60`
   - `CORS_ORIGINS=https://your-frontend.example.com` (comma-separated, or leave empty if API-only)
4. **Startup & Memory Sizing:**
   - Flyway runs automatically on startup before Hibernate validates the schema (`ddl-auto=validate`).
   - `Dockerfile` sets `JAVA_TOOL_OPTIONS="-Xmx350m -XX:+UseSerialGC"` to stay safely within a **512 MB** free/starter container (leaving ~160 MB for JVM metaspace, thread stacks, and OS overhead; `UseSerialGC` minimizes GC memory overhead).
   - Free-tier Render instances sleep after inactivity and take ~30–60s to wake on the first request.
5. **Rotating `JWT_SECRET`:** Update `JWT_SECRET` in Render's Environment tab and redeploy. **All previously issued JWTs become invalid immediately**, so users must log in again.
