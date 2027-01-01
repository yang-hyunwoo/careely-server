package com.careely.spring.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 인증 및 인가 실패가 공통 응답과 Bearer 헤더를 반환하는지 검증한다.
 */
@SpringBootTest(classes = ServletSecurityErrorHandlerTests.TestApplication.class)
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class ServletSecurityErrorHandlerTests {

    private static final KeyPair SIGNING_KEYS = generateSigningKeys();

    private final MockMvc mvc;

    @Autowired
    ServletSecurityErrorHandlerTests(MockMvc mvc) {
        this.mvc = mvc;
    }

    @Test
    void resolvesBigIntSubjectFromAuthenticatedJwtInsteadOfRequestParameter() throws Exception {
        mvc.perform(get("/current-subject").param("actorId", "5")
                        .with(jwt().jwt(token -> token.subject(Long.toString(Long.MAX_VALUE)))))
                .andExpect(status().isOk())
                .andExpect(content().string(Long.toString(Long.MAX_VALUE)));
    }

    @Test
    void missingJwtReturnsCommonUnauthorizedResponse() throws Exception {
        mvc.perform(get("/current-subject").param("actorId", "5"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, startsWith("Bearer")))
                .andExpect(jsonPath("$.errCode").value("UNAUTHORIZED"));
    }

    @Test
    void rejectsNonCanonicalJwtSubject() throws Exception {
        mvc.perform(get("/current-subject").with(jwt().jwt(token -> token.subject("01"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errCode").value("UNAUTHORIZED"));
    }

    @Test
    void returnsCommonResponseForUnauthenticatedRequest(CapturedOutput output) throws Exception {
        mvc.perform(get("/protected?token=not-for-http-logs").header("X-Request-ID", "careely-test-401"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("X-Request-ID", "careely-test-401"))
                .andExpect(header().string("WWW-Authenticate", startsWith("Bearer")))
                .andExpect(jsonPath("$.resultCode").value("ERROR"))
                .andExpect(jsonPath("$.errCode").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("로그인이 필요합니다."));

        assertTrue(output.getOut().contains(
            "requestId=careely-test-401 method=GET path=<unmatched> status=401 elapsedMs="));
        assertFalse(output.getOut().contains("not-for-http-logs"));
        assertFalse(output.getOut().contains("path=/protected"));
    }

    @Test
    void returnsCommonResponseForExpiredBearerToken() throws Exception {
        String token = signedToken(Instant.now().minusSeconds(300));

        mvc.perform(get("/protected").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, startsWith("Bearer error=\"invalid_token\"")))
                .andExpect(jsonPath("$.errCode").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));
    }

    @Test
    void acceptsValidBearerTokenSignedWithSameKey() throws Exception {
        String token = signedToken(Instant.now().plusSeconds(300));

        mvc.perform(get("/protected").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void returnsUnauthorizedWhenMethodRequiresRoleAndRequestIsAnonymous() throws Exception {
        mvc.perform(get("/method-admin"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, startsWith("Bearer")))
                .andExpect(jsonPath("$.errCode").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));
    }

    @Test
    @WithMockUser(roles = "USER")
    void returnsForbiddenWhenMethodRequiresRoleAndAuthenticatedUserLacksIt() throws Exception {
        mvc.perform(get("/method-admin"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errCode").value("FORBIDDEN"))
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));
    }

    private static String signedToken(Instant expiresAt) throws JOSEException {
        SignedJWT token = new SignedJWT(
            new JWSHeader(JWSAlgorithm.RS256),
            new JWTClaimsSet.Builder()
                .subject("member")
                .issueTime(Date.from(Instant.now().minusSeconds(600)))
                .expirationTime(Date.from(expiresAt))
                .build()
        );
        token.sign(new RSASSASigner(SIGNING_KEYS.getPrivate()));
        return token.serialize();
    }

    private static KeyPair generateSigningKeys() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Cannot create test signing keys", exception);
        }
    }

    @Test
    @WithMockUser(roles = "USER")
    void returnsCommonResponseForInsufficientRole(CapturedOutput output) throws Exception {
        mvc.perform(get("/admin").header("X-Request-ID", "careely-test-403"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.resultCode").value("ERROR"))
                .andExpect(jsonPath("$.errCode").value("FORBIDDEN"))
                .andExpect(jsonPath("$.message").value("접근 권한이 없습니다."));

        assertTrue(output.getOut().contains(
            "requestId=careely-test-403 method=GET path=<unmatched> status=403 elapsedMs="));
        assertFalse(output.getOut().contains("path=/admin"));
    }

    @Test
    @WithMockUser
    void logsUnmatchedRequestWithoutItsOriginalPath(CapturedOutput output) throws Exception {
        mvc.perform(get("/not-a-route/private-segment").header("X-Request-ID", "careely-test-404"))
                .andExpect(status().isNotFound());

        assertTrue(output.getOut().contains(
            "requestId=careely-test-404 method=GET path=<unmatched> status=404 elapsedMs="));
        assertFalse(output.getOut().contains("path=/not-a-route/private-segment"));
    }

    @Test
    @WithMockUser
    void logsMatchedTemplateWithoutPathParameter(CapturedOutput output) throws Exception {
        mvc.perform(get("/protected/private-segment").header("X-Request-ID", "careely-test-200"))
                .andExpect(status().isOk());

        assertTrue(output.getOut().contains(
            "requestId=careely-test-200 method=GET path=/protected/{id} status=200 elapsedMs="));
        assertFalse(output.getOut().contains("path=/protected/private-segment"));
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
    @EnableMethodSecurity
    static class TestSecurityConfiguration {

        @Bean
        JwtDecoder jwtDecoder() {
            return NimbusJwtDecoder.withPublicKey((RSAPublicKey) SIGNING_KEYS.getPublic()).build();
        }


        @Bean
        SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            ServletSecurityErrorHandler errorHandler
        ) throws Exception {
            return http.authorizeHttpRequests(authorize -> authorize
                            .requestMatchers("/current-subject").permitAll()
                            .requestMatchers("/method-admin").permitAll()
                            .requestMatchers("/admin").hasRole("ADMIN")
                            .anyRequest().authenticated())
                    .exceptionHandling(exceptions -> exceptions
                            .authenticationEntryPoint(errorHandler)
                            .accessDeniedHandler(errorHandler))
                    .oauth2ResourceServer(resourceServer -> resourceServer
                            .authenticationEntryPoint(errorHandler)
                            .accessDeniedHandler(errorHandler)
                            .jwt(Customizer.withDefaults()))
                    .build();
        }
    }

    /**
     * 인증 및 인가 경계를 확인하는 테스트용 요청 경로다.
     */
    @RestController
    static class ProtectedController {

        @GetMapping("/current-subject")
        Long currentSubject(@CurrentSubject Long actorId) {
            return actorId;
        }

        @GetMapping({"/protected", "/protected/{id}"})
        String getProtectedResource() {
            return "protected";
        }

        @GetMapping("/admin")
        String getAdminResource() {
            return "admin";
        }

        @PreAuthorize("hasRole('ADMIN')")
        @GetMapping("/method-admin")
        String getMethodAdminResource() {
            return "method-admin";
        }
    }
}
