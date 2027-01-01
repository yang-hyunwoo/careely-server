package com.careely.community;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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

    private static final String POSTS = "/api/community/question-posts";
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

    @ParameterizedTest
    @CsvSource({
        "/api/community/question-posts, /api/admin/community/question-posts",
        "/api/community/v1/question-posts, /api/community/v1/admin/question-posts"
    })
    void onlyAuthorCanPublishAndOnlyAdminCanHide(String postsPath, String adminPostsPath) throws Exception {
        String content = """
            {"title":"면접 질문","category":"BACKEND","questionText":"인덱스란 무엇인가요?"}
            """;
        mvc.perform(post(postsPath).contentType("application/json").content(content))
            .andExpect(status().isUnauthorized());
        String response = mvc.perform(post(postsPath).with(actor(10L, "USER"))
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

        mvc.perform(get(postsPath + "/{id}", id)).andExpect(status().isNotFound());
        mvc.perform(put(postsPath + "/{id}", id).with(actor(10L, "USER"))
                .contentType("application/json").content(content))
            .andExpect(status().isNoContent());
        mvc.perform(post(postsPath + "/{id}/publish", id).with(actor(20L, "USER")))
            .andExpect(status().isForbidden());
        mvc.perform(post(postsPath + "/{id}/publish", id).with(actor(10L, "USER")))
            .andExpect(status().isNoContent());
        mvc.perform(post(postsPath + "/{id}/publish", id).with(actor(10L, "USER")))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.httpCode").value(409))
            .andExpect(jsonPath("$.errCode").value("QUESTION_POST_STATE_CONFLICT"))
            .andExpect(jsonPath("$.errCodeMsg").value("현재 게시글 상태 또는 내용으로 요청을 처리할 수 없습니다."))
            .andExpect(jsonPath("$.timestamp").value(endsWith("Z")));
        mvc.perform(get(postsPath + "/{id}", id))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("PUBLISHED"));
        mvc.perform(put(postsPath + "/{id}", id).with(actor(10L, "USER"))
                .contentType("application/json").content(content))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.httpCode").value(409))
            .andExpect(jsonPath("$.errCode").value("QUESTION_POST_STATE_CONFLICT"))
            .andExpect(jsonPath("$.errCodeMsg").value("현재 게시글 상태 또는 내용으로 요청을 처리할 수 없습니다."))
            .andExpect(jsonPath("$.timestamp").value(endsWith("Z")));
        mvc.perform(get(postsPath).param("category", "BACKEND"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].preview").value("인덱스란 무엇인가요?"));

        mvc.perform(post(adminPostsPath + "/{id}/hide", id).with(actor(10L, "USER")))
            .andExpect(status().isForbidden());
        auth.expect(requestTo("http://auth.test/api/auth/me"))
            .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer access-30"))
            .andRespond(withSuccess("""
                {"resultCode":"SUCCESS","httpCode":200,"message":"내 계정을 조회했습니다.",
                 "errCode":null,"errCodeMsg":null,"timestamp":"2026-12-31T00:00:00Z",
                 "data":{"accountId":30,"email":"admin@example.com","role":"ADMIN"}}
                """, MediaType.APPLICATION_JSON));
        mvc.perform(post(adminPostsPath + "/{id}/hide", id).with(actor(30L, "ADMIN")))
            .andExpect(status().isNoContent());
        mvc.perform(get(postsPath + "/{id}", id)).andExpect(status().isNotFound());

        mvc.perform(delete(postsPath + "/{id}", id).with(actor(10L, "USER")))
            .andExpect(status().isNoContent());
        mvc.perform(delete(postsPath + "/{id}", id).with(actor(10L, "USER")))
            .andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @CsvSource({
        "/api/community/question-posts, /api/admin/community/question-posts",
        "/api/community/v1/question-posts, /api/community/v1/admin/question-posts"
    })
    void returnsLocalizedValidationMessage(String postsPath, String adminPostsPath) throws Exception {
        mvc.perform(get(postsPath).param("size", "101")).andExpect(status().isBadRequest());
        String content = "{\"title\":\"" + "가".repeat(201) + "\"}";
        mvc.perform(post(postsPath).with(actor(10L, "USER")).contentType("application/json").content(content))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.data[0].field").value("title"))
            .andExpect(jsonPath("$.data[0].message").value("200자 이하여야 합니다."));
    }

    @ParameterizedTest
    @CsvSource({
        "/api/community/question-posts, /api/admin/community/question-posts",
        "/api/community/v1/question-posts, /api/community/v1/admin/question-posts"
    })
    void openApiRequiresAdminAndDocumentsBearerOnlyForProtectedOperations(String postsPath, String adminPostsPath) throws Exception {
        mvc.perform(get("/v3/api-docs").with(actor(10L, "USER"))).andExpect(status().isForbidden());
        mvc.perform(get("/v3/api-docs").with(actor(30L, "ADMIN")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.paths['" + postsPath + "'].get.security").doesNotExist())
            .andExpect(jsonPath("$.paths['" + postsPath + "'].post.security[0].bearerAuth").isArray())
            .andExpect(jsonPath("$.paths['" + adminPostsPath + "/{id}/hide'].post.responses['409']").exists());
    }

    @ParameterizedTest
    @CsvSource({
        "/api/community/question-posts, /api/admin/community/question-posts",
        "/api/community/v1/question-posts, /api/community/v1/admin/question-posts"
    })
    void preservesPublishedPostWhenAdministratorRoleWasRevoked(String postsPath, String adminPostsPath) throws Exception {
        long id = createPublishedPost();
        auth.expect(requestTo("http://auth.test/api/auth/me"))
            .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer access-31"))
            .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        mvc.perform(post(adminPostsPath + "/{id}/hide", id).with(actor(31L, "ADMIN")))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errCode").value("FORBIDDEN"));

        auth.verify();
        assertPostIsPublished(id);
    }

    @ParameterizedTest
    @CsvSource({
        "/api/community/question-posts, /api/admin/community/question-posts",
        "/api/community/v1/question-posts, /api/community/v1/admin/question-posts"
    })
    void preservesPublishedPostWhenAdministratorAccountWasSuspended(String postsPath, String adminPostsPath) throws Exception {
        long id = createPublishedPost();
        auth.expect(requestTo("http://auth.test/api/auth/me"))
            .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer access-32"))
            .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        mvc.perform(post(adminPostsPath + "/{id}/hide", id).with(actor(32L, "ADMIN")))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errCode").value("FORBIDDEN"));

        auth.verify();
        assertPostIsPublished(id);
    }

    @ParameterizedTest
    @CsvSource({
        "/api/community/question-posts, /api/admin/community/question-posts",
        "/api/community/v1/question-posts, /api/community/v1/admin/question-posts"
    })
    void preservesPublishedPostWhenAuthIsUnavailable(String postsPath, String adminPostsPath) throws Exception {
        long id = createPublishedPost();
        auth.expect(requestTo("http://auth.test/api/auth/me"))
            .andRespond(withStatus(HttpStatus.BAD_GATEWAY));

        mvc.perform(post(adminPostsPath + "/{id}/hide", id).with(actor(33L, "ADMIN")))
            .andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.errCode").value("AUTH_ACCOUNT_CHECK_UNAVAILABLE"));

        auth.verify();
        assertPostIsPublished(id);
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
