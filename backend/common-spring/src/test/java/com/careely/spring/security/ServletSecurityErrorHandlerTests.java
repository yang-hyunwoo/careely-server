package com.careely.spring.security;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 인증 및 인가 실패가 공통 응답과 Bearer 헤더를 반환하는지 검증한다.
 */
@SpringBootTest(classes = ServletSecurityErrorHandlerTests.TestApplication.class)
@AutoConfigureMockMvc
class ServletSecurityErrorHandlerTests {

    private final MockMvc mvc;

    @Autowired
    ServletSecurityErrorHandlerTests(MockMvc mvc) {
        this.mvc = mvc;
    }

    @Test
    void returnsCommonResponseForUnauthenticatedRequest() throws Exception {
        mvc.perform(get("/protected"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", startsWith("Bearer")))
                .andExpect(jsonPath("$.resultCode").value("ERROR"))
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("로그인이 필요합니다."));
    }

    @Test
    @WithMockUser(roles = "USER")
    void returnsCommonResponseForInsufficientRole() throws Exception {
        mvc.perform(get("/admin"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.resultCode").value("ERROR"))
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"))
                .andExpect(jsonPath("$.message").value("접근 권한이 없습니다."));
    }

    /**
     * 공통 보안 응답 자동 설정을 불러오는 테스트 애플리케이션이다.
     */
    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import({TestSecurityConfiguration.class, ProtectedController.class})
    static class TestApplication {
    }

    /**
     * 인증 및 관리자 권한이 필요한 테스트 경로를 설정한다.
     */
    @Configuration
    @EnableWebSecurity
    static class TestSecurityConfiguration {

        @Bean
        SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            ServletSecurityErrorHandler errorHandler
        ) throws Exception {
            return http.authorizeHttpRequests(authorize -> authorize
                            .requestMatchers("/admin").hasRole("ADMIN")
                            .anyRequest().authenticated())
                    .exceptionHandling(exceptions -> exceptions
                            .authenticationEntryPoint(errorHandler)
                            .accessDeniedHandler(errorHandler))
                    .build();
        }
    }

    /**
     * 인증 및 인가 경계를 확인하는 테스트용 요청 경로다.
     */
    @RestController
    static class ProtectedController {

        @GetMapping("/protected")
        String getProtectedResource() {
            return "protected";
        }

        @GetMapping("/admin")
        String getAdminResource() {
            return "admin";
        }
    }
}
