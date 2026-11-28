package ch.barbulescu.testability.examples.failsafe;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** An integration test: Failsafe runs it after the jar is packaged, in a JVM of its own. */
class CalculatorIT {

    @Test
    void addsInThePackagedJar() {
        assertEquals(3, new Calculator().add(1, 2));
    }
}
