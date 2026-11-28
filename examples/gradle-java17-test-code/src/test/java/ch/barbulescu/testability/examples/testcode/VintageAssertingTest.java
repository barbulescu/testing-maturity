package ch.barbulescu.testability.examples.testcode;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** JUnit 4: an expected exception is a check too. */
public class VintageAssertingTest {

    private final Calculator calculator = new Calculator();

    @Test
    public void assertsTheResult() {
        assertEquals(2, calculator.divide(4, 2));
    }

    @Test(expected = ArithmeticException.class)
    public void expectsAnException() {
        calculator.divide(1, 0);
    }

    @Test
    public void callsWithoutChecking() {
        calculator.divide(4, 2);
    }
}
