package com.careely.auth.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * 로그인 시 발급한 Refresh 토큰의 해시와 발급 조건을 보관한다.
 */
@Entity
@Table(name = "auth_refresh_sessions")
public class AuthRefreshSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private long userId;

    @Column(nullable = false, length = 64)
    private String tokenHash;

    @Column(nullable = false)
    private int authVersion;

    @Column(nullable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant consumedAt;

    protected AuthRefreshSession() {
    }

    public AuthRefreshSession(AuthAccount account, String tokenHash, Instant issuedAt, Instant expiresAt) {
        this.userId = account.id();
        this.tokenHash = tokenHash;
        this.authVersion = account.authVersion();
        this.expiresAt = expiresAt;
        this.createdAt = issuedAt;
    }

    public boolean isValidFor(int tokenVersion, Instant now) {
        return authVersion == tokenVersion && expiresAt.isAfter(now);
    }

    public boolean isConsumed() {
        return consumedAt != null;
    }

    public void consume(Instant now) {
        if (isConsumed() || !expiresAt.isAfter(now)) {
            throw new IllegalStateException("Refresh session cannot be consumed");
        }
        consumedAt = now;
    }
}
