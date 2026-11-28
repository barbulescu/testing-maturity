package ch.barbulescu.testability.classifier;

/**
 * Something a report shows that is worth fixing, next to the level. Findings don't change the
 * level: they point at different problems, which one ladder can't rank against each other.
 * Like the levels and their thresholds, these are only examples of what can be read from a
 * report.
 */
public enum Finding {

    /** {@code spring.testDatabaseReplacedClasses}: Boot swapped the configured DataSource for an embedded one. */
    EMBEDDED_DATABASE("embedded-database"),
    /** {@code spring.embeddedKafkaClasses}: an in-process broker instead of the one production uses. */
    EMBEDDED_KAFKA("embedded-kafka"),
    /** {@code spring.transactionalTestClasses}: a rollback hides what only happens at commit. */
    ROLLED_BACK_TRANSACTIONS("rolled-back-transactions"),
    /** {@code spring.commitTestClasses}: test data stays behind for the tests after them. */
    COMMITTING_TESTS("committing-tests"),
    /** {@code spring.contextsLoaded}: each distinct test configuration costs a full context load. */
    MANY_CONTEXTS("many-contexts"),
    /** {@code spring.dirtiesContextClasses} and {@code dirtiesContextMethods}: contexts thrown away. */
    DIRTIES_CONTEXT("dirties-context"),
    /** {@code spring.mockBeanFields} per Spring test class: little real code under test for the cost of a context. */
    MANY_MOCK_BEANS("many-mock-beans"),
    /** {@code mocking.testsByMockCount}: tests that know too much about how the code is wired. */
    MANY_MOCKS("many-mocks"),
    /** {@code mocking.testsUsingStaticMocks}. */
    STATIC_MOCKS("static-mocks"),
    /** {@code mocking.testsUsingDeepStubs}. */
    DEEP_STUBS("deep-stubs"),
    /** {@code mocking.testsUsingLenientMocks}. */
    LENIENT_MOCKS("lenient-mocks"),
    /** {@code mocking.testsUsingSpies}. */
    SPIES("spies"),
    /** {@code onClasspath.powermock}: mocking statics, constructors and finals by rewriting classes. */
    POWERMOCK("powermock"),
    /** {@code mocking.testsVerifyingNoMoreInteractions}: tests that break on any new call. */
    PINNED_INTERACTIONS("pinned-interactions"),
    /** {@code tests.code.withoutAssertions}: tests that pass whatever the code returns. */
    NO_ASSERTIONS("no-assertions"),
    /** {@code tests.code.sleeping}: tests that wait a fixed time instead of for a condition. */
    SLEEPING_TESTS("sleeping-tests"),
    /** {@code tests.code.readingClock} and {@code unseededRandom}: inputs that change on every run. */
    NONDETERMINISTIC_INPUTS("nondeterministic-inputs"),
    /** {@code tests.fixedOrderClasses}: tests that likely depend on each other. */
    FIXED_ORDER("fixed-order"),
    /** {@code tests.byDuration}: tests that take over a second each. */
    SLOW_TESTS("slow-tests"),
    /** {@code tests.skipped}: disabled tests. */
    DISABLED_TESTS("disabled-tests"),
    /** {@code spring.junit4Classes} and {@code tests.byEngine.junit-vintage}. */
    JUNIT4("junit4"),
    /** {@code versions.springBoot} below 3. */
    OUTDATED_SPRING_BOOT("outdated-spring-boot"),
    /** {@code coverage.jacoco} is {@code false}. */
    COVERAGE_NOT_MEASURED("coverage-not-measured");

    private final String label;

    Finding(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
