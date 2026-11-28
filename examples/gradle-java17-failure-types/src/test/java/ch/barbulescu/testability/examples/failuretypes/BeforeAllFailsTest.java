package ch.barbulescu.testability.examples.failuretypes;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The class fails before any of its tests start, so JUnit reports no events for them: they
 * are neither failed nor skipped, only not run.
 */
class BeforeAllFailsTest {

    @BeforeAll
    static void startSomethingThatIsNotThere() {
        throw new IllegalStateException("secret-before-all-message");
    }

    @Test
    void first() {
    }

    @Test
    void second() {
    }
}
