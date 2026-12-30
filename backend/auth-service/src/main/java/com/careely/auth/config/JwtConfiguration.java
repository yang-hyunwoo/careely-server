package com.careely.auth.config;

import java.time.Clock;
import java.util.Map;

import com.careely.auth.repository.AuthAccountRepository;
import com.careely.auth.token.AuthRole;
import com.careely.auth.token.AuthenticatedAccountJwt;
import com.careely.auth.token.JwtKeyRing;
import com.careely.auth.token.JwtTokenService;
import com.careely.security.jwt.AccessJwtDecoders;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.MappedJwtClaimSetConverter;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * JWT 발급과 로컬 공개키를 사용하는 Access JWT 검증을 구성한다.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JwtProperties.class)
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class JwtConfiguration {

    @Bean
    JwtKeyRing jwtKeyRing(JwtProperties properties) {
        return JwtKeyRing.fromProperties(properties);
    }

    @Bean
    JwtTokenService jwtTokenService(JwtKeyRing keyRing, JwtProperties properties, Clock clock) {
        return new JwtTokenService(keyRing, properties, clock);
    }

    @Bean
    JwtDecoder jwtDecoder(JwtKeyRing keyRing, JwtProperties properties, AuthAccountRepository accounts) {
        var processor = new DefaultJWTProcessor<SecurityContext>();
        processor.setJWSKeySelector(new JWSVerificationKeySelector<>(
                JWSAlgorithm.RS256, new ImmutableJWKSet<>(keyRing.publicJwkSet())));
        processor.setJWTClaimsSetVerifier(null);

        var decoder = new NimbusJwtDecoder(processor);
        decoder.setClaimSetConverter(MappedJwtClaimSetConverter.withDefaults(
                Map.of("iss", claim -> claim, "aud", claim -> claim)));
        decoder.setJwtValidator(AccessJwtDecoders.accessValidator(properties.issuer(), properties.accessAudience()));
        return token -> {
            var jwt = decoder.decode(token);
            long userId = Long.parseLong(jwt.getSubject());
            AuthRole role = AuthRole.valueOf(jwt.getClaimAsString("role"));
            int version = ((Number) jwt.getClaims().get("auth_version")).intValue();
            var authenticated = accounts.findById(userId)
                    .filter(account -> account.matchesAuthentication(role, version))
                    .orElseThrow(() -> new BadJwtException("Account authentication state does not match"));
            return new AuthenticatedAccountJwt(jwt, authenticated.id(), authenticated.email(), authenticated.role());
        };
    }
}
