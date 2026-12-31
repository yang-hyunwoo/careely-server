package com.careely.community.config;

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

/**
 * 현재 계정 조회에 사용하는 Auth HTTP 클라이언트를 구성한다.
 */
@Configuration(proxyBeanMethods = false)
public class AuthAccountClientConfiguration {

    @Bean
    RestClient authAccountClient(
        @Value("${careely.community.auth-base-url}") URI authBaseUrl,
        Environment environment
    ) {
        boolean production = environment.acceptsProfiles(Profiles.of("prod"));
        String scheme = authBaseUrl.getScheme();
        boolean https = "https".equalsIgnoreCase(scheme);
        boolean localHttp = !production && "http".equalsIgnoreCase(scheme);
        if ((!https && !localHttp) || authBaseUrl.getHost() == null || authBaseUrl.getUserInfo() != null) {
            throw new IllegalArgumentException(production
                    ? "Community AUTH_SERVICE_URL must be an absolute HTTPS URL without user info in prod"
                    : "Community AUTH_SERVICE_URL must be an absolute HTTP or HTTPS URL without user info");
        }

        HttpClient http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        var requests = new JdkClientHttpRequestFactory(http);
        requests.setReadTimeout(Duration.ofSeconds(3));
        return RestClient.builder().baseUrl(authBaseUrl.toString()).requestFactory(requests).build();
    }
}
