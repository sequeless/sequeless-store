package org.sequeless.store.spi;

import java.util.Objects;
import java.util.Optional;
import org.sequeless.kernel.values.ObjectId;
import org.sequeless.spi.object.Page;

/**
 * The filters and page of a {@link AutomationHistory#runs} request. A run belongs to the type when its
 * object has exactly {@code typeIri}, or when {@code machineIri} is present and the run names that
 * machine. Every {@code Optional} that is empty leaves its filter out.
 *
 * @param typeIri the type IRI the runs belong to; must not be blank
 * @param machineIri the state machine IRI whose runs also belong to the type, for transition failures
 *     that have no resolvable object; must not be {@code null}
 * @param objectId the object whose runs to list; must not be {@code null}
 * @param transitionName the transition whose runs to list; must not be {@code null}
 * @param outcome the outcome to list, or empty for both outcomes; must not be {@code null}
 * @param page the page to return, 0-based; must not be {@code null}
 */
public record RunQuery(
        String typeIri,
        Optional<String> machineIri,
        Optional<ObjectId> objectId,
        Optional<String> transitionName,
        Optional<RunOutcome> outcome,
        Page page) {

    public RunQuery {
        if (typeIri == null || typeIri.isBlank()) {
            throw new IllegalArgumentException("RunQuery typeIri must not be blank");
        }
        Objects.requireNonNull(machineIri, "machineIri must not be null");
        Objects.requireNonNull(objectId, "objectId must not be null");
        Objects.requireNonNull(transitionName, "transitionName must not be null");
        Objects.requireNonNull(outcome, "outcome must not be null");
        Objects.requireNonNull(page, "page must not be null");
    }
}
