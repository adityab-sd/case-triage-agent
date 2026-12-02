package io.github.adityabsd.casetriage.safety;

import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** The only actions that can ever run, and only after a human approves. Anything else is refused. */
public final class ActionAllowList {

    private final Set<String> allowed;

    public ActionAllowList(Set<String> allowed) {
        this.allowed = allowed.stream().map(ActionAllowList::normalise).collect(Collectors.toUnmodifiableSet());
    }

    public boolean isAllowed(String actionId) {
        return actionId != null && allowed.contains(normalise(actionId));
    }

    public Set<String> actions() {
        return allowed;
    }

    public static String normalise(String actionId) {
        return actionId.trim().toUpperCase(Locale.ROOT);
    }
}
