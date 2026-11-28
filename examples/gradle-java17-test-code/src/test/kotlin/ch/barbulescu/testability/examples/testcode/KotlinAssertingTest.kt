package ch.barbulescu.testability.examples.testcode

import org.junit.jupiter.api.Assertions.assertAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** Kotlin compiles a lambda into a method of its own; its assertion still counts for the test. */
class KotlinAssertingTest {

    private val calculator = Calculator()

    @Test
    fun `asserts in a lambda`() {
        assertAll({ assertEquals(2, calculator.divide(4, 2)) })
    }

    @Test
    fun `calls without checking`() {
        calculator.divide(4, 2)
    }
}
