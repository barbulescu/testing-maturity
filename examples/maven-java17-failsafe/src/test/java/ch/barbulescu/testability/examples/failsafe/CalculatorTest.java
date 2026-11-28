package ch.barbulescu.testability.examples.failsafe;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A unit test: Surefire runs it in the test phase. */
class CalculatorTest {

    @Test
    void adds() {
        assertEquals(3, new Calculator().add(1, 2));
    }

    @Test
    void addsNegatives() {
        assertEquals(-3, new Calculator().add(-1, -2));
    }
}
