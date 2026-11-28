package ch.barbulescu.testability.probe.junit;

import ch.barbulescu.testability.probe.core.ClassFileCalls;

import java.io.IOException;
import java.io.InputStream;
import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What a test's own code calls, read from its bytecode without a bytecode library: the
 * {@link TestCallKinds} of every call it makes. Mockito runs {@code verifyNoMoreInteractions}
 * without telling any listener, and nothing at all reports an assertion, so this is the only
 * way to see them.
 * <p>
 * A test's calls are those of its method, and of the {@code @BeforeEach}/{@code @AfterEach}
 * (JUnit 4: {@code @Before}/{@code @After}) methods that run for it. Calls are followed into
 * the methods of the test class, its base classes and, for a {@code @Nested} class, its
 * enclosing classes; into the lambdas compiled out of those methods; and into any class of the
 * test sources, such as a shared helper or an anonymous class, which is every class loaded
 * from the same place as the test class. A call into any other class, such as a library, is
 * classified but not followed.
 */
final class TestCodeScanner {

    /** {@link #kindsOf} for a test whose method's bytecode couldn't be read. */
    static final int NOT_SCANNED = -1;

    private static final Set<String> LIFECYCLE_ANNOTATIONS = new HashSet<>(Arrays.asList(
            "org.junit.jupiter.api.BeforeEach", "org.junit.jupiter.api.AfterEach",
            "org.junit.Before", "org.junit.After"));
    private static final String JUNIT4_TEST = "org.junit.Test";
    private static final String JUNIT4_NO_EXPECTED_EXCEPTION = "org.junit.Test$None";

    private final Map<Class<?>, Map<String, List<ClassFileCalls.Call>>> callsByClass = new ConcurrentHashMap<>();
    private final Map<String, Integer> kindsByTest = new ConcurrentHashMap<>();

    /**
     * The {@link TestCallKinds} flags of every call the test makes, or {@link #NOT_SCANNED}.
     * A JUnit 4 {@code @Test(expected = ...)} counts as an assertion. Computed once per test
     * method, so every invocation of a {@code @ParameterizedTest} gets the same answer.
     */
    int kindsOf(Class<?> testClass, Method testMethod) {
        String key = testClass.getName() + "#" + testMethod.getName() + descriptorOf(testMethod);
        Integer kinds = kindsByTest.get(key);
        if (kinds == null) {
            try {
                kinds = scan(testClass, testMethod);
            } catch (RuntimeException | LinkageError | StackOverflowError e) {
                // A class file or a class the probe can't read, or helpers calling each other
                // deeper than the stack allows: the test is left out rather than the probe
                // reporting an error of its own.
                kinds = NOT_SCANNED;
            }
            kindsByTest.put(key, kinds);
        }
        return kinds;
    }

    private int scan(Class<?> testClass, Method testMethod) {
        Scan scan = new Scan(codeLocationOf(testClass), testClass.getClassLoader());
        List<Class<?>> receivers = receiversOf(testClass);
        if (!scan.follow(testClass, testMethod.getName() + descriptorOf(testMethod), receivers)) {
            return NOT_SCANNED;
        }
        for (Class<?> receiver : receivers) {
            for (Class<?> current = receiver; isScanned(current); current = current.getSuperclass()) {
                for (Method method : current.getDeclaredMethods()) {
                    if (isLifecycleMethod(method)) {
                        scan.follow(receiver, method.getName() + descriptorOf(method), receivers);
                    }
                }
            }
        }
        if (expectsException(testMethod)) {
            scan.kinds |= TestCallKinds.ASSERTS;
        }
        return scan.kinds;
    }

    /** One test's walk through the calls its code makes. */
    private final class Scan {

        private final URL testSources;
        private final ClassLoader loader;
        private final Set<String> visited = new HashSet<>();
        int kinds;

        Scan(URL testSources, ClassLoader loader) {
            this.testSources = testSources;
            this.loader = loader;
        }

        /**
         * Resolves {@code methodKey} like a virtual call on {@code receiver}, from it up through
         * its base classes, and follows its calls. False when no class declares it.
         */
        boolean follow(Class<?> receiver, String methodKey, List<Class<?>> receivers) {
            for (Class<?> current = receiver; isScanned(current); current = current.getSuperclass()) {
                Map<String, List<ClassFileCalls.Call>> calls = callsOf(current);
                List<ClassFileCalls.Call> methodCalls = calls.get(methodKey);
                if (methodCalls == null) {
                    continue;
                }
                if (visited.add(current.getName() + "#" + methodKey)) {
                    for (ClassFileCalls.Call call : methodCalls) {
                        followCall(call, receivers);
                    }
                    followLambdas(current, calls, methodKey, receivers);
                }
                return true;
            }
            return false;
        }

        private void followCall(ClassFileCalls.Call call, List<Class<?>> receivers) {
            kinds |= TestCallKinds.of(call);
            Class<?> callReceiver = receiverFor(call.owner, receivers);
            if (callReceiver != null) {
                follow(callReceiver, call.name + call.descriptor, receivers);
                return;
            }
            Class<?> helper = testSourcesClass(call.owner);
            if (helper == null) {
                return;
            }
            if ("<init>".equals(call.name) && isAnonymous(helper)) {
                // An anonymous class, or a lambda Kotlin compiled into a class: what it does
                // runs later, through an interface method the bytecode doesn't name here.
                for (String methodKey : callsOf(helper).keySet()) {
                    follow(helper, methodKey, receiversOf(helper));
                }
            } else {
                follow(helper, call.name + call.descriptor, receiversOf(helper));
            }
        }

