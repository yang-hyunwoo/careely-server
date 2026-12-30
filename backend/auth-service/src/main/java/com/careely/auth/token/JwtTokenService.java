package com.careely.auth.token;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import com.careely.auth.config.JwtProperties;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

/**
 * 서버 내부에서 Access와 Refresh JWT를 발급한다.
 */
public final class JwtTokenService {

    private final JwtKeyRing keyRing;
    private final JwtProperties properties;
    private final Clock clock;

    public JwtTokenService(JwtKeyRing keyRing, JwtProperties properties, Clock clock) {
        this.keyRing = keyRing;
        this.properties = properties;
        this.clock = clock;
        if (properties.accessTtl() == null || properties.accessTtl().isNegative()
                || properties.accessTtl().isZero() || properties.refreshTtl() == null
                || properties.refreshTtl().isNegative() || properties.refreshTtl().isZero()) {
            throw new IllegalArgumentException("JWT token lifetimes must be positive");
        }
        if (properties.issuer().isBlank() || properties.accessAudience().isBlank()
                || properties.refreshAudience().isBlank()
                || properties.accessAudience().equals(properties.refreshAudience())) {
            throw new IllegalArgumentException("JWT issuer and distinct audiences are required");
        }
    }

    public String createAccessToken(UUID subject, AuthRole role, int authVersion) {
        return createToken(subject, role, authVersion, TokenUse.ACCESS,
                properties.accessAudience(), properties.accessTtl());
    }

    public String createRefreshToken(UUID subject, AuthRole role, int authVersion) {
        return createToken(subject, role, authVersion, TokenUse.REFRESH,
                properties.refreshAudience(), properties.refreshTtl());
    }

    private String createToken(
            UUID subject,
            AuthRole role,
            int authVersion,
            TokenUse use,
            String audience,
            Duration ttl
    ) {
        if (subject == null || role == null || authVersion < 0) {
            throw new IllegalArgumentException("JWT subject, role and auth version are required");
        }
        Instant issuedAt = clock.instant();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(properties.issuer())
                .audience(audience)
                .subject(subject.toString())
                .issueTime(Date.from(issuedAt))
                .expirationTime(Date.from(issuedAt.plus(ttl)))
                .jwtID(UUID.randomUUID().toString())
                .claim("role", role.name())
                .claim("auth_version", authVersion)
                .claim("token_use", use.claimValue())
                .build();
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(keyRing.activeKid()).build(), claims);
        try {
            jwt.sign(new RSASSASigner(keyRing.signingKey()));
            return jwt.serialize();
        } catch (JOSEException exception) {
            throw new IllegalStateException("JWT signing failed", exception);
        }
    }
}
