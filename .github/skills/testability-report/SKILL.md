---
name: testability-report
description: Explain testability-probe JSON reports (testability-probe-<workerId>.json), work out each module's level and findings, and give prioritized, concrete guidance on how to improve the tests of the application that produced them. Use when asked what a report means, what level a module is at, why it isn't at the next level, or how to improve its tests.
---

Use this skill to read the JSON reports that the testability probe writes (`testability-probe-<workerId>.json`), explain what they say about how an application's tests run, and tell the team what to improve first.

The probe records **facts** only. A report never contains test names, class names or exception messages, only counts, flags and exception **types**. Keep your explanations to what the facts support, and say so when a conclusion needs a look at the code.

## Sources of truth

- If this repository's `README.md` is in the workspace, it is the authoritative description of every field ("Report schema" and "How to read it"), the blind spots, and the reference classifier ("Classifier (reference)"). Read the relevant sections before you explain a field you are unsure about. Don't contradict it.
- The reference classifier is in `classifier/src/main/java/ch/barbulescu/testability/classifier/`: `Classifier.java` (levels, styles, findings and their thresholds), `Reports.java` (grouping and merging), `Level.java`, `Finding.java`, `TestStyle.java`. If the code and this skill disagree, the code wins. Its rules are examples, not canonical. If the user's organization has its own rules, use those.
- If the application's source code is in the workspace, use it: find the tests behind a count (see "Finding the cause in the code") and point to files and lines. Without the code, give the guidance in general terms and say which searches would find the cause.

## Step 1: Get the reports

Ask for the reports if none were given: pasted JSON, file paths, or a directory. Reports go to `-Dtestability.probe.dir`, the `TESTABILITY_PROBE_DIR` environment variable, or `java.io.tmpdir`. Ask for **all** reports of a build, not just one: parallel forks and PIT each write their own.

If this repository is in the workspace and you can run commands, run the reference classifier first and build your explanation on its output:

```bash
./gradlew -q :classifier:installDist
classifier/build/install/classifier/bin/classifier <directory-or-report-files>
```

It prints one line per module (level and styles), then one indented line per finding:

```
group/payments:services/payments @abc12345 (3 reports, 1 from PIT): LEVEL_3 (…) styles: mutation-testing parameterized
  embedded-database: 2 test classes on an embedded database instead of the configured one
  many-contexts: 6 contexts loaded, 24600 ms in all, ~4100 ms each
```

If you can't run it, apply the rules below by hand, the same way.

## Step 2: Group and merge

1. **Check `schemaVersion`.** This guidance is for schema version 1. For another version, say that fields may differ.
2. **Group reports by module:** the same `moduleDir` in the same `ci.projectPath` at the same `ci.commitSha`. Outside CI the `ci` fields are `null`, so `moduleDir` alone decides. Reports from two pipelines on the same commit would be counted twice: use one pipeline's reports.
3. **Set aside PIT minion reports** (`"runner": "PITEST"`). Their failed tests are killed mutants, not broken tests, and their `buildTool` is `UNKNOWN`. They only show that the module runs mutation testing, which matters for level 5.
4. **Merge the remaining reports of a module** as if one JVM had run all their tests:
   - counts are added up (`tests.succeeded`, `spring.contextsLoaded`, `mocking.testsUsingSpies`, every bucket of `byDuration` and `testsByMockCount`, …)
   - fields whose name starts with `max` take the highest value (`maxConcurrentTests`, `maxMocksPerTest`, `maxTestDurationMs`, `bootStarts.maxDurationMs`)
   - flags are `true` if any report has them (`used.testcontainers`, `used.wiremock`, `onClasspath.*`, `coverage.jacoco`)
   - lists get every distinct entry (`probeErrors`, `bootStarts.failureRootCauses`)
   - anything else (CI context, versions, build tool) comes from the first report that has it
   - Surefire's and Failsafe's reports of a module (`mavenPlugin` `SUREFIRE` and `FAILSAFE`) are merged too: Failsafe's are the module's integration tests. Look at them apart when the question is about unit tests or integration tests only.
