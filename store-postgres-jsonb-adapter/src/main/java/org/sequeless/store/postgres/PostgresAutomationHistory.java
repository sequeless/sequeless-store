package org.sequeless.store.postgres;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import org.sequeless.kernel.identity.Scope;
import org.sequeless.kernel.values.ObjectId;
import org.sequeless.spi.object.PageResult;
import org.sequeless.store.spi.AutomationHistory;
import org.sequeless.store.spi.RunCounts;
import org.sequeless.store.spi.RunOutcome;
import org.sequeless.store.spi.RunQuery;
import org.sequeless.store.spi.RunRecord;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * The Postgres {@link AutomationHistory}: a read-only view over {@code sq_outbox} (the fired transitions,
 * {@code kind = 'TransitionFired'}) and {@code sq_automation_failure} (V12), joined to {@code sq_object} for
 * the type of a failure's object. It issues only {@code SELECT} statements.
 *
 * <p>A FAILED row's object is the outbox row its {@code workflow_id} names, or the UUID prefix of the
 * {@code workflow_id} when no outbox row matches (a timer key or an action id). The prefix is used only
 * when it has the full UUID layout, so the cast cannot fail the query. Each query scans the tenant's rows
 * and filters them in the database, which is acceptable at the expected size.
 */
public final class PostgresAutomationHistory implements AutomationHistory {

    private static final int MAX_LAST_ENTERED_IDS = 500;

    private static final String FIRED_RUNS = """
            SELECT id::text AS id, occurred_at, payload->>'transitionName' AS transition_name, object_id,
                   payload->>'typeIri' AS type_iri, payload->>'machineIri' AS machine_iri,
                   payload->>'fromState' AS from_state, payload->>'toState' AS to_state,
                   payload->>'principalId' AS principal_id, NULL AS cause, 'FIRED' AS outcome
            FROM sq_outbox
            WHERE tenant_id = :tenantId AND kind = 'TransitionFired'
              AND (payload->>'typeIri' = :typeIri OR payload->>'machineIri' = :machineIri)
            """;

    /** The failure rows with their object id and the object's type, joined as the FAILED runs need them. */
    private static final String FAILED_FROM = """
            (SELECT x.*, CASE WHEN left(x.workflow_id, 36)
                    ~ '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
                  THEN left(x.workflow_id, 36)::uuid END AS key_id
             FROM sq_automation_failure x WHERE x.tenant_id = :tenantId) f
            LEFT JOIN sq_outbox o ON o.id = f.key_id AND o.tenant_id = f.tenant_id
            LEFT JOIN sq_object s ON s.id = COALESCE(o.object_id, f.key_id) AND s.tenant_id = f.tenant_id
            """;

    private static final String FAILED_RUNS = """
            SELECT f.workflow_id AS id, f.failed_at AS occurred_at, f.transition_name,
                   COALESCE(o.object_id, f.key_id) AS object_id, s.type_iri, f.machine_iri, f.from_state,
                   NULL AS to_state, NULL AS principal_id, f.cause, 'FAILED' AS outcome
            FROM
            """ + FAILED_FROM + """
            WHERE (s.type_iri = :typeIri OR f.machine_iri = :machineIri)
            """;

    private static final String FIRED_COUNTS = """
            SELECT payload->>'transitionName' AS transition_name, count(*) AS n
            FROM sq_outbox
            WHERE tenant_id = :tenantId AND kind = 'TransitionFired'
              AND (payload->>'typeIri' = :typeIri OR payload->>'machineIri' = :machineIri)
              AND occurred_at >= :since
            GROUP BY payload->>'transitionName'
            """;

    private static final String FAILED_COUNTS = """
            SELECT f.transition_name AS transition_name, count(*) AS n
            FROM
            """ + FAILED_FROM + """
            WHERE (s.type_iri = :typeIri OR f.machine_iri = :machineIri)
              AND f.failed_at >= :since
            GROUP BY f.transition_name
            """;

    private static final String LAST_ENTERED = """
            SELECT object_id, max(occurred_at) AS entered_at
            FROM sq_outbox
            WHERE tenant_id = :tenantId AND kind = 'TransitionFired'
              AND payload->>'toState' = :stateIri AND object_id IN (:ids)
            GROUP BY object_id
            """;

    private final JdbcClient jdbcClient;

    /** @param jdbcClient the client bound to the persistence {@code DataSource}; must not be {@code null} */
    public PostgresAutomationHistory(JdbcClient jdbcClient) {
        this.jdbcClient = Objects.requireNonNull(jdbcClient, "jdbcClient must not be null");
    }

    @Override
    public PageResult<RunRecord> runs(Scope scope, RunQuery query) {
        Objects.requireNonNull(scope, "scope must not be null");
        Objects.requireNonNull(query, "query must not be null");

        Map<String, Object> params = new HashMap<>();
        params.put("tenantId", scope.tenantId().value());
        params.put("typeIri", query.typeIri());
        params.put("machineIri", query.machineIri().orElse(null));
        query.objectId().ifPresent(id -> params.put("objectId", id.value()));
        query.transitionName().ifPresent(name -> params.put("transitionName", name));

        String union = String.join(" UNION ALL ", runParts(query));
        params.put("limit", query.page().size());
        params.put("offset", (long) query.page().number() * query.page().size());

        long total = jdbcClient
                .sql("SELECT count(*) FROM (" + union + ") runs")
                .params(params)
                .query(Long.class)
                .single();
        List<RunRecord> items = jdbcClient
                .sql("SELECT * FROM (" + union + ") runs ORDER BY occurred_at DESC, id LIMIT :limit OFFSET :offset")
                .params(params)
                .query(PostgresAutomationHistory::mapRun)
                .list();
        return new PageResult<>(items, query.page().number(), query.page().size(), total);
    }

