# Dashboard Enhancement — Phase 8

Phase 8 connects the frontend dashboards to the existing role-scoped Spring Boot dashboard APIs.

Architecture:

    Authenticated session -> Shared Dashboard component
                          -> Customer dashboard endpoint
                          -> Company dashboard endpoint
                          -> Admin dashboard endpoint

The dashboard includes loading, error with retry, empty visit, unread notification, responsive summary-card, and quick-action states. Existing portal sections remain available through the navigation header.
