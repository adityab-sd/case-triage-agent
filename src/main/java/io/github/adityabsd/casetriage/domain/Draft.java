package io.github.adityabsd.casetriage.domain;

import java.util.List;

/**
 * Output of the draft step.
 *
 * @param citedArticleIds runbook ids the reply relies on; code checks they were really retrieved
 * @param suggestedActionId what the model suggests, or null; code checks it against the allow-list
 */
public record Draft(String reply, List<String> citedArticleIds, String suggestedActionId) {

    public Draft {
        reply = reply == null ? "" : reply;
        citedArticleIds = citedArticleIds == null ? List.of() : List.copyOf(citedArticleIds);
    }
}
