# Warranty communications and operations

## Phase 30H

Use bearer authentication and UTC dates. GET and PUT `/api/customers/warranties/preferences` read and replace the signed-in customer's channel settings. Both channels default to off. Submit both booleans, for example `{"emailEnabled":true,"smsEnabled":false}`. Opting out skips pending deliveries. A message already in transit can still arrive.

Customers can POST `{"rating":5,"comments":"The charger is working again."}` to `/api/customers/warranty-claims/{id}/feedback` after a repair or replacement reaches RESOLVED or CLOSED. A repeat of the same response is safe. Different feedback for the same claim returns 409. GET the feedback suffix under the customer, verified company or admin claim route. Company staff can read the comments.

The existing notification outbox records warranty, renewal and claim events. The appointment worker adds a reminder during the 24 hours before a scheduled inspection or service visit. Phase 30A sends 30, 7 and 1 day expiry reminders. Use EVMS_NOTIFICATIONS_ENABLED and the existing Kafka configuration for the inbox.

### External delivery

Set EVMS_MESSAGING_ENABLED=true, EVMS_MESSAGING_URL to a trusted HTTPS relay, and EVMS_MESSAGING_TOKEN through the deployment secret manager. Enable the relay only after confirming contact verification and opt-in behaviour. The dispatcher requires an active customer and the applicable email_verified or phone_verified flag. Only customer warranty events are eligible. The external queue works independently of Kafka.

The relay must accept POST JSON fields channel (EMAIL or SMS), to, subject and body, plus Bearer authentication and an Idempotency-Key unique per event and channel. The relay owns sender identity, SMS template registration and provider delivery tracking. Deduplicate the key for at least 24 hours, including manual retries. A 2xx response means accepted by the relay. The worker retries failures with backoff for five attempts, skips obsolete appointments and skips messages over 24 hours old. Disabling the worker pauses processing. Check the backlog before enabling it again.

## Phase 30I

Under `/api/admins/warranties/operations`, GET the base for worker timestamps, issue counts, delivery totals, payment mode and aggregated ratings. GET /audit for limit, retry and alert records. GET /failures lists failed relay sends. Both lists accept zero-based page and return up to 100 rows. After correcting the cause, POST /deliveries/{id}/{channel}/retry for a failed event less than 24 hours old. Use the original event ID and EMAIL or SMS. For payment failures use the existing admin reconciliation queue and verified ledger.

The monitor runs every minute and queues one admin alert per issue category per day while active. A zero count resets the alert. Workers older than ten minutes require investigation. Monitor the operations timestamp externally so an application or scheduler outage is visible even when internal notifications stop. Use the existing Kafka dead-letter topic for broker delivery investigation.

The per-account MySQL limits per calendar minute are 180 reads, 30 writes and 10 evidence content requests on the covered warranty and payment routes. HTTP 429 includes Retry-After. Apply request size and connection limits at the ingress before multipart parsing. Housekeeping removes old minute counters after an hour, appointment deduplication keys after 30 days and accepted or skipped delivery entries after 90 days in bounded batches. Review failed deliveries and retain financial, consent, claim and audit records according to the applicable retention policy. Use the Phase 30G audited evidence purge for eligible closed claims.

### Database backup and recovery

1. Configure a restricted MySQL login path named evms-backup on the backup host. Store encrypted backups outside the application host. Include evidence blobs and Flyway history. Avoid schema changes during the snapshot.
2. Run `mysqldump --login-path=evms-backup --single-transaction --quick --hex-blob --no-tablespaces --set-gtid-purged=OFF --max-allowed-packet=256M ev_management` into a new protected backup file. Verify the exit code, checksum and encryption before publishing it to backup storage.
3. Restore into a fresh isolated MySQL 8.4 schema using `mysql --login-path=evms-restore --max-allowed-packet=256M evms_restore < snapshot.sql`. Keep outbound messaging, Kafka and payment workers isolated. Check Flyway checksums, evidence sizes, invoice balances and record counts against the snapshot. Record actual recovery time.
4. Before cutover, pause writes, reconcile transactions since the snapshot, and reconcile previously accepted relay keys and gateway captures to prevent duplicate deliveries. Preserve the prior database for rollback. Resume workers after validation.

Razorpay stays in test mode. PAYMENTS_ENABLED requires a test key, separate API and webhook secrets and bounded timeouts. Live payments require merchant onboarding, signed webhook configuration, payout and refund procedures and a separately reviewed gateway change.
