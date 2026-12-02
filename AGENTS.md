# teamboard-api - project context

Multi-tenant task board REST API (organizations, members with roles, projects, tasks, comments,
audit log) written to demonstrate production-style Spring Boot: JPA, Spring Security + JWT,
per-organization authorization, tenant isolation, optimistic locking, Flyway migrations.
Backend portfolio project. Work is organized in phases (no deadline). Code, commits,
identifiers: English.
README: Thai or English. API only: Swagger UI (springdoc) is the demo surface; no frontend
unless a task asks.

## Stack
- Java 21, Spring Boot 3.x (use the latest stable 3.x from start.spring.io; do not guess the
version number)
- Maven Wrapper (./mvnw; mvnw.cmd on Windows). Group `dev.teamboard`, artifact `teamboard-api`.
- spring-boot-starter: web, data-jpa, security, validation, actuator, oauth2-resource-server
- Flyway (flyway-core + flyway-database-postgresql), PostgreSQL JDBC driver, springdoc-openapi-starter-webmvc-ui
- Tests: JUnit 5, spring-boot-starter-test, spring-security-test, MockMvc. NO Testcontainers,
NO Docker locally:
tests run against a separate hosted Postgres database (Neon), configured by env vars.
- No Lombok. DTOs are Java records. Constructor injection only.
- Deploy: Render using a small Dockerfile (built remotely) + Neon Postgres.

## Layout (package by feature)
src/main/java/dev/teamboard/
  TeamboardApplication.java
  config/     SecurityConfig, JwtConfig (encoder/decoder beans), OpenApiConfig, AppProperties
  common/     ApiException, ErrorCode, GlobalExceptionHandler (ProblemDetail), PageResponse
  auth/       AuthController, AuthService, TokenService, dto/
  user/       User, UserRepository
  org/        Organization, Membership, Role, OrgController, MemberController, OrgAccess (authorization bean)
  project/    Project, ProjectRepository, ProjectController, ProjectService
  task/       Task, TaskStatus, TaskPriority, TaskSpecifications, TaskController, TaskService
  comment/    Comment, CommentController, CommentService
  audit/      AuditLog, AuditService, AuditController
src/main/resources/ application.yml, db/migration/V1__*.sql ...
src/test/java/dev/teamboard/ (mirrors main; support/ has TestData factories, JWT helper)
pom.xml  mvnw  mvnw.cmd  .env.example  .gitignore  README.md  Dockerfile (phase 7)

