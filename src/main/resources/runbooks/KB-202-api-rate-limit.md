# API rate limit exceeded
id: KB-202
category: INTEGRATION_FAILURE
action: NONE
keywords: api, rate, limit, 429, throttled, requests, quota
---
Use when an integration gets HTTP 429 or "rate limit exceeded".

1. Confirm the 429 errors in the logs for the account.
2. Explain the daily request limit and suggest batching or backoff.
3. No automated action. Raising a limit needs an account owner decision.
