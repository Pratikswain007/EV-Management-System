# Technician accounts, availability and job offers

Flyway V28 links login accounts, skills and shifts to installation_technicians. Existing roster IDs and historical assignments are preserved. All dates and times below use UTC. Send local timestamps in YYYY-MM-DDTHH:mm:ss format.

## Onboarding

1. A verified company uses POST /api/companies/technicians with employeeCode and displayName, or selects an existing active technician from its roster.
2. POST /api/companies/technicians/invite accepts technicianId, email, optional designation and joinedOn. Return the one-time activationCode to the technician through a private channel. It expires in 24 hours. Reissuing an invitation invalidates the old code. The database stores only its digest. An email identifies one technician account.
3. The technician sends token (the activationCode) and password (8–128 characters) to POST /api/technicians/activate. Success returns 204. POST /api/technicians/login accepts email and password and returns the standard JWT response.
4. Use the bearer token for GET /api/technicians/profile. PUT the same path to replace phone, address, qualification and experienceYears. The verified company and administrators can inspect the profile using GET /api/companies/technicians/{id} or /api/admins/technicians/{id}.
5. The existing company PATCH /api/companies/technicians/{id}/status accepts active. Clear outstanding work before deactivation. Authentication checks technician status and employer verification on each request.

## Scheduling

Company paths below start at /api/companies/technicians.

- PUT /{id}/skills takes a skills array inside a JSON object. Values are AC_INSTALLATION, DC_INSTALLATION, SITE_INSPECTION, ELECTRICAL_WIRING, TROUBLESHOOTING, REPLACEMENT, PREVENTIVE_MAINTENANCE and FIRMWARE.
- PUT /{id}/shifts replaces shifts with an ordered JSON array of startsAt and endsAt pairs. Each interval lasts at most 24 hours. Change shifts when the technician has no open jobs. An empty calendar permits any otherwise eligible time.
- GET /availability?start=…&end=… accepts an optional skill filter. Only active portal technicians appear. Skill selection helps dispatchers choose staff. Scheduling enforces availability, shift boundaries and booking conflicts.
- Technicians use PUT /api/technicians/availability?status=AVAILABLE, ON_BREAK or OFF_DUTY for new bookings. Existing commitments remain visible.

## Dispatch and acceptance

Existing installation assignment and rescheduling routes issue offers for activated technicians. Roster-only installations and repairs continue through the company workflow. Existing assignments made before activation can be offered by assigning the same technician again before the visit.

For warranty claims, include technicianId, scheduledAt and serviceEndsAt when scheduling an inspection, repair or replacement. A replacement assignment uses the approval step. A subsequent replacement action starts work. Renewal inspections accept the same three fields when scheduling after payment. Use the existing source workflow to record results and completion.

A verified company can POST /api/companies/technicians/surveys/{requestId} with technicianId, startsAt and endsAt for an accepted installation request. Use POST /api/companies/technicians/surveys/jobs/{jobId}/start, /complete or /cancel with version and a reason for completion or cancellation. Close the survey before installation scheduling.

GET /api/technicians/dashboard returns status counts and upcoming work. GET /api/technicians/jobs?page=0 returns 50 assignments per page. GET /api/technicians/jobs/{id} includes the event history and site address during accepted and active work. Company and admin equivalents use /api/companies/technicians/jobs and /api/admins/technicians/jobs.

POST /api/technicians/jobs/{id}/accept or /decline with the current version. Declining requires a reason. The offer expires at the earlier of the scheduled start or EVMS_JOB_ACCEPT_MINUTES after assignment (default 30). The worker checks every 30 seconds. The company can reassign declined or expired visits through the source workflow. Accepted technicians can use /depart and /check-in in sequence. Source workflows control work start and completion. Each job transition records actor, version and UTC time and queues company and technician notifications. Refresh after a 409 conflict.