5. **Watch for Gradle's test-retry plugin.** It reruns failed tests in a **new JVM**, so neither report counts a flaky test. Two reports for one module in one job (`ci.jobId`), where one has `tests.failed > 0`, and the build passed, mean a retry: treat it as a flaky test. You can't tell it apart from a failing parallel fork without the build's outcome, so ask.

## Step 3: Level and styles

The levels form one ladder; each requires the one before it. Use these unless the user gave other rules:

| Level | Condition |
|---|---|
| `LEVEL_0` NO_VISIBILITY | No report, no `tests` section, or zero tests recorded (`succeeded + failed + skipped + aborted == 0`). Also a module with only PIT minion reports: nothing shows the build's own tests |
| `LEVEL_1` TESTS_RUN | Tests ran, but `tests.failed > 0`, `tests.failedContainers.count > 0`, `tests.flakyTests > 0`, `tests.retryingTestMethods > 0`, `probeErrors` not empty, or `tests.succeeded == 0` |
| `LEVEL_2` TESTS_PASS_CLEANLY | Tests ran, all passed, no retrying tests, no probe errors. `aborted` (failing assumptions) isn't a failure |
| `LEVEL_3` INTEGRATION_AWARE | Level 2, plus `used.testcontainers`, `spring.bootTestClasses > 0`, `spring.serviceConnectionClasses > 0`, `spring.dynamicPropertySourceClasses > 0` or `used.wiremock`. `onClasspath.wiremock` alone doesn't count |
| `LEVEL_4` PRODUCTION_LIKE | Level 3, plus real infrastructure (`used.testcontainers` or `spring.serviceConnectionClasses > 0`), and `spring.testDatabaseReplacedClasses == 0` and `spring.embeddedKafkaClasses == 0` |
| `LEVEL_5` MUTATION_VERIFIED | Level 4, plus at least one PIT minion report for the module. A single report can never reach it |

Always say **what blocks the next level**, with the field and its value. That's usually the most useful sentence in the answer, for example: "Level 3, not 4: `spring.testDatabaseReplacedClasses` is 2, so two test classes run on H2 instead of the configured database."

Test styles describe how a module tests, not how well, and don't change the level: `property-based` (`tests.byEngine.jqwik`), `architecture-rules` (`archunit`), `bdd` (`cucumber`), `specification` (`spock`, `kotest`), `mutation-testing` (a PIT minion report), `integration-test-phase` (a report with `"mavenPlugin": "FAILSAFE"`), and `parameterized`, `dynamic`, `nested` (a count above 0 in `tests.style`).

## Step 4: Findings

Findings are what the reports show that is worth fixing, next to the level. They don't change the level, because they point at problems one ladder can't rank against each other. The reference classifier reports these (thresholds are examples):

