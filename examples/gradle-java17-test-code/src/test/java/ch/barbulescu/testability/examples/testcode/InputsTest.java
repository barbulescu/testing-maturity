package ch.barbulescu.testability.examples.testcode;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Two tests read inputs that change on every run, two get the same ones every time. */
class InputsTest {

    private final Calculator calculator = new Calculator();

    @Test
    void readsTheSystemClock() {
        int dayOfMonth = LocalDate.now().getDayOfMonth();
        assertEquals(1, calculator.divide(dayOfMonth, dayOfMonth));
    }

    @Test
    void usesAFixedClock() {
        Clock clock = Clock.fixed(Instant.parse("2026-01-02T00:00:00Z"), ZoneOffset.UTC);
        assertEquals(2, LocalDate.now(clock).getDayOfMonth());
    }

    @Test
    void usesUnseededRandomness() {
        int divisor = new Random().nextInt(9) + 1;
        assertTrue(calculator.divide(divisor * 3, divisor) == 3, UUID.randomUUID().toString());
    }

    @Test
    void usesASeededRandom() {
        int divisor = new Random(42).nextInt(9) + 1;
        assertEquals(3, calculator.divide(divisor * 3, divisor));
    }
}
