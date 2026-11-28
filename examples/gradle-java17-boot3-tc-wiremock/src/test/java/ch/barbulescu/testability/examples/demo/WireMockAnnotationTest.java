package ch.barbulescu.testability.examples.demo;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import org.junit.jupiter.api.Test;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** WireMock's declarative extension: the annotation starts a server for the class. */
@WireMockTest
class WireMockAnnotationTest {

    @Test
    void stubsAResponse(WireMockRuntimeInfo wireMock) throws Exception {
        stubFor(get(urlEqualTo("/hello")).willReturn(ok("annotated")));

        java.net.URI uri = java.net.URI.create(wireMock.getHttpBaseUrl() + "/hello");
        String body;
        try (java.io.InputStream in = uri.toURL().openStream()) {
            body = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }

        assertTrue(body.contains("annotated"));
    }
}
