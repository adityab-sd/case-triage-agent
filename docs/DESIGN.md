# Design

![Architecture](architecture.svg)

## The problem it solves

The first reply to a routine Tier 1/2 support case follows the same routine every time: read the case, find the runbook, look at logs if needed, reply, and sometimes take one small action. This service does that routine and stops wherever a person should decide.

## The workflow (a state machine in plain Java)

`TriageWorkflow` moves a case through these states. Every transition is saved as a checkpoint and written to the audit log.

```
RECEIVED --classify--> CLASSIFIED --retrieve--> RETRIEVED --[sensitive? weak? tie?]--> draft --> AWAITING_APPROVAL --approve--> APPROVED --> ACTION_EXECUTED
                                                                  \                  \--reject---> ACTION_REJECTED
                                                                   \--> DRAFT_READY (no action needed; a person sends the reply)
   any automatic step --(low evidence, bad output, model call failed, budget used up)--> ESCALATED
```

| Step | Who | What it does | Moves to ESCALATED when |
| --- | --- | --- | --- |
| Redact | code | Removes emails, tokens, keys and `password=` style secrets. Raw text is never stored | (never) |
| 1. Classify | model | Category, urgency, confidence | Category is `OTHER` or confidence < `min-confidence` (0.6) |
| 2. Retrieve | code | `kb_search` returns the top 3 runbooks; `log_lookup` runs only for integration and error cases | The case is a sensitive request (see below), or the best runbook is KB-103, or the best score < `min-retrieval-score` (0.35), or the top two are within `min-score-margin` (0.05) |
| 3. Draft | model, checked by code | Reply that cites runbook ids, plus one suggested action or none. `propose_action` checks the allow-list | The reply cites nothing (the model may say "no runbook fits"), or cites a runbook that was not retrieved, or the suggested action is not on the allow-list |
| 4. Approve | human, then code | A named person approves or rejects; only then does the action adapter run | The action was removed from the allow-list since it was proposed |

The model never chooses the next step. It returns data (a classification, a draft), and code decides what to do with it.

## Safeguards

| Risk | Control | Where |
| --- | --- | --- |
| Secrets in case text | Redacted before the model, the audit log and the checkpoint | `safety/Redactor` |
| Prompt injection | Case text is wrapped in `<case_text>` tags, with any tags the customer typed removed. This is not trusted on its own; the next two rows limit the damage if an injection works | `safety/UntrustedText` |
| Model invents an action | Only allow-listed actions can be proposed; anything else escalates the case and is logged as `action_blocked` | `tools/ActionProposer`, `safety/ActionAllowList` |
| Action runs without a person | `approve` needs a named approver (not blank, not `agent`), the case must be `AWAITING_APPROVAL`, and the allow-list is checked again at execution | `TriageWorkflow.approve` |
| Sensitive request (admin access, customer data, switching off MFA, bulk deletes) | Code-level check on the redacted text, plus security runbook KB-103 marked `escalate: always`; either sends the case to a person before any draft | `safety/SensitiveRequestCheck`, `TriageWorkflow.retrieve` |
| Nothing clearly fits | Tie rule: top two runbooks within 0.05 escalate; the model may return no citation, which escalates | `TriageWorkflow.retrieve/draft` |
| Model makes things up | The reply must cite a runbook that was really retrieved; low confidence or weak retrieval escalates before any draft | `TriageWorkflow.draft` |
| Runaway cost | One cap on tool calls (4) and tokens (20,000; the model is a reasoning model) per case | `TriageSettings` |
| Two approvals at once | `AWAITING_APPROVAL -> APPROVED` is one conditional `UPDATE ... WHERE status = 'AWAITING_APPROVAL'`; only one request can win, the rest get 409 | `CheckpointStore.compareAndSet`, `JdbcStores` |
| Model timeout or error | Caught; the case escalates instead of being left half-done | `TriageWorkflow.classify/draft` |
| No record of who did what | Append-only `audit_log`: step, redacted input, output, actor, time | `store/AuditLog`, `app/JdbcStores` |

Each row has a JUnit test in `TriageWorkflowTest` or the `safety` and `tools` tests.

## Tools

| Tool | Read-only? | Implementation |
| --- | --- | --- |
| `kb_search` | yes | Keyword scoring over 9 markdown runbooks: the share of a runbook's keywords found in the case, plus a bonus if the runbook is for the predicted category. Behind the `KnowledgeSearch` interface, so embeddings can replace it |
| `log_lookup` | yes | Returns simulated log lines for the account named in the case |
| `propose_action` | yes | Checks the suggestion against the allow-list. Never executes |

Allow-listed actions (all simulated): `GRANT_SANDBOX_ACCESS`, `RERUN_INTEGRATION_SYNC`, `UNLOCK_USER_ACCOUNT`.

