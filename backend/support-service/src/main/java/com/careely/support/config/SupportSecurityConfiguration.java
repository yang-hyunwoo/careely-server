package com.careely.support.config;

import com.careely.security.jwt.AccessJwtAuthenticationConverter;
import com.careely.security.jwt.AccessJwtDecoders;
import com.careely.spring.security.ServletSecurityErrorHandler;
import com.careely.spring.trace.RequestIdFilter;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Support의 Access JWT 인증과 관리자 약관 등록 권한을 구성한다.
 */
@Configuration(proxyBeanMethods = false)
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class SupportSecurityConfiguration {

    @Bean
    SecurityFilterChain supportSecurityFilterChain(
        HttpSecurity http,
        ServletSecurityErrorHandler errorHandler,
        @Value("${SUPPORT_OPENAPI_ENABLED:false}") boolean openApiEnabled
    ) throws Exception {
        return http
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(requests -> {
                    requests.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                            .requestMatchers(HttpMethod.GET, "/actuator/health",
                                    "/api/support/v1/terms/{documentType}",
                                    "/api/support/v1/images/{id}").permitAll()
                            .requestMatchers(HttpMethod.GET, "/api/support/v1/admin/terms",
                                    "/api/support/v1/admin/terms/{id}",
                                    "/api/support/v1/admin/images/{id}/url").hasRole("ADMIN")
                            .requestMatchers(HttpMethod.PATCH, "/api/support/v1/admin/terms/{id}").hasRole("ADMIN")
                            .requestMatchers(HttpMethod.POST, "/api/support/v1/admin/terms",
                                    "/api/support/v1/admin/terms/{id}/publish",
                                    "/api/support/v1/admin/images").hasRole("ADMIN");
                    if (openApiEnabled) {
                        requests.requestMatchers(HttpMethod.GET, "/v3/api-docs", "/v3/api-docs/**",
                                "/scalar", "/scalar/**").permitAll();
                    }
                    requests.requestMatchers(HttpMethod.POST, "/api/support/v1/admin/terms/{id}/discard")
                            .hasRole("ADMIN");
                    requests.anyRequest().denyAll();
                })
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(errorHandler)
                        .accessDeniedHandler(errorHandler))
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .authenticationEntryPoint(errorHandler)
                        .accessDeniedHandler(errorHandler)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(AccessJwtAuthenticationConverter.create())))
                .build();
    }

    @Bean
    FilterRegistrationBean<RequestIdFilter> requestIdFilterRegistration() {
        var registration = new FilterRegistrationBean<>(new RequestIdFilter());
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }

    @Bean
    JwtDecoder supportJwtDecoder(
        @Value("${careely.support.jwt.jwks-uri}") String jwksUri,
        @Value("${careely.support.jwt.issuer}") String issuer,
        @Value("${careely.support.jwt.audience}") String audience
    ) {
        return AccessJwtDecoders.fromJwkSet(jwksUri, issuer, audience);
    }
}
