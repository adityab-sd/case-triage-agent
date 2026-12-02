package io.github.adityabsd.casetriage.tools;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** Turns text into a set of lower-case words for keyword matching. */
public final class Words {

    private static final Set<String> STOP = Set.of(
            "the", "and", "for", "our", "you", "your", "can", "with", "this", "that", "have", "has", "not",
            "but", "are", "was", "from", "please", "hi", "hello", "thanks", "team", "since", "into", "just");

    private Words() {}

    public static Set<String> of(String text) {
        if (text == null) {
            return Set.of();
        }
        return Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+"))
                .filter(w -> w.length() >= 3 || w.equals("id") || w.equals("ui"))
                .filter(w -> !STOP.contains(w))
                .map(Words::stem)
                .collect(Collectors.toUnmodifiableSet());
    }

    /** Very small stemmer: "logins" and "login" should match. */
    static String stem(String word) {
        return word.length() > 4 && word.endsWith("s") && !word.endsWith("ss")
                ? word.substring(0, word.length() - 1)
                : word;
    }
}
