# Phase 15 — Installed charger registry

Open **Chargers** in the customer, company or admin menu. Customers see their own equipment, companies see equipment for their installations, and administrators see the full registry. Access is enforced by the backend on the list, individual record and history requests.

```mermaid
flowchart LR
    Menu[Portal navigation] --> List[Registry and exact serial search]
    List --> Details[Asset details]
    Details --> History[Lifecycle history]
    List --> Register[Admin registration]
    Details --> Manage[Admin lifecycle form]
    List & Details & History --> Read[Cancellable resource reads]
    Read & Register & Manage --> API[Session API and Axios]
    API --> Controller[Spring ChargerController]
    Controller --> Registry[ChargerRegistry]
```

## Finding equipment

Submit a serial number for an exact match, or submit an empty search to list all accessible assets. Paging retrieves 20 assets at a time. Select a charger to see its installation date, address, serial, installation and report IDs. For replacements, the previous charger link opens its original record. History entries include the equipment details recorded at the time of each change, the actor, timestamp and any supplied reason.

## Admin workflows and API contract

Paths are relative to the role prefix selected by the existing Axios client.

| Operation | Method and path | Behaviour |
| --- | --- | --- |
| Search | GET chargers | Accepts page, size and optional serialNumber |
| Inspect | GET chargers/{id} | Returns status, version, references and equipment details |
| Review events | GET chargers/{id}/history | Returns the asset's recorded events |
| Register | POST chargers/installations/{requestId} | Uses an existing completed installation and confirmed report. Opens the returned asset |
| Correct | PATCH chargers/{id} | Updates the active asset's manufacturer, model and serial number |
| Replace | POST chargers/{id}/replace | Takes the old asset out of service and opens its successor |
| Decommission | POST chargers/{id}/decommission | Retires the active asset and refreshes its detail and event history |

Each lifecycle change includes the displayed asset version and a required reason (500 characters maximum). Manufacturer and model accept 100 characters each, and serial number accepts 128. Correction starts with the current values. Replacement starts with empty equipment fields. Replacement and decommissioning require confirmation.

## Operation and troubleshooting

The three queue routes are `#chargers`, `#company-chargers` and `#admin-chargers`. Append an asset ID to open details directly. Reads use the existing cancellable resource hook. Errors on detail and history reads have separate retry controls. Administrators can refresh details before submitting a change after a version conflict. For a registration conflict, check the installation's completion and report confirmation and search for the serial already on record.

The feature lives under `frontend/features/chargers/`. ChargerRegistry.jsx owns the list, details, history and read states. ChargerForm.jsx handles the admin operations and write errors. Build from the repository root with `npm --prefix frontend run build`. Live verification requires authorized accounts and existing installation records.