| Finding | Shown when | Area |
|---|---|---|
| `embedded-database` | `spring.testDatabaseReplacedClasses > 0` | infrastructure |
| `embedded-kafka` | `spring.embeddedKafkaClasses > 0` | infrastructure |
| `rolled-back-transactions` | `spring.transactionalTestClasses > spring.commitTestClasses` | infrastructure |
| `committing-tests` | `spring.commitTestClasses > 0` | test isolation |
| `many-contexts` | `spring.contextsLoaded >= 4` | Spring cost |
| `dirties-context` | `spring.dirtiesContextClasses + dirtiesContextMethods > 0` | Spring cost |
| `many-mock-beans` | `spring.mockBeanFields >= 3 × spring.testClasses` | Spring cost, mocking |
| `many-mocks` | `testsByMockCount` `6-9` + `10+` > 0 | mocking |
| `static-mocks` | `testsUsingStaticMocks > 0` | mocking |
| `deep-stubs` | `testsUsingDeepStubs > 0` | mocking |
| `lenient-mocks` | `testsUsingLenientMocks > 0` | mocking |
| `spies` | `testsUsingSpies > 0` | mocking |
| `pinned-interactions` | `testsVerifyingNoMoreInteractions > 0` | mocking |
| `powermock` | `onClasspath.powermock` | mocking |
| `no-assertions` | `tests.code.withoutAssertions > 0` | test code |
| `sleeping-tests` | `tests.code.sleeping > 0` | test code |
| `nondeterministic-inputs` | `tests.code.readingClock + unseededRandom > 0` | test code |
| `fixed-order` | `tests.fixedOrderClasses > 0` | JUnit |
| `slow-tests` | `byDuration` `1s-10s` + `10s+` > 0 | JUnit |
| `disabled-tests` | `tests.skipped > 0` | JUnit |
| `junit4` | `spring.junit4Classes` or `tests.byEngine.junit-vintage` > 0 | JUnit |
| `outdated-spring-boot` | `versions.springBoot` below 3 | versions |
| `coverage-not-measured` | `coverage.jacoco == false` | coverage |

You may also point out signals the classifier doesn't report, when the numbers support it: `onClasspath.testcontainers` without `used.testcontainers`, `onClasspath.embeddedMongo`, `bootTestsByWebEnvironment` with only `MOCK`, `testsUsingOnlyClassLevelMocks`, a high share of tests verifying interactions, or tests that could run in parallel but don't. Label them as your own observations, not findings.

## Interpretation rules that are easy to get wrong

- `onClasspath.*` means **present**, not used. Testcontainers and WireMock are often inherited from a parent POM. Only `used.testcontainers` shows that Testcontainers talked to Docker. It stays `false` when `@Testcontainers(disabledWithoutDocker = true)` found no Docker: then look at `tests.skipped`. `used.wiremock` shows that a test class that ran declared a WireMock server, or that a test called WireMock. WireMock stands in for a remote service, so it counts for level 3, not level 4.
- A missing section means its adapter never ran, not that its counts are zero. No `spring` section can mean a custom `@TestExecutionListeners` replaced Spring's defaults. No `tests` section under Surefire's JUnit 4 provider means the JUnit Platform never ran.
- If `mocking.mockitoObserved` and `mocking.mockkObserved` are both `false`, every mock count is meaningless. If `mockitoVerificationsObserved` is `false` (Mockito older than `VerificationListener`), `testsVerifyingInteractions` misses plain `verify` calls. EasyMock and JMockit are only seen on the classpath (`onClasspath.easymock`, `onClasspath.jmockit`): their mocks aren't counted, so mock counts are too low when they're there.
- Mock counts are best effort: mocks created on another thread aren't counted, and a mock defined in a `@TestConfiguration` counts only for the first class that loads that context.
- `testsUsingOnlyClassLevelMocks` includes Spring test classes whose mocks are all `@MockBean`/`@MockitoBean` fields, so it's high in most Spring applications. Don't call it a problem without looking at plain tests.
- `coverage.jacoco` says whether JaCoCo's agent reached the test JVM, not how much code is covered. The percentages are in the build's own JaCoCo report.
- `spring.contextsLoaded` counts distinct contexts, not test classes. `contextLoadMs / contextsLoaded` is the average cost of each extra context. A context that failed to load isn't counted or timed.
- `tests.failures.assertion` means a test caught a problem. `tests.failures.error` means the test or its environment broke before it could check anything. A Spring context that fails to load shows up as `java.lang.IllegalStateException` for every test that needed it, and with Boot its root cause is in `bootStarts.failureRootCauses`.
- `tests.failedContainers.count` counts classes (or templates, or engines) that failed themselves, typically in `@BeforeAll`/`@BeforeClass`. Their tests never started and are in no other count, not even `failed`: `testsNotRun` says how many. A module can have `failed == 0` and still a whole class that never ran.
- `tests.code.withoutAssertions` is an upper bound, read from bytecode: a check made in a class outside the test sources (a `testFixtures` jar, a library) or through a method reference isn't seen. A smoke test such as `contextLoads()` legitimately has none. Compare it to `tests.code.scanned`, which covers Jupiter and JUnit 4 tests only.
- `tests.aborted` counts failing assumptions and attempts a retrying extension gave up on. It isn't a failure, but many aborted tests mean tests that don't run in that environment.
- `tests.skipped` counts disabled tests the way the build tool does. A disabled `@ParameterizedTest` counts as one. Tests disabled by commenting them out are invisible.
- `tests.byDuration` runs from a test's start to its finish, including `@BeforeEach`/`@AfterEach`, but excluding `@BeforeAll` and Spring context loading.
- `tests.parallel.maxConcurrentTests` above 1 with no failures shows that tests don't share state that breaks when they run together. Separate JVMs (forks) don't count together.

