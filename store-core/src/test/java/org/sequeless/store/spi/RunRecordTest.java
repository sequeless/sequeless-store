package org.sequeless.store.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.sequeless.kernel.values.ObjectId;

class RunRecordTest {

    private static final Instant OCCURRED_AT = Instant.parse("2026-12-01T10:00:00Z");
    private static final ObjectId OBJECT_ID = new ObjectId(UUID.fromString("0f8fad5b-d9cb-469f-a165-705e4b1c5b01"));
    private static final String TYPE_IRI = "http://example.org/Project";
    private static final String MACHINE_IRI = "http://example.org/ProjectLifecycle";
    private static final String FROM_IRI = "http://example.org/Draft";
    private static final String TO_IRI = "http://example.org/Active";

    @Test
    void rejectsBlankId() {
        assertThatIllegalArgumentException().isThrownBy(() -> fired(" "));
        assertThatIllegalArgumentException().isThrownBy(() -> fired(null));
    }

    @Test
    void causeOnlyForFailed() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new RunRecord(
                        "evt-1",
                        OCCURRED_AT,
                        RunOutcome.FIRED,
                        Optional.of("activate"),
                        Optional.of(OBJECT_ID),
                        Optional.of(TYPE_IRI),
                        Optional.of(MACHINE_IRI),
                        Optional.of(FROM_IRI),
                        Optional.of(TO_IRI),
                        Optional.of("user-1"),
                        Optional.of("IllegalStateException: boom")));

        RunRecord failed = new RunRecord(
                "evt-2",
                OCCURRED_AT,
                RunOutcome.FAILED,
                Optional.of("activate"),
                Optional.of(OBJECT_ID),
                Optional.of(TYPE_IRI),
                Optional.of(MACHINE_IRI),
                Optional.of(FROM_IRI),
                Optional.empty(),
                Optional.empty(),
                Optional.of("IllegalStateException: boom"));
        assertThat(failed.cause()).contains("IllegalStateException: boom");
    }

    @Test
    void keepsAllFields() {
        RunRecord record = new RunRecord(
                "evt-1",
                OCCURRED_AT,
                RunOutcome.FIRED,
                Optional.of("activate"),
                Optional.of(OBJECT_ID),
                Optional.of(TYPE_IRI),
                Optional.of(MACHINE_IRI),
                Optional.of(FROM_IRI),
                Optional.of(TO_IRI),
                Optional.of("user-1"),
                Optional.empty());

        assertThat(record.id()).isEqualTo("evt-1");
        assertThat(record.occurredAt()).isEqualTo(OCCURRED_AT);
        assertThat(record.outcome()).isEqualTo(RunOutcome.FIRED);
        assertThat(record.transitionName()).contains("activate");
        assertThat(record.objectId()).contains(OBJECT_ID);
        assertThat(record.typeIri()).contains(TYPE_IRI);
        assertThat(record.machineIri()).contains(MACHINE_IRI);
        assertThat(record.fromStateIri()).contains(FROM_IRI);
        assertThat(record.toStateIri()).contains(TO_IRI);
        assertThat(record.principalId()).contains("user-1");
        assertThat(record.cause()).isEmpty();
    }

    private static RunRecord fired(String id) {
        return new RunRecord(
                id,
                OCCURRED_AT,
                RunOutcome.FIRED,
                Optional.of("activate"),
                Optional.of(OBJECT_ID),
                Optional.of(TYPE_IRI),
                Optional.of(MACHINE_IRI),
                Optional.of(FROM_IRI),
                Optional.of(TO_IRI),
                Optional.of("user-1"),
                Optional.empty());
    }
}
