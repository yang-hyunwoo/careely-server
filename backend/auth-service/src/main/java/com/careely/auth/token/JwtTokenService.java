package com.careely.auth.token;

import java.security.SecureRandom;
import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;

import com.careely.auth.config.JwtProperties;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

/**
 * 서버 내부에서 JWT를 발급하고 Refresh JWT를 검증한다.
 */
public final class JwtTokenService {

    private static final SecureRandom TOKEN_IDS = new SecureRandom();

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

    public String createAccessToken(long subject, AuthRole role, int authVersion) {
        return createToken(subject, role, authVersion, TokenUse.ACCESS,
                properties.accessAudience(), clock.instant(), properties.accessTtl());
    }

    public String createRefreshToken(long subject, AuthRole role, int authVersion) {
        return issueRefreshToken(subject, role, authVersion).value();
    }

    public IssuedRefreshToken issueRefreshToken(long subject, AuthRole role, int authVersion) {
        Instant issuedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        Duration ttl = properties.refreshTtl();
        String value = createToken(subject, role, authVersion, TokenUse.REFRESH,
                properties.refreshAudience(), issuedAt, ttl);
        return new IssuedRefreshToken(value, issuedAt, issuedAt.plus(ttl).truncatedTo(ChronoUnit.SECONDS));
    }

    public RefreshIdentity verifyRefreshToken(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Invalid Refresh JWT");
        }

        try {
            SignedJWT jwt = SignedJWT.parse(token);
            String keyId = jwt.getHeader().getKeyID();
            if (!JWSAlgorithm.RS256.equals(jwt.getHeader().getAlgorithm()) || keyId == null || keyId.isBlank()
                    || !(keyRing.publicJwkSet().getKeyByKeyId(keyId) instanceof RSAKey key)
                    || !jwt.verify(new RSASSAVerifier(key))) {
                throw new IllegalArgumentException("Invalid Refresh JWT signature");
            }
            return readRefreshIdentity(jwt.getJWTClaimsSet());
        } catch (ParseException | JOSEException exception) {
            throw new IllegalArgumentException("Invalid Refresh JWT", exception);
        }
    }

    private RefreshIdentity readRefreshIdentity(JWTClaimsSet claims) {
        Instant now = clock.instant();
        Date expiration = claims.getExpirationTime();
        Date issuedAt = claims.getIssueTime();
        Date notBefore = claims.getNotBeforeTime();
        if (!properties.issuer().equals(claims.getIssuer())
                || !List.of(properties.refreshAudience()).equals(claims.getAudience())
                || !TokenUse.REFRESH.claimValue().equals(claims.getClaim("token_use"))
                || expiration == null || !expiration.toInstant().isAfter(now)
                || issuedAt == null || issuedAt.toInstant().isAfter(now) || !expiration.after(issuedAt)
                || (notBefore != null && notBefore.toInstant().isAfter(now))) {
            throw new IllegalArgumentException("Invalid Refresh JWT claims");
        }

        String subject = claims.getSubject();
        long userId = Long.parseLong(subject);
        Object version = claims.getClaim("auth_version");
        Object role = claims.getClaim("role");
        if (userId < 1 || !Long.toString(userId).equals(subject)
                || (!(version instanceof Integer) && !(version instanceof Long))
                || ((Number) version).longValue() < 0 || ((Number) version).longValue() > Integer.MAX_VALUE
                || !(role instanceof String roleName)) {
            throw new IllegalArgumentException("Invalid Refresh JWT account claims");
        }
        return new RefreshIdentity(userId, AuthRole.valueOf(roleName), ((Number) version).intValue());
    }

    /**
     * 검증된 Refresh JWT의 계정 상태 비교에 필요한 클레임이다.
     */
    public record RefreshIdentity(long userId, AuthRole role, int authVersion) {
    }

    private String createToken(
            long subject,
            AuthRole role,
            int authVersion,
            TokenUse use,
            String audience,
            Instant issuedAt,
            Duration ttl
    ) {
        if (subject < 1 || role == null || authVersion < 0) {
            throw new IllegalArgumentException("JWT subject, role and auth version are required");
        }
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(properties.issuer())
                .audience(audience)
                .subject(Long.toString(subject))
                .issueTime(Date.from(issuedAt))
                .expirationTime(Date.from(issuedAt.plus(ttl)))
                .jwtID(Long.toString(TOKEN_IDS.nextLong(1, Long.MAX_VALUE)))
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

    /**
     * 발급한 Refresh JWT와 토큰에 기록된 세션 시각을 전달한다.
     */
    public record IssuedRefreshToken(String value, Instant issuedAt, Instant expiresAt) {
        @Override
        public String toString() {
            return "IssuedRefreshToken[REDACTED]";
        }
    }
}
