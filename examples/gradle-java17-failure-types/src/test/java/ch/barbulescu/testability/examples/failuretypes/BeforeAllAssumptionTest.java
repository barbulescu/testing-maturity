package ch.barbulescu.testability.examples.failuretypes;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** An assumption that fails for the whole class aborts it, and with it both its tests. */
class BeforeAllAssumptionTest {

    @BeforeAll
    static void needsAnEnvironmentThatIsNotThere() {
        assumeTrue(System.getenv("NO_SUCH_VARIABLE") != null, "only where NO_SUCH_VARIABLE is set");
    }

    @Test
    void first() {
    }

    @Test
    void second() {
    }
}
