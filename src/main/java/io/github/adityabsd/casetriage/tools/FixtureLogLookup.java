package io.github.adityabsd.casetriage.tools;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Returns simulated log lines for the account named in the case.
 * Each fixture line carries an "account=name" field; a line matches when that name appears in the case text.
 */
public final class FixtureLogLookup implements LogLookup {

    private static final Pattern ACCOUNT = Pattern.compile("account=([a-z0-9-]+)");

    private final List<String> lines;

    public FixtureLogLookup(List<String> lines) {
        this.lines = List.copyOf(lines);
    }

    public static FixtureLogLookup fromClasspath() {
        List<String> lines = Arrays.stream(RunbookLoader.read("fixtures/logs.txt").split("\\R"))
                .map(String::trim)
                .filter(l -> !l.isEmpty() && !l.startsWith("#"))
                .toList();
        return new FixtureLogLookup(lines);
    }

    @Override
    public List<String> lookup(String caseText, int limit) {
        String text = caseText == null ? "" : caseText.toLowerCase(Locale.ROOT);
        return lines.stream()
                .filter(line -> {
                    Matcher m = ACCOUNT.matcher(line);
                    return m.find() && text.contains(m.group(1));
                })
                .limit(limit)
                .toList();
    }
}
