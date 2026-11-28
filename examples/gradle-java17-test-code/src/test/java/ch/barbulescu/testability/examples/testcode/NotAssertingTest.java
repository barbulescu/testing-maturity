package ch.barbulescu.testability.examples.testcode;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Tests that pass whatever the code returns: they only fail if it throws. */
class NotAssertingTest {

    private final Calculator calculator = new Calculator();

    @Test
    void callsWithoutChecking() {
        calculator.divide(4, 2);
    }

    @Test
    void contextLoads() {
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void runsEveryInputWithoutChecking(int divisor) {
        calculator.divide(6, divisor);
    }
}
