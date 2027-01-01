package com.careely.support;

import com.careely.support.domain.enums.TermDocumentType;
import com.careely.support.domain.enums.TermStatus;
import com.careely.support.service.TermQueryService;
import com.careely.support.service.TermRegistrationService;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 기존 버전 문자열이 Flyway 적용 후에도 공개 조회와 관리자 검색에서 유지되는지 검증한다. */
@EnabledIfEnvironmentVariable(named = "SUPPORT_TEST_DB_URL", matches = ".+")
@SpringBootTest(properties = {
    "spring.datasource.url=${SUPPORT_TEST_DB_URL}",
    "spring.datasource.username=${SUPPORT_TEST_DB_USERNAME}",
    "spring.datasource.password=${SUPPORT_TEST_DB_PASSWORD:}",
    "INTERNAL_SERVICE_TOKEN=support-internal-token-test-value-001"
})
@AutoConfigureMockMvc
class TermVersionLegacyPostgresTest {

    private static final String SCHEMA = "support_legacy_terms_" + UUID.randomUUID().toString().replace("-", "");
    private static final LocalDate EFFECTIVE_DATE = LocalDate.of(2027, 1, 1);
    private static final String CONSENT_VERSION = "v1.10";

    @Autowired
    private TermQueryService queries;

    @Autowired
    private TermRegistrationService registrations;

    @Autowired
    private MockMvc mvc;

    @DynamicPropertySource
    static void prepareLegacySchema(DynamicPropertyRegistry properties) throws SQLException {
        String url = System.getenv("SUPPORT_TEST_DB_URL");
        String username = System.getenv("SUPPORT_TEST_DB_USERNAME");
        String password = System.getenv().getOrDefault("SUPPORT_TEST_DB_PASSWORD", "");
        Flyway.configure().dataSource(url, username, password).defaultSchema(SCHEMA)
                .target("5").load().migrate();

        try (var connection = DriverManager.getConnection(url, username, password)) {
            connection.setSchema(SCHEMA);
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("""
                        INSERT INTO term_versions (document_type, version_number, body_html, effective_date,
                                                   status, created_by, published_at, expired_at)
                        VALUES
                            ('TERMS', 9, '<p>만료된 약관</p>', DATE '2026-12-31', 'EXPIRED',
                                1, NOW() - INTERVAL '2 days', NOW() - INTERVAL '1 day'),
                            ('TERMS', 10, '<p>기존 게시 약관</p>', DATE '2027-01-01', 'PUBLISHED',
                                1, NOW() - INTERVAL '1 day', NULL)
                        """);
            }
        }
        properties.add("spring.flyway.schemas", () -> SCHEMA);
        properties.add("spring.flyway.default-schema", () -> SCHEMA);
        properties.add("spring.jpa.properties.hibernate.default_schema", () -> SCHEMA);
    }

    @Test
    void preservesExistingConsentVersionAndUsesSameLabelForNewSearchAndPublication() throws Exception {
        var type = TermDocumentType.TERMS;
        var page = PageRequest.of(0, 20);
        mvc.perform(get("/api/support/v1/terms/TERMS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(CONSENT_VERSION))
                .andExpect(jsonPath("$.data.bodyHtml").value("<p>기존 게시 약관</p>"));
        assertThat(queries.listTerms(page, CONSENT_VERSION, type, TermStatus.PUBLISHED).getContent())
                .extracting(version -> version.getVersion()).containsExactly(CONSENT_VERSION);
        assertThat(queries.listTerms(page, "v1.9", type, TermStatus.EXPIRED).getContent())
                .extracting(version -> version.getVersion()).containsExactly("v1.9");

        var newVersion = registrations.registerTerms(type, "<p>신규 약관</p>", EFFECTIVE_DATE, true, 1L);
        assertThat(newVersion.getVersion()).isEqualTo("v2.1");
        assertThat(queries.listTerms(page, "v2.1", type, TermStatus.PUBLISHED).getContent())
                .extracting(version -> version.getVersion()).containsExactly("v2.1");
        assertThat(queries.listTerms(page, CONSENT_VERSION, type, TermStatus.EXPIRED).getContent())
                .extracting(version -> version.getVersion()).containsExactly(CONSENT_VERSION);
        mvc.perform(get("/api/support/v1/terms/TERMS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value("v2.1"));
    }
}
