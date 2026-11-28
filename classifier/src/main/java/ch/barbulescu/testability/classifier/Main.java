package ch.barbulescu.testability.classifier;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class Main {

    private Main() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            System.err.println("usage: classifier <report.json | directory> ...");
            System.exit(2);
            return;
        }

        ObjectMapper mapper = new ObjectMapper();
        List<JsonNode> reports = new ArrayList<>();
        for (File file : reportFiles(args)) {
            reports.add(mapper.readTree(file));
        }
        for (Map.Entry<String, List<JsonNode>> module : Reports.byModule(reports).entrySet()) {
            System.out.print(describe(module.getKey(), module.getValue()));
        }
    }

    /** The files given, and the {@code testability-probe-*.json} files in the directories given. */
    static List<File> reportFiles(String[] args) {
        List<File> files = new ArrayList<>();
        for (String arg : args) {
            File file = new File(arg);
            File[] inDirectory = file.listFiles(
                    (dir, name) -> name.startsWith("testability-probe-") && name.endsWith(".json"));
            if (inDirectory == null) {
                files.add(file);
            } else {
                Arrays.sort(inDirectory);
                files.addAll(Arrays.asList(inDirectory));
            }
        }
        return files;
    }

    static String describe(String module, List<JsonNode> reports) {
        int mutationRuns = reports.size() - Classifier.testRuns(reports).size();
        StringBuilder out = new StringBuilder(module).append(" (").append(reports.size())
                .append(reports.size() == 1 ? " report" : " reports");
        if (mutationRuns > 0) {
            out.append(", ").append(mutationRuns).append(" from PIT");
        }
        out.append("): ");
        if (mutationRuns == reports.size()) {
            out.append("not classified (only PIT minion reports: their failed tests are killed mutants)");
        } else {
            Level level = Classifier.classifyModule(reports);
            out.append("LEVEL_").append(level.number()).append(" (").append(level.description()).append(")");
        }
        Set<TestStyle> styles = Classifier.moduleStyles(reports);
        if (!styles.isEmpty()) {
            out.append(" styles:");
            for (TestStyle style : styles) {
                out.append(' ').append(style.label());
            }
        }
        out.append('\n');
        for (Map.Entry<Finding, String> finding : Classifier.moduleFindings(reports).entrySet()) {
            out.append("  ").append(finding.getKey().label()).append(": ").append(finding.getValue()).append('\n');
        }
        return out.toString();
    }
}
