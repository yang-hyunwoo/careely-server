package com.careely.auth.domain;

import java.time.Instant;

import com.careely.auth.domain.enums.AccountStatus;
import com.careely.auth.token.AuthRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.Accessors;

/**
 * 이메일 자격 증명과 계정의 인증 상태를 보관한다.
 */
@Entity
@Table(name = "users")
@Getter
@Accessors(fluent = true)
public class AuthAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 254)
    private String email;

    @Column(length = 64)
    @Getter(AccessLevel.NONE)
    private String nicknameClaim;

    @Column(nullable = false, length = 255)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AuthRole role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Getter(AccessLevel.NONE)
    private AccountStatus status;

    @Column(nullable = false)
    private int authVersion;

    @Column(nullable = false)
    @Getter(AccessLevel.NONE)
    private Instant createdAt;

    @Column(nullable = false)
    @Getter(AccessLevel.NONE)
    private Instant updatedAt;

    protected AuthAccount() {
    }

    private AuthAccount(String email, String nicknameClaim, String passwordHash, Instant now) {
        this.email = email;
        this.nicknameClaim = nicknameClaim;
        this.passwordHash = passwordHash;
        this.role = AuthRole.USER;
        this.status = AccountStatus.ACTIVE;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static AuthAccount register(String email, String nicknameClaim, String passwordHash, Instant now) {
        return new AuthAccount(email, nicknameClaim, passwordHash, now);
    }

    public boolean canAuthenticate() {
        return status == AccountStatus.ACTIVE;
    }

    public boolean matchesAuthentication(AuthRole tokenRole, int tokenVersion) {
        return canAuthenticate() && role == tokenRole && authVersion == tokenVersion;
    }

    public void invalidateAuthentication(Instant now) {
        authVersion = Math.incrementExact(authVersion);
        updatedAt = now;
    }
}
