package com.careely.support.config;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** 현재 계정 조회에 사용하는 Auth HTTP 클라이언트를 구성한다. */
@Configuration(proxyBeanMethods = false)
public class AuthAccountClientConfiguration {

    @Bean
    RestClient authAccountClient(@Value("${careely.support.auth-base-url}") String authBaseUrl) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        var requests = new JdkClientHttpRequestFactory(http);
        requests.setReadTimeout(Duration.ofSeconds(3));
        return RestClient.builder().baseUrl(authBaseUrl).requestFactory(requests).build();
    }
}
