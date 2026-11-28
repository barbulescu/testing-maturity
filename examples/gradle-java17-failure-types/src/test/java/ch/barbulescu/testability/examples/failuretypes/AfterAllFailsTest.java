package ch.barbulescu.testability.examples.failuretypes;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

/** The test passes, then the class fails while cleaning up. */
class AfterAllFailsTest {

    @AfterAll
    static void cleanUp() {
        throw new UnsupportedOperationException("secret-after-all-message");
    }

    @Test
    void passes() {
    }
}
