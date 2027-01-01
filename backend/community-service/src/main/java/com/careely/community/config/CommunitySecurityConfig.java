package com.careely.community.config;

import com.careely.security.jwt.AccessJwtAuthenticationConverter;
import com.careely.security.jwt.AccessJwtDecoders;
import com.careely.spring.security.ServletSecurityErrorHandler;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * 공개 게시글 조회와 작성자 및 관리자 API의 접근 정책을 구성한다.
 */
@Configuration(proxyBeanMethods = false)
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class CommunitySecurityConfig {

    @Bean
    JwtDecoder communityJwtDecoder(
        @Value("${careely.community.jwt.jwk-set-uri}") String jwkSetUri,
        @Value("${careely.community.jwt.issuer}") String issuer,
        @Value("${careely.community.jwt.audience}") String audience
    ) {
        return AccessJwtDecoders.fromJwkSet(jwkSetUri, issuer, audience);
    }

    @Bean
    SecurityFilterChain communitySecurity(HttpSecurity http, ServletSecurityErrorHandler errors) throws Exception {
        return http
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(requests -> requests
                .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                .requestMatchers(HttpMethod.GET, "/v3/api-docs/**", "/scalar", "/scalar/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/community/question-posts",
                    "/api/community/question-posts/{id}", "/api/community/v1/question-posts",
                    "/api/community/v1/question-posts/{id}").permitAll()
                .requestMatchers("/api/admin/community/question-posts/**",
                    "/api/community/v1/admin/question-posts/**").hasRole("ADMIN")
                .requestMatchers("/api/community/question-posts/**",
                    "/api/community/v1/question-posts/**").hasAnyRole("USER", "ADMIN")
                .anyRequest().denyAll())
            .exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(errors).accessDeniedHandler(errors))
            .oauth2ResourceServer(oauth -> oauth
                .authenticationEntryPoint(errors)
                .accessDeniedHandler(errors)
                .jwt(jwt -> jwt.jwtAuthenticationConverter(AccessJwtAuthenticationConverter.create())))
            .build();
    }
}
