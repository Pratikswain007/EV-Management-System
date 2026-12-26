# Phase 12 — Portal polish and recovery

Each route sets the browser title and starts at the top of the page. The authenticated
header stays available if the current page fails to render. Retry remounts the page.
Changing sections also clears the error. Retry does not replay a payment or form submission.

```mermaid
flowchart TD
  Session --> Navigation
  Session --> Boundary[Page boundary keyed by route]
  Boundary --> Screen[Current portal page]
  Boundary -->|Render error| Recovery[Retry or navigate]
  Screen --> Axios
  Axios -->|HTTP failure| Message[Service detail or status message]
  Message --> Screen
  Theme[Role colors and shared styles] --> Screen
  Theme --> Recovery
```

Shared styles align headings, alerts, metric icons and numeric columns. Status badges
include text for payment, report and installation states. Page motion is enabled only
when the browser reports no preference for reduced motion.

## Release checks

Run `npm run build` in the frontend directory. Serve the generated dist folder with
the API proxy configured for /api/. Check each role with its own account, including
navigation after an error. Use Razorpay test mode for checkout and receipt verification.