## Improvement playbook

Bring up only the signals that are present, and quote the numbers ("7 of 12 Spring test classes…", "6 contexts at ~4.1 s each"). For each, give the evidence, why it matters, and the concrete change.

### Getting a report at all (level 0)

- **No report at all.** The probe isn't on the test runtime classpath, or no test JVM ran:
  - Maven: a `test`-scoped dependency in `<dependencies>`, not only in `<dependencyManagement>`, or the Maven extension (`-Dmaven.ext.class.path=…/testability-probe-maven-extension-<version>.jar`).
  - Gradle: `testRuntimeOnly("ch.barbulescu.testability:testability-probe:<version>")`, ideally in a convention plugin.
  - Blind spots, where no report is expected: plain JUnit 4 without Spring and without the JUnit Platform (add `junit-vintage-engine` and run on the JUnit Platform: `useJUnitPlatform()` in Gradle, Surefire 2.22+ in Maven), a module without test sources, and Surefire 2.21 or older with Jupiter tests, which silently never run (upgrade Surefire to 3.x).
- **A report with zero tests, or `succeeded == 0`.** Everything was skipped or nothing was discovered: check includes/excludes, test class naming (`*Test`, `*Tests`, `*IT` with Failsafe), and disabled classes.

### Clean runs (level 1 → 2)

- **`failures.error` dominated by `java.lang.IllegalStateException`, with `bootStarts.failed > 0`.** The Spring context doesn't start in tests. Read `bootStarts.failureRootCauses`:
  - `java.net.UnknownHostException`, `java.net.ConnectException`, `SocketTimeoutException`: the context reaches a real host at startup. Point it at a container (Testcontainers with `@ServiceConnection` or `@DynamicPropertySource`), at WireMock, or set a test property. Beans that connect eagerly can be made `@Lazy` or moved behind a health check.
  - `BeanCreationException`/`NoSuchBeanDefinitionException` root causes: a missing bean or property in the test configuration, often a slice test that needs an `@Import` or a `@MockitoBean`.
- **Other `failures.error` types** (`NullPointerException`, `java.nio.file.NoSuchFileException`, …). The test or its setup is broken, or it depends on the machine: files, ports, time zone, locale, environment variables. Make the test bring what it needs (`@TempDir`, random ports, a fixed `Clock`).
- **`failedContainers.count > 0`.** Class-level setup or cleanup throws: a container or server that doesn't start in `@BeforeAll`, a static resource, a broken `@MethodSource`. `failedContainers.byType` says what was thrown, and `testsNotRun` how many tests that cost. Fix the setup first, since those tests give no signal at all. Move setup that can fail into the tests that need it, or make the missing dependency available.
- **`failures.assertion > 0`.** Real failures: the build shouldn't be green with them. If the build passed anyway, look for `testFailureIgnore`, `ignoreFailures = true` or `continue-on-error` in CI.
- **`flakyTests > 0`.** Fix the cause, don't rerun: shared state between tests (static fields, a shared database without cleanup), test order, wall-clock time, concurrency, or waiting with `Thread.sleep`. Surefire's `rerunFailingTestsCount` and Gradle's test-retry plugin keep the build green but leave the flakiness.
- **`retryingTestMethods > 0`.** `@RetryingTest` (JUnit Pioneer) and `@RepeatedIfExceptionsTest` (rerunner-jupiter) hide flakiness even when the first attempt passes. Remove them once the cause is fixed. `repeatedTestMethods` (`@RepeatedTest`) is fine: it's usually there to catch flakiness.
- **`probeErrors` not empty.** A probe problem, not the application's. Rerun with `-Dtestability.probe.debug=true` and report the exception types to the probe's maintainers.
- **High `aborted`.** An assumption fails in this environment, typically Docker missing in CI. Make Docker available, or accept that those tests don't run there and say so.

