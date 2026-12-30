package com.careely.auth.config;

import com.careely.security.jwt.AccessJwtAuthenticationConverter;
import com.careely.spring.security.ServletSecurityErrorHandler;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Auth의 공개 조회 경로와 Access Bearer 인증 정책을 구성한다.
 */
@Configuration(proxyBeanMethods = false)
public class AuthSecurityConfiguration {

    public static final String JWKS_PATH = "/api/auth/.well-known/jwks.json";

    @Bean
    SecurityFilterChain authSecurityFilterChain(
            HttpSecurity http,
            ServletSecurityErrorHandler errorHandler,
            @Value("${careely.auth.openapi-enabled}") boolean openApiEnabled
    ) throws Exception {
        return http
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(requests -> {
                    requests.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                            .requestMatchers(HttpMethod.GET, JWKS_PATH, "/actuator/health").permitAll();
                    if (openApiEnabled) {
                        requests.requestMatchers(HttpMethod.GET, "/v3/api-docs", "/v3/api-docs/**",
                                "/scalar", "/scalar/**").permitAll();
                    }
                    requests.anyRequest().authenticated();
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
}
