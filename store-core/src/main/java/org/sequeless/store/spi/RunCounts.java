package org.sequeless.store.spi;

/**
 * The number of fired transitions and failed automation activities for one transition name over a
 * time window.
 *
 * @param transitionName the transition name; must not be blank
 * @param fired the number of fired transitions; must not be negative
 * @param failed the number of failed automation activities; must not be negative
 */
public record RunCounts(String transitionName, long fired, long failed) {

    public RunCounts {
        if (transitionName == null || transitionName.isBlank()) {
            throw new IllegalArgumentException("RunCounts transitionName must not be blank");
        }
        if (fired < 0) {
            throw new IllegalArgumentException("RunCounts fired must not be negative");
        }
        if (failed < 0) {
            throw new IllegalArgumentException("RunCounts failed must not be negative");
        }
    }
}
