# WorkPilot

## What WorkPilot is

WorkPilot is a multi-tenant business operations and customer-support platform.
It provides workspaces, team management, ticket tracking, assignments, and conversations.
AI-powered classification, assistance, and workflow automation are planned for later phases.

## Architecture

WorkPilot uses a React/TypeScript frontend and Spring Boot microservices, with the API Gateway as the frontend entry point.
Consul provides service discovery; each data-owning service uses its own PostgreSQL database.

| Component | Port | Responsibility / data |
|---|---:|---|
| API Gateway | 8080 | Routes `/api/auth/**`, `/api/workspaces/**`, and `/api/tickets/**` |
| Auth Service | 8081 | Authentication, users, workspaces, and memberships; PostgreSQL database `workpilot_auth` |
| Ticket Service | 8082 | Tickets and conversations; PostgreSQL database `workpilot_tickets` |
| Consul | 8500 | Service discovery |

Both backend services currently use PostgreSQL at `localhost:5432` with database user `workpilot_app`; configure the database password through `DB_PASSWORD`. The gateway has no datasource configured.

## How tenancy works

The auth service issues a JWT containing the active `workspaceId` and membership `role`; switching workspace through `POST /api/workspaces/{workspaceId}/switch` returns a token for the selected workspace.
Ticket-service requests require a valid JWT with an active workspace claim, and the service scopes ticket operations to that workspace.
Workspace membership is checked by the auth service; a caller who is not a member receives a not-found response to avoid exposing workspace existence.

## Error response contract

Errors use a consistent JSON object; `fieldErrors` is included for request validation failures:

```json
{
  "timestamp": "2026-12-01T10:00:00",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed",
  "path": "/api/tickets",
  "fieldErrors": {
    "title": "Title is required"
  }
}
```

## API

All paths below are served through the gateway and forwarded to the service shown in Architecture.

### Auth Service

| Method | Path | Who may call |
|---|---|---|
| POST | `/api/auth/register` | Public |
| POST | `/api/auth/login` | Public |
| POST | `/api/workspaces` | Authenticated user |
| GET | `/api/workspaces` | Authenticated user |
| GET | `/api/workspaces/{workspaceId}/members` | Authenticated workspace member |
| GET | `/api/workspaces/{workspaceId}/members/{userId}` | Authenticated workspace member |
| POST | `/api/workspaces/{workspaceId}/members` | Authenticated member with sufficient workspace role |
| PATCH | `/api/workspaces/{workspaceId}/members/{userId}` | Authenticated member with sufficient workspace role |
| POST | `/api/workspaces/{workspaceId}/switch` | Authenticated member of the selected workspace |

### Ticket Service

Ticket operations require an authenticated JWT with an active workspace. Ticket and conversation data is scoped to that workspace.

| Method | Path | Who may call |
|---|---|---|
| POST | `/api/tickets` | Authenticated user with active workspace |
| GET | `/api/tickets` | Authenticated user with active workspace |
| GET | `/api/tickets/{id}` | Authenticated user with active workspace |
| PUT | `/api/tickets/{id}` | Authenticated user with active workspace |
| DELETE | `/api/tickets/{id}` | Authenticated user with active workspace |
| PATCH | `/api/tickets/{id}/assign` | Authenticated user with active workspace; assignee must belong to workspace |
| POST | `/api/tickets/{ticketId}/messages` | Authenticated user with active workspace |
| GET | `/api/tickets/{ticketId}/messages` | Authenticated user with active workspace |

## Technology and product direction

- **Frontend:** React, TypeScript, Vite, React Router, Axios, and TanStack Query.
- **UI library:** to be decided (Bootstrap currently in use).
- **Backend:** Java 21, Spring Boot, Spring Security, Spring Data JPA, Spring Cloud Gateway, Consul, and Spring Cloud LoadBalancer.
- **Database:** PostgreSQL; pgvector is planned for AI-oriented vector search.
- **Project goals:** build a production-oriented multi-tenant SaaS platform, secure REST APIs and service-to-service communication, and demonstrate backend engineering, frontend development, database design, and AI integration.
- **Planned AI capabilities:** ticket classification, response suggestions, document-based assistance and semantic search, retrieval-augmented generation (RAG), ticket summarization, sentiment and priority detection, and AI-assisted workflows.
- The broader product direction includes knowledge management, document processing, workflow automation, analytics, and tenant-isolated support operations.

## Security considerations

- Password hashing, JWT authentication, and role-based authorization.
- Tenant-level data isolation and service-level membership checks.
- Secure handling of API keys and environment variables.
- Future AI retrieval and actions must remain scoped to authorized workspace data and validated before execution.

## Running locally

Prerequisites: Java 21, Maven (or the included Maven wrappers), PostgreSQL, and Consul.

1. Create PostgreSQL databases `workpilot_auth` and `workpilot_tickets`, and configure `DB_PASSWORD` for the database user.
2. Set `JWT_SECRET` to a Base64-encoded signing secret. **Use the same value for auth-service and ticket-service** so both can verify tokens.
3. Start Consul on `localhost:8500`.
4. Start auth-service from `backend/auth-service` with `.\mvnw spring-boot:run`.
5. Start ticket-service from `backend/ticket-service` with `.\mvnw spring-boot:run`.
6. Start the gateway from `backend/api-gateway/api-gateway` with `.\mvnw spring-boot:run`.

The configured service ports are auth-service `8081`, ticket-service `8082`, and API Gateway `8080`. Consul is configured at `localhost:8500`.

## Running tests

Run the test suite independently in each service:

```powershell
cd backend\auth-service
.\mvnw test

cd ..\ticket-service
.\mvnw test
```

## Status and roadmap

**Done:** auth-service registration/login and JWT issuance; workspace and membership endpoints; ticket CRUD, assignment, and conversations; gateway routing; Consul service discovery; workspace-scoped JWT authorization; unified JSON API errors; and focused service and HTTP-level tests.

**Next:** continue frontend and core SaaS development, then add knowledge management, AI/RAG, workflows, analytics, and deployment. Docker, Kafka, and Kubernetes are planned after development.

## Project structure

```text
Workpilot/
├── frontend/
├── backend/
│   ├── api-gateway/api-gateway/
│   ├── auth-service/
│   └── ticket-service/
├── docs/
│   ├── api/
│   ├── architecture/
│   └── database/
├── scripts/
├── .gitignore
└── README.md
```

## License

To be determined.
