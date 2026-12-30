package com.careely.auth.config;

import com.careely.security.jwt.AccessJwtAuthenticationConverter;
import com.careely.spring.security.ServletSecurityErrorHandler;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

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
            CookieCsrfTokenRepository csrfTokens,
            @Value("${careely.auth.openapi-enabled}") boolean openApiEnabled
    ) throws Exception {
        var webLogin = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/auth/web/login");
        return http
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokens)
                        .requireCsrfProtectionMatcher(webLogin)
                        .withObjectPostProcessor(new ObjectPostProcessor<CsrfFilter>() {
                            @Override
                            public <O extends CsrfFilter> O postProcess(O filter) {
                                filter.setAccessDeniedHandler(errorHandler);
                                return filter;
                            }
                        }))
                .requestCache(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(requests -> {
                    requests.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                            .requestMatchers(HttpMethod.GET, JWKS_PATH, "/actuator/health").permitAll()
                            .requestMatchers(HttpMethod.GET, "/api/auth/csrf").permitAll()
                            .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/app/login",
                                    "/api/auth/web/login").permitAll();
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

    @Bean
    CookieCsrfTokenRepository authCsrfTokenRepository(Environment environment) {
        boolean production = environment.acceptsProfiles(Profiles.of("prod"));
        var repository = new CookieCsrfTokenRepository();
        repository.setCookieName(production ? "__Host-careely-xsrf" : "careely-xsrf");
        repository.setHeaderName("X-XSRF-TOKEN");
        repository.setCookieCustomizer(cookie -> cookie.httpOnly(true).secure(production).path("/")
                .sameSite(production ? "None" : "Lax"));
        return repository;
    }
}
