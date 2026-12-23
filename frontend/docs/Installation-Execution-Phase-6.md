# Phase 6 installation execution and tracking

Customers open **View details and progress** in My requests. Verified companies open **View installation** from Requests or use the installation link in Calendar. Refresh retrieves changes made by another user.

## Architecture

```mermaid
flowchart TD
  Lists[Customer and company dashboards] --> Summary[Request totals]
  Lists --> Details[RequestDetails]
  Calendar[Company calendar] --> Details
  Details --> Timeline[InstallationTimeline]
  Details --> Actions[Quotation and scheduling actions]
  Details --> Execution[Company execution controls]
  Summary --> API[Axios with role JWT]
  Details --> API
  Actions --> API
  Execution --> API
  API --> Spring[Spring Boot installation controllers]
```

The role determines the base path, either `/api/customers/installation-requests` or `/api/companies/installation-requests`. The dashboard reads the overall total from the list and requests one record per status to read each filtered page.totalElements. Counts include all pages. Failed counts display Unavailable.

The routes `#requests/{id}` and `#company-requests/{id}` load GET /{id}. The timeline shows recorded milestones and the current visit and technician. Rejected and cancelled requests end at their recorded decision. The response contains no assignment history. Visit times and execution timestamps with offsets display in browser local time.

## Company workflow

```mermaid
sequenceDiagram
  participant C as Company
  participant UI as Request details
  participant S as Spring Boot
  C->>UI: Confirm start for scheduled request with technician
  UI->>S: PATCH /{id}/start
  alt Technician active and free
    S-->>UI: IN_PROGRESS and startedAt
    C->>UI: Confirm completion
    UI->>S: PATCH /{id}/complete
    S-->>UI: COMPLETED and completedAt
  else Conflict
    S-->>UI: HTTP 409
    UI-->>C: Show error and allow refresh
  end
```

Both execution actions use the company path with no request body. Spring Boot checks authorization, assignment and valid state transitions and supplies both timestamps. The portal displays the returned request after a successful change.
