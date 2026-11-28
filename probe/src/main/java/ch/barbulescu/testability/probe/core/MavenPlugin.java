package ch.barbulescu.testability.probe.core;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Which Maven plugin forked this JVM: Surefire, which runs a module's unit tests in the
 * {@code test} phase, or Failsafe, which runs its integration tests later, in the
 * {@code integration-test} phase. Both start the same booter, which doesn't say which plugin
 * started it. But the booter's command line names a properties file the plugin wrote for it,
 * and that file names the plugin's reports directory: {@code failsafe-reports} or
 * {@code surefire-reports}, unless the build set {@code reportsDirectory} itself.
 */
public final class MavenPlugin {

    private static final String BOOTER_JAR_PREFIX = "surefirebooter";
    private static final String BOOTER_MAIN_CLASS = "org.apache.maven.surefire.booter.ForkedBooter";
    // surefire-<timestamp>tmp holds the booter's settings, surefire_<n>-<timestamp>tmp the
    // system properties.
    private static final String BOOTER_PROPERTIES_PREFIX = "surefire-";
    private static final String BOOTER_PROPERTIES_SUFFIX = "tmp";

    private static volatile String detected;
    private static volatile boolean detectedOnce;

    private MavenPlugin() {
    }

    /**
     * {@code "SUREFIRE"}, {@code "FAILSAFE"}, or null: not a forked Maven test JVM
     * ({@code forkCount=0}, Gradle), or a reports directory of its own. Read once, while the
     * plugin's file is still there.
     */
    public static String detect() {
        if (!detectedOnce) {
            detected = detect(System.getProperty("sun.java.command"));
            detectedOnce = true;
        }
        return detected;
    }

    /**
     * The command line is {@code <dir>/surefirebooter-<id>.jar <dir> <dump name> <files>} with
     * the manifest-only jar Surefire uses by default, and {@code ForkedBooter <dir> <dump name>
     * <files>} without it ({@code useManifestOnlyJar=false}, {@code useSystemClassLoader=false},
     * the module path). {@code <dir>} may contain spaces, so it's taken from the jar's path, or
     * else as everything up to the dump name, which has none.
     */
    static String detect(String javaCommand) {
        if (javaCommand == null) {
            return null;
        }
        File directory;
        String arguments;
        if (javaCommand.startsWith(BOOTER_MAIN_CLASS + " ")) {
            arguments = javaCommand.substring(BOOTER_MAIN_CLASS.length() + 1);
            int dumpName = arguments.lastIndexOf(' ', firstBooterFile(arguments) - 2);
            if (dumpName <= 0) {
                return null;
            }
            directory = new File(arguments.substring(0, dumpName));
        } else {
            int jarEnd = javaCommand.indexOf(".jar ");
            if (jarEnd < 0) {
                return null;
            }
            File booterJar = new File(javaCommand.substring(0, jarEnd + 4));
            directory = booterJar.getParentFile();
            if (directory == null || !booterJar.getName().startsWith(BOOTER_JAR_PREFIX)) {
                return null;
            }
            arguments = javaCommand.substring(jarEnd + 5);
        }
        for (String argument : arguments.split(" ")) {
            if (argument.startsWith(BOOTER_PROPERTIES_PREFIX) && argument.endsWith(BOOTER_PROPERTIES_SUFFIX)) {
                return pluginOf(new File(directory, argument));
            }
        }
        return null;
    }

    /** Where the first of the booter's file names starts, or 0 when there is none. */
    private static int firstBooterFile(String arguments) {
        int start = arguments.indexOf(" " + BOOTER_PROPERTIES_PREFIX);
        return start < 0 ? 0 : start + 1;
    }

    private static String pluginOf(File booterProperties) {
        Properties properties = new Properties();
        try (InputStream in = new FileInputStream(booterProperties)) {
            properties.load(in);
        } catch (IOException e) {
            return null;
        }
        String reportsDirectory = properties.getProperty("reportsDirectory");
        if (reportsDirectory == null) {
            return null;
        }
        // Its last segment, whatever separator the OS that wrote it uses.
        String name = reportsDirectory.substring(Math.max(reportsDirectory.lastIndexOf('/'), reportsDirectory.lastIndexOf('\\')) + 1);
        if ("failsafe-reports".equals(name)) {
            return "FAILSAFE";
        }
        if ("surefire-reports".equals(name)) {
            return "SUREFIRE";
        }
        return null;
    }
}
