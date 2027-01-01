package com.careely.support;

import com.careely.core.exception.DomainException;
import com.careely.support.domain.TermVersion;
import com.careely.support.domain.enums.TermDocumentType;
import com.careely.support.domain.enums.TermError;
import com.careely.support.domain.enums.TermStatus;
import com.careely.support.repository.TermVersionRepository;
import com.careely.support.repository.TermVersionSearchRepository;
import com.careely.support.service.TermRegistrationService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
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
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
    private static final String ADMIN_TERMS_PATH = "/api/support/v1/admin/terms";
    private static final String PUBLIC_TERMS_PATH = "/api/support/v1/terms/{documentType}";
    private static final String TERM_DETAIL_PATH = ADMIN_TERMS_PATH + "/{id}";
    private static final String PUBLISH_DRAFT_PATH = ADMIN_TERMS_PATH + "/{id}/publish";
    private static final String DISCARD_DRAFT_PATH = ADMIN_TERMS_PATH + "/{id}/discard";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private TermRegistrationService registrations;

    @MockitoBean
    private TermVersionSearchRepository versions;

    @MockitoBean
    private TermVersionRepository termVersions;

    @ParameterizedTest
    @EnumSource(TermDocumentType.class)
    void anonymouslyReadsPublishedTermsWithSanitizedBody(TermDocumentType type) throws Exception {
        var term = new TermVersion(type, 10, "<p onclick=\"ignored()\">약관</p><script>ignored()</script>",
                LocalDate.of(2027, 1, 1), 1L, Instant.now());
        term.publish(Instant.now());
        given(termVersions.findByDocumentTypeAndStatus(type, TermStatus.PUBLISHED)).willReturn(Optional.of(term));

        mvc.perform(get(PUBLIC_TERMS_PATH, type))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.documentType").value(type.name()))
                .andExpect(jsonPath("$.data.version").value("v2.0"))
                .andExpect(jsonPath("$.data.effectiveDate").value("2027-01-01"))
                .andExpect(jsonPath("$.data.bodyHtml").value("<p>약관</p>"))
                .andExpect(jsonPath("$.data.id").doesNotExist());
        auth.verify();
    }

    @Test
    void returnsNotFoundWhenPublicTermsAreNotPublished() throws Exception {
        mvc.perform(get(PUBLIC_TERMS_PATH, TermDocumentType.TERMS))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errCode").value("NOT_FOUND"));
        mvc.perform(get(PUBLIC_TERMS_PATH, "INVALID"))
                .andExpect(status().isBadRequest());
        auth.verify();
    }

    @Test
    void updatesDraftUsingExistingIdAndReturnsDetail() throws Exception {
        allowCurrentAdmin();
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));
        LocalDate effectiveDate = LocalDate.of(2027, 2, 1);
        var draft = new TermVersion(TermDocumentType.TERMS, 2, "<p>수정</p>", effectiveDate, 1L, Instant.now());
        ReflectionTestUtils.setField(draft, "id", 42L);
        given(registrations.updateDraft(42L, "<p>수정</p>", effectiveDate)).willReturn(draft);

        mvc.perform(patch(TERM_DETAIL_PATH, 42).header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .header("X-Request-ID", REQUEST_ID).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"bodyHtml":"<p>수정</p>","effectiveDate":"2027-02-01"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(42))
                .andExpect(jsonPath("$.data.version").value("v1.2"))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.effectiveDate").value("2027-02-01"))
                .andExpect(jsonPath("$.data.bodyHtml").value("<p>수정</p>"));
        auth.verify();
    }

    @Test
    void rejectsDraftUpdateWithoutAdminOrRequiredFields() throws Exception {
        given(jwtDecoder.decode("user-token")).willReturn(accessJwt("user-token", "USER"));
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));

        mvc.perform(patch(TERM_DETAIL_PATH, 42)).andExpect(status().isUnauthorized());
        mvc.perform(patch(TERM_DETAIL_PATH, 42).header(HttpHeaders.AUTHORIZATION, "Bearer user-token"))
                .andExpect(status().isForbidden());
        mvc.perform(patch(TERM_DETAIL_PATH, 42).header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errCode").value("INVALID_REQUEST"));
        verifyNoInteractions(registrations);
    }

    @ParameterizedTest
    @EnumSource(TermStatus.class)
    void getsTermDetailForEveryStatus(TermStatus termStatus) throws Exception {
        allowCurrentAdmin();
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));
        Instant createdAt = Instant.parse("2027-01-01T00:00:00Z");
        var term = new TermVersion(TermDocumentType.TERMS, 1,
                "<p onclick=\"ignored()\"><strong>약관</strong></p><script>ignored()</script>",
                LocalDate.of(2027, 2, 1), 1L, createdAt);
        ReflectionTestUtils.setField(term, "id", 42L);
        if (termStatus == TermStatus.DISCARDED) {
            term.discard();
        } else if (termStatus != TermStatus.DRAFT) {
            term.publish(createdAt);
        }
        if (termStatus == TermStatus.EXPIRED) {
            term.expire(createdAt.plusSeconds(1));
        }
        given(termVersions.findById(42L)).willReturn(Optional.of(term));

        mvc.perform(get(TERM_DETAIL_PATH, 42).header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .header("X-Request-ID", REQUEST_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(42))
                .andExpect(jsonPath("$.data.documentType").value("TERMS"))
                .andExpect(jsonPath("$.data.version").value("v1.1"))
                .andExpect(jsonPath("$.data.effectiveDate").value("2027-02-01"))
                .andExpect(jsonPath("$.data.status").value(termStatus.name()))
                .andExpect(jsonPath("$.data.createdAt").value(createdAt.toString()))
                .andExpect(jsonPath("$.data.bodyHtml").value("<p><strong>약관</strong></p>"));
        auth.verify();
    }

    @Test
    void returnsNotFoundForMissingTermDetail() throws Exception {
        allowCurrentAdmin();
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));
        given(termVersions.findById(42L)).willReturn(Optional.empty());

        mvc.perform(get(TERM_DETAIL_PATH, 42).header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .header("X-Request-ID", REQUEST_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errCode").value("NOT_FOUND"));
        auth.verify();
    }

    @Test
    void rejectsUnauthorizedAndInvalidTermDetailsBeforeQuerying() throws Exception {
        given(jwtDecoder.decode("user-token")).willReturn(accessJwt("user-token", "USER"));
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));

        mvc.perform(get(TERM_DETAIL_PATH, 42)).andExpect(status().isUnauthorized());
        mvc.perform(get(TERM_DETAIL_PATH, 42).header(HttpHeaders.AUTHORIZATION, "Bearer user-token"))
                .andExpect(status().isForbidden());
        mvc.perform(get(TERM_DETAIL_PATH, 0).header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errCode").value("INVALID_REQUEST"));
        mvc.perform(get(TERM_DETAIL_PATH, "invalid").header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errCode").value("INVALID_REQUEST"));
        verifyNoInteractions(termVersions);
    }

    @Test
    void listsTermsForCurrentAdmin() throws Exception {
        allowCurrentAdmin();
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));
        var pageable = PageRequest.of(0, 20);
        given(versions.searchTerms(pageable, null, null, null)).willReturn(Page.empty(pageable));

        mvc.perform(get(ADMIN_TERMS_PATH).header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .header("X-Request-ID", REQUEST_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.httpCode").value(200))
                .andExpect(jsonPath("$.timestamp").value(endsWith("Z")))
                .andExpect(jsonPath("$.data.content").isEmpty())
                .andExpect(jsonPath("$.data.pageNumber").value(0))
                .andExpect(jsonPath("$.data.pageSize").value(20))
                .andExpect(jsonPath("$.data.totalPages").value(0))
                .andExpect(jsonPath("$.data.hasNext").value(false))
                .andExpect(jsonPath("$.data.totalElements").value(0));
        auth.verify();
    }

    @Test
    void passesTermsSearchFiltersToTheQuery() throws Exception {
        allowCurrentAdmin();
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));
        var pageable = PageRequest.of(1, 10);
        given(versions.searchTerms(pageable, "v1.1", TermDocumentType.TERMS, TermStatus.DRAFT))
                .willReturn(Page.empty(pageable));

        mvc.perform(get(ADMIN_TERMS_PATH).param("page", "1").param("size", "10")
                        .param("keyword", "v1.1").param("documentType", "TERMS").param("status", "DRAFT")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .header("X-Request-ID", REQUEST_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pageNumber").value(1))
                .andExpect(jsonPath("$.data.pageSize").value(10));
        auth.verify();
    }

    @Test
    void rejectsUnauthorizedTermsListRequests() throws Exception {
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));
        given(jwtDecoder.decode("user-token")).willReturn(accessJwt("user-token", "USER"));

        mvc.perform(get(ADMIN_TERMS_PATH)).andExpect(status().isUnauthorized());
        mvc.perform(get(ADMIN_TERMS_PATH).header(HttpHeaders.AUTHORIZATION, "Bearer user-token"))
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

    @Test
    void returnsUnauthorizedWithoutBearerToken() throws Exception {
        mvc.perform(post(ADMIN_TERMS_PATH))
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

    @Test
    void returnsForbiddenForUser() throws Exception {
        given(jwtDecoder.decode("user-token")).willReturn(accessJwt("user-token", "USER"));

        mvc.perform(post(ADMIN_TERMS_PATH).header(HttpHeaders.AUTHORIZATION, "Bearer user-token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errCode").value("FORBIDDEN"));
    }

    @Test
    void registersDraftForAdmin() throws Exception {
        allowCurrentAdmin();
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));
        LocalDate effectiveDate = LocalDate.of(2027, 1, 1);
        given(registrations.registerTerms(TermDocumentType.TERMS, "", effectiveDate, false, 1L))
                .willReturn(new TermVersion(TermDocumentType.TERMS, 0, "", effectiveDate, 1L, Instant.now()));

        mvc.perform(post(ADMIN_TERMS_PATH)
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
    void rejectsImmediatePublicationWithBlankBodyBeforeCallingAuthOrRegistration() throws Exception {
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));

        mvc.perform(post(ADMIN_TERMS_PATH)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .header("X-Request-ID", REQUEST_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"documentType":"TERMS","bodyHtml":"","effectiveDate":"2027-01-01","publish":true}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.httpCode").value(400))
                .andExpect(jsonPath("$.errCode").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.errCodeMsg").value("요청 내용을 확인해 주세요."))
                .andExpect(jsonPath("$.timestamp").value(endsWith("Z")));
        auth.verify();
        verifyNoInteractions(registrations);
    }

    @Test
    void mapsBlankDraftPublicationToInvalidRequest() throws Exception {
        allowCurrentAdmin();
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));
        given(registrations.publishDraft(42L)).willThrow(new DomainException(TermError.PUBLISH_REQUIRES_BODY));

        mvc.perform(post(PUBLISH_DRAFT_PATH, 42).header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .header("X-Request-ID", REQUEST_ID))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errCode").value("INVALID_REQUEST"));
        auth.verify();
    }

    @Test
    void reportsPublicationConflictWhenDraftVersionIsBehindCurrent() throws Exception {
        allowCurrentAdmin();
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));
        given(registrations.publishDraft(42L))
                .willThrow(new DomainException(TermError.PUBLISH_VERSION_BEHIND_CURRENT));

        mvc.perform(post(PUBLISH_DRAFT_PATH, 42).header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .header("X-Request-ID", REQUEST_ID))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.httpCode").value(409))
                .andExpect(jsonPath("$.errCode").value("TERM_VERSION_BEHIND_CURRENT"));
        auth.verify();
    }

    @Test
    void preservesSeparateDomainConflictResponsesForPublishingAndEditing() throws Exception {
        allowCurrentAdmin();
        allowCurrentAdmin();
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));
        given(registrations.publishDraft(42L))
                .willThrow(new DomainException(TermError.PUBLISH_REQUIRES_DRAFT));
        given(registrations.updateDraft(42L, "<p>수정</p>", LocalDate.of(2027, 1, 1)))
                .willThrow(new DomainException(TermError.EDIT_REQUIRES_DRAFT));

        mvc.perform(post(PUBLISH_DRAFT_PATH, 42).header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .header("X-Request-ID", REQUEST_ID))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.httpCode").value(409))
                .andExpect(jsonPath("$.errCode").value("TERM_VERSION_NOT_DRAFT"))
                .andExpect(jsonPath("$.errCodeMsg").value("게시 전 초안만 게시할 수 있습니다."));
        mvc.perform(patch(TERM_DETAIL_PATH, 42).header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .header("X-Request-ID", REQUEST_ID).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"bodyHtml":"<p>수정</p>","effectiveDate":"2027-01-01"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.httpCode").value(409))
                .andExpect(jsonPath("$.errCode").value("TERM_DRAFT_EDIT_CONFLICT"))
                .andExpect(jsonPath("$.errCodeMsg").value("게시 전 초안만 수정할 수 있습니다."));
        auth.verify();
    }

    @Test
    void documentsAdminRegistrationContract() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['" + ADMIN_TERMS_PATH + "'].get.responses['200'].content.*.schema['$ref']")
                        .value(hasItem("#/components/schemas/ResponsePageDtoTermListItemResponse")))
                .andExpect(jsonPath("$.paths['" + ADMIN_TERMS_PATH + "'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['" + TERM_DETAIL_PATH + "'].get.responses['404']").exists())
                .andExpect(jsonPath("$.paths['" + TERM_DETAIL_PATH + "'].patch.responses['409']").exists())
                .andExpect(jsonPath("$.paths['" + PUBLISH_DRAFT_PATH + "'].post.responses['200']").exists())
                .andExpect(jsonPath("$.paths['" + DISCARD_DRAFT_PATH + "'].post.responses['409']").exists())
                .andExpect(jsonPath("$.paths['/api/support/admin/terms']").doesNotExist())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"));
    }

    @Test
    void requiresAdminToPublishDraft() throws Exception {
        given(jwtDecoder.decode("user-token")).willReturn(accessJwt("user-token", "USER"));

        mvc.perform(post(PUBLISH_DRAFT_PATH, 1)).andExpect(status().isUnauthorized());
        mvc.perform(post(PUBLISH_DRAFT_PATH, 1).header(HttpHeaders.AUTHORIZATION, "Bearer user-token"))
                .andExpect(status().isForbidden());
    }

    @Test
    void publishesDraftWithExistingVersion() throws Exception {
        allowCurrentAdmin();
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));
        Instant now = Instant.now();
        var draft = new TermVersion(TermDocumentType.TERMS, 4, "<p>약관</p>", LocalDate.of(2027, 1, 1), 1L, now);
        draft.publish(now);
        given(registrations.publishDraft(1L)).willReturn(draft);

        mvc.perform(post(PUBLISH_DRAFT_PATH, 1).header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .header("X-Request-ID", REQUEST_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.httpCode").value(200))
                .andExpect(jsonPath("$.timestamp").value(endsWith("Z")))
                .andExpect(jsonPath("$.data.version").value("v1.4"))
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"));
        auth.verify();
    }

    @Test
    void rejectsInvalidDraftId() throws Exception {
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));

        mvc.perform(post(PUBLISH_DRAFT_PATH, "invalid").header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.httpCode").value(400))
                .andExpect(jsonPath("$.errCode").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.errCodeMsg").value("요청 내용을 확인해 주세요."))
                .andExpect(jsonPath("$.timestamp").value(endsWith("Z")));
        mvc.perform(post(PUBLISH_DRAFT_PATH, 0).header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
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
        rejectWrites("role-revoked-token");
    }

    @Test
    void rejectsStaleAdministratorTokenAfterAccountSuspension() throws Exception {
        rejectWrites("suspended-account-token");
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

    @Test
    void discardsDraftWithSameVersionAndReportsConflicts() throws Exception {
        allowCurrentAdmin();
        allowCurrentAdmin();
        given(jwtDecoder.decode("admin-token")).willReturn(accessJwt("admin-token", "ADMIN"));
        var term = new TermVersion(TermDocumentType.TERMS, 10, "", LocalDate.of(2027, 1, 1), 1L, Instant.now());
        ReflectionTestUtils.setField(term, "id", 42L);
        term.discard();
        given(registrations.discardDraft(42L)).willReturn(term)
                .willThrow(new DomainException(TermError.DISCARD_REQUIRES_DRAFT));

        mvc.perform(post(DISCARD_DRAFT_PATH, 42).header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .header("X-Request-ID", REQUEST_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(42))
                .andExpect(jsonPath("$.data.version").value("v2.0"))
                .andExpect(jsonPath("$.data.status").value("DISCARDED"));
        mvc.perform(post(DISCARD_DRAFT_PATH, 42).header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .header("X-Request-ID", REQUEST_ID))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errCode").value("TERM_DRAFT_DISCARD_CONFLICT"));
        auth.verify();
    }

    @Test
    void requiresAdminToDiscardDraft() throws Exception {
        given(jwtDecoder.decode("user-token")).willReturn(accessJwt("user-token", "USER"));

        mvc.perform(post(DISCARD_DRAFT_PATH, 42)).andExpect(status().isUnauthorized());
        mvc.perform(post(DISCARD_DRAFT_PATH, 42).header(HttpHeaders.AUTHORIZATION, "Bearer user-token"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(registrations);
    }

    private void rejectWrites(String token) throws Exception {
        given(jwtDecoder.decode(token)).willReturn(accessJwt(token, "ADMIN"));
        auth.expect(ExpectedCount.times(3), requestTo("http://auth.test/internal/auth/admin-access"))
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
        mvc.perform(post(DISCARD_DRAFT_PATH, 1).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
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
