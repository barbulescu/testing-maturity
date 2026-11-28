package ch.barbulescu.testability.examples.testcode;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** A helper in the test sources: an assertion made here counts for the test that calls it. */
final class Checks {

    private Checks() {
    }

    static void assertPositive(int value) {
        assertTrue(value > 0, "not positive");
    }
}
