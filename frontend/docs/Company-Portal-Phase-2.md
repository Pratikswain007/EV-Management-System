# Phase 2 company portal and quotation decisions

Companies can review installations and schedule visits after the customer approves the price. Open **Company sign in** on the login page or use `#company-login`. Register with a company name, phone, email and password. Complete the profile with city and state so customers can find the verified company.

## Architecture

```mermaid
flowchart TD
  App[main.jsx role and session] --> Customer[Portal.jsx customer requests]
  App --> Company[Company.jsx profile and inbox]
  Customer --> Actions[Actions.jsx decisions and forms]
  Company --> Actions
  Actions --> Client[api.js Axios with role JWT]
  Company --> Client
  Customer --> Client
  Client --> Customers[Spring Boot /api/customers]
  Client --> Companies[Spring Boot /api/companies]
  Companies --> Services[Installation services]
  Customers --> Services
  Services --> DB[(Existing database)]
```

Each portal uses a separate sessionStorage key. Sign out from each active role on shared devices. Spring Security enforces the role and the service checks ownership and verification. A 401 during an authenticated request ends that role’s session.

## Installation workflow

```mermaid
sequenceDiagram
  participant I as Verified company
  participant S as Spring Boot
  participant C as Customer
  I->>S: PATCH accept on pending request
  I->>S: PUT quotation with equipment, labour and tax
  C->>S: GET requests and review INR total
  alt Customer approves
    C->>S: PATCH quotation/approve
    I->>S: Refresh requests
    I->>S: PUT schedule with start and end
    C->>S: Reload requests to see the visit
  else Customer declines
    C->>S: PATCH quotation/reject with reason
  end
```

The company can also reject a pending request with a reason. An issued quote cannot be replaced. Visit times use the browser’s local time zone and travel to the API as UTC timestamps. The server decides whether a transition is valid.

## API integration

Under `/api/companies`, registration and login use POST. The profile uses GET and PUT on `/me`. The inbox reads `/installation-requests` in pages of ten. Actions append the request ID and action to the current role’s installation request path. Successful changes reload the list. Use Refresh for decisions made by another user.

Run `npm ci` and `npm run dev` from frontend. Vite proxies /api to localhost port 8080 unless BACKEND_URL is set. Use `npm run build` for production and route /api to Spring Boot on the deployed host.
