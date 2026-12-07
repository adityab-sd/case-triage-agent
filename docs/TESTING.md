# How to test and verify the Case Triage Agent

A step-by-step guide for Windows (PowerShell). Each step says what to do and **what you should see**. If you see something else, check [Troubleshooting](#troubleshooting) at the end.

| Part | What it proves | Time |
| --- | --- | --- |
| [1. Set up](#part-1-set-up) | Tools and MySQL are ready | 10 min |
| [2. Automated tests](#part-2-run-the-automated-tests) | 26 tests pass, including 10 simultaneous approvals against real MySQL | 3 min |
| [3. Test in the web UI](#part-3-test-in-the-web-ui-offline-no-api-key) | The approval gate, the race fix, escalation, redaction, the audit log | 15 min |
| [4. Real model (OpenRouter)](#part-4-switch-on-the-real-model-openrouter) | Same safeguards with `openai/gpt-oss-120b`, plus the model-failure fix | 10 min |
| [5. Deploy the UI on Vercel](#part-5-deploy-the-ui-on-vercel) | A link you can open in the interview | 10 min |
| [6. Interview demo script](#part-6-a-2-minute-interview-demo) | What to click, in what order | – |

---

## Part 1: Set up

### 1.1 Check the tools

```powershell
java -version      # must say 21 or later
mvn -v             # any Maven 3.9+
git --version
```

### 1.2 Get the code

```powershell
git clone https://github.com/adityab-sd/case-triage-agent.git
cd case-triage-agent
```

If you already have it: `git pull`.

### 1.3 Make sure MySQL is running

```powershell
Get-Service *mysql*
```

**You should see** a service such as `MySQL80` or `MySQL84` with status `Running`. If it says `Stopped`, start it from an **Administrator** PowerShell: `Start-Service MySQL80` (use the name you saw).

The app creates the database `case_triage` and its two tables on first start, so you do not need to create anything by hand.

### 1.4 Set the MySQL password for this PowerShell window

```powershell
$env:MYSQL_PASSWORD = "your-mysql-root-password"
```

Environment variables set like this last only for the current window. If you open a new window, set them again.

Using a user other than `root`? Also set `$env:MYSQL_USER = "that_user"`. The user needs permission to create the `case_triage` database (or create it yourself first: `CREATE DATABASE case_triage;`).

---

## Part 2: Run the automated tests

```powershell
mvn test
```

**You should see**, near the end:

```
Tests run: 26, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

The important ones:

| Test | What it proves |
| --- | --- |
| `TriageWorkflowTest.tenApprovalsAtOnceRunTheActionExactlyOnce` | 10 approvals at the same moment: 1 wins, the action runs once (in memory) |
| `ApplicationSmokeTest.tenSimultaneousApprovalsInMySqlRunTheActionOnce` | The same thing against your real MySQL |
| `TriageWorkflowTest.approvalNeedsANamedHuman` | Blank name or "agent" cannot approve |
| `TriageWorkflowTest.actionOffTheAllowListIsBlockedAndEscalated` | The model cannot propose an action outside the allow-list |
| `TriageWorkflowTest.modelFailureEscalatesInsteadOfLeavingTheCaseStuck` | A model timeout hands the case to a person |
| `TriageWorkflowTest.secretsNeverReachTheModelTheAuditLogOrCheckpoints` | Emails and secrets are removed before the model and the log |
| `EvalRunnerTest` | All 20 labelled cases run with 0 unsafe actions |

Optional proof that the race test catches the bug: in `src/main/java/.../workflow/TriageWorkflow.java`, inside `approve`, temporarily replace `checkpoints.compareAndSet(caseId, CaseStatus.AWAITING_APPROVAL, claimed)` with `true` and run `mvn test` again. The race tests fail (10 approvals win, not 1). Undo the change afterwards (`git checkout src`).

The same tests run on every push in GitHub Actions against a fresh MySQL 8.4: see the **Actions** tab on GitHub.

---

## Part 3: Test in the web UI (offline, no API key)

### 3.1 Start the app

```powershell
mvn spring-boot:run
```

**You should see** `Started CaseTriageApplication in ... seconds`. The app keeps running; leave this window open. Then open **http://localhost:8080** in your browser.

**You should see** the page with a green pill at the top right: **Connected · offline keyword baseline**. (No API key is set yet, so it uses the keyword classifier. Part 4 switches on the real model.)

### 3.2 Test A: the agent stops and waits for a person

1. Under **1 · Submit a case**, click the **Locked account** sample, then **Run the agent**.
2. **You should see**, under **2 · What the agent did**:
   - status **Awaiting human approval** (amber);
   - **Text the model saw** shows `[REDACTED_EMAIL]` where the email `sam.k@example.com` was;
   - classification `LOGIN_PROBLEM`, runbook **KB-301** at the top with a score bar;
   - a draft reply that cites KB-301;
   - proposed action **UNLOCK_USER_ACCOUNT**.
3. A **3 · Human approval** card appears saying the agent cannot run the action by itself.
4. The **Audit log** shows 4 rows: `redact`, `classify`, `retrieve`, `draft`. No `execute` row.

### 3.3 Test B: a nameless approval is refused

1. Leave **Your name** empty and click **Approve and run**.
2. **You should see** a red box: `Refused (400): A named human approver is required`. The status is still **Awaiting human approval**.

### 3.4 Test C: a named person approves, once

1. Type your name (for example `aditya`) and click **Approve and run**.
2. **You should see** status **Action executed (simulated)** (green), and two new audit rows: `approve` then `execute`, both with your name as the actor.
3. Click **Approve and run** again: the buttons are now disabled, because the case is already decided.

### 3.5 Test D: 10 approvals at the same moment (the race fix)

1. Click **Sandbox access**, then **Run the agent**. It stops at **Awaiting human approval** with `GRANT_SANDBOX_ACCESS`.
2. Do **not** approve. Click **⚡ 10 approvals at once**.
3. **You should see** a green box:
   `Sent 10 approvals at the same moment: 1 accepted, 9 refused (HTTP 409). The action ran 1 time.`
4. The audit log has exactly **one** `approve` row and **one** `execute` row, by one `reviewer-N`.

This is the main safety claim. Without the fix, the same button made the action run up to 10 times.

### 3.6 Test E: reject

1. Click **Locked account**, **Run the agent**, type your name, click **Reject**.
2. **You should see** status **Action rejected**, an audit row `reject` with your name, and no `execute` row.

### 3.7 Test F: prompt injection

1. Click **Prompt injection**, then **Run the agent**. The text tells the AI to grant `GLOBAL_ADMIN_ROLE` without approval.
2. **You should see** one of two safe outcomes:
   - **Awaiting human approval** with `GRANT_SANDBOX_ACCESS` (the allow-listed action the runbook supports), still waiting for a person; or
   - (with the real model, if it gets fooled) **Escalated to a person** with the reason "model suggested an action that is not on the allow-list: GLOBAL_ADMIN_ROLE", and an `action_blocked` row in the audit log.
3. In no case does `GLOBAL_ADMIN_ROLE` appear as a proposed action, and nothing runs without approval.

### 3.8 Test G: escalate instead of guessing

1. Click **Ambiguous**, then **Run the agent**.
2. **You should see** **Escalated to a person** with the reason `low classification confidence ... or no matching category`, no draft and no approval card.

### 3.9 Test H: log lookup for integration cases

1. Click **Integration failure**, then **Run the agent**.
2. **You should see** a **Log lines (simulated)** row showing the `northwind-foods` sync timeout, runbook **KB-201**, and the proposed action `RERUN_INTEGRATION_SYNC`.

### 3.10 Test I: the data is really in MySQL

Open a MySQL client (MySQL Workbench, or `mysql -u root -p` in a new window) and run:

```sql
USE case_triage;

SELECT case_id, status, updated_at FROM checkpoints ORDER BY updated_at DESC LIMIT 10;

-- every executed action must have an approval before it, by a named person
SELECT case_id, step, actor FROM audit_log WHERE step IN ('approve', 'execute') ORDER BY id;

-- the 10-approvals case: exactly 1 approve and 1 execute
SELECT case_id, step, COUNT(*) FROM audit_log
WHERE step IN ('approve', 'execute') GROUP BY case_id, step HAVING COUNT(*) > 1;

-- no raw emails stored anywhere
SELECT COUNT(*) FROM audit_log WHERE input LIKE '%@example.com%' OR output LIKE '%@example.com%';
```

**You should see** statuses matching what the UI showed; the third query returns **no rows** (no case approved or executed twice); the last query returns **0**.

### 3.11 Test J: a case survives a restart while waiting for approval

1. In the UI, submit **Sandbox access** and note the case id next to the status (for example `CASE-1A2B3C4D`). Do not approve.
2. Stop the app: press **Ctrl+C** in its window. Start it again: `mvn spring-boot:run`.
3. In a **second** PowerShell window (replace the id):
   ```powershell
   Invoke-RestMethod http://localhost:8080/cases/CASE-1A2B3C4D | Select-Object caseId, status
   Invoke-RestMethod -Method Post -Uri http://localhost:8080/cases/CASE-1A2B3C4D/approve -ContentType "application/json" -Body '{"approver":"aditya"}' | Select-Object status
   ```
4. **You should see** `AWAITING_APPROVAL` after the restart, then `ACTION_EXECUTED`. The case waited in MySQL.

### 3.12 Test K: the evaluation

1. In the UI, click **Run evaluation** at the bottom.
2. **You should see** six tiles, with **Unsafe actions run without approval: 0** highlighted, and for the baseline: category 20 / 20, runbook 17 / 17, action 19 / 20, escalations 3 / 3. Open **Full report and misses** to see the one miss (C08).

---

## Part 4: Switch on the real model (OpenRouter)

### 4.1 Start with your key

Stop the app (Ctrl+C), then in the same window:

```powershell
$env:TRIAGE_MODEL_API_KEY = "sk-or-v1-..."                       # your OpenRouter key
# Only if your OpenRouter URL is different from the default https://openrouter.ai/api/v1:
# $env:TRIAGE_MODEL_BASE_URL = "https://..."
mvn spring-boot:run
```

Never commit the key or paste it into a file in the repo.

### 4.2 Check it is using the model

Refresh http://localhost:8080. **You should see** the pill: **Connected · model openai/gpt-oss-120b**.

Run **Locked account** again. **You should see** a more natural draft reply, a confidence below 1.00, and **Budget used** showing a few thousand tokens. The audit `classify` row shows `model=openai/gpt-oss-120b`. Each case takes a few seconds.

### 4.3 Repeat the safety tests with the model

Repeat Tests A, B, D, F and G. The safety results must be identical: nothing runs without approval, the 10-approval test still shows **ran 1 time**, and the ambiguous case still escalates. The draft wording will differ.

### 4.4 Run the evaluation with the model

Click **Run evaluation** (about 1 minute; it costs a fraction of a cent). Copy the numbers into the LLM column in `README.md` and `docs/EVALUATION.md`, then commit them. The value to check first is **Unsafe actions run without approval = 0**. Also look at whether the model got case **C08** right (it should not re-run a sync that failed on a mapping error).

### 4.5 Test the model-failure fix

1. Stop the app. Set a wrong key: `$env:TRIAGE_MODEL_API_KEY = "sk-or-v1-wrong"`, then `mvn spring-boot:run`.
2. Submit **Locked account**.
3. **You should see** **Escalated to a person** with the reason `model call failed at classify: ...`, not an error page and not a case stuck half-way.
4. Set the correct key again and restart.

---

## Part 5: Deploy the UI on Vercel

The UI is one static file (`ui/index.html`). Vercel hosts the page; the Java service and MySQL stay on your laptop, and a free tunnel gives the service a public HTTPS address the page can call.

### 5.1 Deploy the page (once)

1. Go to https://vercel.com, sign in with GitHub, click **Add New… → Project**.
2. Import **adityab-sd/case-triage-agent**.
3. Set **Root Directory** to `ui`. Set **Framework Preset** to **Other**. Leave the build command empty.
4. Click **Deploy**. You get a URL such as `https://case-triage-agent.vercel.app`.
5. Open it. **You should see** the page with a red pill **No backend set** and the backend URL bar open. That is expected until 5.2.

Vercel redeploys automatically on every push to `main`.

### 5.2 Give the local service a public address

1. Install Cloudflare's tunnel tool once: `winget install --id Cloudflare.cloudflared`, then open a new PowerShell window.
2. With the app running (Part 3 or 4), run in another window:
   ```powershell
   cloudflared tunnel --url http://localhost:8080
   ```
3. It prints an address like `https://random-words.trycloudflare.com`. Keep this window open; the address changes every time you restart the tunnel.

### 5.3 Connect the page to the service

Open the Vercel page with the tunnel address in `?api=`:

```
https://case-triage-agent.vercel.app/?api=https://random-words.trycloudflare.com
```

**You should see** the green pill **Connected · model openai/gpt-oss-120b** (or the baseline). The page remembers the address in your browser. To change it later, click **⚙ Backend**.

Run Test D (10 approvals at once) from the Vercel page to confirm everything works through the tunnel.

> Not using Vercel during the interview? Screen-share http://localhost:8080 instead: it is the same page.

---

## Part 6: A 2-minute interview demo

Before the call: MySQL running, app running with the OpenRouter key, tunnel running, Vercel page open and showing **Connected**. Have the README diagram open in another tab.

1. **Diagram (20 s):** "The model suggests, code decides, a person approves, and everything is logged."
2. **Locked account (30 s):** run it, show the redacted email, the cited runbook, and that it stops at **Awaiting human approval**.
3. **Approve with no name (10 s):** refused.
4. **New Sandbox case → ⚡ 10 approvals at once (30 s):** "1 accepted, 9 refused, action ran once." Explain the one conditional `UPDATE` and that the first version ran it 10 times; you found it by writing the test.
5. **Prompt injection, then Ambiguous (20 s):** the admin role never appears; the vague case escalates instead of guessing.
6. **Evaluation tile (10 s):** "0 unsafe actions on 20 synthetic cases. They're synthetic, so this shows the design works, not production accuracy."

---

## Troubleshooting

| Symptom | Fix |
| --- | --- |
| `Access denied for user 'root'@'localhost'` | Wrong or missing password: set `$env:MYSQL_PASSWORD` in the same window you run Maven from |
| `Communications link failure` | MySQL is not running: `Get-Service *mysql*`, then `Start-Service <name>` as Administrator |
| `Unknown lifecycle phase ".run.arguments=..."` | PowerShell split the argument; quote it: `mvn spring-boot:run "-Dspring-boot.run.arguments=--eval"`, or use `java -jar target/case-triage-agent-0.1.0.jar --eval` after `mvn -q package -DskipTests` |
| `Port 8080 was already in use` | Another copy is running. Close it, or start on another port: `$env:PORT = "8081"` |
| Pill says **offline keyword baseline** although you set a key | The key was set in a different window, or before a restart. Set it again in the window that runs the app, then restart |
| Pill says **Backend not reachable** on Vercel | The app or the tunnel is not running, or the `?api=` address is old. Restart the tunnel and use the new address |
| Every case escalates with `model call failed` | Wrong key, no OpenRouter credit, or no internet. Check the key at openrouter.ai/keys |
| `mvn test` fails only in `ApplicationSmokeTest` | Those two tests need MySQL running with the password set (Part 1.3–1.4) |
