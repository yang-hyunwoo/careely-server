package com.careely.auth.service;

import java.time.Clock;
import java.time.Instant;

import com.careely.auth.repository.AuthAccountRepository;
import com.careely.auth.repository.AuthRefreshSessionRepository;
import com.careely.auth.token.JwtTokenService;
import com.careely.spring.exception.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 계정 단위로 Refresh 교체와 재사용에 따른 세션 폐기를 직렬화한다.
 */
@Service
public class AuthRefreshService {

    private final JwtTokenService tokens;
    private final AuthAccountRepository accounts;
    private final AuthRefreshSessionRepository sessions;
    private final SessionTokenIssuer issuer;
    private final Clock clock;

    public AuthRefreshService(
            JwtTokenService tokens,
            AuthAccountRepository accounts,
            AuthRefreshSessionRepository sessions,
            SessionTokenIssuer issuer,
            Clock clock
    ) {
        this.tokens = tokens;
        this.accounts = accounts;
        this.sessions = sessions;
        this.issuer = issuer;
        this.clock = clock;
    }

    @Transactional(noRollbackFor = RefreshTokenReuseException.class)
    public TokenPair refreshTokens(String token) {
        JwtTokenService.RefreshIdentity identity = verifyRefreshToken(token);
        var account = accounts.findByIdForAuthenticationUpdate(identity.userId())
                .orElseThrow(this::invalidRefresh);
        if (!account.canAuthenticate()) {
            throw new ApiException(AuthErrorCode.ACCOUNT_BLOCKED);
        }
        if (!account.matchesAuthentication(identity.role(), identity.authVersion())) {
            throw invalidRefresh();
        }

        var session = sessions.findByUserIdAndTokenHash(identity.userId(), SessionTokenIssuer.fingerprint(token))
                .orElseThrow(this::invalidRefresh);
        Instant now = clock.instant();
        if (!session.isValidFor(identity.authVersion(), now)) {
            throw invalidRefresh();
        }
        if (session.isConsumed()) {
            account.invalidateAuthentication(now);
            sessions.deleteUnconsumedSessions(identity.userId());
            throw new RefreshTokenReuseException();
        }

        session.consume(now);
        return issuer.issueFor(account);
    }

    private JwtTokenService.RefreshIdentity verifyRefreshToken(String token) {
        try {
            return tokens.verifyRefreshToken(token);
        } catch (IllegalArgumentException exception) {
            throw invalidRefresh();
        }
    }

    private ApiException invalidRefresh() {
        return new ApiException(AuthErrorCode.INVALID_REFRESH_TOKEN);
    }
}
