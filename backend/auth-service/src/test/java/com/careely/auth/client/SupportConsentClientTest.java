package com.careely.auth.client;

import com.careely.auth.config.ConsentPolicy;
import com.careely.auth.domain.enums.ConsentType;
import com.careely.auth.service.PublishedConsentDocuments.Document;
import com.careely.spring.exception.ApiException;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Support 공개 약관 HTTP 계약 및 조회 실패를 검증한다. */
class SupportConsentClientTest {

    private final AtomicBoolean collectionPublished = new AtomicBoolean(true);
    private HttpServer server;
    private volatile String documentHtml = "<p>동의 &amp; 확인</p>";
    private SupportConsentClient client;

    @BeforeEach
    void startSupport() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        addDocument("TERMS", "v2.0");
        addDocument("PRIVACY_POLICY", "v1.0");
        addDocument("PRIVACY_COLLECTION_CONSENT", "v3.0");
        server.start();
        client = new SupportConsentClient(new ConsentPolicy("v1", "http://127.0.0.1:" + server.getAddress().getPort()));
    }

    @AfterEach
    void stopSupport() {
        server.stop(0);
    }

    @Test
    void mapsEveryPublishedDocumentToItsConsentType() {
        assertThat(client.getPublishedDocuments()).containsExactly(
                new Document(ConsentType.TERMS, "v2.0", "동의 & 확인", "<p>동의 &amp; 확인</p>"),
                new Document(ConsentType.PRIVACY, "v1.0", "동의 & 확인", "<p>동의 &amp; 확인</p>"),
                new Document(ConsentType.PRIVACY_COLLECTION_CONSENT, "v3.0", "동의 & 확인", "<p>동의 &amp; 확인</p>"));
    }

    @Test
    void retainsLinksAndTableStructureWithoutActiveHtml() {
        documentHtml = """
                <table><caption>수집 항목</caption><thead><tr><th scope=col>항목</th></tr></thead>
                <tbody><tr><td colspan=2>이메일</td></tr></tbody></table>
                <p><a href=https://example.com/policy>정책</a>
                <a href=javascript:alert(1)>위험 URL</a><script>alert(1)</script></p>
                """;

        String bodyHtml = client.getPublishedDocuments().getFirst().bodyHtml();

        assertThat(bodyHtml).contains("<caption>수집 항목</caption>", "<thead>", "<tbody>",
                "<th scope=\"col\">", "<td colspan=\"2\">", "href=\"https://example.com/policy\"")
                .doesNotContain("javascript:", "<script", "alert(1)");
    }

    @Test
    void rejectsAnIncompletePublishedPolicy() {
        collectionPublished.set(false);
        assertThatThrownBy(client::getPublishedDocuments).isInstanceOf(ApiException.class)
                .hasMessage("현재 회원가입을 진행할 수 없습니다.");
    }

    private void addDocument(String type, String version) {
        server.createContext("/api/support/v1/terms/" + type, exchange -> {
            try (exchange) {
                if ("PRIVACY_COLLECTION_CONSENT".equals(type) && !collectionPublished.get()) {
                    exchange.sendResponseHeaders(404, -1);
                    return;
                }
                byte[] body = """
                        {"resultCode":"SUCCESS","data":{"documentType":"%s","version":"%s",
                         "bodyHtml":"%s"}}
                        """.formatted(type, version, documentHtml.replace("\n", "")).getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
    }
}
