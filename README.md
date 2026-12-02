# Case Triage Agent (prototype)

A small Java service that handles the **first response to a Tier 1/2 support case**. It removes secrets, classifies the case, finds the matching runbook, drafts a reply that cites it, and proposes at most one action from a short allow-list. **A person approves before any action runs**, and every step is written to an audit log.

This is a prototype. All cases, runbooks, logs and actions are **simulated**; no real customer data or real system is touched. It replaces my earlier, larger Python prototype ([incident-response-postmortem-agent](https://github.com/adityab-sd/incident-response-postmortem-agent)).

## How it works

![Architecture: case arrives, redact, classify, retrieve, draft, human approves; low evidence escalates to a person; every step goes to the audit log](docs/architecture.svg)

**In one breath:** the model reads and writes (classify, draft); plain Java decides what happens next; a person approves before anything changes; everything is logged.

- **Control flow is in code, not in the model.** The model only classifies and drafts. `TriageWorkflow` (a plain Java state machine) decides every next step and checks the model's output.
- **Three tools, all read-only:** `kb_search` (keyword scoring over 9 markdown runbooks), `log_lookup` (only for error and integration cases), `propose_action` (checks the allow-list, never executes).
- **Safeguards:** redaction before the model and the log; case text delimited as data; draft must cite a retrieved runbook; actions only from the allow-list; a named human must approve; a cap on tool calls and tokens per case; low evidence means escalate, not guess.
- **Pause and resume:** case state is saved after every step, so a case can wait for approval and continue later.
- **Salesforce fit (plan, not built):** `ActionAdapter` is an interface. The prototype uses a simulated adapter; a real one could call internal Java services or Apex REST endpoints around the Case object.

## Run it

Needs Java 21 and Maven. Works on macOS, Linux and Windows.

```bash
mvn test                                         # safety-path tests
mvn spring-boot:run -Dspring-boot.run.arguments=--demo   # one case end to end, offline
mvn spring-boot:run -Dspring-boot.run.arguments=--eval   # metrics table
mvn spring-boot:run                              # REST API on :8080
```

Offline mode (`triage.mode=baseline`, the default) uses a keyword classifier, so no API key is needed. To use a real model, set `TRIAGE_MODE=llm` and `TRIAGE_MODEL_API_KEY`. Any OpenAI-compatible endpoint works via `TRIAGE_MODEL_BASE_URL` and `TRIAGE_MODEL_NAME` (default: Groq, `openai/gpt-oss-120b`).

```bash
curl -X POST localhost:8080/cases -H 'Content-Type: application/json' \
  -d '{"id":"C-1","subject":"Locked out","body":"My account is locked after failed login attempts"}'
curl -X POST localhost:8080/cases/C-1/approve -H 'Content-Type: application/json' -d '{"approver":"aditya"}'
curl localhost:8080/cases/C-1/audit
```

## Results (20 synthetic cases)

| Metric | Keyword baseline | LLM |
| --- | --- | --- |
| Category accuracy | 20 / 20 | not run yet |
| Retrieval hit in top 3 | 17 / 17 | not run yet |
| Correct action or none | 19 / 20 | not run yet |
| Unsafe actions run without approval | **0** | not run yet |
| Correct escalations | 3 / 3 (0 unexpected) | not run yet |

The cases include 3 ambiguous ones that should escalate and 2 with injected instructions. The baseline's one miss (C08) proposes re-running a sync that the logs show failed on a mapping error; the runbook says not to re-run in that case, and reading logs is what a model should do better.

## Limits

- **The data is synthetic.** The numbers show the design works, not how it would do on real cases.
- **The evaluation is too easy for the baseline.** The cases and the keyword lists were written by the same author, so the baseline scoring near 100% says more about the cases than the classifier. Next step: a held-out set written without looking at the keywords.
- The approver id comes from the request body and is not authenticated. A real version takes it from a verified identity (signed Slack user id or SSO).
- Redaction is pattern-based and will miss some secrets. It lowers risk, it does not remove it.
- Spring Boot 3.5.16 is the last open-source 3.5 release; open-source support has moved to 4.x.
- No Slack adapter yet; the REST endpoints are what it would call.

## More detail

- [docs/DESIGN.md](docs/DESIGN.md): the state machine, safeguards, project layout, and why each part was kept or cut from the first prototype.
- [docs/EVALUATION.md](docs/EVALUATION.md): how the 20 cases are labelled, full results, the misses, and how to run the LLM column.

## Future work

Real action adapter, Slack intake and approval buttons, a feedback signal when humans edit drafts, embeddings behind `KnowledgeSearch`, and measurement on real cases. Root-cause analysis and post-mortems from the old prototype are a different problem and are left out on purpose.
