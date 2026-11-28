package ch.barbulescu.testability.probe.junit;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Whether a test class starts a WireMock server for its tests. WireMock leaves nothing behind
 * once its server stops (its Jetty threads have Jetty's generic names and end with it), so the
 * class is read instead, by name: WireMock isn't needed at compile time.
 */
final class WireMockDetector {

    // @WireMockTest (WireMock's JUnit 5 extension), wiremock-spring-boot's @EnableWireMock before
    // and after it moved to the WireMock organization, and Spring Cloud Contract's.
    private static final Set<String> ANNOTATIONS = new HashSet<>(Arrays.asList(
            "com.github.tomakehurst.wiremock.junit5.WireMockTest",
            "org.wiremock.spring.EnableWireMock",
            "com.maciejwalkowiak.wiremock.spring.EnableWireMock",
            "org.springframework.cloud.contract.wiremock.AutoConfigureWireMock"));
    // WireMockRule and WireMockClassRule (JUnit 4) are WireMockServers too.
    private static final Set<String> SERVER_TYPES = new HashSet<>(Arrays.asList(
            "com.github.tomakehurst.wiremock.WireMockServer",
            "com.github.tomakehurst.wiremock.junit5.WireMockExtension"));

    private WireMockDetector() {
    }

    /**
     * One of the annotations on the class, its base classes or, for a {@code @Nested} class, its
     * enclosing classes, also through another annotation; or a field of a server type, static or
     * not, declared in any of them.
     */
    static boolean declaresWireMock(Class<?> testClass) {
        try {
            for (Class<?> outer = testClass; outer != null; outer = outer.getEnclosingClass()) {
                for (Class<?> current = outer; current != null && current != Object.class; current = current.getSuperclass()) {
                    if (hasAnnotation(annotationsOf(current), new HashSet<String>()) || hasServerField(current)) {
                        return true;
                    }
                }
            }
        } catch (LinkageError | RuntimeException e) {
            // A class the JVM can't fully resolve, such as an enclosing class that's missing.
        }
        return false;
    }

    /**
     * An annotation whose attributes reference a class that isn't on the classpath can't be
     * read; what it carries simply isn't found.
     */
    private static Annotation[] annotationsOf(Class<?> type) {
        try {
            return type.getDeclaredAnnotations();
        } catch (LinkageError | RuntimeException e) {
            return new Annotation[0];
        }
    }

    private static boolean hasAnnotation(Annotation[] annotations, Set<String> visited) {
        for (Annotation annotation : annotations) {
            Class<? extends Annotation> type = annotation.annotationType();
            if (ANNOTATIONS.contains(type.getName())) {
                return true;
            }
            if (!type.getName().startsWith("java.") && visited.add(type.getName())
                    && hasAnnotation(annotationsOf(type), visited)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasServerField(Class<?> type) {
        Field[] fields;
        try {
            fields = type.getDeclaredFields();
        } catch (LinkageError e) {
            return false; // a field's type is missing from the classpath
        }
        for (Field field : fields) {
            for (Class<?> current = field.getType(); current != null; current = current.getSuperclass()) {
                if (SERVER_TYPES.contains(current.getName())) {
                    return true;
                }
            }
        }
        return false;
    }
}
