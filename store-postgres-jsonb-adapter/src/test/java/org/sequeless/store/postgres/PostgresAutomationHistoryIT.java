package org.sequeless.store.postgres;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.sequeless.kernel.identity.Principal;
import org.sequeless.kernel.identity.Scope;
import org.sequeless.kernel.identity.TenantId;
import org.sequeless.kernel.values.ObjectId;
import org.sequeless.spi.object.Page;
import org.sequeless.spi.object.PageResult;
import org.sequeless.spi.outbox.OutboxEntry;
import org.sequeless.store.spi.RunCounts;
import org.sequeless.store.spi.RunOutcome;
import org.sequeless.store.spi.RunQuery;
import org.sequeless.store.spi.RunRecord;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Proves the Postgres {@link PostgresAutomationHistory} (L-STO) against a real PostgreSQL 18 started by
 * Testcontainers, with the whole command migration set applied. The rows are seeded directly: fired
 * transitions in {@code sq_outbox} (the payload shape {@code DefaultTransitionService} writes), failures in
 * {@code sq_automation_failure} (V12) with explicit {@code failed_at} times, and objects in {@code sq_object}.
 */
@Testcontainers
class PostgresAutomationHistoryIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18");

    private static final String TYPE = "http://example.org/Project";
    private static final String OTHER_TYPE = "http://example.org/Invoice";
    private static final String MACHINE = "http://example.org/ProjectLifecycle";
    private static final String OTHER_MACHINE = "http://example.org/InvoiceLifecycle";
    private static final String DRAFT = "http://example.org/Draft";
    private static final String ACTIVE = "http://example.org/Active";
    private static final String CLOSED = "http://example.org/Closed";
    private static final Scope SCOPE = new Scope(new TenantId("tenant-1"), new Principal("user-1", Set.of()));
    private static final Scope OTHER_SCOPE = new Scope(new TenantId("tenant-2"), new Principal("user-2", Set.of()));
    private static final Page FIRST_PAGE = new Page(0, 50);
    private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    private static JdbcClient jdbcClient;
    private static PostgresAutomationHistory history;

    @BeforeAll
    static void migrateAndCreateHistory() {
        DataSource dataSource = new SimpleDriverDataSource(
                new org.postgresql.Driver(), POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        StoreTestSchema.migrate(dataSource);
        jdbcClient = JdbcClient.create(dataSource);
        history = new PostgresAutomationHistory(jdbcClient);
    }

    @AfterEach
    void truncateTables() {
        jdbcClient
                .sql("TRUNCATE TABLE sq_object, sq_outbox, sq_automation_failure")
                .update();
    }

    @Test
    void listsFiredTransitionsNewestFirst() {
        UUID object = insertObject("tenant-1", TYPE);
        UUID oldest = insertFired("tenant-1", object, TYPE, MACHINE, "activate", DRAFT, ACTIVE, T0);
        UUID middle = insertFired("tenant-1", object, TYPE, MACHINE, "close", ACTIVE, CLOSED, T0.plusSeconds(60));
        UUID newest = insertFired("tenant-1", object, TYPE, MACHINE, "activate", CLOSED, ACTIVE, T0.plusSeconds(120));

        PageResult<RunRecord> result = history.runs(SCOPE, typeQuery(FIRST_PAGE));

        assertThat(result.totalItems()).isEqualTo(3L);
        assertThat(ids(result)).containsExactly(newest.toString(), middle.toString(), oldest.toString());
        RunRecord close = result.items().get(1);
        assertThat(close.outcome()).isEqualTo(RunOutcome.FIRED);
        assertThat(close.occurredAt()).isEqualTo(T0.plusSeconds(60));
        assertThat(close.transitionName()).contains("close");
        assertThat(close.objectId()).contains(new ObjectId(object));
        assertThat(close.typeIri()).contains(TYPE);
        assertThat(close.machineIri()).contains(MACHINE);
        assertThat(close.fromStateIri()).contains(ACTIVE);
        assertThat(close.toStateIri()).contains(CLOSED);
        assertThat(close.principalId()).contains("user-1");
        assertThat(close.cause()).isEmpty();
    }

    @Test
    void filtersByObjectTransitionAndOutcome() {
        UUID objectA = insertObject("tenant-1", TYPE);
        UUID objectB = insertObject("tenant-1", TYPE);
        UUID activateA = insertFired("tenant-1", objectA, TYPE, MACHINE, "activate", DRAFT, ACTIVE, T0);
        UUID closeA = insertFired("tenant-1", objectA, TYPE, MACHINE, "close", ACTIVE, CLOSED, T0.plusSeconds(60));
        UUID activateB =
                insertFired("tenant-1", objectB, TYPE, MACHINE, "activate", DRAFT, ACTIVE, T0.plusSeconds(120));
        // An action failure of A's activate row: its workflow id is the outbox row id and the action index.
        insertFailure(
                activateA + ":0",
                "tenant-1",
                "TransitionActionWorkflow",
                MACHINE,
                DRAFT,
                "activate",
                T0.plusSeconds(180));

        RunQuery activateOfA = new RunQuery(
                TYPE,
                Optional.of(MACHINE),
                Optional.of(new ObjectId(objectA)),
                Optional.of("activate"),
                Optional.empty(),
                FIRST_PAGE);
        PageResult<RunRecord> both = history.runs(SCOPE, activateOfA);
        assertThat(both.totalItems()).isEqualTo(2L);
        assertThat(ids(both)).containsExactly(activateA + ":0", activateA.toString());

        RunQuery failedOnly = new RunQuery(
                TYPE,
                Optional.of(MACHINE),
                Optional.of(new ObjectId(objectA)),
                Optional.of("activate"),
                Optional.of(RunOutcome.FAILED),
                FIRST_PAGE);
        RunRecord failure = onlyRun(history.runs(SCOPE, failedOnly));
        assertThat(failure.id()).isEqualTo(activateA + ":0");
        assertThat(failure.outcome()).isEqualTo(RunOutcome.FAILED);
        assertThat(failure.cause()).contains("IllegalStateException: boom");

        RunQuery firedOfA = new RunQuery(
                TYPE,
                Optional.of(MACHINE),
                Optional.of(new ObjectId(objectA)),
                Optional.empty(),
                Optional.of(RunOutcome.FIRED),
                FIRST_PAGE);
        assertThat(ids(history.runs(SCOPE, firedOfA))).containsExactly(closeA.toString(), activateA.toString());

        RunQuery closes = new RunQuery(
                TYPE, Optional.of(MACHINE), Optional.empty(), Optional.of("close"), Optional.empty(), FIRST_PAGE);
        assertThat(ids(history.runs(SCOPE, closes))).containsExactly(closeA.toString());

        RunQuery ofB = new RunQuery(
                TYPE,
                Optional.of(MACHINE),
                Optional.of(new ObjectId(objectB)),
                Optional.empty(),
                Optional.empty(),
                FIRST_PAGE);
        assertThat(ids(history.runs(SCOPE, ofB))).containsExactly(activateB.toString());
    }

    @Test
    void pagesWithTheCorrectTotal() {
        UUID object = insertObject("tenant-1", TYPE);
        List<UUID> fired = IntStream.range(0, 5)
                .mapToObj(i ->
                        insertFired("tenant-1", object, TYPE, MACHINE, "activate", DRAFT, ACTIVE, T0.plusSeconds(i)))
                .toList();

        PageResult<RunRecord> first = history.runs(SCOPE, typeQuery(new Page(0, 2)));
        assertThat(first.totalItems()).isEqualTo(5L);
        assertThat(ids(first))
                .containsExactly(fired.get(4).toString(), fired.get(3).toString());

        PageResult<RunRecord> last = history.runs(SCOPE, typeQuery(new Page(2, 2)));
        assertThat(last.totalItems()).isEqualTo(5L);
        assertThat(ids(last)).containsExactly(fired.get(0).toString());

        PageResult<RunRecord> beyond = history.runs(SCOPE, typeQuery(new Page(3, 2)));
        assertThat(beyond.totalItems()).isEqualTo(5L);
        assertThat(beyond.items()).isEmpty();
    }

    @Test
    void listsAChangeEventFailureWithItsObjectAndType() {
        UUID object = insertObject("tenant-1", TYPE);
        UUID row = insertOutboxRow("tenant-1", "ObjectUpdated", object, Map.of(), T0);
        insertFailure(row.toString(), "tenant-1", "ChangeEventWorkflow", null, null, null, T0.plusSeconds(10));

        RunRecord run = onlyRun(history.runs(SCOPE, typeQuery(FIRST_PAGE)));

        assertThat(run.id()).isEqualTo(row.toString());
        assertThat(run.outcome()).isEqualTo(RunOutcome.FAILED);
        assertThat(run.objectId()).contains(new ObjectId(object));
        assertThat(run.typeIri()).contains(TYPE);
        assertThat(run.transitionName()).isEmpty();
        assertThat(run.machineIri()).isEmpty();
        assertThat(run.cause()).contains("IllegalStateException: boom");
    }

    @Test
    void listsATimerFailureByTheObjectPrefix() {
        UUID object = insertObject("tenant-1", TYPE);
        String timerKey = OutboxEntry.timerKey(new ObjectId(object), DRAFT, "expire");
        insertFailure(timerKey, "tenant-1", "TimerWorkflow", null, null, null, T0);

        RunRecord run = onlyRun(history.runs(SCOPE, typeQuery(FIRST_PAGE)));

        assertThat(run.id()).isEqualTo(timerKey);
        assertThat(run.outcome()).isEqualTo(RunOutcome.FAILED);
        assertThat(run.objectId()).contains(new ObjectId(object));
        assertThat(run.typeIri()).contains(TYPE);
    }

    @Test
    void listsATransitionFailureByMachineIriWhenItsObjectCannotBeResolved() {
        UUID unknown = UUID.randomUUID();
        insertFailure(unknown + ":0", "tenant-1", "TransitionActionWorkflow", MACHINE, DRAFT, "activate", T0);

        RunRecord run = onlyRun(history.runs(SCOPE, typeQuery(FIRST_PAGE)));

        assertThat(run.id()).isEqualTo(unknown + ":0");
        assertThat(run.outcome()).isEqualTo(RunOutcome.FAILED);
        assertThat(run.objectId()).contains(new ObjectId(unknown));
        assertThat(run.typeIri()).isEmpty();
        assertThat(run.machineIri()).contains(MACHINE);
        assertThat(run.transitionName()).contains("activate");
        assertThat(run.fromStateIri()).contains(DRAFT);

        RunQuery typeOnly =
                new RunQuery(TYPE, Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), FIRST_PAGE);
        assertThat(history.runs(SCOPE, typeOnly).totalItems()).isZero();
    }

    @Test
    void machineIriAloneDoesNotMatchAnotherMachine() {
        UUID invoice = insertObject("tenant-1", OTHER_TYPE);
        insertFired("tenant-1", invoice, OTHER_TYPE, OTHER_MACHINE, "send", DRAFT, ACTIVE, T0);
        insertFailure(
                UUID.randomUUID() + ":0", "tenant-1", "TransitionActionWorkflow", OTHER_MACHINE, DRAFT, "send", T0);

        assertThat(history.runs(SCOPE, typeQuery(FIRST_PAGE)).totalItems()).isZero();

        RunQuery invoiceQuery = new RunQuery(
                OTHER_TYPE, Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), FIRST_PAGE);
        assertThat(history.runs(SCOPE, invoiceQuery).totalItems()).isEqualTo(1L);
    }

    @Test
    void skipsAFailureWithNoObjectAndNoMachineMatch() {
        insertFailure("not-a-uuid:0", "tenant-1", "TransitionActionWorkflow", null, null, "activate", T0);
        insertFailure(UUID.randomUUID() + ":0", "tenant-1", "TransitionActionWorkflow", null, DRAFT, "activate", T0);

        assertThat(history.runs(SCOPE, typeQuery(FIRST_PAGE)).items()).isEmpty();
        RunQuery typeOnly =
                new RunQuery(TYPE, Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), FIRST_PAGE);
        assertThat(history.runs(SCOPE, typeOnly).items()).isEmpty();
    }

    @Test
    void isTenantScoped() {
        UUID object = insertObject("tenant-2", TYPE);
        UUID fired = insertFired("tenant-2", object, TYPE, MACHINE, "activate", DRAFT, ACTIVE, T0);
        insertFailure(
                fired + ":0", "tenant-2", "TransitionActionWorkflow", MACHINE, DRAFT, "activate", T0.plusSeconds(1));

        assertThat(history.runs(SCOPE, typeQuery(FIRST_PAGE)).totalItems()).isZero();
        assertThat(history.counts(SCOPE, TYPE, Optional.of(MACHINE), T0.minusSeconds(3600)))
                .isEmpty();
        assertThat(history.lastEntered(SCOPE, List.of(new ObjectId(object)), ACTIVE))
                .isEmpty();

        assertThat(history.runs(OTHER_SCOPE, typeQuery(FIRST_PAGE)).totalItems())
                .isEqualTo(2L);
        assertThat(history.lastEntered(OTHER_SCOPE, List.of(new ObjectId(object)), ACTIVE))
                .containsOnlyKeys(new ObjectId(object));
    }

    @Test
    void countsFiredAndFailedPerTransitionInTheWindow() {
        UUID object = insertObject("tenant-1", TYPE);
        Instant since = T0.plusSeconds(3600);
        insertFired("tenant-1", object, TYPE, MACHINE, "activate", DRAFT, ACTIVE, since.minusSeconds(60));
        insertFired("tenant-1", object, TYPE, MACHINE, "activate", DRAFT, ACTIVE, since.plusSeconds(60));
        insertFired("tenant-1", object, TYPE, MACHINE, "activate", ACTIVE, CLOSED, since.plusSeconds(120));
        insertFired("tenant-1", object, TYPE, MACHINE, "close", CLOSED, ACTIVE, since.plusSeconds(180));
        insertFailure(
                UUID.randomUUID() + ":0",
                "tenant-1",
                "TransitionActionWorkflow",
                MACHINE,
                DRAFT,
                "activate",
                since.plusSeconds(60));
        insertFailure(
                UUID.randomUUID() + ":0",
                "tenant-1",
                "TransitionActionWorkflow",
                MACHINE,
                DRAFT,
                "activate",
                since.minusSeconds(60));
        // A timer failure has no transition name, so it is skipped rather than counted.
        insertFailure(
                OutboxEntry.timerKey(new ObjectId(object), DRAFT, "expire"),
                "tenant-1",
                "TimerWorkflow",
                null,
                null,
                null,
                since.plusSeconds(60));

        List<RunCounts> counts = history.counts(SCOPE, TYPE, Optional.of(MACHINE), since);

        assertThat(counts).containsExactly(new RunCounts("activate", 2, 1), new RunCounts("close", 1, 0));
    }

    @Test
    void lastEnteredReturnsTheLatestFiredIntoTheStateAndSkipsOthers() {
        UUID a = insertObject("tenant-1", TYPE);
        UUID b = insertObject("tenant-1", TYPE);
        UUID c = insertObject("tenant-1", TYPE);
        insertFired("tenant-1", a, TYPE, MACHINE, "activate", DRAFT, ACTIVE, T0);
        insertFired("tenant-1", a, TYPE, MACHINE, "reactivate", CLOSED, ACTIVE, T0.plusSeconds(7200));
        insertFired("tenant-1", a, TYPE, MACHINE, "close", ACTIVE, CLOSED, T0.plusSeconds(10800));
        insertFired("tenant-1", b, TYPE, MACHINE, "activate", DRAFT, ACTIVE, T0.plusSeconds(3600));
        insertFired("tenant-1", c, TYPE, MACHINE, "close", DRAFT, CLOSED, T0);

        Map<ObjectId, Instant> entered =
                history.lastEntered(SCOPE, List.of(new ObjectId(a), new ObjectId(b), new ObjectId(c)), ACTIVE);

        assertThat(entered)
                .containsExactlyInAnyOrderEntriesOf(
                        Map.of(new ObjectId(a), T0.plusSeconds(7200), new ObjectId(b), T0.plusSeconds(3600)));
    }

    @Test
    void lastEnteredWithNoIdsReturnsAnEmptyMapWithoutAQuery() {
        // The data source points at a port nothing listens on: any query would fail, so an empty result
        // shows that no query ran.
        JdbcClient unreachable = JdbcClient.create(new SimpleDriverDataSource(
                new org.postgresql.Driver(), "jdbc:postgresql://127.0.0.1:1/unreachable", "unused", "unused"));

        assertThat(new PostgresAutomationHistory(unreachable).lastEntered(SCOPE, List.of(), ACTIVE))
                .isEmpty();
    }

    @Test
    void lastEnteredRejectsMoreThan500Ids() {
        List<ObjectId> ids = IntStream.range(0, 501)
                .mapToObj(i -> new ObjectId(UUID.randomUUID()))
                .toList();

        assertThatIllegalArgumentException().isThrownBy(() -> history.lastEntered(SCOPE, ids, ACTIVE));
        assertThat(history.lastEntered(SCOPE, ids.subList(0, 500), ACTIVE)).isEmpty();
    }

    private static RunQuery typeQuery(Page page) {
        return new RunQuery(TYPE, Optional.of(MACHINE), Optional.empty(), Optional.empty(), Optional.empty(), page);
    }

    private static List<String> ids(PageResult<RunRecord> result) {
        return result.items().stream().map(RunRecord::id).toList();
    }

    private static RunRecord onlyRun(PageResult<RunRecord> result) {
        assertThat(result.items()).hasSize(1);
        return result.items().get(0);
    }

    private static UUID insertObject(String tenantId, String typeIri) {
        UUID id = UUID.randomUUID();
        jdbcClient
                .sql("INSERT INTO sq_object (id, tenant_id, type_iri, state, deleted_at, version, props,"
                        + " created_at, created_by, updated_at, updated_by)"
                        + " VALUES (:id, :tenantId, :typeIri, :state, NULL, 1, CAST('{}' AS jsonb),"
                        + " now(), 'user-1', now(), 'user-1')")
                .param("id", id)
                .param("tenantId", tenantId)
                .param("typeIri", typeIri)
                .param("state", DRAFT)
                .update();
        return id;
    }

    private static UUID insertFired(
            String tenantId,
            UUID objectId,
            String typeIri,
            String machineIri,
            String transitionName,
            String fromState,
            String toState,
            Instant occurredAt) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("tenantId", tenantId);
        payload.put("principalId", "user-1");
        payload.put("transitionName", transitionName);
        payload.put("fromState", fromState);
        payload.put("toState", toState);
        payload.put("ontologyVersion", 1);
        payload.put("typeIri", typeIri);
        payload.put("machineIri", machineIri);
        return insertOutboxRow(tenantId, OutboxEntry.KIND_TRANSITION_FIRED, objectId, payload, occurredAt);
    }

    private static UUID insertOutboxRow(
            String tenantId, String kind, UUID objectId, Map<String, Object> fields, Instant occurredAt) {
        UUID id = UUID.randomUUID();
        Map<String, Object> payload = new HashMap<>(fields);
        payload.put("objectId", objectId.toString());
        jdbcClient
                .sql("INSERT INTO sq_outbox (id, tenant_id, object_id, kind, payload, occurred_at, attempts)"
                        + " VALUES (:id, :tenantId, :objectId, :kind, CAST(:payload AS jsonb), :occurredAt, 0)")
                .param("id", id)
                .param("tenantId", tenantId)
                .param("objectId", objectId)
                .param("kind", kind)
                .param("payload", OutboxPayloadJsonCodec.toJson(payload))
                .param("occurredAt", Timestamp.from(occurredAt))
                .update();
        return id;
    }

    private static void insertFailure(
            String workflowId,
            String tenantId,
            String workflowType,
            String machineIri,
            String fromState,
            String transitionName,
            Instant failedAt) {
        jdbcClient
                .sql("INSERT INTO sq_automation_failure (workflow_id, tenant_id, workflow_type, machine_iri,"
                        + " from_state, transition_name, cause, failed_at)"
                        + " VALUES (:workflowId, :tenantId, :workflowType, :machineIri, :fromState,"
                        + " :transitionName, 'IllegalStateException: boom', :failedAt)")
                .param("workflowId", workflowId)
                .param("tenantId", tenantId)
                .param("workflowType", workflowType)
                .param("machineIri", machineIri)
                .param("fromState", fromState)
                .param("transitionName", transitionName)
                .param("failedAt", Timestamp.from(failedAt))
                .update();
    }
}
