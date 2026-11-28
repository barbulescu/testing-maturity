package ch.barbulescu.testability.probe.junit;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.junit.WireMockRule;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import org.junit.jupiter.api.Test;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The fixtures are only read: no server is ever created or started. */
class WireMockDetectorTest {

    @WireMockTest
    static class AnnotatedFixture {
    }

    @Retention(RetentionPolicy.RUNTIME)
    @WireMockTest
    @interface WithStubServer {
    }

    @WithStubServer
    static class MetaAnnotatedFixture {
    }

    @SuppressWarnings("unused")
    static class ExtensionFieldFixture {
        static WireMockExtension wireMock;
    }

    @SuppressWarnings("unused")
    static class ServerFieldFixture {
        WireMockServer server;
    }

    @SuppressWarnings("unused")
    static class RuleFieldFixture {
        WireMockRule rule;
    }

    static class SubclassFixture extends ServerFieldFixture {
    }

    @WireMockTest
    static class EnclosingFixture {
        class Nested {
        }
    }

    @SuppressWarnings("unused")
    static class PlainFixture {
        String name;
    }

    @Test
    void annotationsDeclareWireMock() {
        assertTrue(WireMockDetector.declaresWireMock(AnnotatedFixture.class));
        assertTrue(WireMockDetector.declaresWireMock(MetaAnnotatedFixture.class));
    }

    @Test
    void serverFieldsDeclareWireMock() {
        assertTrue(WireMockDetector.declaresWireMock(ExtensionFieldFixture.class));
        assertTrue(WireMockDetector.declaresWireMock(ServerFieldFixture.class));
        assertTrue(WireMockDetector.declaresWireMock(RuleFieldFixture.class));
    }

    @Test
    void baseAndEnclosingClassesCount() {
        assertTrue(WireMockDetector.declaresWireMock(SubclassFixture.class));
        assertTrue(WireMockDetector.declaresWireMock(EnclosingFixture.Nested.class));
    }

    @Test
    void aClassWithoutWireMockDoesNotDeclareIt() {
        assertFalse(WireMockDetector.declaresWireMock(PlainFixture.class));
        assertFalse(WireMockDetector.declaresWireMock(WireMockDetectorTest.class));
    }
}
