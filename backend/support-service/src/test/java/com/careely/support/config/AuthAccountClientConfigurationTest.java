package com.careely.support.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;

/** 운영 Auth 연결은 HTTPS를 요구하고 로컬 HTTP 연결을 허용하는지 검증한다. */
class AuthAccountClientConfigurationTest {

    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(AuthAccountClientConfiguration.class)
            .withPropertyValues("careely.support.internal-service-token=support-internal-token-test-value-001");

    @Test
    void rejectsHttpInProduction() {
        context.withPropertyValues("spring.profiles.active=prod", "careely.support.auth-base-url=http://auth.internal")
                .run(result -> assertThat(result.getStartupFailure())
                        .hasRootCauseInstanceOf(IllegalArgumentException.class)
                        .hasStackTraceContaining("AUTH_SERVICE_URL must be an absolute HTTPS URL"));
    }

    @Test
    void acceptsHttpsInProduction() {
        context.withPropertyValues("spring.profiles.active=prod", "careely.support.auth-base-url=https://auth.internal")
                .run(result -> assertThat(result).hasSingleBean(RestClient.class));
    }

    @Test
    void acceptsHttpForLocalDevelopment() {
        context.withPropertyValues("careely.support.auth-base-url=http://localhost:8081")
                .run(result -> assertThat(result).hasSingleBean(RestClient.class));
    }
}
