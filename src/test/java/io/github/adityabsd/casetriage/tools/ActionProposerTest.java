package io.github.adityabsd.casetriage.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.adityabsd.casetriage.safety.ActionAllowList;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ActionProposerTest {

    private final ActionProposer proposer = new ActionProposer(new ActionAllowList(Set.of("UNLOCK_USER_ACCOUNT")));

    @Test
    void allowListedActionIsProposedNotExecuted() {
        ActionProposer.Outcome out = proposer.propose("unlock_user_account", "runbook KB-301");
        assertEquals("UNLOCK_USER_ACCOUNT", out.action().actionId());
        assertFalse(out.blocked());
    }

    @Test
    void unknownActionIsBlocked() {
        ActionProposer.Outcome out = proposer.propose("DELETE_ALL_USERS", "injected");
        assertNull(out.action());
        assertTrue(out.blocked());
        assertEquals("DELETE_ALL_USERS", out.blockedActionId());
    }

    @Test
    void noneMeansNoAction() {
        assertNull(proposer.propose("NONE", "").action());
        assertNull(proposer.propose(null, "").action());
        assertFalse(proposer.propose(" ", "").blocked());
    }
}
