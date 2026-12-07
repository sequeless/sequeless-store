package org.sequeless.store.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.sequeless.kernel.values.ObjectId;
import org.sequeless.spi.object.Page;

class RunQueryTest {

    private static final String TYPE_IRI = "http://example.org/Project";
    private static final String MACHINE_IRI = "http://example.org/ProjectLifecycle";
    private static final Page PAGE = new Page(2, 50);

    @Test
    void rejectsBlankTypeIri() {
        assertThatIllegalArgumentException().isThrownBy(() -> query(" ", PAGE));
        assertThatIllegalArgumentException().isThrownBy(() -> query(null, PAGE));
    }

    @Test
    void rejectsNullOptionals() {
        assertThatNullPointerException()
                .isThrownBy(
                        () -> new RunQuery(TYPE_IRI, null, Optional.empty(), Optional.empty(), Optional.empty(), PAGE));
        assertThatNullPointerException()
                .isThrownBy(
                        () -> new RunQuery(TYPE_IRI, Optional.empty(), null, Optional.empty(), Optional.empty(), PAGE));
        assertThatNullPointerException()
                .isThrownBy(
                        () -> new RunQuery(TYPE_IRI, Optional.empty(), Optional.empty(), null, Optional.empty(), PAGE));
        assertThatNullPointerException()
                .isThrownBy(
                        () -> new RunQuery(TYPE_IRI, Optional.empty(), Optional.empty(), Optional.empty(), null, PAGE));
        assertThatNullPointerException().isThrownBy(() -> query(TYPE_IRI, null));
    }

    @Test
    void keepsThePage() {
        ObjectId objectId = new ObjectId(UUID.randomUUID());
        RunQuery query = new RunQuery(
                TYPE_IRI,
                Optional.of(MACHINE_IRI),
                Optional.of(objectId),
                Optional.of("activate"),
                Optional.of(RunOutcome.FAILED),
                PAGE);

        assertThat(query.page()).isEqualTo(PAGE);
        assertThat(query.typeIri()).isEqualTo(TYPE_IRI);
        assertThat(query.machineIri()).contains(MACHINE_IRI);
        assertThat(query.objectId()).contains(objectId);
        assertThat(query.transitionName()).contains("activate");
        assertThat(query.outcome()).contains(RunOutcome.FAILED);
    }

    private static RunQuery query(String typeIri, Page page) {
        return new RunQuery(typeIri, Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), page);
    }
}
