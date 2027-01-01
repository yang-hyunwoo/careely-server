package com.careely.member.config;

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
 * 본인 프로필 준비 상태는 Access JWT가 있는 요청에만 제공한다.
 */
@Configuration(proxyBeanMethods = false)
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class MemberSecurityConfiguration {

    @Bean
    JwtDecoder memberJwtDecoder(
        @Value("${careely.member.jwt.jwk-set-uri}") String jwkSetUri,
        @Value("${careely.member.jwt.issuer}") String issuer,
        @Value("${careely.member.jwt.audience}") String audience
    ) {
        return AccessJwtDecoders.fromJwkSet(jwkSetUri, issuer, audience);
    }

    @Bean
    SecurityFilterChain memberSecurity(HttpSecurity http, ServletSecurityErrorHandler errors) throws Exception {
        return http
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(requests -> requests
                .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/members/v1/me/profile-readiness").hasAnyRole("USER", "ADMIN")
                .anyRequest().denyAll())
            .exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(errors).accessDeniedHandler(errors))
            .oauth2ResourceServer(oauth -> oauth
                .authenticationEntryPoint(errors)
                .accessDeniedHandler(errors)
                .jwt(jwt -> jwt.jwtAuthenticationConverter(AccessJwtAuthenticationConverter.create())))
            .build();
    }
}
