# Phase 10 — Invoices and payments

Open Invoices from a customer or verified company account. The dashboard links to the same list.
The customer route is #invoices and the company route is #company-invoices. A trailing /ID opens a bill.

~~~mermaid
flowchart TD
  Completed[Completed installation] --> Report[Company submits report]
  Report --> Review[Customer review]
  Review -->|Correction| Report
  Review -->|Confirmed| Draft[Company drafts invoice]
  Draft --> Cancel[Cancel draft]
  Draft --> Issue[Issue with due date]
  Issue --> PDF[Invoice PDF]
  Issue --> Order[Customer requests order]
  Order --> Checkout[Razorpay Checkout]
  Checkout --> Verify[Spring Boot verifies payment]
  Verify --> History[Payment and refund history]
  History -->|Captured| Receipt[Customer receipt PDF]
~~~

~~~mermaid
flowchart LR
  React[Report and billing views] --> Axios[Axios with role JWT]
  Axios --> Spring[Spring Boot]
  Spring --> MySQL
  Spring --> Razorpay
  React --> SDK[Razorpay hosted checkout]
  SDK --> React
~~~

Spring Boot checks approved quotations and confirmed reports. It calculates INR balances and supplies order amounts in paise. Draft and order creation send idempotency keys. The browser loads checkout on demand. Gateway secrets stay on the server.
After checkout, the client submits the receipt, payment ID and signature for verification and reloads the invoice. If confirmation fails, check history before retrying. Refunds are displayed for reference.
