package com.careely.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 기본 Auth 설정의 API 문서 접근 정책을 검증한다.
 */
@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class AuthOpenApiDisabledTest {

    @Autowired
    private MockMvc mvc;

    @DynamicPropertySource
    static void jwtKeys(DynamicPropertyRegistry registry) {
        AuthJwtIntegrationTest.jwtKeys(registry);
    }

    @Test
    void doesNotExposeOpenApiOrScalarToAnonymousRequests() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isUnauthorized());
        mvc.perform(get("/scalar")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/.well-known/jwks.json")).andExpect(status().isOk());
    }
}