## Environment variables (never commit real values; .env.example lists them)
SPRING_DATASOURCE_URL (JDBC form: jdbc:postgresql://HOST/DB?sslmode=require),
SPRING_DATASOURCE_USERNAME,
SPRING_DATASOURCE_PASSWORD, JWT_SECRET (>= 32 bytes), JWT_TTL_MINUTES (default 60),
CORS_ORIGINS,
PORT, SPRING_PROFILES_ACTIVE (local | test | prod),
TEST_DATASOURCE_URL / TEST_DATASOURCE_USERNAME / TEST_DATASOURCE_PASSWORD (a DIFFERENT
database).
Neon gives a postgresql:// URL: convert it to JDBC form and pass user/password separately.
Use Neon's direct (non-pooled) host for Flyway migrations.

## Domain model (Flyway migrations are the source of truth; ddl-auto=validate)
users(id uuid pk, email unique lowercase, password_hash, display_name, created_at timestamptz)
organizations(id uuid pk, name, created_by, created_at)
memberships(org_id, user_id, role varchar OWNER|ADMIN|MEMBER|VIEWER, joined_at; pk(org_id,
user_id))
projects(id uuid pk, org_id fk, name, description, archived boolean default false, created_at,
updated_at,
unique(org_id, name))
tasks(id uuid pk, org_id fk, project_id fk, title, description, status TODO|IN_PROGRESS|DONE,
priority LOW|MEDIUM|HIGH, assignee_id fk users null, due_date date null, version bigint
(@Version),
created_by, created_at, updated_at, deleted_at null)
comments(id uuid pk, org_id fk, task_id fk, author_id fk, body, created_at)
audit_log(id bigserial pk, org_id fk, actor_id fk, entity_type, entity_id uuid, action, changes
jsonb, created_at)
Indexes: tasks(org_id, project_id, status), tasks(org_id, assignee_id), comments(task_id,
created_at),
audit_log(org_id, created_at desc). org_id is denormalized onto child rows on purpose (cheap
tenant filter).
Use uuid for ids, timestamptz (java.time.Instant) for times, varchar + @Enumerated(STRING) for
enums.

## Roles (per organization; a user can have different roles in different orgs)
OWNER  : everything, incl. delete org, change roles of anyone, remove ADMINs
ADMIN  : manage members (not OWNERs), create/archive projects, everything MEMBER can do, read
audit log
MEMBER : create/edit tasks, comment, assign tasks to org members
VIEWER : read-only
Rules: an org must always keep at least one OWNER (409 LAST_OWNER). Roles are NOT put in the
JWT:
the JWT only identifies the user (sub = user id). Membership/role is looked up per request by
OrgAccess.

## API contract (all JSON; paths under /api/v1)
POST /auth/register | POST /auth/login -> {accessToken, tokenType, expiresIn} | GET /auth/me
POST /orgs (creator becomes OWNER) | GET /orgs (mine) | GET /orgs/{orgId} | PATCH /orgs/{orgId} (OWNER) | DELETE /orgs/{orgId} (OWNER)
GET /orgs/{orgId}/members | POST /orgs/{orgId}/members {email, role} (ADMIN+, user must already exist)
PATCH /orgs/{orgId}/members/{userId} {role} | DELETE /orgs/{orgId}/members/{userId}
GET|POST /orgs/{orgId}/projects | GET|PATCH|DELETE /orgs/{orgId}/projects/{projectId} (DELETE = archive)
GET|POST /orgs/{orgId}/projects/{projectId}/tasks (GET filters: status, priority, assigneeId, q, dueBefore,
includeDone; page, size, sort e.g. sort=dueDate,asc; size max 100; sort fields whitelisted)
GET|PATCH|DELETE /orgs/{orgId}/tasks/{taskId} (PATCH body must include `version`; DELETE = soft delete)
GET|POST /orgs/{orgId}/tasks/{taskId}/comments
GET /orgs/{orgId}/audit?entityType=&entityId=&page=&size= (ADMIN+)
GET /actuator/health (public). Swagger UI at /swagger-ui.html (public; supports Bearer auth).

## Errors (RFC 9457 ProblemDetail + extra `code`)
{"type":"about:blank","title":"...","status":409,"detail":"...","code":"VERSION_CONFLICT","errors":[{"field","message"}]}
VALIDATION_ERROR 400, UNAUTHENTICATED 401, FORBIDDEN 403, NOT_FOUND 404, EMAIL_TAKEN 409,
VERSION_CONFLICT 409, LAST_OWNER 409, ASSIGNEE_NOT_MEMBER 422, RATE_LIMITED 429 (extra).
401/403 produced by Spring Security MUST also be JSON in this shape (custom entry point /
access denied handler).

## Hard rules (do not break; they are what the project demonstrates)
1. TENANT ISOLATION: every repository query for org-owned data includes org_id. Never use
findById(id)
alone for tasks/projects/comments. A resource that exists in ANOTHER org returns 404 (not 403),
so ids cannot be probed. Non-members of the org also get 404 for /orgs/{orgId}/... .
2. Authorization lives in OrgAccess + @PreAuthorize (@EnableMethodSecurity), not scattered if-statements.
3. Never expose entities; map to record DTOs. spring.jpa.open-in-view=false. No lazy loading in
controllers.
4. No ddl-auto update/create. Schema changes only via new Flyway migration files; never edit an
applied one.
5. Concurrent edits: Task has @Version; PATCH requires the client's `version`; mismatch -> 409
VERSION_CONFLICT.
6. Writes that change state also write an audit_log row IN THE SAME TRANSACTION (AuditService).
7. Passwords: BCrypt only; emails stored lowercase; never log secrets, tokens or password
hashes.
8. @Transactional on public service methods (readOnly=true for queries). Controllers stay thin.
9. Pagination: cap page size at 100, whitelist sort properties (unknown sort field -> 400, not
500).
10. Soft-deleted tasks are invisible everywhere (use @SQLRestriction) and never counted.
11. Secrets only from environment. In prod profile, refuse to start if JWT_SECRET is missing or
shorter than 32 bytes.

## Conventions
- Small, reviewable commits on feature branches; one Pull Request per phase. Conventional-commit style messages.
- Every endpoint has at least: success test, validation test, 401, and a cross-tenant/forbidden
test.
- Tests must be able to run repeatedly: each test class cleans what it creates; refuse to run if
TEST_DATASOURCE_URL equals SPRING_DATASOURCE_URL.
- Do not add dependencies beyond the Stack section without saying why.
- When a requirement is ambiguous, choose the simplest option, state the assumption in the PR
description.
