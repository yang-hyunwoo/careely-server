package com.careely.support.config;

import com.careely.security.internal.InternalServiceToken;
import com.careely.spring.trace.RequestIdPropagationInterceptor;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** 현재 계정 조회에 사용하는 Auth HTTP 클라이언트를 구성한다. */
@Configuration(proxyBeanMethods = false)
public class AuthAccountClientConfiguration {

    @Bean
    RestClient authAccountClient(
        @Value("${careely.support.auth-base-url}") URI authBaseUrl,
        @Value("${careely.support.internal-service-token}") String configuredToken,
        Environment environment
    ) {
        boolean production = environment.acceptsProfiles(Profiles.of("prod"));
        String scheme = authBaseUrl.getScheme();
        boolean https = "https".equalsIgnoreCase(scheme);
        boolean localHttp = !production && "http".equalsIgnoreCase(scheme);
        if ((!https && !localHttp) || authBaseUrl.getHost() == null || authBaseUrl.getUserInfo() != null) {
            throw new IllegalArgumentException(production
                    ? "Support AUTH_SERVICE_URL must be an absolute HTTPS URL without user info in prod"
                    : "Support AUTH_SERVICE_URL must be an absolute HTTP or HTTPS URL without user info");
        }

        HttpClient http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        var requests = new JdkClientHttpRequestFactory(http);
        requests.setReadTimeout(Duration.ofSeconds(3));
        var token = new InternalServiceToken(configuredToken);
        return RestClient.builder()
                .baseUrl(authBaseUrl.toString())
                .requestFactory(requests)
                .requestInterceptor(new RequestIdPropagationInterceptor())
                .defaultHeaders(token::applyTo)
                .build();
    }
}
