package io.github.adityabsd.casetriage.workflow;

/** States of the triage state machine. */
public enum CaseStatus {
    RECEIVED,
    CLASSIFIED,
    RETRIEVED,
    /** Draft ready and one allow-listed action waits for a human. */
    AWAITING_APPROVAL,
    /** Draft ready, no action needed. A human reviews and sends the reply. */
    DRAFT_READY,
    /** Not enough evidence or something looked wrong; a human takes over with what the agent found. */
    ESCALATED,
    /** A human approved; the action is running. Only one request can move a case into this state. */
    APPROVED,
    ACTION_EXECUTED,
    ACTION_REJECTED;

    /** True when the agent has nothing more to do without a human. */
    public boolean stopsAutomation() {
        return switch (this) {
            case RECEIVED, CLASSIFIED, RETRIEVED -> false;
            default -> true;
        };
    }
}
