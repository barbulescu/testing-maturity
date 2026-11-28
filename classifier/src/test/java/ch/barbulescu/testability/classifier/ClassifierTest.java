package ch.barbulescu.testability.classifier;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClassifierTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void nullReportIsNoVisibility() {
        assertEquals(Level.NO_VISIBILITY, Classifier.classify(null));
    }

    @Test
    void missingTestsSectionIsNoVisibility() throws IOException {
        assertEquals(Level.NO_VISIBILITY, Classifier.classify(json("{\"probeErrors\":[]}")));
    }

    @Test
    void zeroTestsIsNoVisibility() throws IOException {
        assertEquals(Level.NO_VISIBILITY,
                Classifier.classify(json("{\"tests\":{\"succeeded\":0,\"failed\":0,\"skipped\":0},\"probeErrors\":[]}")));
    }

    @Test
    void failingTestsIsLevelOne() throws IOException {
        assertEquals(Level.TESTS_RUN,
                Classifier.classify(json("{\"tests\":{\"succeeded\":2,\"failed\":1,\"skipped\":0},\"probeErrors\":[]}")));
    }

    @Test
    void failedContainerIsLevelOneEvenIfEveryTestThatRanPassed() throws IOException {
        assertEquals(Level.TESTS_RUN, Classifier.classify(json(
                "{\"tests\":{\"succeeded\":2,\"failed\":0,\"skipped\":0,"
                        + "\"failedContainers\":{\"count\":1,\"testsNotRun\":3}},\"probeErrors\":[]}")));
    }

    @Test
    void probeErrorsCapAtLevelOneEvenIfTestsPassed() throws IOException {
        assertEquals(Level.TESTS_RUN, Classifier.classify(
                json("{\"tests\":{\"succeeded\":2,\"failed\":0,\"skipped\":0},\"probeErrors\":[\"java.io.IOException\"]}")));
    }

    @Test
    void cleanPassIsLevelTwo() throws IOException {
        assertEquals(Level.TESTS_PASS_CLEANLY, Classifier.classify(json(
                "{\"tests\":{\"succeeded\":3,\"failed\":0,\"skipped\":0},"
                        + "\"onClasspath\":{\"testcontainers\":false,\"wiremock\":false},\"probeErrors\":[]}")));
    }

    @Test
    void wireMockInUseIsIntegrationAwareButNotProductionLike() throws IOException {
        assertEquals(Level.INTEGRATION_AWARE, Classifier.classify(json(
                "{\"tests\":{\"succeeded\":3,\"failed\":0,\"skipped\":0},"
                        + "\"onClasspath\":{\"wiremock\":true},\"used\":{\"wiremock\":true},\"probeErrors\":[]}")));
    }

    @Test
    void testcontainersUseWithoutStandInsIsLevelFour() throws IOException {
        assertEquals(Level.PRODUCTION_LIKE, Classifier.classify(json(
                "{\"tests\":{\"succeeded\":1,\"failed\":0,\"skipped\":0},"
                        + "\"onClasspath\":{\"testcontainers\":true,\"wiremock\":false},"
                        + "\"used\":{\"testcontainers\":true},\"probeErrors\":[]}")));
    }

    @Test
    void testcontainersPresentButUnusedIsLevelTwo() throws IOException {
        assertEquals(Level.TESTS_PASS_CLEANLY, Classifier.classify(json(
                "{\"tests\":{\"succeeded\":1,\"failed\":0,\"skipped\":0},"
                        + "\"onClasspath\":{\"testcontainers\":true,\"wiremock\":false},"
                        + "\"used\":{\"testcontainers\":false},\"probeErrors\":[]}")));
    }

    @Test
    void wiremockPresenceAloneIsLevelTwo() throws IOException {
        assertEquals(Level.TESTS_PASS_CLEANLY, Classifier.classify(json(
                "{\"tests\":{\"succeeded\":1,\"failed\":0,\"skipped\":0},"
                        + "\"onClasspath\":{\"testcontainers\":false,\"wiremock\":true},\"probeErrors\":[]}")));
    }

    @Test
    void bootTestClassesIsLevelThree() throws IOException {
        assertEquals(Level.INTEGRATION_AWARE, Classifier.classify(json(
                "{\"tests\":{\"succeeded\":1,\"failed\":0,\"skipped\":0},"
                        + "\"onClasspath\":{\"testcontainers\":false,\"wiremock\":false},"
                        + "\"spring\":{\"bootTestClasses\":2},\"probeErrors\":[]}")));
    }

    @Test
    void flakyTestIsLevelOneEvenIfNothingFailed() throws IOException {
        assertEquals(Level.TESTS_RUN, Classifier.classify(json(
                "{\"tests\":{\"succeeded\":2,\"failed\":0,\"aborted\":1,\"skipped\":0,\"flakyTests\":1},"
                        + "\"probeErrors\":[]}")));
    }

    @Test
    void failedAssumptionIsNotAFailure() throws IOException {
        assertEquals(Level.TESTS_PASS_CLEANLY, Classifier.classify(json(
                "{\"tests\":{\"succeeded\":2,\"failed\":0,\"aborted\":1,\"skipped\":0,\"flakyTests\":0},"
                        + "\"probeErrors\":[]}")));
    }

    @Test
    void allSkippedIsNotACleanPass() throws IOException {
        assertEquals(Level.TESTS_RUN, Classifier.classify(json(
                "{\"tests\":{\"succeeded\":0,\"failed\":0,\"skipped\":3},"
                        + "\"onClasspath\":{\"testcontainers\":false,\"wiremock\":false},\"probeErrors\":[]}")));
    }

    @Test
    void enginesShowTheirStyles() throws IOException {
        assertEquals(EnumSet.of(TestStyle.PROPERTY_BASED, TestStyle.ARCHITECTURE_RULES, TestStyle.BDD, TestStyle.SPECIFICATION),
                Classifier.styles(json("{\"tests\":{\"byEngine\":{\"junit-jupiter\":4,\"jqwik\":2,"
                        + "\"archunit\":3,\"cucumber\":5,\"spock\":1}}}")));
        assertEquals(EnumSet.of(TestStyle.SPECIFICATION),
                Classifier.styles(json("{\"tests\":{\"byEngine\":{\"kotest\":7}}}")));
    }

    @Test
    void engineWithoutTestsShowsNoStyle() throws IOException {
        assertEquals(EnumSet.noneOf(TestStyle.class),
                Classifier.styles(json("{\"tests\":{\"byEngine\":{\"junit-jupiter\":4,\"jqwik\":0}}}")));
    }

    @Test
    void testShapesShowTheirStyles() throws IOException {
        assertEquals(EnumSet.of(TestStyle.PARAMETERIZED, TestStyle.NESTED),
                Classifier.styles(json("{\"tests\":{\"byEngine\":{\"junit-jupiter\":9},"
                        + "\"style\":{\"parameterized\":6,\"dynamic\":0,\"nested\":2}}}")));
        assertEquals(EnumSet.of(TestStyle.DYNAMIC),
                Classifier.styles(json("{\"tests\":{\"style\":{\"parameterized\":0,\"dynamic\":3,\"nested\":0}}}")));
    }

    @Test
    void pitMinionReportShowsMutationTesting() throws IOException {
        JsonNode minion = json("{\"runner\":\"PITEST\",\"tests\":{\"succeeded\":4,\"failed\":5,\"skipped\":0},"
                + "\"probeErrors\":[]}");
        assertTrue(Classifier.isMutationRun(minion));
        assertEquals(EnumSet.of(TestStyle.MUTATION_TESTING), Classifier.styles(minion));
    }

    @Test
    void ordinaryReportIsNoMutationRun() throws IOException {
        assertFalse(Classifier.isMutationRun(json("{\"runner\":null,\"tests\":{\"succeeded\":1}}")));
        assertFalse(Classifier.isMutationRun(json("{\"tests\":{\"succeeded\":1}}")));
        assertFalse(Classifier.isMutationRun(null));
    }

    @Test
    void noTestsSectionShowsNoStyle() throws IOException {
        assertEquals(EnumSet.noneOf(TestStyle.class), Classifier.styles(null));
        assertEquals(EnumSet.noneOf(TestStyle.class), Classifier.styles(json("{\"probeErrors\":[]}")));
    }

    @Test
    void stylesDoNotChangeTheLevel() throws IOException {
        assertEquals(Level.TESTS_PASS_CLEANLY, Classifier.classify(json(
                "{\"tests\":{\"byEngine\":{\"jqwik\":2},\"succeeded\":2,\"failed\":0,\"skipped\":0,"
                        + "\"style\":{\"parameterized\":2}},\"probeErrors\":[]}")));
    }

    @Test
    void retryingTestIsLevelOneEvenIfItPassedFirstTime() throws IOException {
        assertEquals(Level.TESTS_RUN, Classifier.classify(json(
                "{\"tests\":{\"succeeded\":2,\"failed\":0,\"skipped\":0,\"flakyTests\":0,\"retryingTestMethods\":1},"
                        + "\"probeErrors\":[]}")));
    }

    @Test
    void dynamicPropertySourceIsLevelThree() throws IOException {
        assertEquals(Level.INTEGRATION_AWARE, Classifier.classify(json(
                "{\"tests\":{\"succeeded\":1,\"failed\":0,\"skipped\":0},"
                        + "\"spring\":{\"bootTestClasses\":0,\"dynamicPropertySourceClasses\":1},\"probeErrors\":[]}")));
    }

    @Test
    void bootTestWithoutRealInfrastructureStaysAtLevelThree() throws IOException {
        assertEquals(Level.INTEGRATION_AWARE, Classifier.classify(json(
                "{\"tests\":{\"succeeded\":1,\"failed\":0,\"skipped\":0},"
                        + "\"used\":{\"testcontainers\":false},"
                        + "\"spring\":{\"bootTestClasses\":2,\"serviceConnectionClasses\":0},\"probeErrors\":[]}")));
    }

    @Test
    void testcontainersWithoutEmbeddedStandInsIsLevelFour() throws IOException {
        assertEquals(Level.PRODUCTION_LIKE, Classifier.classify(json(
                "{\"tests\":{\"succeeded\":1,\"failed\":0,\"skipped\":0},"
                        + "\"used\":{\"testcontainers\":true},"
                        + "\"spring\":{\"testDatabaseReplacedClasses\":0,\"embeddedKafkaClasses\":0},\"probeErrors\":[]}")));
    }

    @Test
    void serviceConnectionIsRealInfrastructure() throws IOException {
        assertEquals(Level.PRODUCTION_LIKE, Classifier.classify(json(
                "{\"tests\":{\"succeeded\":1,\"failed\":0,\"skipped\":0},"
                        + "\"spring\":{\"serviceConnectionClasses\":1},\"probeErrors\":[]}")));
    }

    @Test
    void embeddedDatabaseKeepsLevelThree() throws IOException {
        assertEquals(Level.INTEGRATION_AWARE, Classifier.classify(json(
                "{\"tests\":{\"succeeded\":1,\"failed\":0,\"skipped\":0},"
                        + "\"used\":{\"testcontainers\":true},"
                        + "\"spring\":{\"testDatabaseReplacedClasses\":1},\"probeErrors\":[]}")));
    }

    @Test
    void embeddedKafkaKeepsLevelThree() throws IOException {
        assertEquals(Level.INTEGRATION_AWARE, Classifier.classify(json(
                "{\"tests\":{\"succeeded\":1,\"failed\":0,\"skipped\":0},"
                        + "\"used\":{\"testcontainers\":true},"
                        + "\"spring\":{\"embeddedKafkaClasses\":1},\"probeErrors\":[]}")));
    }

    @Test
    void pitOnAProductionLikeModuleIsLevelFive() throws IOException {
        List<JsonNode> module = List.of(productionLike(), minion());
        assertEquals(Level.MUTATION_VERIFIED, Classifier.classifyModule(module));
        assertTrue(Classifier.moduleStyles(module).contains(TestStyle.MUTATION_TESTING));
    }

    @Test
    void pitDoesNotLiftAModuleBelowLevelFour() throws IOException {
        JsonNode cleanPass = json("{\"tests\":{\"succeeded\":3,\"failed\":0,\"skipped\":0},\"probeErrors\":[]}");
        assertEquals(Level.TESTS_PASS_CLEANLY, Classifier.classifyModule(List.of(cleanPass, minion())));
    }

    @Test
    void productionLikeModuleWithoutPitIsLevelFour() throws IOException {
        assertEquals(Level.PRODUCTION_LIKE, Classifier.classifyModule(List.of(productionLike())));
    }

    @Test
    void moduleWithOnlyPitReportsIsNoVisibility() throws IOException {
        List<JsonNode> module = List.of(minion());
        assertEquals(Level.NO_VISIBILITY, Classifier.classifyModule(module));
        assertEquals(EnumSet.of(TestStyle.MUTATION_TESTING), Classifier.moduleStyles(module));
        assertTrue(Classifier.moduleFindings(module).isEmpty());
    }

    @Test
    void aFailureInOneForkCapsTheModule() throws IOException {
        JsonNode failingFork = json("{\"tests\":{\"succeeded\":1,\"failed\":1,\"skipped\":0},\"probeErrors\":[]}");
        assertEquals(Level.TESTS_RUN, Classifier.classifyModule(List.of(productionLike(), failingFork)));
    }

    @Test
    void cleanReportHasNoFindings() throws IOException {
        assertTrue(Classifier.findings(productionLike()).isEmpty());
        assertTrue(Classifier.findings(null).isEmpty());
    }

    @Test
    void springFindingsCarryTheirEvidence() throws IOException {
        Map<Finding, String> findings = Classifier.findings(json("""
                {"spring":{"testClasses":2,"junit4Classes":1,"mockBeanFields":6,"contextsLoaded":4,"contextLoadMs":10000,
                           "dirtiesContextClasses":1,"dirtiesContextMethods":2,
                           "testDatabaseReplacedClasses":2,"embeddedKafkaClasses":1},
                 "versions":{"springBoot":"2.7.18"}}"""));
        assertEquals(List.of(Finding.EMBEDDED_DATABASE, Finding.EMBEDDED_KAFKA, Finding.MANY_CONTEXTS,
                Finding.DIRTIES_CONTEXT, Finding.MANY_MOCK_BEANS, Finding.JUNIT4, Finding.OUTDATED_SPRING_BOOT),
                List.copyOf(findings.keySet()));
        assertEquals("2 test classes on an embedded database instead of the configured one",
                findings.get(Finding.EMBEDDED_DATABASE));
        assertEquals("1 test class with @EmbeddedKafka", findings.get(Finding.EMBEDDED_KAFKA));
        assertEquals("4 contexts loaded, 10000 ms in all, ~2500 ms each", findings.get(Finding.MANY_CONTEXTS));
        assertEquals("1 class and 2 methods annotated @DirtiesContext", findings.get(Finding.DIRTIES_CONTEXT));
        assertEquals("6 mock beans in 2 Spring test classes", findings.get(Finding.MANY_MOCK_BEANS));
        assertEquals("1 Spring test class on JUnit 4", findings.get(Finding.JUNIT4));
        assertEquals("Spring Boot 2.7.18", findings.get(Finding.OUTDATED_SPRING_BOOT));
    }

    @Test
    void fewContextsAndMockBeansAreNoFinding() throws IOException {
        assertTrue(Classifier.findings(json("""
                {"spring":{"testClasses":3,"mockBeanFields":8,"contextsLoaded":3},
                 "versions":{"springBoot":"3.4.1"}}""")).isEmpty());
    }

    @Test
    void transactionFindingsTellRollbackFromCommit() throws IOException {
        Map<Finding, String> findings = Classifier.findings(json(
                "{\"spring\":{\"transactionalTestClasses\":4,\"commitTestClasses\":1}}"));
        assertEquals(List.of(Finding.ROLLED_BACK_TRANSACTIONS, Finding.COMMITTING_TESTS), List.copyOf(findings.keySet()));
        assertEquals("3 test classes run in transactions that Spring rolls back", findings.get(Finding.ROLLED_BACK_TRANSACTIONS));
        assertEquals("1 test class commits what its tests write (@Commit or @Rollback(false))",
                findings.get(Finding.COMMITTING_TESTS));
    }

    @Test
    void aFailsafeReportShowsASeparateIntegrationTestPhase() throws IOException {
        JsonNode unit = json("{\"mavenPlugin\":\"SUREFIRE\",\"tests\":{\"succeeded\":2}}");
        JsonNode integration = json("{\"mavenPlugin\":\"FAILSAFE\",\"tests\":{\"succeeded\":1}}");
        assertTrue(Classifier.moduleStyles(List.of(unit, integration)).contains(TestStyle.SEPARATE_INTEGRATION_TESTS));
        assertTrue(Classifier.styles(integration).contains(TestStyle.SEPARATE_INTEGRATION_TESTS));
        assertFalse(Classifier.moduleStyles(List.of(unit)).contains(TestStyle.SEPARATE_INTEGRATION_TESTS));
    }

    @Test
    void powerMockOnTheClasspathIsAFinding() throws IOException {
        assertEquals("PowerMock on the test classpath",
                Classifier.findings(json("{\"onClasspath\":{\"powermock\":true,\"easymock\":true}}")).get(Finding.POWERMOCK));
        assertTrue(Classifier.findings(json("{\"onClasspath\":{\"powermock\":false}}")).isEmpty());
    }

    @Test
    void contextCountWithoutLoadTimeStillShowsTheCount() throws IOException {
        assertEquals("5 contexts loaded",
                Classifier.findings(json("{\"spring\":{\"contextsLoaded\":5}}")).get(Finding.MANY_CONTEXTS));
    }

    @Test
    void mockingFindingsCarryTheirEvidence() throws IOException {
        Map<Finding, String> findings = Classifier.findings(json("""
                {"mocking":{"testsUsingStaticMocks":2,"testsUsingDeepStubs":1,"testsUsingLenientMocks":3,
                            "testsUsingSpies":4,"testsVerifyingNoMoreInteractions":1,
                            "testsByMockCount":{"1":9,"2-3":6,"4-5":3,"6-9":1,"10+":1},"maxMocksPerTest":12}}"""));
        assertEquals(List.of(Finding.MANY_MOCKS, Finding.STATIC_MOCKS, Finding.DEEP_STUBS, Finding.LENIENT_MOCKS,
                Finding.SPIES, Finding.PINNED_INTERACTIONS), List.copyOf(findings.keySet()));
        assertEquals("2 tests with 6 or more mocks, at most 12", findings.get(Finding.MANY_MOCKS));
        assertEquals("2 tests mocking static methods", findings.get(Finding.STATIC_MOCKS));
        assertEquals("1 test with deep stubs", findings.get(Finding.DEEP_STUBS));
        assertEquals("1 test checking that no other calls happened", findings.get(Finding.PINNED_INTERACTIONS));
    }

    @Test
    void testFindingsCarryTheirEvidence() throws IOException {
        Map<Finding, String> findings = Classifier.findings(json("""
                {"tests":{"byEngine":{"junit-jupiter":40,"junit-vintage":3},"succeeded":40,"failed":1,"aborted":1,"skipped":2,
                          "fixedOrderClasses":1,"byDuration":{"<100ms":35,"100ms-1s":5,"1s-10s":3,"10s+":1},
                          "maxTestDurationMs":12500,"code":{"scanned":41,"withoutAssertions":5,"sleeping":1,"awaiting":0,
                                  "readingClock":2,"unseededRandom":0}},
                 "coverage":{"jacoco":false}}"""));
        assertEquals(List.of(Finding.NO_ASSERTIONS, Finding.SLEEPING_TESTS, Finding.NONDETERMINISTIC_INPUTS, Finding.FIXED_ORDER, Finding.SLOW_TESTS, Finding.DISABLED_TESTS, Finding.JUNIT4,
                Finding.COVERAGE_NOT_MEASURED), List.copyOf(findings.keySet()));
        assertEquals("5 of 41 tests check nothing", findings.get(Finding.NO_ASSERTIONS));
        assertEquals("1 test calls Thread.sleep or TimeUnit.sleep", findings.get(Finding.SLEEPING_TESTS));
        assertEquals("2 tests read the system clock", findings.get(Finding.NONDETERMINISTIC_INPUTS));
        assertEquals("1 class with a fixed test order", findings.get(Finding.FIXED_ORDER));
        assertEquals("4 tests over 1 s, the slowest 12500 ms", findings.get(Finding.SLOW_TESTS));
        assertEquals("2 of 44 tests disabled", findings.get(Finding.DISABLED_TESTS));
        assertEquals("3 tests run by JUnit Vintage", findings.get(Finding.JUNIT4));
    }

    @Test
    void unreadableBootVersionIsNoFinding() throws IOException {
        assertTrue(Classifier.findings(json("{\"versions\":{\"springBoot\":\"unknown\"}}")).isEmpty());
    }

    @Test
    void pitMinionReportHasNoFindings() throws IOException {
        assertTrue(Classifier.findings(json("{\"runner\":\"PITEST\",\"tests\":{\"skipped\":3}}")).isEmpty());
    }

    @Test
    void moduleFindingsAddUpTheForks() throws IOException {
        JsonNode fork = json("{\"spring\":{\"contextsLoaded\":2,\"contextLoadMs\":4000}}");
        assertEquals("4 contexts loaded, 8000 ms in all, ~2000 ms each",
                Classifier.moduleFindings(List.of(fork, fork)).get(Finding.MANY_CONTEXTS));
    }

    private JsonNode productionLike() throws IOException {
        return json("{\"tests\":{\"succeeded\":3,\"failed\":0,\"skipped\":0},"
                + "\"used\":{\"testcontainers\":true},\"probeErrors\":[]}");
    }

    private JsonNode minion() throws IOException {
        return json("{\"runner\":\"PITEST\",\"tests\":{\"succeeded\":4,\"failed\":5,\"skipped\":0},"
                + "\"probeErrors\":[]}");
    }

    private JsonNode json(String content) throws IOException {
        return mapper.readTree(content);
    }
}
