package org.sequeless.store.spi;

/**
 * Whether a run recorded in the automation history fired a transition or failed to run an automation
 * activity.
 */
public enum RunOutcome {

    /** A transition fired: one {@code TransitionFired} row in {@code sq_outbox}. */
    FIRED,

    /** An automation activity failed after its retries: one row in {@code sq_automation_failure}. */
    FAILED
}
