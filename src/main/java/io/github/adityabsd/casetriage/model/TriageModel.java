package io.github.adityabsd.casetriage.model;

import io.github.adityabsd.casetriage.domain.ArticleHit;
import io.github.adityabsd.casetriage.domain.Classification;
import io.github.adityabsd.casetriage.domain.Draft;
import java.util.List;
import java.util.Set;

/**
 * The two places a model is used: classify and draft. Everything else, including what happens next,
 * is decided by {@link io.github.adityabsd.casetriage.workflow.TriageWorkflow}.
 *
 * <p>Case text arrives already redacted and wrapped by {@link io.github.adityabsd.casetriage.safety.UntrustedText}.
 */
public interface TriageModel {

    String name();

    ModelReply<Classification> classify(String delimitedCaseText);

    ModelReply<Draft> draft(
            String delimitedCaseText,
            Classification classification,
            List<ArticleHit> articles,
            List<String> logLines,
            Set<String> allowedActions);
}
