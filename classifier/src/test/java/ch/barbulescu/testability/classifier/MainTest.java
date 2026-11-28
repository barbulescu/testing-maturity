package ch.barbulescu.testability.classifier;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MainTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void directoriesAreExpandedToTheirReports(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("testability-probe-2.json"), "{}");
        Files.writeString(dir.resolve("testability-probe-1.json"), "{}");
        Files.writeString(dir.resolve("other.json"), "{}");
        File single = dir.resolve("other.json").toFile();
        assertEquals(List.of(dir.resolve("testability-probe-1.json").toFile(),
                        dir.resolve("testability-probe-2.json").toFile(), single),
                Main.reportFiles(new String[] {dir.toString(), single.toString()}));
    }

    @Test
    void mainPrintsOneLinePerModule(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("testability-probe-1.json"),
                "{\"moduleDir\":\"api\",\"tests\":{\"succeeded\":2,\"failed\":0},\"probeErrors\":[]}");
        Files.writeString(dir.resolve("testability-probe-2.json"),
                "{\"moduleDir\":\"api\",\"tests\":{\"succeeded\":1,\"failed\":0},\"probeErrors\":[]}");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        PrintStream original = System.out;
        System.setOut(new PrintStream(out, true, StandardCharsets.UTF_8));
        try {
            Main.main(new String[] {dir.toString()});
        } finally {
            System.setOut(original);
        }
        assertEquals("api (2 reports): LEVEL_2 (" + Level.TESTS_PASS_CLEANLY.description() + ")\n",
                out.toString(StandardCharsets.UTF_8));
    }

    @Test
    void moduleLineShowsLevelStylesAndFindings() throws IOException {
        JsonNode testRun = json("""
                {"tests":{"succeeded":3,"failed":0,"skipped":1,"style":{"parameterized":2}},
                 "used":{"testcontainers":true},"probeErrors":[]}""");
        JsonNode minion = json("{\"runner\":\"PITEST\",\"tests\":{\"succeeded\":1,\"failed\":2}}");
        assertEquals("app (2 reports, 1 from PIT): LEVEL_5 (" + Level.MUTATION_VERIFIED.description() + ")"
                        + " styles: mutation-testing parameterized\n"
                        + "  disabled-tests: 1 of 4 tests disabled\n",
                Main.describe("app", List.of(testRun, minion)));
    }

    @Test
    void moduleWithOnlyPitReportsIsNotClassified() throws IOException {
        JsonNode minion = json("{\"runner\":\"PITEST\",\"tests\":{\"succeeded\":1,\"failed\":2}}");
        assertEquals("app (1 report, 1 from PIT): not classified (only PIT minion reports: their failed tests "
                        + "are killed mutants) styles: mutation-testing\n",
                Main.describe("app", List.of(minion)));
    }

    private JsonNode json(String content) throws IOException {
        return mapper.readTree(content);
    }
}
