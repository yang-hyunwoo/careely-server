package com.careely.auth.token;

import org.springframework.security.oauth2.jwt.Jwt;

/**
 * 검증된 Access JWT와 인증 시점에 확인한 계정 정보를 보관한다.
 */
public final class AuthenticatedAccountJwt extends Jwt {

    private final long accountId;
    private final String email;
    private final AuthRole role;

    public AuthenticatedAccountJwt(Jwt jwt, long accountId, String email, AuthRole role) {
        super(jwt.getTokenValue(), jwt.getIssuedAt(), jwt.getExpiresAt(), jwt.getHeaders(), jwt.getClaims());
        this.accountId = accountId;
        this.email = email;
        this.role = role;
    }

    public long accountId() {
        return accountId;
    }

    public String email() {
        return email;
    }

    public AuthRole role() {
        return role;
    }
}
