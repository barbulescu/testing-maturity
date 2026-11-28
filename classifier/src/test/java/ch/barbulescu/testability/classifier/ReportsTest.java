package ch.barbulescu.testability.classifier;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportsTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void mergeAddsCountsAndKeepsTheHighestMaximum() throws IOException {
        JsonNode merged = Reports.merge(List.of(
                json("""
                        {"schemaVersion":1,"moduleDir":"app","tests":{"succeeded":3,"failed":0,"maxTestDurationMs":900,
                         "byEngine":{"junit-jupiter":3},"parallel":{"maxConcurrentTests":2}}}"""),
                json("""
                        {"schemaVersion":1,"moduleDir":"app","tests":{"succeeded":4,"failed":1,"maxTestDurationMs":300,
                         "byEngine":{"junit-jupiter":4,"jqwik":1},"parallel":{"maxConcurrentTests":3}}}""")));
        assertEquals(1, merged.path("schemaVersion").asInt());
        assertEquals("app", merged.path("moduleDir").asText());
        JsonNode tests = merged.path("tests");
        assertEquals(7, tests.path("succeeded").asInt());
        assertEquals(1, tests.path("failed").asInt());
        assertEquals(900, tests.path("maxTestDurationMs").asInt());
        assertEquals(7, tests.path("byEngine").path("junit-jupiter").asInt());
        assertEquals(1, tests.path("byEngine").path("jqwik").asInt());
        assertEquals(3, tests.path("parallel").path("maxConcurrentTests").asInt());
    }

    @Test
    void mergeCombinesFlagsListsAndNulls() throws IOException {
        JsonNode merged = Reports.merge(List.of(
                json("""
                        {"ci":{"jobId":null},"used":{"testcontainers":false},
                         "bootStarts":{"failureRootCauses":["java.net.UnknownHostException"]},"probeErrors":[]}"""),
                json("""
                        {"ci":{"jobId":"42"},"used":{"testcontainers":true},
                         "bootStarts":{"failureRootCauses":["java.net.UnknownHostException","java.io.IOException"]},
                         "probeErrors":[]}""")));
        assertEquals("42", merged.path("ci").path("jobId").asText());
        assertTrue(merged.path("used").path("testcontainers").asBoolean());
        assertEquals(2, merged.path("bootStarts").path("failureRootCauses").size());
        assertEquals(0, merged.path("probeErrors").size());
    }

    @Test
    void mergeLeavesItsInputsUnchanged() throws IOException {
        JsonNode first = json("{\"tests\":{\"succeeded\":3}}");
        Reports.merge(List.of(first, json("{\"tests\":{\"succeeded\":4}}")));
        assertEquals(3, first.path("tests").path("succeeded").asInt());
    }

    @Test
    void mergeSkipsMissingReports() throws IOException {
        List<JsonNode> reports = new ArrayList<>();
        reports.add(null);
        reports.add(json("{\"tests\":{\"succeeded\":2}}"));
        assertEquals(2, Reports.merge(reports).path("tests").path("succeeded").asInt());
    }

    @Test
    void reportsAreGroupedByProjectCommitAndModule() throws IOException {
        JsonNode forkOne = json("""
                {"ci":{"projectPath":"group/payments","commitSha":"abcdef0123456789"},"moduleDir":"api"}""");
        JsonNode forkTwo = json("""
                {"ci":{"projectPath":"group/payments","commitSha":"abcdef0123456789"},"moduleDir":"api"}""");
        JsonNode otherModule = json("""
                {"ci":{"projectPath":"group/payments","commitSha":"abcdef0123456789"},"moduleDir":"core"}""");
        JsonNode local = json("{\"ci\":{\"projectPath\":null,\"commitSha\":null},\"moduleDir\":\"/work\"}");
        Map<String, List<JsonNode>> modules = Reports.byModule(List.of(forkOne, otherModule, forkTwo, local));
        assertEquals(List.of("group/payments:api @abcdef01", "group/payments:core @abcdef01", "/work"),
                List.copyOf(modules.keySet()));
        assertEquals(List.of(forkOne, forkTwo), modules.get("group/payments:api @abcdef01"));
    }

    @Test
    void reportWithoutModuleDirGetsItsOwnGroup() throws IOException {
        assertEquals(List.of("(no moduleDir)"), List.copyOf(Reports.byModule(List.of(json("{}"))).keySet()));
    }

    private JsonNode json(String content) throws IOException {
        return mapper.readTree(content);
    }
}
