# Phase 5 account settings

Customers open My profile (#profile). Companies use Company profile (#company-profile). Administrators can view Admin profile (#admin-profile). All three can change their own password.

## Architecture

```mermaid
flowchart TD
  Session[main.jsx role and session] --> Customer[CustomerProfile]
  Session --> Company[Company profile]
  Session --> Admin[Admin profile]
  Customer --> Password[Shared PasswordForm]
  Company --> Password
  Admin --> Password
  Customer -->|GET and PUT| API[Axios with role JWT]
  Company -->|GET and PUT| API
  Admin -->|GET| API
  Password -->|PATCH| API
  API --> Spring[Spring Security and role profile controllers]
```

The client selects `/api/customers`, `/api/companies` or `/api/admins` from the active session. GET `/me` returns profile details. Customer and company edits submit the full editable field set through PUT `/me`. Customers can change their name, phone and address. A phone number change clears phone verification. Email is read-only.

## Password workflow

```mermaid
sequenceDiagram
  participant U as User
  participant F as PasswordForm
  participant S as Spring Boot
  U->>F: Enter current password and new password twice
  F->>F: Check length, difference and confirmation
  F->>S: PATCH /me/password with currentPassword and newPassword
  alt Password updated
    S-->>F: 204 No Content
    F->>U: Clear fields and confirm success
  else Validation or credential error
    S-->>F: Error response
    F->>U: Display message for correction
  end
```

New passwords must contain 8 to 128 characters. Confirmation stays in the browser. The server checks the current password and rejects reuse. The shared client handles the empty success response for this operation. An expired session returns the user to the corresponding sign-in screen.
