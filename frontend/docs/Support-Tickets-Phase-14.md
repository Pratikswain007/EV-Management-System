# Phase 14 — Support tickets

This guide covers the React interface for backend phases 28A and 28B. It follows a ticket from customer submission through staff response, resolution and customer confirmation. The existing Spring Boot service owns authorization, persistence, deadlines and notifications.

## 1. Finding a ticket

| Portal | Queue | Detail URL fragment | Records available |
| --- | --- | --- | --- |
| Customer | `#support` | `#support/{id}` | Tickets belonging to the signed-in customer |
| EV company | `#company-support` | `#company-support/{id}` | Linked tickets except payment, refund and company complaints |
| Admin | `#admin-support` | `#admin-support/{id}` | All tickets including confidential categories |

Select **Support** from the main navigation. On compact screens open the menu first. Select a status to narrow the queue, then select a ticket subject. Use **Refresh** for current server data. Browser Back restores the previous queue filter and page from that history entry. The **Support tickets** link opens the queue at its default view.

Each summary shows the category, priority, status, creation time, linked records and first response information. Administrators also see the customer, linked company and current administrator assignment. Unassigned tickets have no assigned administrator ID.

## 2. Application architecture

```mermaid
flowchart TD
  N[main.jsx navigation and Session] --> S[SupportCenter]
  S --> L[TicketList]
  S --> C[CreateTicket]
  S --> D[TicketDetails]
  D --> A[TicketActions]
  D --> M[TicketConversation]
  D --> H[TicketHistory]
  D --> Q[Shared ticket summary]
  L --> Q
  Q --> R[ResponseDeadline]
  L --> U[useResource]
  D --> U
  C --> U
  C -->|Create with idempotency key| P[Session API]
  A --> W[submitAction]
  W --> P
  U --> P
  P --> X[api.js / Axios / role JWT]
  X --> T[SupportController]
  X --> I[Installation and invoice controllers]
  T --> B[SupportService]
  B --> DB[(Existing database)]
  B --> F[ResponseDeadlines]
  B --> O[Existing notifications]
```

### Ownership by file

All feature files below live in `frontend/features/support/`.

| File | Responsibility | First place to look when debugging |
| --- | --- | --- |
| `SupportCenter.jsx` | Dispatches list, creation and detail views | Wrong page for a hash or role |
| `TicketList.jsx` | Status filter, paging, shared summary and links | Missing row, page or assignment |
| `CreateTicket.jsx` | Category, reference picker, validation and retry key | Missing invoice or duplicate submission |
| `TicketDetails.jsx` | Detail loading, revisions, activity pagination and success feedback | Stale data after a write |
| `TicketActions.jsx` | Role-specific form fields, audience hints and submit feedback | Missing action or invalid input |
| `TicketConversation.jsx` | Message body, author, time and note visibility | Incorrect audience label |
| `TicketHistory.jsx` | Actor, event, status transition and reason | Unexpected audit entry |
| `ResponseDeadline.jsx` | First response, due time, reminder and breach | Deadline indicators |
| `supportApi.js` | Cancellable reads, retry and action request construction | Method, body or stale request |
| `supportUtils.js` | Categories, statuses, priority colors, formatting and available actions | Role or status mismatch |

Outside this folder, `frontend/main.jsx` registers menu items and routes. Its session supplies the authenticated API function and handles expired sessions. The existing page boundary resets when the hash changes. `frontend/style.css` scopes wrapping and form sizing to the support portal. Shared components in `components/UI.jsx` provide headings, badges, loading, empty and error states.

## 3. Customer submission

Open **New ticket** at `#support/new`. Choose the category before the reference. Changing category resets the reference picker so a previous invoice or request cannot leak into an unrelated submission.

| Category value | Choose in the form | Company access |
| --- | --- | --- |
| INSTALLATION | Installation request | Linked company |
| TECHNICIAN | Installation request | Linked company |
| SCHEDULING | Installation request | Linked company |
| QUOTATION | Installation request | Linked company |
| TECHNICAL | Installation request | Linked company |
| PAYMENT | Issued invoice | Excluded |
| REFUND | Issued invoice | Excluded |
| COMPANY_COMPLAINT | Installation request identifying the company | Excluded |
| GENERAL | No reference | No linked company in this flow |

The picker uses the customer's own records. The service derives company ownership from the selected record. The UI uses one reference at a time. This avoids sending contradictory request and invoice IDs. A company complaint uses the request to identify the company while keeping the complaint private from that company.

Installation requests and invoices use Spring page objects with `content` and `page.totalPages`. The picker fetches ten records at a time. Draft invoices lack an issue date and are excluded. A page may therefore contain no eligible invoices even when another page has issued records. Use **Next** when available.

The subject allows 160 characters and the description allows 3,000. Both are required and trimmed. The service validates ownership and checks company availability for nonconfidential linked tickets. A successful submission displays the returned ticket number and a link to its detail view.

### Creation and retry sequence

