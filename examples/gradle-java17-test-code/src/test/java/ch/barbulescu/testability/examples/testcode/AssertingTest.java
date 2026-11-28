package ch.barbulescu.testability.examples.testcode;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** Every test checks something, each in another way. */
class AssertingTest {

    private final Calculator calculator = new Calculator();

    @Test
    void jupiterAssertion() {
        assertEquals(2, calculator.divide(4, 2));
    }

    @Test
    void assertJ() {
        assertThat(calculator.divide(9, 3)).isEqualTo(3);
    }

    @Test
    void throughAHelper() {
        Checks.assertPositive(calculator.divide(4, 2));
    }

    @Test
    void expectsAnException() {
        assertThrows(ArithmeticException.class, () -> calculator.divide(1, 0));
    }

    @Test
    void verifiesACall() {
        Runnable callback = mock(Runnable.class);
        callback.run();
        verify(callback).run();
    }
}