        /** javac names a lambda after the method it's in, {@code lambda$name$0}; Kotlin {@code name$lambda$0}. */
        private void followLambdas(Class<?> declaringClass, Map<String, List<ClassFileCalls.Call>> calls,
                String methodKey, List<Class<?>> receivers) {
            String name = methodKey.substring(0, methodKey.indexOf('('));
            String javaPrefix = "lambda$" + name + "$";
            String kotlinPrefix = name + "$lambda";
            for (String candidate : new ArrayList<>(calls.keySet())) {
                if (candidate.startsWith(javaPrefix) || candidate.startsWith(kotlinPrefix)) {
                    follow(declaringClass, candidate, receivers);
                }
            }
        }

        /** A class loaded from where the test class was, or null for any other class. */
        private Class<?> testSourcesClass(String owner) {
            if (testSources == null || loader == null || owner.startsWith("java/") || owner.startsWith("[")) {
                return null;
            }
            try {
                Class<?> type = Class.forName(owner.replace('/', '.'), false, loader);
                return isScanned(type) && testSources.equals(codeLocationOf(type)) ? type : null;
            } catch (ClassNotFoundException | LinkageError | RuntimeException e) {
                return null;
            }
        }
    }

    /** The test class, then the classes enclosing it as far as an inner ({@code @Nested}) class reaches. */
    private static List<Class<?>> receiversOf(Class<?> testClass) {
        List<Class<?>> receivers = new ArrayList<>();
        for (Class<?> current = testClass; current != null; current = current.getEnclosingClass()) {
            receivers.add(current);
            if (Modifier.isStatic(current.getModifiers())) {
                break;
            }
        }
        return receivers;
    }

    /** The receiver whose hierarchy declares {@code owner}, or null for a class outside the test's. */
    private static Class<?> receiverFor(String owner, List<Class<?>> receivers) {
        String className = owner.replace('/', '.');
        for (Class<?> receiver : receivers) {
            for (Class<?> current = receiver; isScanned(current); current = current.getSuperclass()) {
                if (current.getName().equals(className)) {
                    return receiver;
                }
            }
        }
        return null;
    }

    private Map<String, List<ClassFileCalls.Call>> callsOf(Class<?> type) {
        Map<String, List<ClassFileCalls.Call>> calls = callsByClass.get(type);
        if (calls == null) {
            calls = readCalls(type);
            callsByClass.put(type, calls);
        }
        return calls;
    }

    private static Map<String, List<ClassFileCalls.Call>> readCalls(Class<?> type) {
        ClassLoader loader = type.getClassLoader();
        String resource = type.getName().replace('.', '/') + ".class";
        try (InputStream in = loader == null ? null : loader.getResourceAsStream(resource)) {
            return in == null ? Collections.<String, List<ClassFileCalls.Call>>emptyMap() : ClassFileCalls.read(in);
        } catch (IOException | RuntimeException e) {
            return Collections.emptyMap();
        }
    }

    /** The JDK's classes never call anything for the test. */
    private static boolean isScanned(Class<?> type) {
        return type != null && type != Object.class && type.getClassLoader() != null && !type.isInterface();
    }

    private static URL codeLocationOf(Class<?> type) {
        CodeSource codeSource = type.getProtectionDomain().getCodeSource();
        return codeSource == null ? null : codeSource.getLocation();
    }

    /** Some Kotlin class names make {@code isAnonymousClass} throw on Java 8. */
    private static boolean isAnonymous(Class<?> type) {
        try {
            return type.isAnonymousClass();
        } catch (InternalError e) {
            return false;
        }
    }

    private static boolean isLifecycleMethod(Method method) {
        for (Annotation annotation : method.getAnnotations()) {
            if (LIFECYCLE_ANNOTATIONS.contains(annotation.annotationType().getName())) {
                return true;
            }
        }
        return false;
    }

    /** JUnit 4's {@code @Test(expected = ...)}, read by name: the test fails unless it throws. */
    static boolean expectsException(Method method) {
        for (Annotation annotation : method.getAnnotations()) {
            if (!JUNIT4_TEST.equals(annotation.annotationType().getName())) {
                continue;
            }
            try {
                Object expected = annotation.annotationType().getMethod("expected").invoke(annotation);
                return expected instanceof Class && !JUNIT4_NO_EXPECTED_EXCEPTION.equals(((Class<?>) expected).getName());
            } catch (ReflectiveOperationException | RuntimeException e) {
                return false;
            }
        }
        return false;
    }

    static String descriptorOf(Method method) {
        StringBuilder descriptor = new StringBuilder("(");
        for (Class<?> parameter : method.getParameterTypes()) {
            descriptor.append(descriptorOf(parameter));
        }
        return descriptor.append(')').append(descriptorOf(method.getReturnType())).toString();
    }

    private static String descriptorOf(Class<?> type) {
        if (type.isArray()) {
            return type.getName().replace('.', '/');
        }
        if (!type.isPrimitive()) {
            return "L" + type.getName().replace('.', '/') + ";";
        }
        if (type == void.class) {
            return "V";
        }
        if (type == boolean.class) {
            return "Z";
        }
        if (type == long.class) {
            return "J";
        }
        return String.valueOf(Character.toUpperCase(type.getName().charAt(0)));
    }
}
