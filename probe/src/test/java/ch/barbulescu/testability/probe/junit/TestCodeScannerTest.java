package ch.barbulescu.testability.probe.junit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.BDDMockito;
import org.mockito.InOrder;
import org.mockito.Mockito;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The fixtures are only read, never run: their methods carry no {@code @Test}, so no engine
 * picks them up, and their lifecycle methods never run either.
 */
class TestCodeScannerTest {

    private final TestCodeScanner scanner = new TestCodeScanner();

    @SuppressWarnings("unused")
    static class DirectCallsFixture {
        Runnable mock;
        InOrder inOrder;

        void verifiesOnly() {
            Mockito.verify(mock).run();
        }

        void noMoreInteractions() {
            Mockito.verifyNoMoreInteractions(mock);
        }

        void noInteractions() {
            Mockito.verifyNoInteractions(mock);
        }

        void inOrderNoMoreInteractions() {
            inOrder.verifyNoMoreInteractions();
        }

        void bddNoMoreInteractions() {
            BDDMockito.then(mock).shouldHaveNoMoreInteractions();
        }

        void throughHelper() {
            checkMocks();
        }

        void throughStaticHelper() {
            checkMocksOf(mock);
        }

        void inLambda() {
            Runnable later = () -> Mockito.verifyNoInteractions(mock);
            later.run();
        }

        void recursesWithoutPinning(int depth) {
            if (depth > 0) {
                recursesWithoutPinning(depth - 1);
            }
        }

        private void checkMocks() {
            Mockito.verifyNoMoreInteractions(mock);
        }

        private static void checkMocksOf(Object mock) {
            Mockito.verifyNoMoreInteractions(mock);
        }
    }

    @SuppressWarnings("unused")
    static class AfterEachFixture {
        Runnable mock;

        void anyTest() {
        }

        @AfterEach
        void tearDown() {
            Mockito.verifyNoMoreInteractions(mock);
        }
    }

    @SuppressWarnings("unused")
    static class BeforeEachOnlyVerifiesFixture {
        Runnable mock;

        void anyTest() {
        }

        @BeforeEach
        void setUp() {
            Mockito.verify(mock).run();
        }
    }

    @SuppressWarnings("unused")
    static class JUnit4AfterFixture {
        Runnable mock;

        public void anyTest() {
        }

        @org.junit.After
        public void tearDown() {
            Mockito.verifyNoInteractions(mock);
        }
    }

    @SuppressWarnings("unused")
    static class BaseFixture {
        Runnable mock;

        @AfterEach
        void tearDown() {
            check();
        }

        void check() {
        }
    }

    @SuppressWarnings("unused")
    static class OverridingFixture extends BaseFixture {
        void anyTest() {
        }

        @Override
        void check() {
            Mockito.verifyNoMoreInteractions(mock);
        }
    }

    @SuppressWarnings("unused")
    static class EnclosingFixture {
        Runnable mock;

        @AfterEach
        void tearDown() {
            Mockito.verifyNoMoreInteractions(mock);
        }

        // Like a @Nested class, which would make Jupiter run the fixture.
        class Inner {
            void anyTest() {
            }
        }

        static class StaticNested {
            void anyTest() {
            }
        }
    }

    @Test
    void verifyAloneDoesNotPinInteractions() {
        assertFalse(scans(DirectCallsFixture.class, "verifiesOnly"));
        assertFalse(scans(BeforeEachOnlyVerifiesFixture.class, "anyTest"));
    }

    @Test
    void everyFormOfNoMoreInteractionsIsFound() {
        assertTrue(scans(DirectCallsFixture.class, "noMoreInteractions"));
        assertTrue(scans(DirectCallsFixture.class, "noInteractions"));
        assertTrue(scans(DirectCallsFixture.class, "inOrderNoMoreInteractions"));
        assertTrue(scans(DirectCallsFixture.class, "bddNoMoreInteractions"));
    }

    @Test
    void callsAreFollowedIntoHelpersAndLambdasOfTheClass() {
        assertTrue(scans(DirectCallsFixture.class, "throughHelper"));
        assertTrue(scans(DirectCallsFixture.class, "throughStaticHelper"));
        assertTrue(scans(DirectCallsFixture.class, "inLambda"));
    }

    @Test
    void recursionEnds() {
        assertFalse(scans(DirectCallsFixture.class, "recursesWithoutPinning"));
    }

    @Test
    void lifecycleMethodsCountForEveryTest() {
        assertTrue(scans(AfterEachFixture.class, "anyTest"));
        assertTrue(scans(JUnit4AfterFixture.class, "anyTest"));
    }

    @Test
    void aBaseClassCallIsResolvedOnTheTestClass() {
        assertTrue(scans(OverridingFixture.class, "anyTest"));
    }

    @Test
    void anEnclosingClassCountsForANestedClassOnly() {
        assertTrue(scans(EnclosingFixture.Inner.class, "anyTest"));
        assertFalse(scans(EnclosingFixture.StaticNested.class, "anyTest"));
    }

    @SuppressWarnings({"unused", "ConstantValue"})
    static class AssertionsFixture {
        Runnable mock;
        int value = 1;

        void noCheck() {
            Integer.parseInt("1");
        }

        void callsALibraryThatChecksNothing() {
            java.util.Objects.requireNonNull(mock);
        }

        void jupiter() {
            org.junit.jupiter.api.Assertions.assertEquals(1, value);
        }

        void jupiterThrows() {
            org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> {
                throw new IllegalStateException();
            });
        }

