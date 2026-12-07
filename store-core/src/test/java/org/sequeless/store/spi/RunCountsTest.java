package org.sequeless.store.spi;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class RunCountsTest {

    @Test
    void rejectsNegativeCounts() {
        assertThatIllegalArgumentException().isThrownBy(() -> new RunCounts("activate", -1, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new RunCounts("activate", 0, -1));
    }

    @Test
    void rejectsBlankTransitionName() {
        assertThatIllegalArgumentException().isThrownBy(() -> new RunCounts(" ", 1, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new RunCounts(null, 1, 0));
    }
}
