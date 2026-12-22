# Phase 4 — Technician management and installation calendar

Verified companies can manage their team and plan scheduled visits. A technician is a company roster entry. Registering one does not create a separate sign-in.

## Using the company portal

1. Open **Technicians** (`#company-technicians`). Enter a display name (up to 100 characters) and a unique employee code (up to 40 letters, digits, periods, underscores or hyphens).
2. Open **Calendar** (`#company-calendar`). The first view covers today and the next six days. Pick a start date or move a week at a time. Dates and times use the browser’s time zone.
3. On an upcoming visit, choose **Assign technician** or **Change technician**. Browse the roster pages and select an active team member. The server checks availability when you save.
4. Use **Unassign** to remove the technician while keeping the appointment. Use **Reschedule** to set a future start and a later end. If the visit moves beyond the displayed dates, use the new date in the confirmation to find it.
5. Customers can reload **My requests** to see the assigned name. Companies also see the assignment in **Requests**.

## Architecture

```mermaid
flowchart TD
  App[main.jsx company navigation] --> Company[Company.jsx verification check]
  Company --> Team[Technicians]
  Company --> Calendar[Calendar and visit editor]
  Calendar --> Picker[Technician picker]
  Picker --> API[api.js Axios with company JWT]
  Team --> API
  Calendar --> API
  API --> Controller[InstallationSchedulingController]
  Controller --> Service[InstallationSchedulingService]
  Service --> DB[(Existing database)]
  DB --> Requests[Customer installation request API]
  Requests --> Portal[Portal.jsx displays technician name]
```

## API and scheduling rules

All paths below use the company prefix `/api/companies`. Lists use zero-based page and size parameters. The calendar sends the start of the selected local day and the start of the eighth day as UTC timestamps.

| Method | Path | Data |
| --- | --- | --- |
| GET | /technicians | page, size |
| POST | /technicians | employeeCode, displayName |
| PATCH | /technicians/{id}/status | active |
| GET | /installation-requests/calendar | from, to, page, size |
| PUT | /installation-requests/{id}/technician | technicianId |
| DELETE | /installation-requests/{id}/technician | No body |
| PUT | /installation-requests/{id}/schedule | startsAt, endsAt |

```mermaid
sequenceDiagram
  participant C as Company
  participant UI as Calendar
  participant S as Spring Boot
  C->>UI: Select an upcoming visit and technician
  UI->>S: PUT technician assignment
  S->>S: Check ownership, activity and overlapping visits
  alt Assignment accepted
    S-->>UI: Updated installation request
    UI->>S: Reload selected calendar window
    UI-->>C: Show assigned name
  else Conflict
    S-->>UI: HTTP 409
    UI-->>C: Display error and keep editor open
  end
```

Spring Boot also blocks deactivation during ongoing or upcoming assignments. Reassign or remove upcoming assignments before deactivating a technician. A visit already in progress must finish first.
