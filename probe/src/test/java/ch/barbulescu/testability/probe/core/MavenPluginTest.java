package ch.barbulescu.testability.probe.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Booter files laid out the way Surefire 3.5 and Failsafe 3.5 write them. */
class MavenPluginTest {

    @TempDir
    Path temp;

    @Test
    void failsafeWritesItsOwnReportsDirectory() throws IOException {
        Path dir = booterDirectory(temp.resolve("target/surefire"), "/work/target/failsafe-reports");

        assertEquals("FAILSAFE", MavenPlugin.detect(commandLine(dir)));
    }

    @Test
    void surefireWritesItsOwnReportsDirectory() throws IOException {
        Path dir = booterDirectory(temp.resolve("target/surefire"), "/work/target/surefire-reports");

        assertEquals("SUREFIRE", MavenPlugin.detect(commandLine(dir)));
    }

    @Test
    void aDirectoryWithSpacesIsFound() throws IOException {
        Path dir = booterDirectory(temp.resolve("my project/target/surefire"), "C:\\\\work\\\\target\\\\failsafe-reports");

        assertEquals("FAILSAFE", MavenPlugin.detect(commandLine(dir)));
    }

    @Test
    void withoutTheManifestOnlyJarTheBooterIsTheMainClass() throws IOException {
        Path dir = booterDirectory(temp.resolve("my project/target/surefire"), "/work/target/failsafe-reports");

        assertEquals("FAILSAFE", MavenPlugin.detect("org.apache.maven.surefire.booter.ForkedBooter " + dir
                + " 2026-11-28T19-26-32_475-jvmRun1 surefire-20261128192632521_1tmp surefire_0-20261128192632521_2tmp"));
        assertNull(MavenPlugin.detect("org.apache.maven.surefire.booter.ForkedBooter " + dir));
    }

    @Test
    void aReportsDirectoryOfTheBuildsOwnTellsNothing() throws IOException {
        Path dir = booterDirectory(temp.resolve("target/surefire"), "/work/target/test-reports");

        assertNull(MavenPlugin.detect(commandLine(dir)));
    }

    @Test
    void anythingButAForkedBooterTellsNothing() {
        assertNull(MavenPlugin.detect(null));
        assertNull(MavenPlugin.detect("worker.org.gradle.process.internal.worker.GradleWorkerMain 'Gradle Test Executor 1'"));
        assertNull(MavenPlugin.detect("org.codehaus.plexus.classworlds.launcher.Launcher -B test"));
        // The booter's files are gone, or were never there.
        assertNull(MavenPlugin.detect(temp + "/surefirebooter-1_3.jar " + temp + " 2026-jvmRun1 surefire-1_1tmp surefire_0-1_2tmp"));
    }

    @Test
    void theseTestsRunInTheBuildsOwnTestTask() {
        boolean maven = "MAVEN".equals(System.getProperty("testability.probe.test.buildTool"));
        assertEquals(maven ? "SUREFIRE" : null, MavenPlugin.detect());
    }

    private static Path booterDirectory(Path dir, String reportsDirectory) throws IOException {
        Files.createDirectories(dir);
        Files.write(dir.resolve("surefirebooter-20261128192632521_3.jar"), new byte[0]);
        Files.write(dir.resolve("surefire-20261128192632521_1tmp"),
                ("#surefire\nreportsDirectory=" + reportsDirectory.replace(":", "\\:") + "\nforkNumber=1\n")
                        .getBytes(StandardCharsets.ISO_8859_1));
        Files.write(dir.resolve("surefire_0-20261128192632521_2tmp"), "basedir=/work\n".getBytes(StandardCharsets.ISO_8859_1));
        return dir;
    }

    private static String commandLine(Path dir) {
        return dir.resolve("surefirebooter-20261128192632521_3.jar") + " " + dir
                + " 2026-11-28T19-26-32_475-jvmRun1 surefire-20261128192632521_1tmp surefire_0-20261128192632521_2tmp";
    }
}
