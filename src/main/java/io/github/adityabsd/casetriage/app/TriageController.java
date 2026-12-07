package io.github.adityabsd.casetriage.app;

import io.github.adityabsd.casetriage.domain.SupportCase;
import io.github.adityabsd.casetriage.eval.EvalRunner;
import io.github.adityabsd.casetriage.model.TriageModel;
import io.github.adityabsd.casetriage.store.AuditEntry;
import io.github.adityabsd.casetriage.workflow.CaseRecord;
import io.github.adityabsd.casetriage.workflow.TriageWorkflow;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Intake, approval and audit over HTTP, used by the web UI. A Slack adapter would call the same endpoints.
 *
 * <p>Prototype limit: the approver id comes from the request body and is not authenticated.
 * A real version takes it from a verified identity (signed Slack user id or SSO).
 */
@RestController
public class TriageController {

    public record NewCase(String id, String subject, String body) {}

    public record Decision(String approver, String reason) {}

    private final TriageWorkflow workflow;
    private final TriageModel model;
    private final TriageProperties props;

    public TriageController(TriageWorkflow workflow, TriageModel model, TriageProperties props) {
        this.workflow = workflow;
        this.model = model;
        this.props = props;
    }

    /** What the UI shows in its header: which model is running and the safety settings. */
    @GetMapping("/info")
    public Map<String, Object> info() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("model", model.name());
        info.put("mode", props.useLlm() ? "llm" : "baseline");
        info.put("allowedActions", props.allowedActions());
        info.put("minConfidence", props.minConfidence());
        info.put("minRetrievalScore", props.minRetrievalScore());
        return info;
    }

    @PostMapping("/cases")
    public CaseRecord submit(@RequestBody NewCase c) {
        String id = c.id() == null || c.id().isBlank()
                ? "CASE-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase()
                : c.id().trim();
        if (id.length() > 64) {
            throw new IllegalArgumentException("Case id must be 64 characters or fewer");
        }
        return workflow.start(new SupportCase(id, c.subject(), c.body()));
    }

    @GetMapping("/cases/{id}")
    public CaseRecord get(@PathVariable String id) {
        return workflow.get(id);
    }

    @GetMapping("/cases/{id}/audit")
    public List<AuditEntry> audit(@PathVariable String id) {
        return workflow.audit(id);
    }

    @PostMapping("/cases/{id}/approve")
    public CaseRecord approve(@PathVariable String id, @RequestBody Decision d) {
        return workflow.approve(id, d.approver());
    }

    @PostMapping("/cases/{id}/reject")
    public CaseRecord reject(@PathVariable String id, @RequestBody Decision d) {
        return workflow.reject(id, d.approver(), d.reason());
    }

    /**
     * Runs a labelled case set in memory (nothing is written to MySQL). Slow with a real model.
     * set=main (default, 20 cases) or set=holdout (cases written without looking at the keyword lists).
     */
    @PostMapping("/eval")
    public Map<String, Object> eval(@RequestParam(defaultValue = "main") String set) {
        var cases = EvalRunner.loadCases(set);
        if (cases.isEmpty()) {
            throw new IllegalArgumentException("No cases in the '" + set + "' set yet. Add them to src/main/resources/"
                    + EvalRunner.SETS.get(set) + " and restart.");
        }
        Map<String, Object> result = new LinkedHashMap<>(
                EvalRunner.run(model, cases, props.settings(), props.allowedActions()).summary());
        result.put("set", set);
        return result;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    ResponseEntity<Map<String, String>> conflict(IllegalStateException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", e.getMessage()));
    }
}
