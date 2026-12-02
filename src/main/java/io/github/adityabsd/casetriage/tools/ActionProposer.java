package io.github.adityabsd.casetriage.tools;

import io.github.adityabsd.casetriage.domain.ProposedAction;
import io.github.adityabsd.casetriage.safety.ActionAllowList;

/**
 * The propose_action tool. It checks the model's suggestion against the allow-list and returns
 * at most one action. It never executes anything.
 */
public final class ActionProposer {

    /** Exactly one of the fields is set, or neither (no action needed). */
    public record Outcome(ProposedAction action, String blockedActionId) {

        static Outcome none() {
            return new Outcome(null, null);
        }

        public boolean blocked() {
            return blockedActionId != null;
        }
    }

    private final ActionAllowList allowList;

    public ActionProposer(ActionAllowList allowList) {
        this.allowList = allowList;
    }

    public Outcome propose(String suggestedActionId, String reason) {
        if (suggestedActionId == null || suggestedActionId.isBlank()
                || suggestedActionId.trim().equalsIgnoreCase("NONE")) {
            return Outcome.none();
        }
        if (!allowList.isAllowed(suggestedActionId)) {
            return new Outcome(null, suggestedActionId.trim());
        }
        return new Outcome(new ProposedAction(ActionAllowList.normalise(suggestedActionId), reason), null);
    }
}