        void inLambda() {
            org.junit.jupiter.api.Assertions.assertAll(() -> org.junit.jupiter.api.Assertions.assertTrue(value > 0));
        }

        void junit4() {
            org.junit.Assert.assertTrue(value > 0);
        }

        void hamcrest() {
            org.hamcrest.MatcherAssert.assertThat(value, org.hamcrest.CoreMatchers.is(1));
        }

        void javaAssert() {
            assert value > 0;
        }

        void mockitoVerify() {
            Mockito.verify(mock).run();
        }

        void throughHelperClass() {
            TestCodeScannerHelpers.checkPositive(value);
        }

        void throughHelperClassThatChecksNothing() {
            TestCodeScannerHelpers.log(value);
        }

        void inAnonymousClass() {
            new Runnable() {
                @Override
                public void run() {
                    org.junit.jupiter.api.Assertions.assertTrue(value > 0);
                }
            }.run();
        }

        @org.junit.Test(expected = IllegalStateException.class)
        public void junit4ExpectedException() {
            throw new IllegalStateException();
        }

        @org.junit.Test
        public void junit4WithoutExpectedException() {
        }
    }

    @SuppressWarnings("unused")
    static class SleepingFixture {
        void sleeps() throws InterruptedException {
            Thread.sleep(1);
        }

        void sleepsInAHelper() throws InterruptedException {
            pause();
        }

        void doesNotSleep() {
        }

        private void pause() throws InterruptedException {
            java.util.concurrent.TimeUnit.MILLISECONDS.sleep(1);
        }
    }

    @Test
    void sleepingIsFoundAlsoInHelpers() {
        assertTrue((kindsOf(SleepingFixture.class, "sleeps") & TestCallKinds.SLEEPS) != 0);
        assertTrue((kindsOf(SleepingFixture.class, "sleepsInAHelper") & TestCallKinds.SLEEPS) != 0);
        assertEquals(0, kindsOf(SleepingFixture.class, "doesNotSleep") & TestCallKinds.SLEEPS);
    }

    @Test
    void aTestWithoutAnyCheckDoesNotAssert() {
        assertFalse(asserts(AssertionsFixture.class, "noCheck"));
        assertFalse(asserts(AssertionsFixture.class, "callsALibraryThatChecksNothing"));
        assertFalse(asserts(AssertionsFixture.class, "throughHelperClassThatChecksNothing"));
        assertFalse(asserts(AssertionsFixture.class, "junit4WithoutExpectedException"));
    }

    @Test
    void assertionsOfEveryKindAreFound() {
        assertTrue(asserts(AssertionsFixture.class, "jupiter"));
        assertTrue(asserts(AssertionsFixture.class, "jupiterThrows"));
        assertTrue(asserts(AssertionsFixture.class, "junit4"));
        assertTrue(asserts(AssertionsFixture.class, "hamcrest"));
        assertTrue(asserts(AssertionsFixture.class, "javaAssert"));
        assertTrue(asserts(AssertionsFixture.class, "mockitoVerify"));
        assertTrue(asserts(AssertionsFixture.class, "junit4ExpectedException"));
    }

    @Test
    void assertionsAreFoundInLambdasHelperClassesAndAnonymousClasses() {
        assertTrue(asserts(AssertionsFixture.class, "inLambda"));
        assertTrue(asserts(AssertionsFixture.class, "throughHelperClass"));
        assertTrue(asserts(AssertionsFixture.class, "inAnonymousClass"));
    }

    @Test
    void pinningIsAlsoAnAssertion() {
        assertTrue(asserts(DirectCallsFixture.class, "noMoreInteractions"));
    }

    @Test
    void aMethodWithoutReadableBytecodeIsNotScanned() throws NoSuchMethodException {
        assertEquals(TestCodeScanner.NOT_SCANNED, scanner.kindsOf(String.class, String.class.getMethod("length")));
    }

    @Test
    void descriptorsMatchTheBytecode() throws NoSuchMethodException {
        assertEquals("(I)V", TestCodeScanner.descriptorOf(
                DirectCallsFixture.class.getDeclaredMethod("recursesWithoutPinning", int.class)));
        assertEquals("([Ljava/lang/String;JZ)[[D", TestCodeScanner.descriptorOf(
                Signatures.class.getDeclaredMethod("mixed", String[].class, long.class, boolean.class)));
    }

    @SuppressWarnings("unused")
    static class Signatures {
        double[][] mixed(String[] names, long count, boolean flag) {
            return null;
        }
    }

    private boolean scans(Class<?> testClass, String methodName) {
        return (kindsOf(testClass, methodName) & TestCallKinds.VERIFIES_NO_MORE_INTERACTIONS) != 0;
    }

    private boolean asserts(Class<?> testClass, String methodName) {
        int kinds = kindsOf(testClass, methodName);
        assertNotEquals(TestCodeScanner.NOT_SCANNED, kinds, methodName + " must be readable");
        return (kinds & TestCallKinds.ASSERTS) != 0;
    }

    private int kindsOf(Class<?> testClass, String methodName) {
        for (Method method : testClass.getDeclaredMethods()) {
            if (method.getName().equals(methodName)) {
                return scanner.kindsOf(testClass, method);
            }
        }
        throw new AssertionError("no method " + methodName + " in " + testClass);
    }
}

/** A helper in the test sources, outside the test class: the scan follows calls into it. */
final class TestCodeScannerHelpers {

    private TestCodeScannerHelpers() {
    }

    static void checkPositive(int value) {
        org.junit.jupiter.api.Assertions.assertTrue(value > 0);
    }

    static void log(int value) {
        String.valueOf(value);
    }
}
