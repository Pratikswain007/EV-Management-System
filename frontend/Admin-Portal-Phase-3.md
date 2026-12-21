# Phase 3 Admin Portal

Phase 3 adds the administration interface for reviewing companies and managing customer accounts. It uses the existing Spring Boot admin controllers and keeps the frontend inside the existing Vite application.

## Frontend structure

```mermaid
flowchart TD
  App[main.jsx role routing] --> Admin[Admin.jsx]
  Admin --> API[api.js Axios client]
  API --> Login[POST /api/admins/login]
  API --> Companies[/api/admins/companies]
  API --> Customers[/api/admins/customers]
  API --> Profile[/api/admins/me]
  Companies --> Security[Spring Security ADMIN role]
  Customers --> Security
  Profile --> Security
  Security --> Database[(Existing database)]
```

## Admin workflows

```mermaid
sequenceDiagram
  participant A as Admin
  participant F as React Admin Portal
  participant B as Spring Boot
  A->>F: Open admin sign in
  F->>B: POST /api/admins/login
  B-->>F: JWT access token
  A->>F: Open company or customer list
  F->>B: GET paginated account list
  B-->>F: PagedModel response
  A->>F: Verify, reject, suspend, or activate
  F->>B: PATCH admin action
  B-->>F: Updated account response
  F->>B: Reload current page
```

## Backend contract used

- `POST /api/admins/login`
- `GET /api/admins/me`
- `GET /api/admins/companies`
- `GET /api/admins/companies/pending`
- `PATCH /api/admins/companies/{id}/verify`
- `PATCH /api/admins/companies/{id}/reject`
- `PATCH /api/admins/companies/{id}/suspend`
- `GET /api/admins/customers`
- `PATCH /api/admins/customers/{id}/suspend`
- `PATCH /api/admins/customers/{id}/activate`

The UI sends the backend enum values for account and verification filters. Account actions are shown only when the current response state allows the action. The backend remains the final authority for authorization and state transitions.

## Navigation

The admin routes use hash navigation to match the existing application. The admin session uses `evms-admin-token`, separate from customer and company tokens. Admin routes are `#admin-companies`, `#admin-customers`, and `#admin-profile`.
