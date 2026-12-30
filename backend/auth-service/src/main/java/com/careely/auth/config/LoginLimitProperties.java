package com.careely.auth.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 이메일별 로그인 시도 제한을 설정한다.
 */
@ConfigurationProperties(prefix = "careely.auth.login-limit")
public record LoginLimitProperties(String keyPrefix, int maxAttempts, Duration window, Duration cooldown) {
    public LoginLimitProperties {
        if (keyPrefix == null || keyPrefix.isBlank() || maxAttempts < 1
                || window == null || window.toMillis() < 1
                || cooldown == null || cooldown.toMillis() < 1) {
            throw new IllegalArgumentException("Invalid login limit configuration");
        }
    }
}
