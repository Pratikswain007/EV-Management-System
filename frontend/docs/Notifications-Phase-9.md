# Phase 9 — Notification center

Customers, companies and admins can open their inbox from the header bell or dashboard.
The routes are `#notifications`, `#company-notifications` and `#admin-notifications`.
Spring Boot identifies the recipient from the signed-in user's JWT.

```mermaid
flowchart LR
  Header[Header bell] --> Inbox
  Dashboard --> Inbox
  Header --> Count[GET unread-count]
  Inbox --> List[GET notifications]
  Inbox --> Read[PATCH one or all]
  Count & List & Read --> Axios[Axios with session JWT]
  Axios --> API[Spring Boot notification controller]
  API --> DB[(Recipient notifications)]
```

All requests use the shared `/api/notifications` base. The All and Unread filters
request 20 entries at a time. Full pages trigger a one-row lookup at the next offset.
Read actions use `/{id}/read` or `/read-all` and return HTTP 204. Success refreshes
the inbox and badge. Mark all applies across pages. The badge also refreshes on
navigation and window focus. Dashboard totals update when the dashboard loads or refreshes.
