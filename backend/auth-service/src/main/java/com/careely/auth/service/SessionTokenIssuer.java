package com.careely.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import com.careely.auth.domain.AuthAccount;
import com.careely.auth.domain.AuthRefreshSession;
import com.careely.auth.repository.AuthRefreshSessionRepository;
import com.careely.auth.token.JwtTokenService;
import org.springframework.stereotype.Component;

/**
 * 호출자의 트랜잭션에서 토큰을 발급하고 Refresh 세션 지문을 저장한다.
 */
@Component
public class SessionTokenIssuer {

    private final JwtTokenService tokens;
    private final AuthRefreshSessionRepository sessions;

    public SessionTokenIssuer(JwtTokenService tokens, AuthRefreshSessionRepository sessions) {
        this.tokens = tokens;
        this.sessions = sessions;
    }

    public TokenPair issueFor(AuthAccount account) {
        String accessToken = tokens.createAccessToken(account.id(), account.role(), account.authVersion());
        var refresh = tokens.issueRefreshToken(account.id(), account.role(), account.authVersion());
        sessions.save(new AuthRefreshSession(account, fingerprint(refresh.value()),
                refresh.issuedAt(), refresh.expiresAt()));
        return new TokenPair(accessToken, refresh.value());
    }

    static String fingerprint(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
