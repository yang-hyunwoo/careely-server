package com.careely.security.jwt;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 다른 용도나 잘못된 인증 버전의 토큰을 거부하는지 검증한다.
 */
class AccessJwtDecodersTest {

    @Test
    void verifiesAccessUseAndAuthVersion() {
        var validator = AccessJwtDecoders.accessValidator("careely-auth", "careely-api");

        assertFalse(validator.validate(token("access").claim("auth_version", 0).build()).hasErrors());
        assertTrue(validator.validate(token("refresh").claim("auth_version", 0).build()).hasErrors());
        assertTrue(validator.validate(token("access").build()).hasErrors());
        assertTrue(validator.validate(token("access").claim("auth_version", -1).build()).hasErrors());
        assertTrue(validator.validate(token("access").claim("auth_version", "0").build()).hasErrors());
        assertTrue(validator.validate(token("access").header("kid", "").claim("auth_version", 0).build()).hasErrors());
    }

    private Jwt.Builder token(String use) {
        Instant now = Instant.now();
        return Jwt.withTokenValue("test-token")
            .header("alg", "RS256")
            .header("kid", "test-key")
            .claim("iss", "careely-auth")
            .claim("aud", List.of("careely-api"))
            .claim("role", "USER")
            .claim("token_use", use)
            .subject(UUID.randomUUID().toString())
            .issuedAt(now)
            .expiresAt(now.plusSeconds(60));
    }
}
