package com.careely.auth.repository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

import com.careely.auth.config.LoginLimitProperties;
import com.careely.auth.service.AuthErrorCode;
import com.careely.auth.service.LoginAttemptLimiter;
import com.careely.auth.service.LoginRateLimitExceededException;
import com.careely.spring.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;

/**
 * Redis에서 로그인 시도를 원자적으로 집계한다.
 */
@Repository
public class RedisLoginAttemptLimiter implements LoginAttemptLimiter {
    private static final Logger log = LoggerFactory.getLogger(RedisLoginAttemptLimiter.class);
    private static final DefaultRedisScript<List> SCRIPT = createScript();

    private final StringRedisTemplate redis;
    private final LoginLimitProperties properties;

    public RedisLoginAttemptLimiter(StringRedisTemplate redis, LoginLimitProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    @Override
    public void checkAttempt(String normalizedEmail) {
        List<?> decision;
        try {
            decision = redis.execute(SCRIPT, List.of(properties.keyPrefix() + fingerprint(normalizedEmail)),
                    Integer.toString(properties.maxAttempts()),
                    Long.toString(properties.window().toMillis()),
                    Long.toString(properties.cooldown().toMillis()));
            if (decision == null || decision.size() != 2
                    || !(decision.get(0) instanceof Number allowed)
                    || !(decision.get(1) instanceof Number retryMillis)
                    || (allowed.longValue() != 0 && allowed.longValue() != 1)
                    || retryMillis.longValue() <= 0) {
                throw new IllegalStateException("Invalid login limit decision");
            }
            if (allowed.longValue() == 0) {
                throw new LoginRateLimitExceededException((retryMillis.longValue() + 999) / 1000);
            }
        } catch (LoginRateLimitExceededException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            log.warn("Login limiter unavailable. errorType={}", exception.getClass().getSimpleName());
            throw new ApiException(AuthErrorCode.LOGIN_LIMIT_UNAVAILABLE);
        }
    }

    private String fingerprint(String normalizedEmail) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(normalizedEmail.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private static DefaultRedisScript<List> createScript() {
        DefaultRedisScript<List> script = new DefaultRedisScript<>();
        script.setLocation(new ClassPathResource("redis/account-login-limit.lua"));
        script.setResultType(List.class);
        return script;
    }
}
