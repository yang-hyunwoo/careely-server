package com.careely.auth;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;

import com.careely.auth.config.JwtProperties;
import com.careely.auth.domain.AuthAccount;
import com.careely.auth.repository.AuthAccountRepository;
import com.careely.auth.token.AuthRole;
import com.careely.auth.token.JwtKeyRing;
import com.careely.auth.token.JwtTokenService;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 공개 JWKS, 토큰 발급 및 Bearer 인증의 연결을 검증한다.
 */
@SpringBootTest(properties = "AUTH_OPENAPI_ENABLED=true")
@ActiveProfiles("test")
@AutoConfigureMockMvc
class AuthJwtIntegrationTest {

    private static final String JWKS_PATH = "/api/auth/.well-known/jwks.json";
    private static final String PRIVATE_PATH = "/api/auth/private";
    private static final RSAKey ACTIVE_KEY = generateKey("current");
    private static final RSAKey PREVIOUS_KEY = generateKey("previous");
    private static final long SUBJECT = 43L;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JwtTokenService tokens;

    @Autowired
    private AuthAccountRepository accounts;

    @DynamicPropertySource
    static void jwtKeys(DynamicPropertyRegistry registry) {
        registry.add("careely.auth.jwt.active-kid", ACTIVE_KEY::getKeyID);
        registry.add("careely.auth.jwt.private-key-base64", () -> encodePrivateKey(ACTIVE_KEY));
        registry.add("careely.auth.jwt.public-jwks-json",
                () -> new JWKSet(List.of(ACTIVE_KEY.toPublicJWK(), PREVIOUS_KEY.toPublicJWK())).toString());
    }

