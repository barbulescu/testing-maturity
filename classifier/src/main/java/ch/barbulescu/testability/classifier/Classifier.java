package ch.barbulescu.testability.classifier;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A REFERENCE implementation only. The whole point of keeping level rules
 * out of the probe itself (see the probe's own package docs) is that an
 * organization can swap this for its own - these specific thresholds are
 * illustrative, not canonical. It looks at one report, or at all the
 * reports of one module; it has nothing to say about the (probe-invisible)
 * denominator of modules that never produced a report at all - that
 * comparison has to happen one level up, against a service list.
 */
public final class Classifier {

    // Example thresholds for the findings.
    static final int MANY_CONTEXTS = 4;
    static final int MANY_MOCK_BEANS_PER_CLASS = 3;
    static final int OLDEST_CURRENT_SPRING_BOOT = 3;

    private Classifier() {
    }

    /**
     * Whether the report comes from one of PIT's minion JVMs. Those run the tests against
     * mutated code, so their failed tests are killed mutants, not broken tests: such a report
     * shows that the module runs mutation testing and says nothing about its level.
     * {@link #classify} doesn't tell these apart, so callers check first.
     */
    public static boolean isMutationRun(JsonNode report) {
        return report != null && "PITEST".equals(report.path("runner").asText(null));
    }

    public static Level classify(JsonNode report) {
        if (report == null) {
            return Level.NO_VISIBILITY;
        }

        JsonNode tests = report.get("tests");
        if (tests == null) {
            return Level.NO_VISIBILITY;
        }

        int succeeded = tests.path("succeeded").asInt(0);
        int failed = tests.path("failed").asInt(0);
        int skipped = tests.path("skipped").asInt(0);
        int aborted = tests.path("aborted").asInt(0);
        if (succeeded + failed + skipped + aborted == 0) {
            return Level.NO_VISIBILITY;
        }

        boolean probeHadErrors = report.path("probeErrors").size() > 0;
        // A flaky test that passed in the end isn't a clean pass either. Retrying extensions
        // report the attempts that failed as aborted, so "failed" alone may not show it.
        boolean flaky = tests.path("flakyTests").asInt(0) > 0;
        // A retrying test that passed on its first attempt this time hides flakiness all the same.
        boolean retrying = tests.path("retryingTestMethods").asInt(0) > 0;
        // A class that failed in @BeforeAll leaves its tests out of every count, so "failed" alone
        // may not show it.
        boolean failedContainers = tests.path("failedContainers").path("count").asInt(0) > 0;
        // succeeded == 0 also lands here: if everything ran was skipped, that's not a
        // clean pass, it's a module that didn't really get exercised.
        if (failed > 0 || failedContainers || flaky || retrying || probeHadErrors || succeeded == 0) {
            return Level.TESTS_RUN;
        }

        if (!isIntegrationAware(report)) {
            return Level.TESTS_PASS_CLEANLY;
        }

        if (!isProductionLike(report)) {
            return Level.INTEGRATION_AWARE;
        }

        return Level.PRODUCTION_LIKE;
    }

    /**
     * The level of a module from all its reports: the build's own reports are merged (see
     * {@link Reports#merge}) and classified, and a module at level 4 with at least one PIT
     * minion report reaches level 5. A single report never gets there, since a minion writes
     * a report of its own. A module with only minion reports has no report of its build's
     * tests, so it's {@link Level#NO_VISIBILITY}.
     */
    public static Level classifyModule(List<JsonNode> reports) {
        List<JsonNode> testRuns = testRuns(reports);
        if (testRuns.isEmpty()) {
            return Level.NO_VISIBILITY;
        }
        Level level = classify(Reports.merge(testRuns));
        if (level == Level.PRODUCTION_LIKE && testRuns.size() < reports.size()) {
            return Level.MUTATION_VERIFIED;
        }
        return level;
    }

    /** The reports of a build's own test JVMs, without PIT minions' reports. */
    public static List<JsonNode> testRuns(List<JsonNode> reports) {
        List<JsonNode> testRuns = new ArrayList<>();
        for (JsonNode report : reports) {
            if (!isMutationRun(report)) {
                testRuns.add(report);
            }
        }
        return testRuns;
    }

    private static boolean isIntegrationAware(JsonNode report) {
        // Testcontainers and WireMock on the classpath are often inherited from a parent POM and
        // never used, so only a test that made Testcontainers talk to Docker counts, and a test
        // class that started a WireMock server or a test that called it. WireMock stands in for
        // a remote service, so it doesn't count as real infrastructure for the next level.
        if (usesRealInfrastructure(report) || report.path("used").path("wiremock").asBoolean(false)) {
            return true;
        }
        JsonNode spring = report.path("spring");
        return spring.path("bootTestClasses").asInt(0) > 0
                || spring.path("dynamicPropertySourceClasses").asInt(0) > 0;
    }

    private static boolean usesRealInfrastructure(JsonNode report) {
        return report.path("used").path("testcontainers").asBoolean(false)
                || report.path("spring").path("serviceConnectionClasses").asInt(0) > 0;
    }

    private static boolean isProductionLike(JsonNode report) {
        JsonNode spring = report.path("spring");
        return usesRealInfrastructure(report)
                && spring.path("testDatabaseReplacedClasses").asInt(0) == 0
                && spring.path("embeddedKafkaClasses").asInt(0) == 0;
    }

    /**
     * The test styles a report shows: an engine that ran at least one test, a PIT minion's
     * report, or a non-zero count in {@code tests.style}. They say how a module tests, not how well, so they don't
     * change its level.
     */
    public static Set<TestStyle> styles(JsonNode report) {
        Set<TestStyle> styles = EnumSet.noneOf(TestStyle.class);
        if (isMutationRun(report)) {
            styles.add(TestStyle.MUTATION_TESTING);
        }
        if (report != null && "FAILSAFE".equals(report.path("mavenPlugin").asText(null))) {
            styles.add(TestStyle.SEPARATE_INTEGRATION_TESTS);
        }
        JsonNode tests = report == null ? null : report.get("tests");
        if (tests == null) {
            return styles;
        }
        JsonNode byEngine = tests.path("byEngine");
        if (byEngine.path("jqwik").asInt(0) > 0) {
            styles.add(TestStyle.PROPERTY_BASED);
        }
        if (byEngine.path("archunit").asInt(0) > 0) {
            styles.add(TestStyle.ARCHITECTURE_RULES);
        }
        if (byEngine.path("cucumber").asInt(0) > 0) {
            styles.add(TestStyle.BDD);
        }
        if (byEngine.path("spock").asInt(0) > 0 || byEngine.path("kotest").asInt(0) > 0) {
            styles.add(TestStyle.SPECIFICATION);
        }
        JsonNode style = tests.path("style");
        if (style.path("parameterized").asInt(0) > 0) {
            styles.add(TestStyle.PARAMETERIZED);
        }
        if (style.path("dynamic").asInt(0) > 0) {
            styles.add(TestStyle.DYNAMIC);
        }
        if (style.path("nested").asInt(0) > 0) {
            styles.add(TestStyle.NESTED);
        }
        return styles;
    }

    /**
     * The styles of a module: those of its build's merged reports, plus mutation testing if PIT
     * ran, and separate integration tests if any report comes from Failsafe. Merging keeps the
     * first report's {@code mavenPlugin}, so the reports are looked at one by one for that.
     */
    public static Set<TestStyle> moduleStyles(List<JsonNode> reports) {
        List<JsonNode> testRuns = testRuns(reports);
        Set<TestStyle> styles = testRuns.isEmpty() ? EnumSet.noneOf(TestStyle.class) : styles(Reports.merge(testRuns));
        if (testRuns.size() < reports.size()) {
            styles.add(TestStyle.MUTATION_TESTING);
        }
        for (JsonNode report : testRuns) {
            if ("FAILSAFE".equals(report.path("mavenPlugin").asText(null))) {
                styles.add(TestStyle.SEPARATE_INTEGRATION_TESTS);
            }
        }
        return styles;
    }

    /**
     * What a report shows that is worth fixing, each with the evidence from the report, in the
     * order of {@link Finding}. A PIT minion's report has none, since its failed tests are
     * killed mutants. Findings don't change the level.
     */
    public static Map<Finding, String> findings(JsonNode report) {
        Map<Finding, String> findings = new EnumMap<>(Finding.class);
        if (report == null || isMutationRun(report)) {
            return findings;
        }
        springFindings(report.path("spring"), findings);
        mockingFindings(report.path("mocking"), findings);
        if (report.path("onClasspath").path("powermock").asBoolean(false)) {
            findings.put(Finding.POWERMOCK, "PowerMock on the test classpath");
        }
        testFindings(report.path("tests"), report.path("spring"), findings);

        String bootVersion = report.path("versions").path("springBoot").asText(null);
        if (bootVersion != null && majorVersion(bootVersion) < OLDEST_CURRENT_SPRING_BOOT) {
            findings.put(Finding.OUTDATED_SPRING_BOOT, "Spring Boot " + bootVersion);
        }
        JsonNode jacoco = report.path("coverage").path("jacoco");
        if (jacoco.isBoolean() && !jacoco.asBoolean()) {
            findings.put(Finding.COVERAGE_NOT_MEASURED, "JaCoCo's agent didn't reach the test JVM");
        }
        return findings;
    }

    /** The findings of a module, from its build's merged reports. */
    public static Map<Finding, String> moduleFindings(List<JsonNode> reports) {
        List<JsonNode> testRuns = testRuns(reports);
        return testRuns.isEmpty() ? new EnumMap<>(Finding.class) : findings(Reports.merge(testRuns));
    }

    private static void springFindings(JsonNode spring, Map<Finding, String> findings) {
        int replaced = spring.path("testDatabaseReplacedClasses").asInt(0);
        if (replaced > 0) {
            findings.put(Finding.EMBEDDED_DATABASE, count(replaced, "test class", "test classes")
                    + " on an embedded database instead of the configured one");
        }
        int embeddedKafka = spring.path("embeddedKafkaClasses").asInt(0);
        if (embeddedKafka > 0) {
            findings.put(Finding.EMBEDDED_KAFKA, count(embeddedKafka, "test class", "test classes")
                    + " with @EmbeddedKafka");
        }
        int commits = spring.path("commitTestClasses").asInt(0);
        int rolledBack = spring.path("transactionalTestClasses").asInt(0) - commits;
        if (rolledBack > 0) {
            findings.put(Finding.ROLLED_BACK_TRANSACTIONS, count(rolledBack, "test class runs", "test classes run")
                    + " in transactions that Spring rolls back");
        }
        if (commits > 0) {
            findings.put(Finding.COMMITTING_TESTS, count(commits, "test class commits", "test classes commit")
                    + " what its tests write (@Commit or @Rollback(false))");
        }
        int contexts = spring.path("contextsLoaded").asInt(0);
        if (contexts >= MANY_CONTEXTS) {
            StringBuilder evidence = new StringBuilder(count(contexts, "context", "contexts") + " loaded");
            if (spring.has("contextLoadMs")) {
                long loadMs = spring.path("contextLoadMs").asLong();
                evidence.append(", ").append(loadMs).append(" ms in all, ~").append(loadMs / contexts).append(" ms each");
            }
            findings.put(Finding.MANY_CONTEXTS, evidence.toString());
        }
        int dirtiesClasses = spring.path("dirtiesContextClasses").asInt(0);
        int dirtiesMethods = spring.path("dirtiesContextMethods").asInt(0);
        if (dirtiesClasses + dirtiesMethods > 0) {
            findings.put(Finding.DIRTIES_CONTEXT, count(dirtiesClasses, "class", "classes") + " and "
                    + count(dirtiesMethods, "method", "methods") + " annotated @DirtiesContext");
        }
        int testClasses = spring.path("testClasses").asInt(0);
        int mockBeans = spring.path("mockBeanFields").asInt(0);
        if (testClasses > 0 && mockBeans >= MANY_MOCK_BEANS_PER_CLASS * testClasses) {
            findings.put(Finding.MANY_MOCK_BEANS, count(mockBeans, "mock bean", "mock beans") + " in "
                    + count(testClasses, "Spring test class", "Spring test classes"));
        }
    }

    private static void mockingFindings(JsonNode mocking, Map<Finding, String> findings) {
        JsonNode byMockCount = mocking.path("testsByMockCount");
        int manyMocks = byMockCount.path("6-9").asInt(0) + byMockCount.path("10+").asInt(0);
        if (manyMocks > 0) {
            findings.put(Finding.MANY_MOCKS, count(manyMocks, "test", "tests") + " with 6 or more mocks, at most "
                    + mocking.path("maxMocksPerTest").asInt(0));
        }
        putTests(findings, Finding.STATIC_MOCKS, mocking.path("testsUsingStaticMocks").asInt(0), "mocking static methods");
        putTests(findings, Finding.DEEP_STUBS, mocking.path("testsUsingDeepStubs").asInt(0), "with deep stubs");
        putTests(findings, Finding.LENIENT_MOCKS, mocking.path("testsUsingLenientMocks").asInt(0), "with lenient mocks");
        putTests(findings, Finding.SPIES, mocking.path("testsUsingSpies").asInt(0), "with spies or partial mocks");
        putTests(findings, Finding.PINNED_INTERACTIONS, mocking.path("testsVerifyingNoMoreInteractions").asInt(0),
                "checking that no other calls happened");
    }

    private static void testFindings(JsonNode tests, JsonNode spring, Map<Finding, String> findings) {
        JsonNode code = tests.path("code");
        int withoutAssertions = code.path("withoutAssertions").asInt(0);
        if (withoutAssertions > 0) {
            findings.put(Finding.NO_ASSERTIONS, withoutAssertions + " of "
                    + count(code.path("scanned").asInt(0), "test", "tests") + " check nothing");
        }
        int sleeping = code.path("sleeping").asInt(0);
        if (sleeping > 0) {
            StringBuilder evidence = new StringBuilder(count(sleeping, "test calls", "tests call"))
                    .append(" Thread.sleep or TimeUnit.sleep");
            int awaiting = code.path("awaiting").asInt(0);
            if (awaiting > 0) {
                evidence.append(", ").append(count(awaiting, "waits", "wait")).append(" with Awaitility");
            }
            findings.put(Finding.SLEEPING_TESTS, evidence.toString());
        }
        int readingClock = code.path("readingClock").asInt(0);
        int unseededRandom = code.path("unseededRandom").asInt(0);
        if (readingClock + unseededRandom > 0) {
            List<String> evidence = new ArrayList<>();
            if (readingClock > 0) {
                evidence.add(count(readingClock, "test reads", "tests read") + " the system clock");
            }
            if (unseededRandom > 0) {
                evidence.add(count(unseededRandom, "test uses", "tests use") + " randomness without a seed");
            }
            findings.put(Finding.NONDETERMINISTIC_INPUTS, String.join(", ", evidence));
        }
        int fixedOrder = tests.path("fixedOrderClasses").asInt(0);
        if (fixedOrder > 0) {
            findings.put(Finding.FIXED_ORDER, count(fixedOrder, "class", "classes") + " with a fixed test order");
        }
        JsonNode byDuration = tests.path("byDuration");
        int slow = byDuration.path("1s-10s").asInt(0) + byDuration.path("10s+").asInt(0);
        if (slow > 0) {
            findings.put(Finding.SLOW_TESTS, count(slow, "test", "tests") + " over 1 s, the slowest "
                    + tests.path("maxTestDurationMs").asLong(0) + " ms");
        }
        int skipped = tests.path("skipped").asInt(0);
        if (skipped > 0) {
            int total = tests.path("succeeded").asInt(0) + tests.path("failed").asInt(0)
                    + tests.path("aborted").asInt(0) + skipped;
            findings.put(Finding.DISABLED_TESTS, skipped + " of " + count(total, "test", "tests") + " disabled");
        }
        int junit4Classes = spring.path("junit4Classes").asInt(0);
        int vintageTests = tests.path("byEngine").path("junit-vintage").asInt(0);
        if (junit4Classes + vintageTests > 0) {
            List<String> evidence = new ArrayList<>();
            if (vintageTests > 0) {
                evidence.add(count(vintageTests, "test", "tests") + " run by JUnit Vintage");
            }
            if (junit4Classes > 0) {
                evidence.add(count(junit4Classes, "Spring test class", "Spring test classes") + " on JUnit 4");
            }
            findings.put(Finding.JUNIT4, String.join(", ", evidence));
        }
    }

    private static void putTests(Map<Finding, String> findings, Finding finding, int tests, String what) {
        if (tests > 0) {
            findings.put(finding, count(tests, "test", "tests") + " " + what);
        }
    }

    private static String count(long n, String singular, String plural) {
        return n + " " + (n == 1 ? singular : plural);
    }

    private static int majorVersion(String version) {
        int end = 0;
        while (end < version.length() && Character.isDigit(version.charAt(end))) {
            end++;
        }
        return end == 0 ? Integer.MAX_VALUE : Integer.parseInt(version.substring(0, end));
    }
}
