package ch.barbulescu.testability.harness;

import ch.barbulescu.testability.classifier.Classifier;
import ch.barbulescu.testability.classifier.Reports;
import ch.barbulescu.testability.classifier.TestStyle;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Surefire runs the unit tests in the test phase and Failsafe the {@code *IT} class in the
 * integration-test phase, each in a JVM of its own. Both start the same booter; the report
 * tells them apart by the reports directory the plugin wrote into the booter's properties.
 */
class MavenJava17FailsafeTest {

    private static final String EXAMPLE_NAME = "maven-java17-failsafe";
    private static final String IMAGE = "maven:3.9.6-eclipse-temurin-17";
    private static final String WORKDIR = "/work";
    private static final String PROBE_REPO_CONTAINER_PATH = "/probe/repo";
    private static final String PROBE_REPORT_DIR = WORKDIR + "/probe-report";

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void probeRunMatchesBaselineAndProducesOneReportPerPlugin() throws Exception {
        Path examplesDir = Paths.get(System.getProperty("testability.harness.examplesDir"));
        Path exampleDir = examplesDir.resolve(EXAMPLE_NAME);
        assertTrue(Files.isDirectory(exampleDir), "example project not found: " + exampleDir);

        BuildResult baseline = ContainerBuildRunner.run(IMAGE, exampleDir, WORKDIR, PROBE_REPORT_DIR,
                null, PROBE_REPO_CONTAINER_PATH, mavenCommand(false));
        assertEquals(0, baseline.exitCode, "baseline build must succeed:\n" + baseline.log);
        assertTrue(baseline.reports.isEmpty(), "baseline run must not produce any probe report");

        BuildResult probeRun = ContainerBuildRunner.run(IMAGE, exampleDir, WORKDIR, PROBE_REPORT_DIR,
                System.getProperty("testability.harness.probeRepoDir"), PROBE_REPO_CONTAINER_PATH, mavenCommand(true));
        assertEquals(baseline.exitCode, probeRun.exitCode,
                "probe run must exit with the same status as baseline:\n" + probeRun.log);
        assertEquals(2, probeRun.reports.size(),
                "Surefire's and Failsafe's JVMs must each write a report:\n" + probeRun.log);

        JsonNode expected = objectMapper.readTree(exampleDir.resolve("expected.json").toFile());
        Map<String, JsonNode> byPlugin = new HashMap<>();
        List<JsonNode> reports = new ArrayList<>();
        for (String content : probeRun.reports) {
            JsonNode report = objectMapper.readTree(content);
            JsonSubset.assertSubset(expected, report, "$");
            byPlugin.put(report.path("mavenPlugin").asText(null), report);
            reports.add(report);
        }

        assertEquals(2, byPlugin.get("SUREFIRE").path("tests").path("succeeded").asInt(),
                "Surefire's report must have the two unit tests:\n" + byPlugin);
        assertEquals(1, byPlugin.get("FAILSAFE").path("tests").path("succeeded").asInt(),
                "Failsafe's report must have the integration test:\n" + byPlugin);
        assertTrue(Classifier.moduleStyles(reports).contains(TestStyle.SEPARATE_INTEGRATION_TESTS),
                "a Failsafe report shows a separate integration test phase:\n" + byPlugin);
        assertEquals(1, Reports.byModule(reports).size(), "both reports belong to the one module");
    }

    private String mavenCommand(boolean withProbe) {
        StringBuilder args = new StringBuilder("mvn -B verify");
        if (withProbe) {
            args.append(" -Dtestability.probe.repo=file://").append(PROBE_REPO_CONTAINER_PATH)
                    .append(" -Dtestability.probe.groupId=").append(System.getProperty("testability.harness.probeGroupId"))
                    .append(" -Dtestability.probe.artifactId=").append(System.getProperty("testability.harness.probeArtifactId"))
                    .append(" -Dtestability.probe.version=").append(System.getProperty("testability.harness.probeVersion"));
        }
        return args.toString();
    }
}