    @Test
    void jwksExposesOnlyRsaPublicSigningParameters() throws Exception {
        var response = mvc.perform(get(JWKS_PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keys.length()").value(2))
                .andExpect(jsonPath("$.keys[0].use").value("sig"))
                .andReturn().getResponse();
        JWKSet published = JWKSet.parse(response.getContentAsString());

        assertThat(published.getKeys()).allSatisfy(key ->
                assertThat(key.toJSONObject()).containsOnlyKeys("kty", "kid", "use", "alg", "n", "e"));
        assertThat(published.getKeyByKeyId("current")).isEqualTo(ACTIVE_KEY.toPublicJWK());
        assertThat(published.getKeyByKeyId("previous")).isEqualTo(PREVIOUS_KEY.toPublicJWK());
    }

    @Test
    void openApiDocumentsThePublicJwksSchema() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['" + JWKS_PATH + "'].get.responses['200']").exists())
                .andExpect(jsonPath("$.components.schemas.JwksResponse.properties.keys").exists())
                .andExpect(jsonPath("$.paths['/api/auth/v1/me'].get.responses['200'].content").exists())
                .andExpect(jsonPath("$.paths['/api/auth/me']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/auth/register']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/auth/web/refresh']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/auth/v1/.well-known/jwks.json']").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.CurrentAccountResponse.properties.accountId").exists())
                .andExpect(jsonPath("$.paths['/api/auth/v1/register'].post.responses['202'].content").exists())
                .andExpect(jsonPath("$.paths['/api/auth/v1/registration-consents'].get.responses['200'].content")
                        .exists())
                .andExpect(jsonPath("$.paths['/api/auth/v1/app/login'].post.responses['200'].content").exists())
                .andExpect(jsonPath("$.paths['/api/auth/v1/web/login'].post.responses['200'].content").exists())
                .andExpect(jsonPath("$.paths['/api/auth/v1/csrf'].get.responses['200'].content").exists())
                .andExpect(jsonPath("$.paths['/api/auth/v1/app/refresh'].post.responses['200'].content").exists())
                .andExpect(jsonPath("$.paths['/api/auth/v1/web/refresh'].post.responses['200'].content").exists());
    }

    @Test
    void issuesDistinctAccessAndRefreshTokensWithContractClaims() throws Exception {
        String access = tokens.createAccessToken(SUBJECT, AuthRole.ADMIN, 3);
        String refresh = tokens.createRefreshToken(SUBJECT, AuthRole.ADMIN, 3);

        assertToken(access, "careely-api", "access", Duration.ofMinutes(15));
        assertToken(refresh, "careely-auth", "refresh", Duration.ofDays(14));
        assertThat(SignedJWT.parse(access).getJWTClaimsSet().getJWTID())
                .isNotEqualTo(SignedJWT.parse(refresh).getJWTClaimsSet().getJWTID());
    }

    @Test
    void rejectsMissingInvalidAndRefreshCredentialsOnProtectedPaths() throws Exception {
        mvc.perform(get(PRIVATE_PATH))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", startsWith("Bearer")))
                .andExpect(jsonPath("$.errCode").value("UNAUTHORIZED"));
        mvc.perform(get(JWKS_PATH).header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errCode").value("UNAUTHORIZED"));
        String refresh = tokens.createRefreshToken(SUBJECT, AuthRole.USER, 0);
        mvc.perform(get(PRIVATE_PATH).header("Authorization", "Bearer " + refresh))
                .andExpect(status().isUnauthorized());
        long userId = accounts.save(AuthAccount.register("bearer-test@example.com", null, "unused", Instant.now())).id();
        String access = tokens.createAccessToken(userId, AuthRole.USER, 0);
        mvc.perform(get(PRIVATE_PATH).header("Authorization", "Bearer " + access))
                .andExpect(status().isNotFound());
    }

    @Test
    void loadsPrivateKeyFromFileBeforeInlineValue(@TempDir Path directory) throws Exception {
        Path keyFile = directory.resolve("signing-key");
        Files.writeString(keyFile, encodePrivateKey(ACTIVE_KEY) + System.lineSeparator());
        var settings = new JwtProperties("careely-auth", "careely-api", "careely-auth",
                Duration.ofMinutes(15), Duration.ofDays(14), "current", "invalid-inline-key",
                keyFile.toString(), new JWKSet(ACTIVE_KEY.toPublicJWK()).toString());
        JwtKeyRing keyRing = JwtKeyRing.fromProperties(settings);

        assertThat(keyRing.activeKid()).isEqualTo(ACTIVE_KEY.getKeyID());
        assertThat(keyRing.signingKey().getEncoded()).isEqualTo(ACTIVE_KEY.toPrivateKey().getEncoded());
    }

    @Test
    void rejectsMissingMismatchedDuplicateAndPrivateKeyConfiguration() throws JOSEException {
        RSAKey publicKey = ACTIVE_KEY.toPublicJWK();
        for (String invalidJwks : List.of(
                new JWKSet(PREVIOUS_KEY.toPublicJWK()).toString(),
                new JWKSet(List.of(publicKey, publicKey)).toString(),
                new JWKSet(ACTIVE_KEY).toString(false),
                new JWKSet(new RSAKey.Builder(PREVIOUS_KEY.toRSAPublicKey())
                        .keyID(ACTIVE_KEY.getKeyID()).algorithm(JWSAlgorithm.RS256).build()).toString())) {
            assertThatIllegalArgumentException().isThrownBy(() -> JwtKeyRing.fromProperties(properties(invalidJwks)));
        }
    }

    @Test
    void acceptsRotatedSigningKeyAndRejectsExpiredOrMissingExpiration() throws Exception {
        long userId = accounts.save(AuthAccount.register("previous-key@example.com", null, "unused", Instant.now())).id();
        var claims = new JWTClaimsSet.Builder()
                .issuer("careely-auth")
                .audience("careely-api")
                .subject(Long.toString(userId))
                .claim("role", "USER")
                .claim("auth_version", 0)
                .claim("token_use", "access");
        String missingExpiration = signWithPreviousKey(claims.build());
        String expired = signWithPreviousKey(claims.expirationTime(Date.from(Instant.now().minusSeconds(120))).build());
        String valid = signWithPreviousKey(claims.expirationTime(Date.from(Instant.now().plusSeconds(120))).build());

        mvc.perform(get(PRIVATE_PATH).header("Authorization", "Bearer " + missingExpiration))
                .andExpect(status().isUnauthorized());
        mvc.perform(get(PRIVATE_PATH).header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized());
        mvc.perform(get(PRIVATE_PATH).header("Authorization", "Bearer " + valid))
                .andExpect(status().isNotFound());
    }

    @Test
    void refreshRequiresUnexpiredTokenWithRefreshAudienceAndUse() throws Exception {
        Instant now = Instant.now();
        var claims = new JWTClaimsSet.Builder()
                .issuer("careely-auth")
                .audience("careely-auth")
                .subject(Long.toString(SUBJECT))
                .issueTime(Date.from(now.minusSeconds(60)))
                .expirationTime(Date.from(now.plusSeconds(120)))
                .claim("role", "USER")
                .claim("auth_version", 0)
                .claim("token_use", "refresh");

        var identity = tokens.verifyRefreshToken(signWithPreviousKey(claims.build()));
        assertThat(identity.userId()).isEqualTo(SUBJECT);
        assertThatIllegalArgumentException().isThrownBy(() -> tokens.verifyRefreshToken(
                signWithPreviousKey(claims.expirationTime(Date.from(now.minusSeconds(1))).build())));
        claims.expirationTime(Date.from(now.plusSeconds(120))).audience("careely-api");
        assertThatIllegalArgumentException().isThrownBy(() -> tokens.verifyRefreshToken(signWithPreviousKey(claims.build())));
        claims.audience("careely-auth").claim("token_use", "access");
        assertThatIllegalArgumentException().isThrownBy(() -> tokens.verifyRefreshToken(signWithPreviousKey(claims.build())));
    }

    private static String signWithPreviousKey(JWTClaimsSet claims) throws JOSEException {
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(PREVIOUS_KEY.getKeyID()).build(), claims);
        jwt.sign(new RSASSASigner(PREVIOUS_KEY));
        return jwt.serialize();
    }

    private void assertToken(String token, String audience, String use, Duration ttl) throws Exception {
        SignedJWT jwt = SignedJWT.parse(token);
        assertThat(jwt.getHeader().getAlgorithm()).isEqualTo(JWSAlgorithm.RS256);
        assertThat(jwt.getHeader().getKeyID()).isEqualTo("current");
        assertThat(jwt.verify(new RSASSAVerifier(ACTIVE_KEY.toRSAPublicKey()))).isTrue();

        var claims = jwt.getJWTClaimsSet();
        assertThat(claims.getIssuer()).isEqualTo("careely-auth");
        assertThat(claims.getSubject()).isEqualTo(Long.toString(SUBJECT));
        assertThat(claims.getAudience()).containsExactly(audience);
        assertThat(claims.getStringClaim("role")).isEqualTo("ADMIN");
        assertThat(claims.getIntegerClaim("auth_version")).isEqualTo(3);
        assertThat(claims.getStringClaim("token_use")).isEqualTo(use);
        assertThat(Duration.between(claims.getIssueTime().toInstant(), claims.getExpirationTime().toInstant()))
                .isEqualTo(ttl);
    }

    private static JwtProperties properties(String jwks) {
        return new JwtProperties("careely-auth", "careely-api", "careely-auth",
                Duration.ofMinutes(15), Duration.ofDays(14), "current", encodePrivateKey(ACTIVE_KEY), "", jwks);
    }

    private static String encodePrivateKey(RSAKey key) {
        try {
            return Base64.getEncoder().encodeToString(key.toPrivateKey().getEncoded());
        } catch (JOSEException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static RSAKey generateKey(String kid) {
        try {
            return new RSAKeyGenerator(2048).keyID(kid).algorithm(JWSAlgorithm.RS256)
                    .keyUse(KeyUse.SIGNATURE).generate();
        } catch (JOSEException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
