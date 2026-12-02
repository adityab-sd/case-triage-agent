package io.github.adityabsd.casetriage.tools;

import java.util.List;

/** The log_lookup tool. Read-only. Only called for error and integration cases. */
public interface LogLookup {

    List<String> lookup(String caseText, int limit);
}