```mermaid
sequenceDiagram
  actor Customer
  participant Form as CreateTicket
  participant API as Session and Axios
  participant Service as SupportService
  Customer->>Form: Choose category and record
  Form->>API: Read customer references when required
  API-->>Form: Page of records
  Customer->>Form: Submit subject and description
  Form->>Form: Trim fields and compare payload
  Form->>API: POST tickets with Idempotency-Key
  API->>Service: Authenticated creation request
  alt New valid ticket
    Service->>Service: Record creation and schedule first response
    Service-->>API: Created ticket
    API-->>Form: Ticket ID
    Form-->>Customer: Open ticket link
  else Response lost
    Form-->>Customer: Error with form retained
    Customer->>Form: Retry unchanged submission
    Form->>API: Same payload and key
    API->>Service: Look up existing submission
    Service-->>Form: Matching ticket through API
  end
```

The key is a UUID stored in a React ref alongside the last serialized payload. Repeating an unchanged submission in the same mounted form reuses that key. Changing the submitted payload generates a fresh key. Leaving or reloading the form discards the key. After a connection failure followed by a page reload, check the queue before creating another ticket. The submit controls are disabled during the request.

## 4. Communication and confidentiality

Open a ticket and choose **Ticket action**. The form displays the audience before submission. Switching actions clears the previous input. This prevents text drafted as an internal note from automatically becoming a public reply.

| Visibility returned by the API | Customer | Linked company with access | Administrator |
| --- | --- | --- | --- |
| PUBLIC | Yes | Yes | Yes |
| COMPANY_ADMIN | No | Yes | Yes |
| ADMIN | No | No | Yes |

A public reply is visible to everyone who can access that ticket. Company notes are shared with administrators. Administrator notes are restricted to administrators. The API filters messages according to the authenticated account. Internal notes have a warning background and an explicit audience label.

**Action reasons appear in shared ticket history.** Use an internal note for staff-only information. Messages and notes allow 3,000 characters. Escalation, resolution and reopening require a reason of up to 500 characters. Whitespace alone is rejected. Replies and notes are unavailable while a ticket is resolved or closed.

The conversation and history have independent paging controls. Both start with the oldest entries. **Later** moves toward newer entries. A newly submitted reply can be on a later page of a long conversation. History includes the actor role, timestamp, action, available status changes and reason. Messages appear in the conversation separately from lifecycle events.

## 5. Lifecycle and staff operations

```mermaid
stateDiagram-v2
  [*] --> OPEN
  OPEN --> ASSIGNED: Admin assigns
  OPEN --> ESCALATED: Escalate
  ASSIGNED --> ESCALATED: Escalate
  IN_PROGRESS --> ESCALATED: Escalate
  WAITING_FOR_CUSTOMER --> ESCALATED: Escalate
  OPEN --> RESOLVED: Staff resolves
  ASSIGNED --> RESOLVED: Staff resolves
  IN_PROGRESS --> RESOLVED: Staff resolves
  WAITING_FOR_CUSTOMER --> RESOLVED: Staff resolves
  ESCALATED --> RESOLVED: Staff resolves
  RESOLVED --> CLOSED: Customer confirms
  RESOLVED --> REOPENED: Customer or admin reopens
  CLOSED --> REOPENED: Customer or admin reopens
  REOPENED --> ESCALATED: Escalate
  REOPENED --> RESOLVED: Staff resolves
```

The queue recognizes all eight statuses. The controller exposes no direct operation to set IN_PROGRESS or WAITING_FOR_CUSTOMER. The interface can display and filter those values when the service returns them.

| Operation | Eligible roles | Result |
| --- | --- | --- |
| Escalate | All with access | Moves an active, un-escalated ticket to ESCALATED |
| Resolve | Company or admin | Records the resolution and moves an active ticket to RESOLVED |
| Confirm | Customer | Closes a RESOLVED ticket |
| Reopen | Customer or admin | Returns a CLOSED or RESOLVED ticket to REOPENED |
| Assign | Admin | Sets an active administrator ID and moves OPEN to ASSIGNED. Other statuses remain unchanged |
| Change priority | Admin | Updates priority and invokes backend deadline scheduling |

For company staff, first review the customer's description and public conversation. Send a public response when contacting the customer. Use an internal note for coordination. Resolve with a customer-readable explanation once the issue is addressed.

For administrators, filter by ESCALATED to triage complaints. Review history and current ownership before assigning. The assignment form accepts a positive numeric administrator ID. The service verifies that the administrator exists and is active. The current integration has no administrator directory picker. Assignment and priority remain available to admins independently of reply eligibility.

For customers, read the resolution reason in history before selecting **Confirm resolution**. If the issue persists, choose **Reopen ticket** and explain what remains unresolved. A company cannot reopen a ticket.

## 6. First response deadlines

New tickets start at MEDIUM priority. Administrators can select LOW, MEDIUM, HIGH or CRITICAL. The backend calculates the due time using its configured priority rules. The UI uses the timestamps returned with each ticket and makes no assumptions about the number of hours allowed.

