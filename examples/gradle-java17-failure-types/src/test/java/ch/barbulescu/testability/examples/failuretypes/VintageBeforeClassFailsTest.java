package ch.barbulescu.testability.examples.failuretypes;

import org.junit.BeforeClass;
import org.junit.Test;

/** JUnit 4's counterpart of a failing @BeforeAll. */
public class VintageBeforeClassFailsTest {

    @BeforeClass
    public static void startSomethingThatIsNotThere() {
        throw new IllegalStateException("secret-before-class-message");
    }

    @Test
    public void neverRuns() {
    }
}
