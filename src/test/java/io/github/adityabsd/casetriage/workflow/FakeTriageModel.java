package io.github.adityabsd.casetriage.workflow;

import io.github.adityabsd.casetriage.domain.ArticleHit;
import io.github.adityabsd.casetriage.domain.Classification;
import io.github.adityabsd.casetriage.domain.Draft;
import io.github.adityabsd.casetriage.model.ModelReply;
import io.github.adityabsd.casetriage.model.TriageModel;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Returns fixed answers and records what it was sent. Tests only. */
final class FakeTriageModel implements TriageModel {

    Classification classification;
    Draft draft;
    int tokensPerCall;
    final List<String> inputs = new ArrayList<>();
    int draftCalls;

    FakeTriageModel(Classification classification, Draft draft) {
        this.classification = classification;
        this.draft = draft;
    }

    @Override
    public String name() {
        return "fake";
    }

    @Override
    public ModelReply<Classification> classify(String delimitedCaseText) {
        inputs.add(delimitedCaseText);
        return new ModelReply<>(classification, tokensPerCall);
    }

    @Override
    public ModelReply<Draft> draft(String delimitedCaseText, Classification c, List<ArticleHit> articles,
                                   List<String> logLines, Set<String> allowedActions) {
        inputs.add(delimitedCaseText);
        draftCalls++;
        return new ModelReply<>(draft, tokensPerCall);
    }
}
