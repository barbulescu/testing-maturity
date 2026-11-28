package ch.barbulescu.testability.classifier;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;

/**
 * Puts the reports of one module together. One module writes several reports: one per test
 * JVM when the build runs parallel forks (Gradle {@code maxParallelForks}, Surefire
 * {@code forkCount > 1}), and more from PIT's minions. Only all of them together say how the
 * module tests.
 */
public final class Reports {

    // Fields that are the same in every report of a module, so adding them up makes no sense.
    private static final Set<String> NOT_ADDED = Set.of("schemaVersion");

    private Reports() {
    }

    /**
     * Groups reports by module: the same {@code moduleDir} in the same project at the same
     * commit. Outside CI the project and commit are {@code null}, so {@code moduleDir} alone
     * decides. The key is a readable name for the module. Reports from two pipelines on the
     * same commit end up in one group, so pass the reports of one pipeline.
     */
    public static Map<String, List<JsonNode>> byModule(Collection<JsonNode> reports) {
        Map<String, List<JsonNode>> modules = new LinkedHashMap<>();
        for (JsonNode report : reports) {
            modules.computeIfAbsent(moduleName(report), name -> new ArrayList<>()).add(report);
        }
        return modules;
    }

    private static String moduleName(JsonNode report) {
        JsonNode ci = report.path("ci");
        String projectPath = ci.path("projectPath").asText(null);
        String commitSha = ci.path("commitSha").asText(null);
        String moduleDir = report.path("moduleDir").asText("(no moduleDir)");
        StringBuilder name = new StringBuilder();
        if (projectPath != null) {
            name.append(projectPath).append(':');
        }
        name.append(moduleDir);
        if (commitSha != null) {
            name.append(" @").append(commitSha, 0, Math.min(8, commitSha.length()));
        }
        return name.toString();
    }

    /**
     * Merges reports into one, as if a single JVM had run all their tests: counts are added
     * up, fields whose name starts with {@code max} take the highest value, flags are
     * {@code true} if any report has them, lists get every distinct entry, and any other
     * value (the CI context, versions, the build tool) comes from the first report that has
     * it. Don't merge PIT minions' reports with the others: their failed tests are killed
     * mutants.
     */
    public static JsonNode merge(Collection<JsonNode> reports) {
        ObjectNode merged = JsonNodeFactory.instance.objectNode();
        for (JsonNode report : reports) {
            if (report != null && report.isObject()) {
                mergeInto(merged, report);
            }
        }
        return merged;
    }

    private static void mergeInto(ObjectNode target, JsonNode source) {
        for (Entry<String, JsonNode> field : source.properties()) {
            String name = field.getKey();
            JsonNode value = field.getValue();
            JsonNode current = target.get(name);
            if (current == null || current.isNull()) {
                target.set(name, value.deepCopy());
            } else if (current.isObject() && value.isObject()) {
                mergeInto((ObjectNode) current, value);
            } else if (current.isArray() && value.isArray()) {
                addMissing((ArrayNode) current, value);
            } else if (current.isIntegralNumber() && value.isIntegralNumber() && !NOT_ADDED.contains(name)) {
                target.put(name, name.startsWith("max")
                        ? Math.max(current.asLong(), value.asLong())
                        : current.asLong() + value.asLong());
            } else if (current.isBoolean() && value.isBoolean()) {
                target.put(name, current.asBoolean() || value.asBoolean());
            }
        }
    }

    private static void addMissing(ArrayNode target, JsonNode source) {
        for (JsonNode element : source) {
            boolean present = false;
            for (JsonNode existing : target) {
                present |= existing.equals(element);
            }
            if (!present) {
                target.add(element.deepCopy());
            }
        }
    }
}
