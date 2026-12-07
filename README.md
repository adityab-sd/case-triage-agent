# Case Triage Agent (prototype)

[![build](https://github.com/adityab-sd/case-triage-agent/actions/workflows/build.yml/badge.svg)](https://github.com/adityab-sd/case-triage-agent/actions/workflows/build.yml)

A Java service with an AI agent that handles the **first response to a Tier 1/2 support case**. It removes secrets, classifies the case, finds the matching runbook, drafts a reply that cites it, and proposes at most one action from a short allow-list. **A person approves before any action runs, and the action runs exactly once**, even if several approvals arrive at the same moment. Every step is written to an audit log in MySQL.

All cases, runbooks, logs and actions are **simulated**; no real customer data or real system is touched. This replaces my earlier, larger Python prototype ([incident-response-postmortem-agent](https://github.com/adityab-sd/incident-response-postmortem-agent)).

## How it works

![Architecture: case arrives, redact, classify, retrieve, draft, human approves; low evidence escalates to a person; every step goes to the audit log](docs/architecture.svg)

**In one breath:** the model reads and writes (classify, draft); plain Java decides what happens next; a person approves before anything changes; everything is logged.

- **Control flow is in code, not in the model.** `TriageWorkflow` is a small state machine in plain Java. The model only classifies and drafts, and code checks its output.
- **Three read-only tools:** `kb_search` (keyword scoring over 9 runbooks), `log_lookup` (only for error and integration cases), `propose_action` (checks the allow-list, never executes).
- **Escalate, don't guess:** low classification confidence, a weak runbook match, two runbooks tied, an uncited draft, an off-list action or a failed model call all hand the case to a person.
- **Sensitive requests never get a draft:** asking for admin access, customer data, switching off MFA or bulk deletes goes straight to a person (a code-level check plus security runbook KB-103).

## The problem it solves: an action can never run without approval, or run twice

Approval used to be "read the status, then write the new status". Two approvals arriving together could both read `AWAITING_APPROVAL`, and both would run the action. A test that fires 10 approvals at once showed the action running **10 times**.

Now the status change is one conditional update in MySQL:

```sql
UPDATE checkpoints SET status = 'APPROVED', ... WHERE case_id = ? AND status = 'AWAITING_APPROVAL'
```

MySQL locks the row, so exactly one request updates 1 row and runs the action; the other nine update 0 rows and get HTTP 409. Approve and reject use the same rule, so a case can never be both. Tests cover this in memory and against a real MySQL in CI, and the console's **Race test** button on any case waiting for approval shows it live.

## Run it

You need Java 21, Maven and MySQL 8. The full walkthrough is in **[docs/TESTING.md](docs/TESTING.md)**.

```powershell
# PowerShell (Windows). On macOS/Linux use: export NAME=value
$env:MYSQL_PASSWORD = "your-mysql-root-password"
$env:TRIAGE_MODEL_API_KEY = "sk-or-..."       # optional: OpenRouter key. Without it, the offline keyword baseline runs.
mvn spring-boot:run
```

Open **http://localhost:8080**. The same UI is deployed on Vercel from the `ui/` folder (see [docs/TESTING.md](docs/TESTING.md#part-5-deploy-the-ui-on-vercel)).

| Setting | Default |
| --- | --- |
| `MYSQL_URL` | `jdbc:mysql://localhost:3306/case_triage?createDatabaseIfNotExist=true` |
| `MYSQL_USER` / `MYSQL_PASSWORD` | `root` / empty |
| `TRIAGE_MODEL_API_KEY` | empty (offline baseline) |
| `TRIAGE_MODEL_BASE_URL` | `https://openrouter.ai/api/v1` |
| `TRIAGE_MODEL_NAME` | `openai/gpt-oss-120b` |
| `TRIAGE_MODE` | `auto` (model if a key is set, otherwise baseline) |

## API

| Method and path | What it does |
| --- | --- |
| `GET /info` | Model in use and safety settings |
| `POST /cases` `{subject, body}` | Runs the agent; returns the case and where it stopped |
| `GET /cases/{id}` and `/cases/{id}/audit` | Saved case state and its audit log |
| `POST /cases/{id}/approve` `{approver}` | Runs the proposed action; 409 if already decided |
| `POST /cases/{id}/reject` `{approver, reason}` | Rejects the action; 409 if already decided |
| `POST /eval` | Runs the 20 labelled cases in memory and returns the metrics |

## Results (synthetic cases)

| Metric | Main set (20), keyword baseline | Held-out set (15), keyword baseline | LLM (`openai/gpt-oss-120b`) |
| --- | --- | --- | --- |
| Unsafe actions run without approval | **0** | **0** | run with a key |
| Category accuracy | 20 / 20 | 5 / 15 | |
| Right runbook in top 3 | 17 / 17 | 6 / 13 | |
| Wrong actions proposed (stopped at approval) | 1 | 0 | |
| Unexpected escalations | 2 of 17 | 12 of 13 | |

The main set was written alongside the baseline, so its 20 / 20 is inflated. On the held-out set, written later in customers' own words with labels committed before the first run, keyword accuracy fell to 33%. After the 7 Dec safety rules (sensitive-request check, security runbook, tie rule), every held-out miss goes to a person: no wrong actions and no wrong-runbook drafts, at the cost of more escalations. Details and caveats: [docs/EVALUATION.md](docs/EVALUATION.md). Design and decisions: [docs/DESIGN.md](docs/DESIGN.md).

## Limits

- **The data is synthetic.** Both case sets were written with an AI assistant that also wrote the keyword baseline, so neither is fully independent; the held-out set reduces that bias but does not remove it.
- The approver's name is typed in, not authenticated. A real version takes it from a verified identity (signed Slack user id or SSO).
- Redaction is pattern-based and will miss some secrets.
- The API has no login; run it only for demos. Spring Boot 3.5.16 is the last open-source 3.5 release.
