# Integration sync job failed
id: KB-201
category: INTEGRATION_FAILURE
action: RERUN_INTEGRATION_SYNC
keywords: sync, integration, job, failed, nightly, connector, records
---
Use when a scheduled integration sync failed and records are missing or stale.

1. Look at the logs for the account. A one-off timeout or expired token is usually safe to re-run.
2. If the logs show a mapping or schema error, do not re-run; escalate to the integration owner.
3. Otherwise propose RERUN_INTEGRATION_SYNC. A human approves before it runs.
