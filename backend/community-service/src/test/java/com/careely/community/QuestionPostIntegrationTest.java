package com.careely.community;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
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
    private static final String ADMIN_POSTS = "/api/admin/community/question-posts";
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
            .andExpect(status().isConflict());
        mvc.perform(get(POSTS + "/{id}", id))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("PUBLISHED"));
        mvc.perform(put(POSTS + "/{id}", id).with(actor(10L, "USER"))
                .contentType("application/json").content(content))
            .andExpect(status().isConflict());
        mvc.perform(get(POSTS).param("category", "BACKEND"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].preview").value("인덱스란 무엇인가요?"));

        mvc.perform(post(ADMIN_POSTS + "/{id}/hide", id).with(actor(10L, "USER")))
            .andExpect(status().isForbidden());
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

    private static RequestPostProcessor actor(long id, String role) {
        return jwt().jwt(token -> token.subject(Long.toString(id)))
            .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
