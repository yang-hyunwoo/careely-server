package com.careely.community;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import tools.jackson.databind.ObjectMapper;

import static org.hamcrest.Matchers.endsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * PostgreSQL 마이그레이션, 게시글 상태 전이, HTTP 인가 및 문서 공개 범위를 검증한다.
 */
@SpringBootTest(properties = "springdoc.api-docs.enabled=true")
@AutoConfigureMockMvc
class QuestionPostIntegrationTest {

    private static final String POSTS = "/api/community/v1/question-posts";
    private static final String ADMIN_POSTS = "/api/community/v1/admin/question-posts";
    private static final GenericContainer<?> POSTGRES = new GenericContainer<>("postgres:17-alpine")
        .withEnv("POSTGRES_DB", "community")
        .withEnv("POSTGRES_USER", "community")
        .withEnv("POSTGRES_PASSWORD", "community-test")
        .withExposedPorts(5432)
        .waitingFor(Wait.forLogMessage(".*database system is ready to accept connections.*\\s", 2));

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private MockRestServiceServer auth;

    @BeforeEach
    void resetAuth() {
        auth.reset();
    }

    @DynamicPropertySource
    static void configurePostgres(DynamicPropertyRegistry properties) {
        POSTGRES.start();
        properties.add("spring.datasource.url", () ->
            "jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(5432) + "/community"
        );
        properties.add("spring.datasource.username", () -> "community");
        properties.add("spring.datasource.password", () -> "community-test");
    }

    @AfterAll
    static void stopPostgres() {
        POSTGRES.stop();
    }

    @Test
    void onlyAuthorCanPublishAndOnlyAdminCanHide() throws Exception {
        String content = """
            {"title":"면접 질문","category":"BACKEND","questionText":"인덱스란 무엇인가요?"}
            """;
        mvc.perform(post(POSTS).contentType("application/json").content(content))
            .andExpect(status().isUnauthorized());
        String response = mvc.perform(post(POSTS).with(actor(10L, "USER"))
                .contentType("application/json").content(content))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.httpCode").value(201))
            .andExpect(jsonPath("$.errCode").doesNotExist())
            .andExpect(jsonPath("$.errCodeMsg").doesNotExist())
            .andExpect(jsonPath("$.timestamp").value(endsWith("Z")))
            .andExpect(jsonPath("$.data.status").value("DRAFT"))
            .andExpect(jsonPath("$.data.sourceTurnId").doesNotExist())
            .andReturn().getResponse().getContentAsString();
        long id = json.readTree(response).path("data").path("id").asLong();

        mvc.perform(get(POSTS + "/{id}", id)).andExpect(status().isNotFound());
        mvc.perform(put(POSTS + "/{id}", id).with(actor(10L, "USER"))
                .contentType("application/json").content(content))
            .andExpect(status().isNoContent());
        mvc.perform(post(POSTS + "/{id}/publish", id).with(actor(20L, "USER")))
            .andExpect(status().isForbidden());
        mvc.perform(post(POSTS + "/{id}/publish", id).with(actor(10L, "USER")))
            .andExpect(status().isNoContent());
        mvc.perform(post(POSTS + "/{id}/publish", id).with(actor(10L, "USER")))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.httpCode").value(409))
            .andExpect(jsonPath("$.errCode").value("QUESTION_POST_STATE_CONFLICT"))
            .andExpect(jsonPath("$.errCodeMsg").value("현재 게시글 상태 또는 내용으로 요청을 처리할 수 없습니다."))
            .andExpect(jsonPath("$.timestamp").value(endsWith("Z")));
        mvc.perform(get(POSTS + "/{id}", id))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("PUBLISHED"));
        mvc.perform(put(POSTS + "/{id}", id).with(actor(10L, "USER"))
                .contentType("application/json").content(content))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.httpCode").value(409))
            .andExpect(jsonPath("$.errCode").value("QUESTION_POST_STATE_CONFLICT"))
            .andExpect(jsonPath("$.errCodeMsg").value("현재 게시글 상태 또는 내용으로 요청을 처리할 수 없습니다."))
            .andExpect(jsonPath("$.timestamp").value(endsWith("Z")));
        mvc.perform(get(POSTS).param("category", "BACKEND"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].preview").value("인덱스란 무엇인가요?"));

        mvc.perform(post(ADMIN_POSTS + "/{id}/hide", id).with(actor(10L, "USER")))
            .andExpect(status().isForbidden());
        auth.expect(requestTo("http://auth.test/api/auth/v1/me"))
            .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer access-30"))
            .andRespond(withSuccess("""
                {"resultCode":"SUCCESS","httpCode":200,"message":"내 계정을 조회했습니다.",
                 "errCode":null,"errCodeMsg":null,"timestamp":"2026-12-31T00:00:00Z",
                 "data":{"accountId":30,"email":"admin@example.com","role":"ADMIN"}}
                """, MediaType.APPLICATION_JSON));
        mvc.perform(post(ADMIN_POSTS + "/{id}/hide", id).with(actor(30L, "ADMIN")))
            .andExpect(status().isNoContent());
        mvc.perform(get(POSTS + "/{id}", id)).andExpect(status().isNotFound());

        mvc.perform(delete(POSTS + "/{id}", id).with(actor(10L, "USER")))
            .andExpect(status().isNoContent());
        mvc.perform(delete(POSTS + "/{id}", id).with(actor(10L, "USER")))
            .andExpect(status().isNotFound());
    }

