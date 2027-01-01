package com.careely.gateway;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 실제 Gateway가 요청을 대상 서비스로 전달하고 경로와 쿼리를 유지하는지 검증한다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayRoutingTest {

    private static final List<HttpServer> BACKENDS = new ArrayList<>();
    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    @LocalServerPort
    private int gatewayPort;

    @DynamicPropertySource
    static void registerBackendUrls(DynamicPropertyRegistry registry) {
        registerBackend(registry, "AUTH_SERVICE_URL", "auth");
        registerBackend(registry, "MEMBER_SERVICE_URL", "member");
        registerBackend(registry, "RESUME_SERVICE_URL", "resume");
        registerBackend(registry, "INTERVIEW_SERVICE_URL", "interview");
        registerBackend(registry, "AI_SERVICE_URL", "ai");
        registerBackend(registry, "COMMUNITY_SERVICE_URL", "community");
        registerBackend(registry, "SUPPORT_SERVICE_URL", "support");
    }

    @AfterAll
    static void stopBackends() {
        BACKENDS.forEach(backend -> backend.stop(0));
        BACKENDS.clear();
    }

    @ParameterizedTest
    @CsvSource({
        "auth, /api/auth/.well-known/jwks.json",
        "member, /api/members/v1/me/profile-readiness",
        "resume, /api/resumes/42",
        "resume, /api/resume-experiences/42",
        "interview, /api/interviews/42",
        "interview, /api/interview-previews/42",
        "ai, /api/ai/jobs/42",
        "community, /api/notices/42",
        "community, /api/community/v1/admin/question-posts/42",
        "community, /api/admin/reports",
        "auth, /api/auth/v1/me",
        "community, /api/community/v1/question-posts/42",
        "support, /api/support/v1/admin/terms"
    })
    void routesRequestWithoutChangingItsTarget(String backend, String path) throws IOException, InterruptedException {
        String requestTarget = path + "?cursor=next%2Fpage";
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + gatewayPort + requestTarget))
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();

        HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(backend + " " + requestTarget);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/auth/me",
        "/api/members/me/profile-readiness",
        "/api/community/question-posts/42",
        "/api/support/admin/terms"
    })
    void doesNotRouteUnversionedBusinessApi(String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + gatewayPort + path))
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();

        HttpResponse<Void> response = CLIENT.send(request, HttpResponse.BodyHandlers.discarding());

        assertThat(response.statusCode()).isEqualTo(404);
    }

    private static void registerBackend(DynamicPropertyRegistry registry, String property, String backendName) {
        HttpServer backend;
        try {
            backend = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException exception) {
            throw new UncheckedIOException("Cannot start test backend " + backendName, exception);
        }
        BACKENDS.add(backend);
        backend.createContext("/", exchange -> {
            try (exchange) {
                byte[] body = (backendName + " " + exchange.getRequestURI()).getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        backend.start();
        registry.add(property, () -> "http://127.0.0.1:" + backend.getAddress().getPort());
    }
}
