package org.sequeless.store.spi;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.sequeless.kernel.identity.Scope;
import org.sequeless.kernel.values.ObjectId;
import org.sequeless.spi.object.PageResult;

/**
 * The read-only outbound port over the automation history: the fired transitions in {@code sq_outbox}
 * and the failed automation activities in {@code sq_automation_failure}. It writes nothing and adds no
 * table. Every method filters by {@code scope.tenantId()}; the port makes no authorization check, so the
 * host decides who may call it.
 *
 * <p>A guard refusal and a stale timer are not recorded, so no method returns them. Dead-lettered outbox
 * rows are not read here.
 */
public interface AutomationHistory {

    /**
     * Lists the runs that match {@code query}, newest first, with the total number of matching runs.
     *
     * @param scope the tenant to read; must not be {@code null}
     * @param query the filters and page; must not be {@code null}
     * @return the page of runs, with the total across every page
     */
    PageResult<RunRecord> runs(Scope scope, RunQuery query);

    /**
     * Counts the fired transitions and failed automation activities of each transition name, for runs
     * at or after {@code since}. A run belongs to the type as {@link RunQuery} defines it.
     *
     * @param scope the tenant to read; must not be {@code null}
     * @param typeIri the type IRI the runs belong to; must not be blank
     * @param machineIri the state machine IRI whose runs also belong to the type; must not be {@code null}
     * @param since the start of the window, inclusive; must not be {@code null}
     * @return one entry per transition name that has a run in the window, sorted by name
     */
    List<RunCounts> counts(Scope scope, String typeIri, Optional<String> machineIri, Instant since);

    /**
     * Reports, for each object, when it last entered {@code stateIri} by a fired transition. An object
     * with no such transition is absent from the result, and the caller falls back to its own creation
     * time for an object created in that state.
     *
     * @param scope the tenant to read; must not be {@code null}
     * @param objectIds the objects to look up; must not be {@code null}; at most 500; an empty collection
     *     returns an empty map without a query
     * @param stateIri the state IRI; must not be {@code null}
     * @return the latest entry time of each object that entered the state
     * @throws IllegalArgumentException if {@code objectIds} holds more than 500 ids
     */
    Map<ObjectId, Instant> lastEntered(Scope scope, Collection<ObjectId> objectIds, String stateIri);
}