    @Test
    void returnsLocalizedValidationMessage() throws Exception {
        mvc.perform(get(POSTS).param("size", "101")).andExpect(status().isBadRequest());
        String content = "{\"title\":\"" + "가".repeat(201) + "\"}";
        mvc.perform(post(POSTS).with(actor(10L, "USER")).contentType("application/json").content(content))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.data[0].field").value("title"))
            .andExpect(jsonPath("$.data[0].message").value("200자 이하여야 합니다."));
    }

    @Test
    void openApiRequiresAdminAndDocumentsBearerOnlyForProtectedOperations() throws Exception {
        mvc.perform(get("/v3/api-docs").with(actor(10L, "USER"))).andExpect(status().isForbidden());
        mvc.perform(get("/v3/api-docs").with(actor(30L, "ADMIN")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.paths['" + POSTS + "'].get.security").doesNotExist())
            .andExpect(jsonPath("$.paths['" + POSTS + "'].post.security[0].bearerAuth").isArray())
            .andExpect(jsonPath("$.paths['" + ADMIN_POSTS + "/{id}/hide'].post.responses['409']").exists());
    }

    @Test
    void preservesPublishedPostWhenAdministratorRoleWasRevoked() throws Exception {
        long id = createPublishedPost();
        auth.expect(requestTo("http://auth.test/api/auth/v1/me"))
            .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer access-31"))
            .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        mvc.perform(post(ADMIN_POSTS + "/{id}/hide", id).with(actor(31L, "ADMIN")))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errCode").value("FORBIDDEN"));

        auth.verify();
        assertPostIsPublished(id);
    }

    @Test
    void preservesPublishedPostWhenAdministratorAccountWasSuspended() throws Exception {
        long id = createPublishedPost();
        auth.expect(requestTo("http://auth.test/api/auth/v1/me"))
            .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer access-32"))
            .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        mvc.perform(post(ADMIN_POSTS + "/{id}/hide", id).with(actor(32L, "ADMIN")))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errCode").value("FORBIDDEN"));

        auth.verify();
        assertPostIsPublished(id);
    }

    @Test
    void preservesPublishedPostWhenAuthIsUnavailable() throws Exception {
        long id = createPublishedPost();
        auth.expect(requestTo("http://auth.test/api/auth/v1/me"))
            .andRespond(withStatus(HttpStatus.BAD_GATEWAY));

        mvc.perform(post(ADMIN_POSTS + "/{id}/hide", id).with(actor(33L, "ADMIN")))
            .andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.errCode").value("AUTH_ACCOUNT_CHECK_UNAVAILABLE"));

        auth.verify();
        assertPostIsPublished(id);
    }

    @Test
    void unversionedPathsAreDeniedAndExcludedFromOpenApi() throws Exception {
        mvc.perform(get("/api/community/question-posts").with(actor(10L, "USER")))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/community/question-posts/1/hide").with(actor(30L, "ADMIN")))
            .andExpect(status().isForbidden());
        mvc.perform(get("/v3/api-docs").with(actor(30L, "ADMIN")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.paths['/api/community/question-posts']").doesNotExist())
            .andExpect(jsonPath("$.paths['/api/community/question-posts/{id}']").doesNotExist())
            .andExpect(jsonPath("$.paths['/api/community/question-posts/{id}/publish']").doesNotExist())
            .andExpect(jsonPath("$.paths['/api/admin/community/question-posts/{id}/hide']").doesNotExist());
    }

    private long createPublishedPost() throws Exception {
        String response = mvc.perform(post(POSTS).with(actor(10L, "USER"))
                .contentType("application/json")
                .content("""
                    {"title":"관리자 권한 확인","questionText":"질문 본문"}
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.httpCode").value(201))
            .andExpect(jsonPath("$.errCode").doesNotExist())
            .andExpect(jsonPath("$.errCodeMsg").doesNotExist())
            .andExpect(jsonPath("$.timestamp").value(endsWith("Z")))
            .andReturn().getResponse().getContentAsString();
        long id = json.readTree(response).path("data").path("id").asLong();
        mvc.perform(post(POSTS + "/{id}/publish", id).with(actor(10L, "USER")))
            .andExpect(status().isNoContent());
        return id;
    }

    private void assertPostIsPublished(long id) throws Exception {
        mvc.perform(get(POSTS + "/{id}", id))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("PUBLISHED"));
    }

    private static RequestPostProcessor actor(long id, String role) {
        return jwt().jwt(token -> token.subject(Long.toString(id)).tokenValue("access-" + id))
            .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    /** Auth 계정 조회를 HTTP 요청 수준에서 검증하는 테스트 클라이언트다. */
    @TestConfiguration(proxyBeanMethods = false)
    static class AuthClientTestConfiguration {

        @Bean
        RestClient.Builder testAuthClientBuilder() {
            return RestClient.builder().baseUrl("http://auth.test");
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
}