    @Override
    public List<RunCounts> counts(Scope scope, String typeIri, Optional<String> machineIri, Instant since) {
        Objects.requireNonNull(scope, "scope must not be null");
        if (typeIri == null || typeIri.isBlank()) {
            throw new IllegalArgumentException("typeIri must not be blank");
        }
        Objects.requireNonNull(machineIri, "machineIri must not be null");
        Objects.requireNonNull(since, "since must not be null");

        Map<String, Object> params = new HashMap<>();
        params.put("tenantId", scope.tenantId().value());
        params.put("typeIri", typeIri);
        params.put("machineIri", machineIri.orElse(null));
        params.put("since", Timestamp.from(since));

        Map<String, Long> fired = countByTransition(FIRED_COUNTS, params);
        Map<String, Long> failed = countByTransition(FAILED_COUNTS, params);
        Set<String> names = new TreeSet<>(fired.keySet());
        names.addAll(failed.keySet());
        return names.stream()
                .map(name -> new RunCounts(name, fired.getOrDefault(name, 0L), failed.getOrDefault(name, 0L)))
                .toList();
    }

    @Override
    public Map<ObjectId, Instant> lastEntered(Scope scope, Collection<ObjectId> objectIds, String stateIri) {
        Objects.requireNonNull(scope, "scope must not be null");
        Objects.requireNonNull(objectIds, "objectIds must not be null");
        Objects.requireNonNull(stateIri, "stateIri must not be null");
        if (objectIds.size() > MAX_LAST_ENTERED_IDS) {
            throw new IllegalArgumentException(
                    "lastEntered accepts at most " + MAX_LAST_ENTERED_IDS + " object ids, got " + objectIds.size());
        }
        if (objectIds.isEmpty()) {
            return Map.of();
        }
        List<UUID> ids = objectIds.stream().map(ObjectId::value).toList();
        return jdbcClient
                .sql(LAST_ENTERED)
                .param("tenantId", scope.tenantId().value())
                .param("stateIri", stateIri)
                .param("ids", ids)
                .query((rs, rowNum) -> Map.entry(
                        new ObjectId(rs.getObject("object_id", UUID.class)),
                        rs.getObject("entered_at", OffsetDateTime.class).toInstant()))
                .list()
                .stream()
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    /**
     * The SQL parts of a runs query: the FIRED part, the FAILED part, or both joined by {@code UNION ALL}
     * when the query names no outcome. Each optional predicate is added to the part it filters.
     */
    private static List<String> runParts(RunQuery query) {
        Optional<RunOutcome> outcome = query.outcome();
        boolean fired = outcome.isEmpty() || outcome.get() == RunOutcome.FIRED;
        boolean failed = outcome.isEmpty() || outcome.get() == RunOutcome.FAILED;
        List<String> parts = new ArrayList<>(2);
        if (fired) {
            parts.add(FIRED_RUNS + predicates(query, "object_id", "payload->>'transitionName'"));
        }
        if (failed) {
            parts.add(FAILED_RUNS + predicates(query, "COALESCE(o.object_id, f.key_id)", "f.transition_name"));
        }
        return parts;
    }

    private static String predicates(RunQuery query, String objectColumn, String transitionColumn) {
        StringBuilder sql = new StringBuilder();
        if (query.objectId().isPresent()) {
            sql.append(" AND ").append(objectColumn).append(" = :objectId");
        }
        if (query.transitionName().isPresent()) {
            sql.append(" AND ").append(transitionColumn).append(" = :transitionName");
        }
        return sql.toString();
    }

    private Map<String, Long> countByTransition(String sql, Map<String, Object> params) {
        Map<String, Long> counts = new HashMap<>();
        jdbcClient
                .sql(sql)
                .params(params)
                .query((rs, rowNum) -> new NamedCount(rs.getString("transition_name"), rs.getLong("n")))
                .list()
                .forEach(count -> {
                    if (count.transitionName() != null) {
                        counts.merge(count.transitionName(), count.count(), Long::sum);
                    }
                });
        return counts;
    }

    private static RunRecord mapRun(ResultSet rs, int rowNum) throws SQLException {
        return new RunRecord(
                rs.getString("id"),
                rs.getObject("occurred_at", OffsetDateTime.class).toInstant(),
                RunOutcome.valueOf(rs.getString("outcome")),
                Optional.ofNullable(rs.getString("transition_name")),
                Optional.ofNullable(rs.getObject("object_id", UUID.class)).map(ObjectId::new),
                Optional.ofNullable(rs.getString("type_iri")),
                Optional.ofNullable(rs.getString("machine_iri")),
                Optional.ofNullable(rs.getString("from_state")),
                Optional.ofNullable(rs.getString("to_state")),
                Optional.ofNullable(rs.getString("principal_id")),
                Optional.ofNullable(rs.getString("cause")));
    }

    private record NamedCount(String transitionName, long count) {}
}
