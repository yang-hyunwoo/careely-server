package com.careely.auth.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Auth의 토큰 발급과 키 설정을 바인딩한다.
 */
@ConfigurationProperties(prefix = "careely.auth.jwt")
public record JwtProperties(
        String issuer,
        String accessAudience,
        String refreshAudience,
        Duration accessTtl,
        Duration refreshTtl,
        String activeKid,
        String privateKeyBase64,
        String privateKeyFile,
        String publicJwksJson
) {
    @Override
    public String toString() {
        return "JwtProperties";
    }
}
