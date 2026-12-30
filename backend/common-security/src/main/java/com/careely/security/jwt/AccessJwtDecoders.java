package com.careely.security.jwt;

import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.MappedJwtClaimSetConverter;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.util.List;
import java.util.Map;

/**
 * Auth 공개키와 Careely Access JWT 계약을 사용하는 디코더를 제공한다.
 */
public final class AccessJwtDecoders {

    private AccessJwtDecoders() {
    }

    public static JwtDecoder fromJwkSet(String jwkSetUri, String issuer, String audience) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri)
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .build();
        decoder.setClaimSetConverter(MappedJwtClaimSetConverter.withDefaults(
                Map.of("iss", claim -> claim, "aud", claim -> claim)
        ));
        decoder.setJwtValidator(accessValidator(issuer, audience));
        return decoder;
    }

    public static OAuth2TokenValidator<Jwt> accessValidator(String issuer, String audience) {
        if (issuer == null || issuer.isBlank() || audience == null || audience.isBlank()) {
            throw new IllegalArgumentException("JWT issuer and audience are required");
        }

        return new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefault(),
                jwt -> validAccessClaims(jwt, issuer, audience)
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"))
        );
    }

    private static boolean validAccessClaims(Jwt jwt, String issuer, String audience) {
        return jwt.getHeaders().get("kid") instanceof String keyId && !keyId.isBlank()
                && jwt.getExpiresAt() != null
                && issuer.equals(jwt.getClaims().get("iss"))
                && audienceMatches(jwt.getClaims().get("aud"), audience)
                && "access".equals(jwt.getClaims().get("token_use"))
                && validAuthVersion(jwt.getClaims().get("auth_version"))
                && validSubject(jwt.getSubject())
                && validRole(jwt.getClaims().get("role"));
    }

    private static boolean validAuthVersion(Object claim) {
        return (claim instanceof Integer || claim instanceof Long)
                && ((Number) claim).longValue() >= 0
                && ((Number) claim).longValue() <= Integer.MAX_VALUE;
    }

    private static boolean audienceMatches(Object claim, String audience) {
        if (claim instanceof String actualAudience) {
            return audience.equals(actualAudience);
        }
        if (claim instanceof List<?> audiences) {
            return !audiences.isEmpty()
                    && audiences.stream().allMatch(String.class::isInstance)
                    && audiences.contains(audience);
        }
        return false;
    }

    private static boolean validSubject(String subject) {
        if (subject == null) {
            return false;
        }
        try {
            long userId = Long.parseLong(subject);
            return userId > 0 && Long.toString(userId).equals(subject);
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private static boolean validRole(Object role) {
        return "USER".equals(role) || "ADMIN".equals(role);
    }
}
