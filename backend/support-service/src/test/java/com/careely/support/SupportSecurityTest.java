package com.careely.support;

import com.careely.support.domain.TermVersion;
import com.careely.support.domain.enums.TermDocumentType;
import com.careely.support.service.TermRegistrationService;
import com.careely.support.repository.TermVersionRepository;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestClient;

import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 관리자 약관 등록 경로의 인증·인가와 공통 오류 응답을 검증한다.
 */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:support-security",
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=none",
    "SUPPORT_OPENAPI_ENABLED=true",
    "INTERNAL_SERVICE_TOKEN=support-internal-token-test-value-001"
})
@AutoConfigureMockMvc
@Import(SupportSecurityTest.AuthTestConfiguration.class)
class SupportSecurityTest {

    private static final String REQUEST_ID = "terms-admin-123";
    private static final String INTERNAL_TOKEN = "support-internal-token-test-value-001";
    private static final String LEGACY_ADMIN_TERMS_PATH = "/api/support/admin/terms";
    private static final String ADMIN_TERMS_PATH = "/api/support/v1/admin/terms";
    private static final String PUBLISH_DRAFT_PATH = ADMIN_TERMS_PATH + "/{id}/publish";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private TermRegistrationService registrations;

    @MockitoBean
    private TermVersionRepository versions;

