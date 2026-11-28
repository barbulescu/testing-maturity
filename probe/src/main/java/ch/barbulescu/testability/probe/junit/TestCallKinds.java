package ch.barbulescu.testability.probe.junit;

import ch.barbulescu.testability.probe.core.ClassFileCalls;

/**
 * What one call in a test's bytecode says about the test, as flags. Matched by the internal
 * name of the class that declares the method ({@code org/assertj/...}) and the method's
 * name, so the probe needs none of these libraries.
 */
final class TestCallKinds {

    /** {@code verifyNoMoreInteractions} and its forms: the test pins every call on its mocks. */
    static final int VERIFIES_NO_MORE_INTERACTIONS = 1;
    /** An assertion, a verification, or anything else that fails the test when a check fails. */
    static final int ASSERTS = 1 << 1;
    /** {@code Thread.sleep} or {@code TimeUnit.sleep}: waiting a fixed time instead of for a condition. */
    static final int SLEEPS = 1 << 2;
    /** Awaitility: waiting for a condition. */
    static final int AWAITS = 1 << 3;
    /** WireMock: stubbing, verifying or starting a server, under its old and new package names. */
    static final int USES_WIREMOCK = 1 << 4;

    /** A class (or package, with a trailing slash) and a method name prefix; null matches every method. */
    private static final class Rule {
        final String owner;
        final String namePrefix;

        Rule(String owner, String namePrefix) {
            this.owner = owner;
            this.namePrefix = namePrefix;
        }

        boolean matches(ClassFileCalls.Call call) {
            return call.owner.startsWith(owner) && (namePrefix == null || call.name.startsWith(namePrefix));
        }
    }

    private static final String[] NO_MORE_INTERACTIONS_NAMES = {
            "verifyNoMoreInteractions", "verifyNoInteractions", "verifyZeroInteractions",
            "shouldHaveNoMoreInteractions", "shouldHaveNoInteractions", "shouldHaveZeroInteractions"};
    // Mockito, BDDMockito, InOrder, BDDMockito.Then, and mockito-kotlin before and after it moved.
    private static final String[] MOCKITO_OWNERS = {"org/mockito/", "com/nhaarman/mockitokotlin2/"};

    private static final Rule[] ASSERTIONS = {
            // JUnit: Jupiter (and its Kotlin extensions), JUnit 4, JUnit 3, and JUnit 4's rules that check.
            new Rule("org/junit/jupiter/api/Assertions", null),
            new Rule("org/junit/Assert", null),
            new Rule("junit/framework/Assert", null),
            new Rule("junit/framework/TestCase", "assert"),
            new Rule("junit/framework/TestCase", "fail"),
            new Rule("org/junit/rules/ExpectedException", "expect"),
            new Rule("org/junit/rules/ErrorCollector", "check"),
            // Assertion libraries.
            new Rule("org/assertj/", null),
            new Rule("org/hamcrest/MatcherAssert", null),
            new Rule("org/hamcrest/junit/MatcherAssert", null),
            new Rule("com/google/common/truth/", null),
            new Rule("kotlin/test/", null),
            new Rule("io/kotest/assertions/", null),
            new Rule("io/kotest/matchers/", null),
            new Rule("strikt/api/", null),
            new Rule("org/skyscreamer/jsonassert/", null),
            new Rule("net/javacrumbs/jsonunit/", null),
            new Rule("org/xmlunit/assertj", null),
            new Rule("org/xmlunit/matchers/", null),
            new Rule("org/approvaltests/", null),
            new Rule("org/springframework/test/util/AssertionErrors", null),
            // Checks that come with a test tool: MockMvc's andExpect, WebTestClient's expect...,
            // MockRestServiceServer.verify, REST Assured's then(), Reactor's StepVerifier,
            // Awaitility's until..., an ArchUnit rule's check, WireMock's verify.
            new Rule("org/springframework/test/web/", "andExpect"),
            new Rule("org/springframework/test/web/", "expect"),
            new Rule("org/springframework/test/web/client/MockRestServiceServer", "verify"),
            new Rule("io/restassured/response/Validatable", null),
            new Rule("reactor/test/StepVerifier", null),
            new Rule("org/awaitility/", "until"),
            new Rule("com/tngtech/archunit/lang/", "check"),
            new Rule("com/github/tomakehurst/wiremock/", "verify"),
            // Mock verifications: Mockito (also through BDD's then(mock).should()), mockito-kotlin, MockK.
            new Rule("org/mockito/", "verify"),
            new Rule("org/mockito/BDDMockito$Then", "should"),
            new Rule("org/mockito/kotlin/", "verify"),
            new Rule("com/nhaarman/mockitokotlin2/", "verify"),
            new Rule("io/mockk/", "verify"),
            new Rule("io/mockk/", "coVerify"),
            new Rule("io/mockk/", "confirmVerified"),
            // A plain Java assert, or a test that throws one itself.
            new Rule("java/lang/AssertionError", "<init>"),
            new Rule("org/opentest4j/AssertionFailedError", "<init>"),
    };

    private static final Rule[] SLEEPS_RULES = {
            new Rule("java/lang/Thread", "sleep"),
            new Rule("java/util/concurrent/TimeUnit", "sleep"),
    };

    private TestCallKinds() {
    }

    static int of(ClassFileCalls.Call call) {
        int kinds = 0;
        if (isNoMoreInteractionsCall(call)) {
            kinds |= VERIFIES_NO_MORE_INTERACTIONS | ASSERTS;
        }
        if (matchesAny(ASSERTIONS, call)) {
            kinds |= ASSERTS;
        }
        if (matchesAny(SLEEPS_RULES, call)) {
            kinds |= SLEEPS;
        }
        if (call.owner.startsWith("org/awaitility/")) {
            kinds |= AWAITS;
        }
        if (call.owner.startsWith("com/github/tomakehurst/wiremock/") || call.owner.startsWith("org/wiremock/")) {
            kinds |= USES_WIREMOCK;
        }
        return kinds;
    }

    private static boolean isNoMoreInteractionsCall(ClassFileCalls.Call call) {
        for (String name : NO_MORE_INTERACTIONS_NAMES) {
            if (name.equals(call.name)) {
                for (String owner : MOCKITO_OWNERS) {
                    if (call.owner.startsWith(owner)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean matchesAny(Rule[] rules, ClassFileCalls.Call call) {
        for (Rule rule : rules) {
            if (rule.matches(call)) {
                return true;
            }
        }
        return false;
    }
}
