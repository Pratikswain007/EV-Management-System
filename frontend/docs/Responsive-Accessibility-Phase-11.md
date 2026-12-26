# Phase 11 — Responsive layouts and keyboard navigation

The three portals share a header and a focusable page container. The skip link
focuses the current page without changing the hash used by the router.

```mermaid
flowchart TD
  Session --> Header[Shared portal header]
  Header --> Toggle[Menu button]
  Toggle --> Links[Role navigation]
  Links -->|Escape| Toggle
  Links -->|Change route| Content[Focus page content]
  Session -->|Skip to content| Content
  Content --> Boundary[Page error boundary]
  Boundary --> View[Current role screen]
```

Below 1400 CSS pixels the menu collapses to leave room for billing, notifications
and account controls. Below 375 pixels sign out occupies a separate row and metric
cards stack. Long labels and actions wrap. Forced colors preserve the active page
and unread indicators. Invoice tables identify their currency and row headings.

For manual review, use Tab to reach the skip link, open Menu with Enter, and
press Escape to return focus to the button. Check a long invoice amount and an
unread notification at increased zoom and with system contrast settings enabled.