### Real infrastructure (level 2 → 3 → 4)

- **`onClasspath.testcontainers` true, `used.testcontainers` false.** The dependency is there but unused, or `disabledWithoutDocker` skipped the tests (check `skipped`). Either use it or remove it from the module.
- **No integration evidence at all (stuck at level 2).** Add at least one `@SpringBootTest` that starts the real application context, and use Testcontainers for its database or broker.
- **`embedded-database`.** Tests run on H2/HSQLDB/Derby while production runs another database. SQL dialects, constraints, locking and migrations differ, so these tests miss real bugs. Use the real database in a container:

  ```java
  @DataJpaTest
  @AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
  @Testcontainers
  class OrderRepositoryTest {
      @Container
      @ServiceConnection
      static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");
  }
  ```

  `@ServiceConnection` needs Boot 3.1+. On older Boot, use `@DynamicPropertySource` to set `spring.datasource.url`, `username` and `password`. Keep one shared container (a static field in a base class, or Testcontainers' singleton pattern) so contexts stay cacheable.
- **`embedded-kafka`.** Prefer the Testcontainers Kafka module (`KafkaContainer` with `@ServiceConnection`), which runs the broker version production uses.
- **`onClasspath.embeddedMongo`** (Flapdoodle). Same reasoning: `MongoDBContainer`.
- **`bootTestsByWebEnvironment` all `MOCK`.** No test goes through a real HTTP server, so serialization, filters, security and error handling over the wire are only partly tested. Add a few `@SpringBootTest(webEnvironment = RANDOM_PORT)` tests for the critical endpoints, with `TestRestTemplate` or `WebTestClient`.
- **Outgoing HTTP clients without WireMock** (`used.wiremock` false). Test the clients against WireMock (or OkHttp's MockWebServer), including timeouts and error responses. `onClasspath.wiremock` true with `used.wiremock` false means the dependency is there but no test starts a server: use it or remove it.
- **From level 4 to 5.** Add PIT (`pitest-maven` with `pitest-junit5-plugin`, or the `info.solidsoft.pitest` Gradle plugin), starting with the core domain packages (`targetClasses`) to keep it fast.

### Spring test cost

- **`many-contexts`.** Every distinct combination of `@MockBean`/`@MockitoBean` fields, properties, profiles, `@Import`s and context initializers creates a new context. Use the average (`contextLoadMs / contextsLoaded`) to show the cost. Move shared mock beans and configuration into one abstract base class or a meta-annotation, so classes share one cached context. Check that `spring.test.context.cache.maxSize` (default 32) isn't lowered.
- **`rolled-back-transactions`.** Rolling back after each test is a fine default for isolation, so don't call it wrong on its own. Point out what it hides: constraints and triggers checked at commit, JPA flushes (an insert that would fail at commit passes), `@TransactionalEventListener`s that never fire, and lazy loading that works only because the test holds the transaction open. Suggest a few tests of the critical write paths without `@Transactional` (call `entityManager.flush()`, or clean up in `@AfterEach` / with `@Sql`), and never combine `@Transactional` with a `RANDOM_PORT` test: the server's thread doesn't take part in the test's transaction, so nothing is rolled back.
- **`committing-tests`.** `@Commit`/`@Rollback(false)` leave rows behind for every later test, a common cause of order-dependent and flaky tests. Clean up explicitly (`@Sql(executionPhase = AFTER_TEST_METHOD)`, truncating tables in `@AfterEach`), or use a fresh container per test class.
- **`dirties-context`.** Each `@DirtiesContext` throws a context away, and the tests after it rebuild one. Reset state explicitly instead: `@Transactional` tests that roll back, cleaning tables in `@BeforeEach`, `Mockito.reset` on mock beans (Spring resets them after each test by default), or clearing caches.
- **`many-mock-beans`.** A `@SpringBootTest` that mocks most beans tests little real code while paying for a full context. Either make it a real integration test (real beans, containers), or a plain unit test that creates the class with its collaborators in the constructor.
- **Many `bootTestClasses` and few `sliceTestClasses`.** Use slices for one layer (`@WebMvcTest`, `@WebFluxTest`, `@DataJpaTest`, `@JdbcTest`, `@JsonTest`, `@RestClientTest`) and plain unit tests for logic that needs no Spring at all.
- **High `bootStarts.maxDurationMs`.** Find slow startup work (eager connections, schema creation, large component scans) and make it lazy or move it out of the test configuration.

### Mocking

- **`many-mocks`.** The class under test has too many collaborators, or the test knows too much about how it's wired. Split the class by responsibility, or test a larger unit with fakes (an in-memory repository) instead of a mock per collaborator. `testsByOwnMockCount` shows whether the test sets them up itself.
- **`static-mocks`.** Usually time, randomness, UUIDs, or static utilities. Inject a `java.time.Clock`, a `Supplier<UUID>`, or a small interface, and use a fixed or fake one in tests.
- **`deep-stubs`** (`RETURNS_DEEP_STUBS`). The code reaches through chains of objects (`a.getB().getC().value()`). Pass the value it actually needs, or add a method on the first object.
- **`lenient-mocks`.** Leniency hides stubbing the test no longer uses. Remove `lenient()`/`Strictness.LENIENT` and delete the stubs strict stubs then report as unused.
- **`spies`.** Partial mocks mix the object under test with stubs, so the test checks a half-real object. Extract the stubbed behaviour into a collaborator and mock that.
- **`powermock`.** PowerMock rewrites classes in its own class loader to mock statics, constructors and finals. It's no longer maintained, doesn't support JUnit 5 or current Mockito, and makes tests slow and fragile. Mockito's `mockStatic` and `mockConstruction` (Mockito 3.4+) cover most uses; better still, inject what the code now reaches statically.
- **`pinned-interactions`.** `verifyNoMoreInteractions`, `verifyNoInteractions` and `only()` break on any new call, even when the result is still right. Keep them only where "nothing else may happen" is a real requirement (no payment sent, no email). Otherwise assert on the result.
- **Many `testsVerifyingInteractions` compared to tests using mocks.** Prefer checking returned values and state over checking calls. Verify calls only for real side effects at the boundary (messages sent, external calls made).
- **`plainTestsUsingMocks` close to `plainTests`.** Nearly every unit test mocks something. Look for value objects and pure functions that need no mocks, and for repeated stubbing that a fake would replace.
- **`testsUsingOnlyClassLevelMocks` in plain tests.** Mocks in `@BeforeAll`, static fields, or a `PER_CLASS` instance carry stubbing and recorded calls from one test into the next. Create them per test.

### Test code

- **`no-assertions`.** These tests run code and pass whatever it returns: they only fail when it throws, so they add coverage without checking behaviour, and mutation testing would show most of their mutants surviving. Add an assertion on the result or the state the code changed. A test that's there to show something doesn't throw should say so with `assertDoesNotThrow`. A Spring Boot `contextLoads()` can stay, but one is enough. If many tests check in a shared helper outside the test sources, the count is too high: say so.
- **`nondeterministic-inputs`.** A test that reads the system clock or unseeded randomness runs against other inputs every time, so a failure may never come back when someone looks. Use fixed values: `Clock.fixed(...)` passed to the code (or `now(clock)`), a seeded `new Random(42)`, a fixed `UUID`, or jqwik/`@ParameterizedTest` when varied inputs are the point, which report the input that failed. If the code under test reads the clock itself, inject a `Clock` there too: that's the same cause as many `static-mocks`.
- **`sleeping-tests`.** A fixed sleep is either too short (flaky on a slow CI runner) or too long (slow everywhere). Wait for the condition instead: Awaitility's `await().atMost(5, SECONDS).until(...)` or `untilAsserted(...)`, a `CountDownLatch`, or a `CompletableFuture`'s `get` with a timeout. For time-based logic, inject a `Clock` and advance it. `tests.code.awaiting` above 0 means the module already uses Awaitility, so point to it. Connect it to `slow-tests` and `flakyTests` when they're present too.

### JUnit-level smells

- **`fixed-order`.** `@TestMethodOrder` (except `MethodOrderer.Random`) or `@FixMethodOrder` usually means tests depend on each other. Make each test set up its own state, then switch to random order to prove it.
- **`slow-tests`.** Typically `Thread.sleep`, polling with fixed delays, or real I/O in unit tests. Wait for a condition with Awaitility (`await().atMost(5, SECONDS).until(...)`), or inject a `Clock` and advance it. Integration tests over 1 s can be fine: say which kind they likely are, given the module's Spring and Testcontainers numbers.
- **`disabled-tests`.** Disabled tests rot. Give each an owner, then fix or delete it. A test disabled because Docker is missing in CI is an infrastructure problem.
- **`junit4`.** Migrate to JUnit Jupiter: OpenRewrite's `org.openrewrite.java.testing.junit5.JUnit4to5Migration` recipe does most of it. `SpringRunner` becomes `@ExtendWith(SpringExtension.class)`, implied by `@SpringBootTest`.
- **`parallel.enabled` false or `maxConcurrentTests` ≤ 1 with a long `tests.durationMs`.** Once tests don't share state, enable Jupiter's parallel execution in `junit-platform.properties`: `junit.jupiter.execution.parallel.enabled=true` and `junit.jupiter.execution.parallel.mode.classes.default=concurrent`. Mark classes that share state with `@Isolated` or `@ResourceLock`.
- **`timeoutClasses`/`timeoutMethods`.** Fine as a safety net. Many of them can point at tests that sometimes hang.

### Coverage and versions

- **`coverage-not-measured`.** JaCoCo's agent didn't reach the test JVM. With Maven, Surefire's `<argLine>` must include `@{argLine}` (for example `<argLine>@{argLine} -Xmx1g</argLine>`), and `forkCount=0` disables it. With Gradle, apply the `jacoco` plugin to the module that runs the tests.
- **`outdated-spring-boot`.** Spring Boot 2.x is out of open-source support. Upgrading brings `@ServiceConnection`, `@MockitoBean` and better Testcontainers support, which several fixes above rely on.
- **Styles worth suggesting where they fit:** `@ParameterizedTest` for tables of inputs, jqwik for invariants over generated inputs, ArchUnit for layering rules, PIT to check that tests actually assert something.

## Finding the cause in the code

When the application's source is in the workspace, search the test sources (`src/test`, `src/integrationTest`, …) for what a finding points at, and list the files you find:

| Finding or signal | Search for |
|---|---|
| `embedded-database` | `@AutoConfigureTestDatabase`, `@DataJpaTest`, `@JdbcTest`, `jdbc:h2`, `h2` in test resources and build files |
| `embedded-kafka` | `@EmbeddedKafka`, `spring-kafka-test` |
| `many-contexts` | the sets of `@MockBean`/`@MockitoBean` fields, `@TestPropertySource`, `@ActiveProfiles`, `@Import` and `properties =` per test class |
| `rolled-back-transactions` | `@Transactional` on test classes and methods, `@DataJpaTest`, `@JdbcTest`, and `webEnvironment = RANDOM_PORT` on the same classes |
| `committing-tests` | `@Commit`, `@Rollback(false)` |
| `dirties-context` | `@DirtiesContext` |
| `many-mock-beans` | `@MockBean`, `@MockitoBean`, `@SpyBean`, `@MockitoSpyBean` counted per class |
| `many-mocks` | classes with many `@Mock` fields or `mock(` calls |
| `static-mocks` | `mockStatic`, `mockConstruction`, `mockkStatic`, `mockkObject`, `mockkConstructor` |
| `deep-stubs` | `RETURNS_DEEP_STUBS` |
| `lenient-mocks` | `lenient()`, `Strictness.LENIENT`, `@MockitoSettings` |
| `spies` | `spy(`, `@Spy`, `@SpyBean`, `@MockitoSpyBean`, `spyk`, `CALLS_REAL_METHODS` |
| `pinned-interactions` | `verifyNoMoreInteractions`, `verifyNoInteractions`, `verifyZeroInteractions`, `only()` |
| `no-assertions` | test methods without `assert`, `assertThat`, `verify`, `expect`, `should` or `check` calls, and their helpers |
| `nondeterministic-inputs` | `LocalDate.now()`, `LocalDateTime.now()`, `Instant.now()`, `System.currentTimeMillis()`, `new Date()`, `new Random()`, `Math.random()`, `UUID.randomUUID()` in test sources |
| `powermock` | `org.powermock`, `@RunWith(PowerMockRunner.class)`, `@PrepareForTest` |
| `sleeping-tests` | `Thread.sleep`, `TimeUnit.*.sleep`, `SECONDS.sleep` in test sources and test helpers |
| `fixed-order` | `@TestMethodOrder`, `@FixMethodOrder`, `@Order` |
| `slow-tests` | `Thread.sleep`, `TimeUnit.*.sleep`, `SECONDS.sleep` |
| `disabled-tests` | `@Disabled`, `@Ignore`, `@DisabledIf*`, `disabledWithoutDocker` |
| `junit4` | `org.junit.Test`, `@RunWith`, `junit-vintage-engine` |
| retrying tests | `@RetryingTest`, `@RepeatedIfExceptionsTest`, `rerunFailingTestsCount`, `org.gradle.test-retry` |
| failed containers | `@BeforeAll`, `@AfterAll`, `@BeforeClass`, `@AfterClass`, `@ClassRule`, `@MethodSource` factories, and the class named by `failedContainers.byType` thrown there |
| context fails to start | the class named by the root cause type, and beans connecting at startup (`@PostConstruct`, `InitializingBean`, `ApplicationRunner`) |
| coverage not measured | `<argLine>` in Surefire's configuration without `@{argLine}`, `forkCount` |

## Answer format

1. **Verdict.** For each module: level and styles, one line each, with the reason, and what blocks the next level, for example "LEVEL_3: Testcontainers in use. Not level 4: 2 test classes run on an embedded database."
2. **What the report shows.** A short summary grouped by tests, Spring, mocking and infrastructure. Explain any field the user asked about in plain words.
3. **Top improvements.** Three to five, ordered by impact:
   1. what keeps the build from being trustworthy: failures, flakiness, retries, contexts that don't start
   2. what makes tests miss real bugs: embedded stand-ins, mock-heavy tests, pinned interactions
   3. speed and maintainability: Spring context cost, slow tests, JUnit 4, missing coverage

   For each: the evidence from the report, why it matters, and the concrete change, with file references when you have the code.
4. **What the reports can't tell.** Blind spots, missing sections and best-effort counts that limit the conclusions, and what to check by hand.

Be direct and specific. Don't pad the answer with signals that are absent or fine, beyond one line saying what looks healthy. With many modules, summarize them in a table (module, level, blocker to the next level, top finding) before going into the worst ones.
