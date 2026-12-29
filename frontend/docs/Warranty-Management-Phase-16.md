# Phase 16 — Charger warranties, renewals and service claims

Open **Warranties** in the portal menu. Customer routes start at `#warranties`, installer routes at `#company-warranties` and administrator routes at `#admin-warranties`. The dashboard links to coverage and open claims. Warranty notices link to the referenced record. From an active charger, companies and admins can start registration with the asset ID already filled in.

## Architecture

```mermaid
flowchart TD
    Menu[Role menu and dashboard] --> Center[WarrantyCenter]
    Inbox[Notification links] --> Center
    Charger[Charger registry] --> Center
    Center --> Coverage[Coverage and plans]
    Center --> Requests[Extension and renewal requests]
    Center --> Claims[Claims and service]
    Coverage --> Claims
    Coverage --> Requests
    Requests --> Billing[Invoice detail and Razorpay Checkout]
    Claims --> Billing
    Coverage & Requests & Claims --> Shared[Shared forms and cancellable reads]
    Shared & Billing --> Session[Session API with role and JWT]
    Session --> Axios[api.js]
    Axios --> Core[WarrantyController]
    Axios --> Sales[WarrantyRequestController]
    Axios --> Service[ClaimController]
    Axios --> Ledger[Invoice and payment APIs]
```

- `main.jsx` chooses the portal from the hash. Each session uses its existing role token. Server authorization and ownership checks apply to every request.
- `features/warranties/WarrantyCenter.jsx` owns tabs, claim filters, pagination and refresh. `Coverage.jsx` owns certificates, plans, settings and purchase requests. `Claims.jsx` handles eligibility, claim actions and evidence. `Shared.jsx` builds forms, record views, invoice links and retry controls with the existing support resource hook and Bootstrap.
- API paths below are relative to the role prefix selected by the shared client. Coverage, plan and purchase lists use 20 records per page. Claims, revenue and payment review use 50. These APIs return arrays without totals. A full last page may lead to an empty page with a Previous button.

## Coverage and plans

| Portal suffix | API | Use |
| --- | --- | --- |
| Base and /{id} | GET warranties and warranties/{id} | Review provider, plan, serial, dates, status, coverage and exclusions |
| /{id} | GET warranties/{id}/certificate and /coverage-history | Download a private PDF and follow linked coverage periods |
| /plans | GET warranties/plans | Browse company plans or inspect plans as an administrator |
| /register or /register/{assetId} | POST warranties | Register existing coverage with assetId, planId and startsOn |
| /policy | GET and PUT warranties/policy or admin GET warranties/policies | Manage or inspect eligibility windows, inspection requirements and approval deadlines |
| /revenue | GET warranties/revenue | Inspect financial totals for purchases |

Companies create plans with provider and name up to 120 characters, duration 1–600 months, a nonnegative INR price with up to two decimal places, coverage and exclusions up to 2,000 characters each. Set the uppercase family and sale options through PUT warranties/plans/{id}/options before issuing. Paid offers require a positive price. Add component and category rules through POST warranties/plans/{id}/claim-rules before the first purchase or issuance. Retirement stops new registrations and preserves earlier records.

Use an enabled registration plan and active charger from the same installer. Registration records existing entitlement. Paid extensions use the purchase workflow. Admins can GET warranties/{id}/history and PATCH warranties/{id} with the current version, reason and action. Correction needs a different start date. Cancellation requires confirmation. A retired asset cannot resume coverage.

## Extension and renewal

1. Open coverage details. GET warranties/{id}/eligibility returns the operation, deadline, inspection requirement and any blocking reason. Eligible customers see GET warranties/{id}/available-plans.
2. Review terms and confirm one offer. POST warranties/{id}/extensions or /renewals carries planId and a request key reused for retries while the offer remains mounted. Check existing requests before resubmitting after a reload. Renewal gaps stay uncovered.
3. Open /requests or /requests/{id}. GET warranties/requests/{id} includes invoices and request version. The history suffix lists prior actions. Companies review, reject, request inspection, schedule after payment, record the outcome and approve. Customers can cancel in eligible states. Appointments use UTC local date and time.
4. Follow the invoice link to checkout. The shared client submits the order key and verifies the Razorpay response. Checkout uses server options for eligible EMI purchases. Return to the request and refresh after payment reconciliation. Follow the successor link once issued.
5. Administrators open /payment-review, inspect payments and use retry-issuance only for eligible requests. A retry still requires a verified payment and valid entitlement.

## Claims, service and disputes

On coverage details, check the UTC incident date, uppercase component code and category against GET warranties/{id}/claim-eligibility. Manual review permits submission without promising coverage. POST warranties/{id}/claims adds the description, optional usage and error code, and a request key. The backend derives ownership. The component and date identify duplicate incidents on the asset.

Use /claims and /claims/{id} to open GET warranty-claims and warranty-claims/{id}. Search by status code, charger or warranty ID and date range. Admins can also filter by customer or company and open /overdue, /disputes and /risk-review.

| Role | Actions under POST warranty-claims/{id}/ |
| --- | --- |
| Customer | respond, accept-quotation, cancel, dispute |
| Installer | triage, request-information, inspection, inspection/schedule, inspection/result, approve, reject, quotation, schedule-service, service-start, service-complete, replacement, resolve, close, cancel |
| Administrator | review, resume, override, reopen, close, finalize-replacement |

The installer can waive a ₹300 visit fee. When payable, wait for verified payment before scheduling. Enter parts, labour and customer share in integer paise. For example, ₹150 equals 15000 paise. The customer must accept the quoted version before service billing. Refresh after checkout. Check refunded and captured totals before retrying. The ledger determines activation and refund recovery.

For replacement, the installer approves and starts work. The administrator checks the current charger version via the asset link and supplies manufacturer, model, new serial, costs and reason. Review transferred coverage and predecessor history after completion. The administrator can inspect asset-history and payment-history alongside claim history. Keep notes suitable for customer viewing.

## Evidence, failures and verification

The documents action reads the selected file locally using Web Crypto over HTTPS or localhost. Only filename, declared MIME, size, SHA-256, kind and version are sent. JPEG, PNG and PDF accept up to 10 MiB, MP4 up to 50 MiB. Use a simple filename and lowercase extension. Retain originals. The server stores unverified metadata without binary downloads.

Reads show independent loading, empty and retry states. On a version conflict, refresh and review the current decision before resubmitting. Refresh discards unsaved form values. If the session expires, sign in again. A forbidden installer action may require verification. Payment, inspection and coverage constraints remain enforced by Spring.

Run `npm --prefix frontend run build` from the repository root. Live verification needs authorized accounts, existing chargers, warranties and configured payment services. No fixture data is created by the frontend.
