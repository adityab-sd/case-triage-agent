package io.github.adityabsd.casetriage.domain;

/** Output of the classify step. Confidence is clamped to 0..1. */
public record Classification(Category category, Urgency urgency, double confidence) {

    public Classification {
        category = category == null ? Category.OTHER : category;
        urgency = urgency == null ? Urgency.MEDIUM : urgency;
        confidence = Double.isNaN(confidence) ? 0.0 : Math.max(0.0, Math.min(1.0, confidence));
    }
}