| Ticket field | Interpretation |
| --- | --- |
| `createdAt` | Time the ticket was opened |
| `firstResponseDueAt` | Scheduled first response deadline |
| `firstRespondedAt` | First recorded staff response or resolution |
| `remindedAt` | Time the backend recorded a reminder |
| `breachedAt` | Time the backend recorded a missed deadline |

A public company or admin reply counts toward first response. A customer message or internal note does not. Resolving a ticket also invokes response handling. A late response can coexist with an earlier breach, so both timestamps are displayed. The UI treats the service's UTC local date-time values as UTC and displays them in the browser's local time zone.

Use **Refresh** to retrieve updated deadline and reminder information. The interface does not run a background timer or send duplicate notifications. The existing backend handles notification delivery.

## 7. HTTP contract

All paths below are relative to the active role prefix. The existing `api.js` selects `/api/customers/`, `/api/companies/` or `/api/admins/` and sends the bearer token. The support feature passes relative paths to avoid duplicate prefixes.

| Method | Relative path | Input | Expected result |
| --- | --- | --- | --- |
| GET | `installation-requests` | page, size | Customer request page |
| GET | `invoices` | page, size | Customer invoice page |
| POST | `tickets` | category, subject, description, requestId, invoiceId and Idempotency-Key header | Created ticket, HTTP 201 |
| GET | `tickets` | page, size, optional status | Ticket array, newest first |
| GET | `tickets/{id}` | Ticket ID | Ticket object |
| GET | `tickets/{id}/messages` | page, size | Visible message array, oldest first |
| GET | `tickets/{id}/history` | page, size | History array, oldest first |
| POST | `tickets/{id}/messages` | body string in JSON field `body` | Public entry |
| POST | `tickets/{id}/notes` | JSON field `body` | Internal entry |
| POST | `tickets/{id}/escalate` | JSON field `reason` | Updated ticket |
| POST | `tickets/{id}/resolve` | JSON field `reason` | Updated ticket |
| POST | `tickets/{id}/confirm` | No body | Closed ticket |
| POST | `tickets/{id}/reopen` | JSON field `reason` | Reopened ticket |
| POST | `tickets/{id}/assign` | Numeric `adminId` | Updated ticket |
| PATCH | `tickets/{id}/priority` | Uppercase priority in `value` | Updated ticket |

Confirmation explicitly sets POST because the shared client defaults to GET when no body is supplied. Priority explicitly sets PATCH. Creation sends null for unused references. Role, customer identity and note visibility are determined by the authenticated service.

## 8. Loading, refresh and failure recovery

Support reads use `useResource`. Its key includes the path, refresh revision and retry count. A changed key hides stale results while the next read is pending. Cleanup aborts the previous Axios request. An aborted request cannot overwrite the current view.

Ticket arrays use zero-based server pages of 20 records. The UI shows page numbers starting at one. A short page disables forward navigation. A full final page can expose one additional Next action because the backend supplies no total. An empty queue page steps back to the previous valid page and remembers the boundary until refresh. Activity views offer **Earlier** after an empty later page.

After a successful action the detail view announces success and reloads the ticket, messages and history. These are separate reads. If a refresh fails after a successful write, retry the failed read before repeating the action. Only ticket creation uses an idempotency key. Refreshing the ticket discards an unsent action draft.

| Symptom | What to check | Recovery |
| --- | --- | --- |
| No matching tickets | Current role and status filter | Clear the filter and refresh |
| No selectable invoices | Issue date and picker page | Check later pages and the Invoices screen |
| HTTP 400 | Category, references, text limits or active admin ID | Correct the field and resubmit |
| HTTP 401 | Session expiry | Sign in to the same portal again |
| HTTP 403 | Role and operation | Check the permitted actions for the account |
| HTTP 404 | Ticket ownership, confidentiality or missing record | Return to the authorized queue |
| HTTP 409 | Concurrent change, unavailable company or conflicting submission | Refresh and check the current record before retrying |
| HTTP 429 | Service request limit | Wait before retrying |
| Network or server error | API availability and last successful action | Inspect the latest record before repeating a write |

In browser developer tools inspect the HTTP method, path, status and response shape. Avoid copying authorization headers, personal information, private notes or payment details into debug reports. For backend diagnosis start with `SupportController.java`, `SupportService.java` and `ResponseDeadlines.java` under the existing support package.

## 9. Presentation and build

The screens use Bootstrap forms, buttons, alerts and panels with existing portal themes. Labels remain visible, actions use native form controls, success announcements use status regions and errors use alerts. Priority has a text label alongside its color. Long descriptions and messages wrap while preserving line breaks. The navigation and page focus follow the existing portal shell.

From the repository root, install the locked frontend dependencies and build with the following commands.

```sh
npm --prefix frontend ci
npm --prefix frontend run build
```

Vite writes production assets to `frontend/dist/`. The build checks module resolution and bundling. Authenticated ticket creation, account visibility, notification delivery and deadline processing depend on a running backend and authorized accounts. No database fixtures, backend edits or new test cases are part of this phase.
