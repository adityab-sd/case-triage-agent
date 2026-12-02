package io.github.adityabsd.casetriage.domain;

public enum Urgency {
    LOW,
    MEDIUM,
    HIGH;

    /** Lenient parse for model output: unknown values become MEDIUM. */
    public static Urgency parse(String value) {
        if (value == null) {
            return MEDIUM;
        }
        try {
            return valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return MEDIUM;
        }
    }
}
