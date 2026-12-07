package io.github.adityabsd.casetriage.tools;

import io.github.adityabsd.casetriage.domain.Article;
import io.github.adityabsd.casetriage.domain.Category;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Loads markdown runbooks from the classpath. Each file starts with a title line and a small header:
 *
 * <pre>
 * # Title
 * id: KB-101
 * category: ACCESS_REQUEST
 * action: GRANT_SANDBOX_ACCESS   (or NONE)
 * keywords: sandbox, access
 * escalate: always            (optional: a person always takes cases that match this runbook)
 * ---
 * body text
 * </pre>
 */
public final class RunbookLoader {

    private RunbookLoader() {}

    /** Reads runbooks/index.txt, which lists one file name per line. */
    public static List<Article> fromClasspath() {
        List<Article> articles = new ArrayList<>();
        for (String line : read("runbooks/index.txt").split("\\R")) {
            String name = line.trim();
            if (!name.isEmpty() && !name.startsWith("#")) {
                articles.add(parse(read("runbooks/" + name)));
            }
        }
        return articles;
    }

    public static Article parse(String markdown) {
        String[] parts = markdown.split("\\R---\\R", 2);
        String[] headerLines = parts[0].split("\\R");
        String title = headerLines[0].replaceFirst("^#\\s*", "").trim();
        Map<String, String> header = new HashMap<>();
        for (int i = 1; i < headerLines.length; i++) {
            int colon = headerLines[i].indexOf(':');
            if (colon > 0) {
                header.put(headerLines[i].substring(0, colon).trim().toLowerCase(),
                        headerLines[i].substring(colon + 1).trim());
            }
        }
        String action = header.getOrDefault("action", "NONE");
        Set<String> keywords = Arrays.stream(header.getOrDefault("keywords", "").split(","))
                .map(String::trim).filter(s -> !s.isEmpty()).collect(Collectors.toSet());
        keywords.add(title);
        return new Article(
                require(header, "id"),
                title,
                Category.parse(require(header, "category")),
                action.equalsIgnoreCase("NONE") ? null : action.toUpperCase(),
                keywords,
                parts.length > 1 ? parts[1].trim() : "",
                "always".equalsIgnoreCase(header.getOrDefault("escalate", "")));
    }

    private static String require(Map<String, String> header, String key) {
        String value = header.get(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Runbook is missing '" + key + "'");
        }
        return value;
    }

    static String read(String resource) {
        try (InputStream in = RunbookLoader.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Missing classpath resource: " + resource);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