## Models

`TriageModel` has three implementations:

- `LlmTriageModel`: the real model through LangChain4j's OpenAI-compatible client (default OpenRouter, `openai/gpt-oss-120b`; configurable). It asks for JSON. If the reply cannot be parsed, it returns an answer that makes the workflow escalate, never a guess.
- `KeywordBaselineModel`: no model. It is the evaluation baseline and the offline mode, so the demo runs without an API key.
- `FakeTriageModel` (tests only): returns fixed answers so safety paths can be tested exactly.

## Project layout

```
src/main/java/io/github/adityabsd/casetriage/
  domain/     records: SupportCase, Classification, Article, Draft, ProposedAction
  safety/     Redactor, UntrustedText, ActionAllowList
  tools/      kb_search, log_lookup, propose_action
  model/      TriageModel + LLM and keyword-baseline implementations
  workflow/   TriageWorkflow (the state machine), CaseRecord, CaseStatus, TriageSettings
  action/     ActionAdapter + SimulatedActionAdapter
  store/      AuditLog, CheckpointStore + in-memory versions
  eval/       EvalRunner (metrics table), Demo
  app/        Spring Boot edge: config, REST controller, MySQL stores, CORS, CLI
ui/
  index.html  the whole web UI (no build step); served by the app and deployed to Vercel
src/main/resources/
  runbooks/   9 markdown runbooks (written for this prototype)
  fixtures/   simulated log lines
  eval/       20 labelled synthetic cases
```

Spring only lives in `app/`. Everything else is plain Java, which keeps the core easy to read and test.

## What changed from the first prototype

This replaces [incident-response-postmortem-agent](https://github.com/adityab-sd/incident-response-postmortem-agent), a Python multi-agent system that grew too large to test or explain well.

| First prototype | Now | Why |
| --- | --- | --- |
| 11 sub-agent tools | 3 tools + 2 model steps | Mirrors how a person does first-line support: read, look up, reply. Each part can be tested |
| 3 model tiers with fallbacks | One model setting | Tiering saves cost, but cost was never measured |
| LangGraph | Plain Java state machine | Four steps do not need a framework; saved state handles pause and resume |
| Approval gate | Kept, made central | It is the main control |
| Injection filter | Delimiting only | A filter cannot be trusted alone; the allow-list and the approval gate limit damage |
| Root-cause ranking, timelines, post-mortems, diagrams | Cut | Different problem |
| PagerDuty and Alertmanager inputs | Cut | One input path |
| Coverage gate, strict typing | Tests on safety paths | What matters is that the controls work |
| Windows-only setup | Cross-platform Maven commands | Anyone can run it |
| Python | Java 21 + Spring Boot | Fits Java service stacks; the action adapter can call Java services directly |

## Choices made while building (and their costs)

| Choice | Why | Cost |
| --- | --- | --- |
| Off-allow-list suggestion escalates instead of being dropped | It signals injection or confusion, so a person should look | More escalations if the model is sloppy |
| Draft must cite a retrieved runbook | Makes "cite your sources" a check in code | A correct reply with a missing citation still escalates |
| REST endpoints before Slack | Approval needs an entry point; Slack would call the same service | The approver id is not authenticated yet |
| JSON parsed from the model's text | Works with any OpenAI-compatible provider | No schema enforcement; bad JSON escalates |
| Spring Boot 3.5.16 | Matches the agreed Spring Boot 3 stack | Last open-source 3.5 release; open-source support is now on 4.x |

## The approval race, and the fix

The first version approved a case by reading its status and then writing the new one. Between the read and the write, another approval could read the same `AWAITING_APPROVAL` status, so both ran the action. A test that sends 10 approvals at the same moment (with a slow action adapter to widen the gap) saw the action run 10 times.

The fix moves the decision into the database. `compareAndSet` runs one `UPDATE ... WHERE case_id = ? AND status = 'AWAITING_APPROVAL'`. InnoDB locks the row for the first update; the others wait, then re-check the `WHERE` against the new status and match 0 rows. Only the request that changed 1 row records the approval and runs the action. Reject uses the same step, so approve and reject cannot both win. The in-memory store used in unit tests does the same with `ConcurrentHashMap.computeIfPresent`.

Tests: `TriageWorkflowTest.tenApprovalsAtOnceRunTheActionExactlyOnce` (in memory; fails on the old code) and `ApplicationSmokeTest.tenSimultaneousApprovalsInMySqlRunTheActionOnce` (real MySQL in CI).

## Integration plan (not built)

`ActionAdapter` is the only place that changes anything. A real adapter could call an internal Java service, or an Apex REST endpoint that updates a support Case record. The approver id would come from a verified identity, such as a signed Slack user id or SSO.
