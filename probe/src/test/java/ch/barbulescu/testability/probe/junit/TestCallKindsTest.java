package ch.barbulescu.testability.probe.junit;

import ch.barbulescu.testability.probe.core.ClassFileCalls;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Libraries that aren't on the probe's test classpath, by the names their calls have in bytecode. */
class TestCallKindsTest {

    @Test
    void assertionLibrariesAssert() {
        assertAsserts("org/assertj/core/api/Assertions", "assertThat");
        assertAsserts("com/google/common/truth/Truth", "assertThat");
        assertAsserts("kotlin/test/AssertionsKt", "assertEquals");
        assertAsserts("io/kotest/matchers/ShouldKt", "shouldBe");
        assertAsserts("org/junit/jupiter/api/AssertionsKt", "assertThrows");
        assertAsserts("junit/framework/TestCase", "assertEquals");
    }

    @Test
    void checksOfTestToolsAssert() {
        assertAsserts("org/springframework/test/web/servlet/ResultActions", "andExpect");
        assertAsserts("org/springframework/test/web/reactive/server/WebTestClient$ResponseSpec", "expectStatus");
        assertAsserts("io/restassured/response/ValidatableResponseOptions", "statusCode");
        assertAsserts("reactor/test/StepVerifier$LastStep", "verifyComplete");
        assertAsserts("org/awaitility/core/ConditionFactory", "untilAsserted");
        assertAsserts("com/tngtech/archunit/lang/ArchRule", "check");
        assertAsserts("io/mockk/MockKKt", "verify");
        assertAsserts("io/mockk/MockKKt", "coVerify");
        assertAsserts("org/mockito/BDDMockito$Then", "should");
    }

    @Test
    void callsThatOnlySetUpDoNotAssert() {
        assertKinds(0, "org/springframework/test/web/servlet/MockMvc", "perform");
        assertKinds(0, "org/mockito/Mockito", "when");
        assertKinds(0, "io/mockk/MockKKt", "every");
        assertKinds(0, "junit/framework/TestCase", "setUp");
        assertKinds(0, "org/junit/Assume", "assumeTrue");
    }

    @Test
    void sleepingAndWaitingForAConditionAreToldApart() {
        assertKinds(TestCallKinds.SLEEPS, "java/lang/Thread", "sleep");
        assertKinds(TestCallKinds.SLEEPS, "java/util/concurrent/TimeUnit", "sleep");
        assertKinds(0, "java/lang/Thread", "start");
        assertKinds(TestCallKinds.AWAITS, "org/awaitility/Awaitility", "await");
        assertKinds(TestCallKinds.AWAITS | TestCallKinds.ASSERTS, "org/awaitility/core/ConditionFactory", "until");
    }

    @Test
    void wireMockCallsUseWireMock() {
        assertKinds(TestCallKinds.USES_WIREMOCK, "com/github/tomakehurst/wiremock/client/WireMock", "stubFor");
        assertKinds(TestCallKinds.USES_WIREMOCK | TestCallKinds.ASSERTS, "com/github/tomakehurst/wiremock/client/WireMock", "verify");
        assertKinds(TestCallKinds.USES_WIREMOCK, "org/wiremock/spring/InjectWireMock", "value");
    }

    @Test
    void noMoreInteractionsPinsAndAsserts() {
        assertKinds(TestCallKinds.VERIFIES_NO_MORE_INTERACTIONS | TestCallKinds.ASSERTS,
                "org/mockito/Mockito", "verifyNoMoreInteractions");
        assertKinds(TestCallKinds.VERIFIES_NO_MORE_INTERACTIONS | TestCallKinds.ASSERTS,
                "org/mockito/kotlin/VerificationKt", "verifyNoInteractions");
    }

    private static void assertAsserts(String owner, String name) {
        assertTrue((TestCallKinds.of(new ClassFileCalls.Call(owner, name, "()V")) & TestCallKinds.ASSERTS) != 0,
                owner + "." + name);
    }

    private static void assertKinds(int expected, String owner, String name) {
        assertEquals(expected, TestCallKinds.of(new ClassFileCalls.Call(owner, name, "()V")), owner + "." + name);
    }
}
