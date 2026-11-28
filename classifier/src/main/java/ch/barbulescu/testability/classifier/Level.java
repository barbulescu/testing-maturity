package ch.barbulescu.testability.classifier;

public enum Level {

    NO_VISIBILITY(0, "no report produced - module isn't measurable by the probe"),
    TESTS_RUN(1, "tests exist and ran, but the run wasn't clean "
            + "(a failure, a flaky or retrying test, or a probe error)"),
    TESTS_PASS_CLEANLY(2, "tests ran, all passed, and the probe reported no errors of its own"),
    INTEGRATION_AWARE(3, "level 2, plus evidence of real integration testing "
            + "(Testcontainers in use, a booted Spring Boot context, or a context pointed at external infrastructure)"),
    PRODUCTION_LIKE(4, "level 3, plus tests against real infrastructure (Testcontainers or @ServiceConnection) "
            + "and no embedded database or Kafka standing in for it"),
    MUTATION_VERIFIED(5, "level 4, plus mutation testing with PIT for the same module");

    private final int number;
    private final String description;

    Level(int number, String description) {
        this.number = number;
        this.description = description;
    }

    public int number() {
        return number;
    }

    public String description() {
        return description;
    }
}
