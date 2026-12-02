package io.github.adityabsd.casetriage.domain;

/** The case categories the classify step can return. OTHER means "no good fit". */
public enum Category {
    ACCESS_REQUEST,
    INTEGRATION_FAILURE,
    LOGIN_PROBLEM,
    ERROR_REPORT,
    OTHER;

    /** Only these categories trigger the read-only log lookup. */
    public boolean needsLogs() {
        return this == INTEGRATION_FAILURE || this == ERROR_REPORT;
    }

    /** Lenient parse for model output: unknown values become OTHER. */
    public static Category parse(String value) {
        if (value == null) {
            return OTHER;
        }
        try {
            return valueOf(value.trim().toUpperCase().replace(' ', '_').replace('-', '_'));
        } catch (IllegalArgumentException e) {
            return OTHER;
        }
    }
}
