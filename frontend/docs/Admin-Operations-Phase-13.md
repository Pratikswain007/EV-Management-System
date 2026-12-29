# Phase 13 — Admin operations

The admin header opens Payments and Tracking. Dashboard links select pending companies,
open or escalated cases, and order or refund exceptions.

```mermaid
flowchart TD
  Dashboard --> PaymentManagement
  PaymentManagement --> Records
  PaymentManagement --> PaymentCaseDetails
  PaymentCaseDetails --> Records
  Dashboard --> InstallationTracking
  InstallationTracking --> Operations[operations.js]
  Records --> Operations
  PaymentCaseDetails --> Operations
  Operations --> Axios[api.js with admin JWT]
  Axios --> Spring[Spring Boot admin controllers]
```

## Troubleshooting

Start with the operation name and HTTP status in the alert. In browser Network,
check the method and path against the table. Keep tokens and payment details private.
Paths below are relative to /api/admins.

| Screen | Request | Where to look |
|---|---|---|
| Reconciliation | GET payments/reconciliation | PaymentManagement.jsx and Records.jsx |
| Claim | POST payments/cases | claimCase sends kind and receipt |
| Investigations | GET payments/cases | Records.jsx loads 25 rows per page |
| Case | GET payments/cases/{id} and GET me | PaymentCaseDetails.jsx compares admin IDs |
| History | GET payments/cases/{id}/history | Records.jsx |
| Update | POST payments/cases/{id}/{action} | updateCase in operations.js |
| Tracking | GET installation-requests/{id}/timeline | InstallationTracking.jsx |

Filters search loaded rows only. Use Load more to extend the search and Refresh to
restart at the newest list state. An empty page ends pagination.

Notes return 204. A 202 recheck response means queued. Refresh to inspect history.
Only the owner can submit actions. Closed cases must be reopened before other actions.
Resolution requires a verified final outcome. For a conflict, refresh the case and
check ownership, status and ledger outcome before resubmitting. Tracking runs only
on form submission because the backend audits access.
