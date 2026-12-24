# Phase 7 shared design system

The portal automatically selects a palette from the current route, including before login. Customer pages use green, company pages use blue and admin pages use purple. The role also appears as text on the sign-in form.

## Theme architecture

```mermaid
flowchart TD
  Hash[URL hash] --> App[main.jsx]
  App --> Role[App container data-role]
  Role --> CSS[style.css role variables]
  CSS --> Controls[Bootstrap controls and focus rings]
  CSS --> Navigation[Portal navigation]
  CSS --> Cards[Panels and summary cards]
  App --> Session[Role session]
  Session --> Views[Customer, company and admin screens]
  Views --> Shared[components/UI.jsx]
  Shared --> Cards
```

## Changing colors

Open **Theme color** on the sign-in page or in portal navigation. Choose a color and press **OK** to save it for this role in this browser. **Cancel** discards the preview. **Restore default** followed by **OK** removes the override. The defaults are customer green (#087559), company blue (#1769AA) and admin purple (#6F42C1).

The Theme component stores each selection in localStorage under evms-theme-{role}. Buttons use the selected color and a contrasting text color. Links and headings use darker shades when needed. To change the built-in palette, edit --default-brand, --dark and --accent in style.css.

Edit the matching data-role rule in style.css. Use --brand for links and primary actions, --dark for headings and hover states, and --accent for the logo and sign-in illustration heading. Tints and focus rings derive from --brand. Check contrast with white button labels and light page backgrounds. Shared typography, spacing, borders and shadows live in :root.

## Reusing dashboard components

Import PageHeader, SummaryCard, StatusBadge, LoadingState, EmptyState and ErrorState from components/UI.jsx. SummaryCard takes a Lucide icon, label and value. StatusBadge uses readable text and Bootstrap semantic colors independent of the portal palette. Pass a retry callback to ErrorState for recoverable reads.

Below 1200 pixels, Menu expands the navigation links. The current section remains highlighted on request detail pages. Summary cards display in two columns on phones and four from the Bootstrap medium breakpoint.

Theme selection only affects presentation. Existing Axios sessions and Spring Security continue to control access.
