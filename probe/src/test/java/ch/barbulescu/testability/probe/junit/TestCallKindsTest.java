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
        assertAsserts("org/easymock/EasyMock", "verify");
        assertAsserts("mockit/Verifications", "<init>");
    }

    @Test
    void callsThatOnlySetUpDoNotAssert() {
        assertKinds(0, "org/springframework/test/web/servlet/MockMvc", "perform");
        // Sets up what the server expects; its verify() is the check.
        assertKinds(0, "org/springframework/test/web/client/MockRestServiceServer", "expect");
        assertAsserts("org/springframework/test/web/client/MockRestServiceServer", "verify");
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
    void theSystemClockIsReadButAGivenClockIsNot() {
        assertCall(TestCallKinds.READS_CLOCK, "java/time/LocalDate", "now", "()Ljava/time/LocalDate;");
        assertCall(TestCallKinds.READS_CLOCK, "java/time/Instant", "now", "()Ljava/time/Instant;");
        assertCall(TestCallKinds.READS_CLOCK, "java/time/ZonedDateTime", "now", "(Ljava/time/ZoneId;)Ljava/time/ZonedDateTime;");
        assertCall(TestCallKinds.READS_CLOCK, "java/lang/System", "currentTimeMillis", "()J");
        assertCall(TestCallKinds.READS_CLOCK, "java/util/Date", "<init>", "()V");
        assertCall(TestCallKinds.READS_CLOCK, "java/time/Clock", "systemUTC", "()Ljava/time/Clock;");
        assertCall(0, "java/time/LocalDate", "now", "(Ljava/time/Clock;)Ljava/time/LocalDate;");
        assertCall(0, "java/time/Clock", "fixed", "(Ljava/time/Instant;Ljava/time/ZoneId;)Ljava/time/Clock;");
        assertCall(0, "java/util/Date", "<init>", "(J)V");
        assertCall(0, "java/lang/System", "nanoTime", "()J");
    }

    @Test
    void randomnessWithoutASeedIsUnseeded() {
        assertCall(TestCallKinds.UNSEEDED_RANDOM, "java/util/Random", "<init>", "()V");
        assertCall(TestCallKinds.UNSEEDED_RANDOM, "java/lang/Math", "random", "()D");
        assertCall(TestCallKinds.UNSEEDED_RANDOM, "java/util/UUID", "randomUUID", "()Ljava/util/UUID;");
        assertCall(TestCallKinds.UNSEEDED_RANDOM, "java/util/Collections", "shuffle", "(Ljava/util/List;)V");
        assertCall(TestCallKinds.UNSEEDED_RANDOM, "kotlin/random/Random$Default", "nextInt", "()I");
        assertCall(0, "java/util/Random", "<init>", "(J)V");
        assertCall(0, "java/util/Collections", "shuffle", "(Ljava/util/List;Ljava/util/Random;)V");
        assertCall(0, "java/util/UUID", "fromString", "(Ljava/lang/String;)Ljava/util/UUID;");
        assertCall(TestCallKinds.UNSEEDED_RANDOM, "kotlin/collections/CollectionsKt", "shuffled",
                "(Ljava/lang/Iterable;)Ljava/util/List;");
        assertCall(0, "kotlin/collections/CollectionsKt", "shuffled",
                "(Ljava/lang/Iterable;Lkotlin/random/Random;)Ljava/util/List;");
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

    private static void assertCall(int expected, String owner, String name, String descriptor) {
        assertEquals(expected, TestCallKinds.of(new ClassFileCalls.Call(owner, name, descriptor)),
                owner + "." + name + descriptor);
    }

    private static void assertKinds(int expected, String owner, String name) {
        assertEquals(expected, TestCallKinds.of(new ClassFileCalls.Call(owner, name, "()V")), owner + "." + name);
    }
}
