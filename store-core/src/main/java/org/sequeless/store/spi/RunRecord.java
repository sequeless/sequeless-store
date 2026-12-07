package org.sequeless.store.spi;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.sequeless.kernel.values.ObjectId;

/**
 * One run in the automation history: a fired transition or a failed automation activity. Fields that a
 * run does not carry are empty. A FAILED run for a change event or a timer has no transition, and a
 * FAILED run has no target state or principal.
 *
 * @param id the row id of a fired transition, or the workflow id of a failure; must not be blank
 * @param occurredAt when the transition fired or the failure was recorded; must not be {@code null}
 * @param outcome whether the run fired or failed; must not be {@code null}
 * @param transitionName the transition the run belongs to; must not be {@code null}
 * @param objectId the object the run acted on; must not be {@code null}
 * @param typeIri the object's type IRI; must not be {@code null}
 * @param machineIri the state machine IRI; must not be {@code null}
 * @param fromStateIri the state the transition left, or the state a failed action ran from; must not be
 *     {@code null}
 * @param toStateIri the state the transition entered; must not be {@code null}
 * @param principalId the principal who caused the transition; must not be {@code null}
 * @param cause the failure's type and message; must not be {@code null}, and present only for a FAILED
 *     run
 */
public record RunRecord(
        String id,
        Instant occurredAt,
        RunOutcome outcome,
        Optional<String> transitionName,
        Optional<ObjectId> objectId,
        Optional<String> typeIri,
        Optional<String> machineIri,
        Optional<String> fromStateIri,
        Optional<String> toStateIri,
        Optional<String> principalId,
        Optional<String> cause) {

    public RunRecord {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("RunRecord id must not be blank");
        }
        Objects.requireNonNull(occurredAt, "occurredAt must not be null");
        Objects.requireNonNull(outcome, "outcome must not be null");
        Objects.requireNonNull(transitionName, "transitionName must not be null");
        Objects.requireNonNull(objectId, "objectId must not be null");
        Objects.requireNonNull(typeIri, "typeIri must not be null");
        Objects.requireNonNull(machineIri, "machineIri must not be null");
        Objects.requireNonNull(fromStateIri, "fromStateIri must not be null");
        Objects.requireNonNull(toStateIri, "toStateIri must not be null");
        Objects.requireNonNull(principalId, "principalId must not be null");
        Objects.requireNonNull(cause, "cause must not be null");
        if (outcome == RunOutcome.FIRED && cause.isPresent()) {
            throw new IllegalArgumentException("RunRecord cause is present only for a FAILED run");
        }
    }
}
