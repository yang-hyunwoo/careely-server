package com.careely.security.jwt;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;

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

    @Test
    void acceptsCanonicalPositiveBigintSubjects() {
        var validator = AccessJwtDecoders.accessValidator("careely-auth", "careely-api");

        for (String subject : List.of("1", "42", Long.toString(Long.MAX_VALUE))) {
            Jwt jwt = token("access").subject(subject).claim("auth_version", 0).build();
            assertFalse(validator.validate(jwt).hasErrors(), subject);
        }
    }

    @Test
    void rejectsSubjectsOutsideTheBigintContract() {
        var validator = AccessJwtDecoders.accessValidator("careely-auth", "careely-api");
        List<String> invalidSubjects = List.of(
            "0", "-1", "+42", "042", " 42", "42.0", "9223372036854775808",
            "550e8400-e29b-41d4-a716-446655440000"
        );

        for (String subject : invalidSubjects) {
            Jwt jwt = token("access").subject(subject).claim("auth_version", 0).build();
            assertTrue(validator.validate(jwt).hasErrors(), subject);
        }
        assertTrue(validator.validate(token("access").claims(claims -> claims.remove("sub"))
            .claim("auth_version", 0).build()).hasErrors());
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
            .subject("42")
            .issuedAt(now)
            .expiresAt(now.plusSeconds(60));
    }
}
