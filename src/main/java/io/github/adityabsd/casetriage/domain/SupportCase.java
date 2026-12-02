package io.github.adityabsd.casetriage.domain;

import java.util.Objects;

/** A Tier 1/2 support case as it arrives. The text is untrusted customer input. */
public record SupportCase(String id, String subject, String body) {

    public SupportCase {
        Objects.requireNonNull(id, "id");
        subject = subject == null ? "" : subject;
        body = body == null ? "" : body;
    }

    /** Subject and body as one block of text. */
    public String text() {
        return subject + "\n" + body;
    }
}
