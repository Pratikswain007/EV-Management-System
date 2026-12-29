# Phase 30G Warranty evidence

Customers, verified companies and administrators can upload and download files for claims within their existing access scope. Use the `/api/{role}/warranty-claims/{id}/documents/content` route with the existing plural role prefix.

- Send a multipart POST with `file`, the current claim `version`, and an uppercase `kind` such as `PHOTO`, `INSPECTION_REPORT`, or `SERVICE_REPORT`. JPEG, PNG and PDF files may be up to 10 MiB. MP4 files may be up to 50 MiB.
- Use the existing GET `/documents` endpoint to list metadata. GET `/documents/content/{sha256}` downloads a scanned file as an attachment. Historical metadata-only records have no downloadable content.
- Administrators can purge a payload from a closed or cancelled claim using DELETE `/documents/content/{sha256}?version=…&reason=…`. This preserves the manifest and writes an audit entry. Schedule retention reviews according to your organization's policy. Database backups follow their own retention schedule.

Set `EVMS_EVIDENCE_SCANNER` to the path of a ClamAV `clamscan`-compatible executable and install current signatures before enabling uploads. Scanner failures and timeouts reject uploads. The application checks filename, size, content signature and declared media type. It computes SHA-256 from uploaded bytes.

V25 stores evidence bytes in the existing MySQL database in the same transaction as metadata and claim history. Size the database and backups for the expected upload volume and configure MySQL's packet limit above the maximum upload size. External object storage is deferred. The existing metadata-only API remains available for compatibility.