    @ParameterizedTest
    @ValueSource(strings = {LEGACY_ADMIN_TERMS_PATH, ADMIN_TERMS_PATH})
    void listsTermsForCurrentAdmin(String termsPath) throws Exception {
        allowCurrentAdmin();
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));
        var pageable = PageRequest.of(0, 20, Sort.Direction.DESC, "createdAt", "id");
        given(versions.findAllProjectedBy(pageable)).willReturn(Page.empty(pageable));

        mvc.perform(get(termsPath).header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .header("X-Request-ID", REQUEST_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.httpCode").value(200))
                .andExpect(jsonPath("$.timestamp").value(endsWith("Z")))
                .andExpect(jsonPath("$.data.items").isEmpty())
                .andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(20))
                .andExpect(jsonPath("$.data.totalElements").value(0));
        auth.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {LEGACY_ADMIN_TERMS_PATH, ADMIN_TERMS_PATH})
    void rejectsUnauthorizedTermsListRequests(String termsPath) throws Exception {
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));
        given(jwtDecoder.decode("user-token")).willReturn(accessJwt("user-token", "USER"));

        mvc.perform(get(termsPath)).andExpect(status().isUnauthorized());
        mvc.perform(get(termsPath).header(HttpHeaders.AUTHORIZATION, "Bearer user-token"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(versions);
    }

    @ParameterizedTest
    @CsvSource({"invalid, 20", "-1, 20", "0, 101", "2147483647, 2"})
    void rejectsInvalidTermsPage(String page, String size) throws Exception {
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));

        mvc.perform(get(ADMIN_TERMS_PATH).param("page", page).param("size", size)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .header("X-Request-ID", REQUEST_ID))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errCode").value("INVALID_REQUEST"));
        auth.verify();
        verifyNoInteractions(versions);
    }

    @Autowired
    private MockRestServiceServer auth;

    @BeforeEach
    void resetAuth() {
        auth.reset();
    }

    @ParameterizedTest
    @ValueSource(strings = {LEGACY_ADMIN_TERMS_PATH, ADMIN_TERMS_PATH})
    void returnsUnauthorizedWithoutBearerToken(String termsPath) throws Exception {
        mvc.perform(post(termsPath))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errCode").value("UNAUTHORIZED"));
    }

    @Test
    void returnsUnauthorizedWhenJwtValidationFails() throws Exception {
        given(jwtDecoder.decode("invalid-token")).willThrow(new BadJwtException("Invalid access token"));

        mvc.perform(post(ADMIN_TERMS_PATH).header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errCode").value("UNAUTHORIZED"));
    }

    @ParameterizedTest
    @ValueSource(strings = {LEGACY_ADMIN_TERMS_PATH, ADMIN_TERMS_PATH})
    void returnsForbiddenForUser(String termsPath) throws Exception {
        given(jwtDecoder.decode("user-token")).willReturn(accessJwt("user-token", "USER"));

        mvc.perform(post(termsPath).header(HttpHeaders.AUTHORIZATION, "Bearer user-token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errCode").value("FORBIDDEN"));
    }

    @ParameterizedTest
    @ValueSource(strings = {LEGACY_ADMIN_TERMS_PATH, ADMIN_TERMS_PATH})
    void registersDraftForAdmin(String termsPath) throws Exception {
        allowCurrentAdmin();
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));
        LocalDate effectiveDate = LocalDate.of(2027, 1, 1);
        given(registrations.registerTerms(TermDocumentType.TERMS, "", effectiveDate, false, 1L))
                .willReturn(new TermVersion(TermDocumentType.TERMS, 0, "", effectiveDate, 1L, Instant.now()));

        mvc.perform(post(termsPath)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .header("X-Request-ID", REQUEST_ID)
                        .header("X-Internal-Token", "untrusted-client-value")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"documentType":"TERMS","bodyHtml":"","effectiveDate":"2027-01-01","publish":false}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.httpCode").value(201))
                .andExpect(jsonPath("$.timestamp").value(endsWith("Z")))
                .andExpect(jsonPath("$.data.version").value("v1.0"))
                .andExpect(jsonPath("$.data.status").value("DRAFT"));
        auth.verify();
    }

    @Test
    void rejectsPublishingBlankBody() throws Exception {
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));

        mvc.perform(post(ADMIN_TERMS_PATH)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"documentType":"TERMS","bodyHtml":"","effectiveDate":"2027-01-01","publish":true}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.httpCode").value(400))
                .andExpect(jsonPath("$.errCode").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.errCodeMsg").value("요청 내용을 확인해 주세요."))
                .andExpect(jsonPath("$.timestamp").value(endsWith("Z")));
    }

    @ParameterizedTest
    @ValueSource(strings = {LEGACY_ADMIN_TERMS_PATH, ADMIN_TERMS_PATH})
    void documentsAdminRegistrationContract(String termsPath) throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['" + termsPath + "'].get.responses['200'].content.*.schema['$ref']")
                        .value(hasItem("#/components/schemas/ResponseTermListResponse")))
                .andExpect(jsonPath("$.paths['" + termsPath + "'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['" + termsPath + "/{id}/publish" + "'].post.responses['200']").exists())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"));
    }

    @ParameterizedTest
    @ValueSource(strings = {LEGACY_ADMIN_TERMS_PATH, ADMIN_TERMS_PATH})
    void requiresAdminToPublishDraft(String termsPath) throws Exception {
        given(jwtDecoder.decode("user-token")).willReturn(accessJwt("user-token", "USER"));

        mvc.perform(post(termsPath + "/{id}/publish", 1)).andExpect(status().isUnauthorized());
        mvc.perform(post(termsPath + "/{id}/publish", 1).header(HttpHeaders.AUTHORIZATION, "Bearer user-token"))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {LEGACY_ADMIN_TERMS_PATH, ADMIN_TERMS_PATH})
    void publishesDraftWithExistingVersion(String termsPath) throws Exception {
        allowCurrentAdmin();
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));
        Instant now = Instant.now();
        var draft = new TermVersion(TermDocumentType.TERMS, 4, "<p>약관</p>", LocalDate.of(2027, 1, 1), 1L, now);
        draft.publish(now);
        given(registrations.publishDraft(1L)).willReturn(draft);

        mvc.perform(post(termsPath + "/{id}/publish", 1).header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .header("X-Request-ID", REQUEST_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.httpCode").value(200))
                .andExpect(jsonPath("$.timestamp").value(endsWith("Z")))
                .andExpect(jsonPath("$.data.version").value("v1.4"))
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"));
        auth.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {LEGACY_ADMIN_TERMS_PATH, ADMIN_TERMS_PATH})
    void rejectsInvalidDraftId(String termsPath) throws Exception {
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));

        mvc.perform(post(termsPath + "/{id}/publish", "invalid").header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.httpCode").value(400))
                .andExpect(jsonPath("$.errCode").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.errCodeMsg").value("요청 내용을 확인해 주세요."))
                .andExpect(jsonPath("$.timestamp").value(endsWith("Z")));
        mvc.perform(post(termsPath + "/{id}/publish", 0).header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.httpCode").value(400))
                .andExpect(jsonPath("$.errCode").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.errCodeMsg").value("요청 내용을 확인해 주세요."))
                .andExpect(jsonPath("$.timestamp").value(endsWith("Z")));
    }

    @Test
    void permitsHealthCheckWithoutBearerToken() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void rejectsStaleAdministratorTokenAfterRoleRemoval() throws Exception {
        rejectBothWrites("role-revoked-token");
    }

    @Test
    void rejectsStaleAdministratorTokenAfterAccountSuspension() throws Exception {
        rejectBothWrites("suspended-account-token");
    }

    @Test
    void rejectsWritesWhenAuthIsUnavailable() throws Exception {
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));
        auth.expect(requestTo("http://auth.test/internal/auth/admin-access")).andRespond(withStatus(HttpStatus.BAD_GATEWAY));

        mvc.perform(post(PUBLISH_DRAFT_PATH, 1).header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errCode").value("AUTH_ACCOUNT_CHECK_UNAVAILABLE"));

        auth.verify();
        verifyNoInteractions(registrations);
    }

    private void rejectBothWrites(String token) throws Exception {
        given(jwtDecoder.decode(token)).willReturn(accessJwt(token, "ADMIN"));
        auth.expect(ExpectedCount.twice(), requestTo("http://auth.test/internal/auth/admin-access"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        mvc.perform(post(ADMIN_TERMS_PATH)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"documentType":"TERMS","bodyHtml":"<p>약관</p>",
                                "effectiveDate":"2027-01-01","publish":true}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errCode").value("FORBIDDEN"));
        mvc.perform(post(PUBLISH_DRAFT_PATH, 1).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errCode").value("FORBIDDEN"));

        auth.verify();
        verifyNoInteractions(registrations);
    }

    private void allowCurrentAdmin() {
        auth.expect(requestTo("http://auth.test/internal/auth/admin-access"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(header("X-Internal-Token", INTERNAL_TOKEN))
                .andExpect(header("X-Request-ID", REQUEST_ID))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
    }

    /** 외부 Auth 호출과 응답을 검증하는 HTTP 테스트 설정이다. */
    @TestConfiguration(proxyBeanMethods = false)
    static class AuthTestConfiguration {

        @Bean
        RestClient.Builder testAuthClientBuilder(@Qualifier("authAccountClient") RestClient configuredClient) {
            return configuredClient.mutate().baseUrl("http://auth.test");
        }

        @Bean
        MockRestServiceServer mockAuthServer(RestClient.Builder testAuthClientBuilder) {
            return MockRestServiceServer.bindTo(testAuthClientBuilder).build();
        }

        @Bean
        @Primary
        RestClient testAuthClient(RestClient.Builder testAuthClientBuilder, MockRestServiceServer mockAuthServer) {
            return testAuthClientBuilder.build();
        }
    }

    private Jwt accessJwt(String token, String role) {
        return Jwt.withTokenValue(token).header("alg", "RS256").subject("1").claim("role", role).build();
    }

}
